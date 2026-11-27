"""Print parameter counts and memory needs for every preset without allocating real memory."""
import torch

from configs import MODELS
from model import GPT

for name, cfg in MODELS.items():
    with torch.device("meta"):          # builds the model shape-only, uses ~0 RAM
        n = GPT(cfg).num_params()
    # rough training memory: bf16 weights+grads (4B) + fp32 master + Adam m,v (12B) = 16 bytes/param
    print(f"{name:6s} {n / 1e6:10.1f}M params | weights bf16 {n * 2 / 1e9:6.2f} GB "
          f"| full training state ~{n * 16 / 1e9:6.1f} GB (+activations)")
