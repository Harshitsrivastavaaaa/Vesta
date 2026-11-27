"""Where everything lives, so every script agrees on the folder layout.

    minillm/
      datasets/<name>.txt       raw text, e.g. made by make_chat_data.py
      data/<name>/              tokenized by prepare.py: train.bin, val.bin, meta.json
      checkpoints/<name>/       trained weights: ckpt.pt
    logs/training/<name>.txt    training progress, written by train.py
    logs/evals/                 test scores, written by eval_chat.py
    android/                    the phone app; export_android.py copies a checkpoint into it

A run "name" ties them together: `python train.py --name chat_v2` reads data/chat_v2,
writes checkpoints/chat_v2/ckpt.pt and logs to logs/training/chat_v2.txt.
"""
from pathlib import Path

ROOT = Path(__file__).resolve().parent          # .../Voice Agent/minillm
PROJECT = ROOT.parent                           # .../Voice Agent
DATASETS = ROOT / "datasets"
DATA = ROOT / "data"
CHECKPOINTS = ROOT / "checkpoints"
LOGS = PROJECT / "logs"
ANDROID_SRC = PROJECT / "android" / "app" / "src"


def data_dir(name: str) -> Path:
    return DATA / name


def checkpoint(name: str) -> Path:
    return CHECKPOINTS / name / "ckpt.pt"
