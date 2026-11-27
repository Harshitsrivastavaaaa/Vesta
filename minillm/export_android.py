"""Export a trained checkpoint into the Android app.

    python export_android.py                  # checkpoints/chat_v2 (what the app ships with)
    python export_android.py --name chat_v1

Writes into ../android/app/src/main/assets/:
  model.bin   - header + all weights as little-endian float32
  vocab.json  - the characters, in token-id order
and a test fixture (../android/app/src/test/resources/reference.txt) holding logits computed
by PyTorch, so the Kotlin unit test can prove the phone gets exactly the same answers.

model.bin layout (all int32/float32, little-endian):
  magic "MINI", version 1, vocab, block_size, n_layer, n_head, d_model, d_ff
  embed[vocab, d_model]                    (also used as the output layer: weights are tied)
  per layer: norm1[d], qkv[3d, d], proj[d, d], norm2[d], gate[ff, d], up[ff, d], down[d, ff]
  final norm[d]
"""
import argparse
import json
import struct

import torch

from model import GPT, ModelConfig
from paths import ANDROID_SRC as APP, checkpoint


def tensors_in_order(sd, n_layer):
    yield sd["embed.weight"]
    for i in range(n_layer):
        b = f"blocks.{i}."
        for name in ("norm1.weight", "attn.qkv.weight", "attn.proj.weight", "norm2.weight",
                     "mlp.gate.weight", "mlp.up.weight", "mlp.down.weight"):
            yield sd[b + name]
    yield sd["norm.weight"]


def main():
    p = argparse.ArgumentParser()
    p.add_argument("--name", default="chat_v2", help="exports checkpoints/<name>")
    args = p.parse_args()

    ck = torch.load(checkpoint(args.name), map_location="cpu")
    cfg = ModelConfig(**ck["cfg"])
    chars = ck["meta"]["chars"]
    sd = ck["model"]

    assets = APP / "main" / "assets"
    assets.mkdir(parents=True, exist_ok=True)
    with open(assets / "model.bin", "wb") as f:
        f.write(b"MINI")
        f.write(struct.pack("<7i", 1, cfg.vocab_size, cfg.block_size, cfg.n_layer,
                            cfg.n_head, cfg.d_model, cfg.d_ff))
        for t in tensors_in_order(sd, cfg.n_layer):
            f.write(t.float().contiguous().numpy().astype("<f4").tobytes())
    (assets / "vocab.json").write_text(json.dumps(chars), encoding="utf-8")

    # Reference logits from PyTorch for the unit test.
    model = GPT(cfg)
    model.load_state_dict(sd)
    model.eval()
    stoi = {c: i for i, c in enumerate(chars)}
    text = "User: hi\nBot: Hello! How can I help you today?\nUser: tell me a joke\nBot: "
    ids = [stoi[c] for c in text if c in stoi]
    with torch.no_grad():
        logits = model(torch.tensor([ids]))[0][0]          # (T, vocab)
    res = APP / "test" / "resources"
    res.mkdir(parents=True, exist_ok=True)
    with open(res / "reference.txt", "w", encoding="utf-8") as f:
        f.write(" ".join(map(str, ids)) + "\n")
        for row in logits.numpy():
            f.write(" ".join(f"{v:.6f}" for v in row) + "\n")

    size = (assets / "model.bin").stat().st_size
    print(f"exported {model.num_params():,} params ({size / 1e6:.1f} MB), vocab {len(chars)} -> {assets}")


if __name__ == "__main__":
    main()
