"""Generate text from a trained checkpoint (continues whatever you type).

    python sample.py --name code --prompt "def " --tokens 400
    python sample.py --name code --interactive
"""
import argparse

import torch

from model import GPT, ModelConfig
from paths import checkpoint

p = argparse.ArgumentParser()
p.add_argument("--name", default="code", help="uses checkpoints/<name>")
p.add_argument("--prompt", default="\n")
p.add_argument("--tokens", type=int, default=300)
p.add_argument("--temperature", type=float, default=0.8)
p.add_argument("--interactive", action="store_true", help="keep asking for prompts")
args = p.parse_args()

ck = torch.load(checkpoint(args.name), map_location="cpu")
model = GPT(ModelConfig(**ck["cfg"]))
model.load_state_dict(ck["model"])
model.eval()

chars = ck["meta"]["chars"]
stoi = {c: i for i, c in enumerate(chars)}


def complete(prompt):
    ids = [stoi[c] for c in prompt if c in stoi] or [0]
    out = model.generate(torch.tensor([ids]), args.tokens, temperature=args.temperature)
    return "".join(chars[i] for i in out[0].tolist())


if args.interactive:
    print("Type a prompt and press Enter (empty line or Ctrl+C to quit).")
    while True:
        try:
            prompt = input("\nprompt> ")
        except (EOFError, KeyboardInterrupt):
            break
        if not prompt:
            break
        print(complete(prompt))
else:
    print(complete(args.prompt))
