"""Chat with a model trained on conversations.

    python chat.py                    # the latest chat model, checkpoints/chat_v2
    python chat.py --name chat_v1

How it works: the model only ever predicts the next character. We keep the whole
conversation as text ("User: ...\nBot: ...\n"), add "User: <what you typed>\nBot: ",
and let the model continue until it writes a newline. That newline means "my turn is over".
This is exactly how big chat models work too, just with special tokens instead of "User:".
"""
import argparse

import torch
import torch.nn.functional as F

from model import GPT, ModelConfig
from paths import checkpoint

p = argparse.ArgumentParser()
p.add_argument("--name", default="chat_v2", help="uses checkpoints/<name>")
p.add_argument("--temperature", type=float, default=0.25)
p.add_argument("--max_reply", type=int, default=200, help="max characters per reply")
args = p.parse_args()

ck = torch.load(checkpoint(args.name), map_location="cpu")
cfg = ModelConfig(**ck["cfg"])
model = GPT(cfg)
model.load_state_dict(ck["model"])
model.eval()
chars = ck["meta"]["chars"]
stoi = {c: i for i, c in enumerate(chars)}


@torch.no_grad()
def reply(history):
    # characters the model never saw are lower-cased if possible, otherwise skipped
    ids = [stoi.get(c, stoi.get(c.lower())) for c in history]
    ids = [i for i in ids if i is not None]
    out = []
    for _ in range(args.max_reply):
        ctx = torch.tensor([ids[-cfg.block_size:]])
        logits = model(ctx)[0][0, -1] / args.temperature
        nxt = torch.multinomial(F.softmax(logits, dim=-1), 1).item()
        ch = chars[nxt]
        if ch == "\n":               # end of the bot's turn
            break
        out.append(ch)
        ids.append(nxt)
    return "".join(out).strip()


print(f"Chatting with the tiny model ({model.num_params() / 1e6:.1f}M params). "
      "Type 'quit' to exit, 'reset' to start over.")
history = ""
while True:
    try:
        user = input("\nYou: ").strip()
    except (EOFError, KeyboardInterrupt):
        break
    if user.lower() in ("quit", "exit"):
        break
    if user.lower() == "reset":
        history = ""
        print("(conversation cleared)")
        continue
    if not user:
        continue
    history += f"User: {user}\nBot: "
    answer = reply(history)
    print(f"Bot: {answer}")
    history += answer + "\n"
