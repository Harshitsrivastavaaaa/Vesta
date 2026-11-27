"""Train (or fine-tune) a model on data/<name>.

    python train.py --name code --size tiny                          # from scratch
    python train.py --name chat_v2 --size chat --init_from chat_v1   # fine-tune chat_v1 on data/chat_v2
    python train.py --name chat_v2 --size chat --resume              # continue after a pause or crash
    python train.py --name code --size tiny --max_iters 300          # quick test

Saves checkpoints/<name>/ckpt.pt whenever the validation loss improves (every eval_every
steps), and writes its progress to logs/training/<name>.txt as well as the screen.
"""
import argparse
import json
import math
import os
import time
from dataclasses import asdict, replace

import numpy as np
import torch

from configs import MODELS, TRAIN
from model import GPT
from paths import LOGS, checkpoint, data_dir


def get_batch(data_path, split, cfg, batch_size, device):
    data = np.memmap(data_path / f"{split}.bin", dtype=np.uint16, mode="r")
    ix = np.random.randint(0, len(data) - cfg.block_size - 1, size=batch_size)
    x = torch.from_numpy(np.stack([data[i:i + cfg.block_size] for i in ix]).astype(np.int64))
    y = torch.from_numpy(np.stack([data[i + 1:i + 1 + cfg.block_size] for i in ix]).astype(np.int64))
    return x.to(device), y.to(device)


@torch.no_grad()
def estimate_loss(model, data_path, cfg, batch_size, device, iters=20):
    model.eval()
    out = {}
    for split in ("train", "val"):
        losses = [model(*get_batch(data_path, split, cfg, batch_size, device))[1].item() for _ in range(iters)]
        out[split] = sum(losses) / len(losses)
    model.train()
    return out


def lr_at(it, lr, warmup, max_iters):
    """Linear warmup, then cosine decay to 10% of peak."""
    if it < warmup:
        return lr * (it + 1) / warmup
    progress = (it - warmup) / max(1, max_iters - warmup)
    return 0.1 * lr + 0.9 * lr * 0.5 * (1 + math.cos(math.pi * min(progress, 1.0)))


def main():
    p = argparse.ArgumentParser()
    p.add_argument("--name", required=True, help="reads data/<name>, writes checkpoints/<name>")
    p.add_argument("--size", default="tiny", choices=MODELS)
    p.add_argument("--init_from", help="start from checkpoints/<INIT_FROM> (fine-tuning; same vocabulary)")
    p.add_argument("--resume", action="store_true", help="continue from checkpoints/<name>")
    p.add_argument("--max_iters", type=int)
    p.add_argument("--batch_size", type=int)
    p.add_argument("--lr", type=float, help="peak learning rate")
    p.add_argument("--warmup", type=int, help="warmup steps")
    args = p.parse_args()

    data_path = data_dir(args.name)
    ckpt_path = checkpoint(args.name)
    ckpt_path.parent.mkdir(parents=True, exist_ok=True)
    log_path = LOGS / "training" / f"{args.name}.txt"
    log_path.parent.mkdir(parents=True, exist_ok=True)

    def log(msg):
        print(msg, flush=True)
        with open(log_path, "a", encoding="utf-8") as f:
            f.write(msg + "\n")

    device = "cuda" if torch.cuda.is_available() else "cpu"
    if device == "cpu":
        torch.set_num_threads(os.cpu_count() or 1)
    tcfg = dict(TRAIN[args.size])
    for k in ("max_iters", "batch_size", "lr", "warmup"):
        if getattr(args, k) is not None:
            tcfg[k] = getattr(args, k)

    meta = json.loads((data_path / "meta.json").read_text(encoding="utf-8"))
    cfg = replace(MODELS[args.size], vocab_size=len(meta["chars"]))

    model = GPT(cfg).to(device)
    opt = torch.optim.AdamW(model.parameters(), lr=tcfg["lr"], betas=(0.9, 0.95), weight_decay=0.1)
    start, best_val = 0, float("inf")
    if args.init_from and not (args.resume and ckpt_path.exists()):
        init = torch.load(checkpoint(args.init_from), map_location=device)
        if init["meta"]["chars"] != meta["chars"]:
            raise SystemExit("--init_from needs the same vocabulary: run prepare.py with "
                             f"--vocab {args.init_from}")
        model.load_state_dict(init["model"])
        log(f"fine-tuning: starting from checkpoints/{args.init_from}")
    if args.resume and ckpt_path.exists():
        ck = torch.load(ckpt_path, map_location=device)
        model.load_state_dict(ck["model"])
        opt.load_state_dict(ck["opt"])
        start, best_val = ck["iter"] + 1, ck["best_val"]
        log(f"resumed from iter {start}")

    log(f"{args.name} | {args.size}: {model.num_params() / 1e6:.2f}M params on {device} | {tcfg}")
    use_bf16 = device == "cuda" and torch.cuda.is_bf16_supported()
    t0 = time.time()
    for it in range(start, tcfg["max_iters"]):
        for g in opt.param_groups:
            g["lr"] = lr_at(it, tcfg["lr"], tcfg["warmup"], tcfg["max_iters"])

        if it % tcfg["eval_every"] == 0 or it == tcfg["max_iters"] - 1:
            losses = estimate_loss(model, data_path, cfg, tcfg["batch_size"], device)
            log(f"iter {it:5d} | train {losses['train']:.3f} | val {losses['val']:.3f}")
            if losses["val"] < best_val:
                best_val = losses["val"]
                torch.save({"model": model.state_dict(), "opt": opt.state_dict(), "iter": it,
                            "best_val": best_val, "cfg": asdict(cfg), "meta": meta}, ckpt_path)

        for _ in range(tcfg["grad_accum"]):
            x, y = get_batch(data_path, "train", cfg, tcfg["batch_size"], device)
            with torch.autocast(device_type=device, dtype=torch.bfloat16, enabled=use_bf16):
                _, loss = model(x, y)
            (loss / tcfg["grad_accum"]).backward()
        torch.nn.utils.clip_grad_norm_(model.parameters(), 1.0)
        opt.step()
        opt.zero_grad(set_to_none=True)

        if it % 50 == 0:
            dt = time.time() - t0
            log(f"  it {it:5d} loss {loss.item():.3f} lr {opt.param_groups[0]['lr']:.2e} ({dt:.0f}s)")

    log(f"done. best val loss {best_val:.3f} -> {ckpt_path}")


if __name__ == "__main__":
    main()
