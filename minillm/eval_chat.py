"""Score chat models on things they should copy or compute.

    python eval_chat.py chat_v1 chat_v2       # compare checkpoints side by side
                                              # (also saved to logs/evals/chat_v1_vs_chat_v2.txt)

Decoding is greedy (always the single most likely character), so results are repeatable.
Each test is a short conversation. It passes if Mini's reply contains the right name,
color or food, or ends with the right number. The names, colors and foods here are NOT
in the training lists, except the "from training list" names.
"""
import argparse
import random
import re

import torch

from model import GPT, ModelConfig
from paths import LOGS, checkpoint

SEEN_NAMES = ["Rahul", "Priya", "Arjun", "Emma", "Omar", "Meera", "Lucas", "Neha"]
NEW_NAMES = ["Olivia", "Daniel", "Rohan", "Grace", "Nikhil", "Chloe", "Ishaan", "Kavya", "Ethan", "Pooja"]
NEW_COLORS = ["scarlet", "azure", "jade", "khaki", "mustard", "plum", "rust", "slate"]
NEW_FOODS = ["khichdi", "lasagna", "poha", "muffins", "risotto", "upma", "burritos", "halwa"]


def made_up_names(n, seed=7):
    """Names built from random letters (a different recipe from the training syllables)."""
    rng = random.Random(seed)
    cons, vow = "bcdfghjklmnprstwy", "aeiou"
    return ["".join(rng.choice(cons) + rng.choice(vow) for _ in range(rng.randint(2, 3))).capitalize()
            for _ in range(n)]


class Bot:
    def __init__(self, name):
        ck = torch.load(checkpoint(name), map_location="cpu")
        self.cfg = ModelConfig(**ck["cfg"])
        self.model = GPT(self.cfg)
        self.model.load_state_dict(ck["model"])
        self.model.eval()
        self.chars = ck["meta"]["chars"]
        self.stoi = {c: i for i, c in enumerate(self.chars)}

    @torch.no_grad()
    def reply(self, history, max_chars=80):
        ids = [self.stoi[c] for c in history if c in self.stoi]
        out = []
        for _ in range(max_chars):
            logits = self.model(torch.tensor([ids[-self.cfg.block_size:]]))[0][0, -1]
            nxt = int(logits.argmax())
            if self.chars[nxt] == "\n":
                break
            out.append(self.chars[nxt])
            ids.append(nxt)
        return "".join(out)


def last_number(text):
    nums = re.findall(r"\d+", text)
    return int(nums[-1]) if nums else None


def tests():
    """(category, conversation, expected) triples. A tuple conversation means: say the
    first part, let Mini answer, then ask the follow-up question."""
    t = []
    for n in SEEN_NAMES:
        t.append(("name from the training list", f"User: my name is {n}\nBot: ", n))
    for n in NEW_NAMES:
        t.append(("new real name", f"User: my name is {n}\nBot: ", n))
    for n in made_up_names(10):
        t.append(("made-up name", f"User: my name is {n}\nBot: ", n))
    for n in NEW_NAMES[:6]:
        t.append(("name typed in lowercase", f"User: my name is {n.lower()}\nBot: ", n.lower()))
    for n in NEW_NAMES[:8]:
        t.append(("remembers your name", (f"User: my name is {n}\nBot: ", "what is my name"), n))
    rng = random.Random(1)
    for _ in range(30):
        a, b = rng.randint(0, 9), rng.randint(0, 9)
        t.append(("addition (0-9)", f"User: what is {a} plus {b}\nBot: ", a + b))
    for _ in range(20):
        a, b = sorted((rng.randint(0, 9), rng.randint(0, 9)), reverse=True)
        t.append(("subtraction (0-9)", f"User: what is {a} minus {b}\nBot: ", a - b))
    for c in NEW_COLORS:
        t.append(("repeats a new color",
                  f"User: what is your favorite color\nBot: My favorite color is blue.\nUser: i like {c}\nBot: ", c))
    for f in NEW_FOODS:
        t.append(("repeats a new food",
                  f"User: what is your favorite food\nBot: I can't eat, but people say pizza is great.\n"
                  f"User: i love {f}\nBot: ", f))
    return t


def main():
    p = argparse.ArgumentParser()
    p.add_argument("outs", nargs="*", default=["chat_v1", "chat_v2"], help="checkpoint names, e.g. chat_v1 chat_v2")
    p.add_argument("--show", type=int, default=2, help="example replies to print per test")
    args = p.parse_args()

    report = []                      # everything printed is also saved to logs/evals/

    def say(line=""):
        print(line, flush=True)
        report.append(line)

    cases = tests()
    scores, examples = {}, {}
    for out in args.outs:
        bot = Bot(out)
        for cat, conv, want in cases:
            if isinstance(conv, tuple):
                first, follow = conv
                history = first + bot.reply(first) + f"\nUser: {follow}\nBot: "
            else:
                history = conv
            r = bot.reply(history)
            ok = (last_number(r) == want) if isinstance(want, int) else (want in r)
            s = scores.setdefault(out, {}).setdefault(cat, [0, 0])
            s[0] += ok
            s[1] += 1
            ex = examples.setdefault((out, cat), [])
            if len(ex) < args.show:
                said = history.rstrip().split("User: ")[-1].split("\n")[0]
                ex.append((said, r, ok))
        print(f"evaluated {out}", flush=True)

    cats = list(dict.fromkeys(c for c, _, _ in cases))
    w = max(len(c) for c in cats)
    say("test".ljust(w) + "".join(f" | {o:>12}" for o in args.outs))
    say("-" * w + "".join("-+-" + "-" * 12 for _ in args.outs))
    for c in cats:
        say(c.ljust(w) + "".join(f" | {scores[o][c][0]:>5} / {scores[o][c][1]:<4}" for o in args.outs))
    say("-" * w + "".join("-+-" + "-" * 12 for _ in args.outs))
    say("TOTAL".ljust(w) + "".join(
        f" | {sum(v[0] for v in scores[o].values()):>5} / {sum(v[1] for v in scores[o].values()):<4}"
        for o in args.outs))

    for out in args.outs:
        say(f"\nexamples from {out}:")
        for c in cats:
            for said, r, ok in examples[(out, c)]:
                say(f"  {'OK ' if ok else 'BAD'} [{c}] {said!r} -> {r!r}")

    path = LOGS / "evals" / f"{'_vs_'.join(args.outs)}.txt"
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text("\n".join(report) + "\n", encoding="utf-8")
    print(f"\nsaved to {path}")


if __name__ == "__main__":
    main()
