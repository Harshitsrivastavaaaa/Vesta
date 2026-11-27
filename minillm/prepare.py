"""Turn a text file into train/val token files using a character-level tokenizer.

    python prepare.py datasets/chat_v2.txt --name chat_v2
    python prepare.py my_book.txt --name book
    python prepare.py datasets/chat_v2.txt --name chat_v2 --vocab chat_v1   # keep chat_v1's vocabulary,
                                                                           # needed to fine-tune chat_v1
Character-level means every distinct character is one token - no extra libraries,
perfect for learning. Real 2B models use a BPE tokenizer (see README).
Writes data/<name>/train.bin and val.bin (uint16 token ids) and data/<name>/meta.json (the vocabulary).
"""
import argparse
import json
from pathlib import Path

import numpy as np

from paths import data_dir


def main():
    p = argparse.ArgumentParser()
    p.add_argument("text_file")
    p.add_argument("--name", required=True, help="writes data/<name>/")
    p.add_argument("--vocab", help="reuse the vocabulary of data/<VOCAB>/ (to fine-tune that model)")
    args = p.parse_args()

    out = data_dir(args.name)
    text = Path(args.text_file).read_text(encoding="utf-8", errors="ignore")
    if args.vocab:
        chars = json.loads((data_dir(args.vocab) / "meta.json").read_text(encoding="utf-8"))["chars"]
        unknown = sorted(set(text) - set(chars))
        if unknown:
            print(f"dropping characters the vocabulary doesn't have: {''.join(unknown)!r}")
            keep = set(chars)
            text = "".join(c for c in text if c in keep)
    else:
        chars = sorted(set(text))
    stoi = {c: i for i, c in enumerate(chars)}
    ids = np.array([stoi[c] for c in text], dtype=np.uint16)

    split = int(0.9 * len(ids))
    out.mkdir(parents=True, exist_ok=True)
    ids[:split].tofile(out / "train.bin")
    ids[split:].tofile(out / "val.bin")
    (out / "meta.json").write_text(json.dumps({"chars": chars}), encoding="utf-8")
    print(f"{len(text):,} chars | vocab {len(chars)} | train {split:,} | val {len(ids) - split:,} tokens -> {out}")


if __name__ == "__main__":
    main()
