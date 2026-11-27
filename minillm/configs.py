"""Model + training presets. Same architecture, different sizes.

  tiny   ~0.8M params  - trains on THIS PC's CPU in minutes (character-level)
  small  ~11M params   - CPU overnight, or minutes on any modern GPU
  2b     ~2.0B params  - needs a BPE tokenizer, ~40B+ tokens and a multi-GPU cluster

Run `python count_params.py` to see exact parameter counts without allocating memory.
"""
from model import ModelConfig

MODELS = {
    "tiny": ModelConfig(block_size=128, n_layer=4, n_head=4, d_model=128, d_ff=344, dropout=0.1),
    # same size as tiny, but sees 256 characters so it remembers a few chat turns back
    "chat": ModelConfig(block_size=256, n_layer=4, n_head=4, d_model=128, d_ff=344, dropout=0.1),
    "small": ModelConfig(block_size=256, n_layer=6, n_head=6, d_model=384, d_ff=1024, dropout=0.1),
    # Llama-style 2B: 24 layers x 2560 wide, 32k BPE vocab, 4k context.
    "2b": ModelConfig(vocab_size=32000, block_size=4096, n_layer=24, n_head=20,
                      d_model=2560, d_ff=6912, dropout=0.0),
}

TRAIN = {
    "tiny":  dict(batch_size=32, grad_accum=1,  lr=2e-3, warmup=100, max_iters=2000, eval_every=200),
    "chat":  dict(batch_size=16, grad_accum=1,  lr=2e-3, warmup=100, max_iters=1500, eval_every=100),
    "small": dict(batch_size=32, grad_accum=2,  lr=1e-3, warmup=200, max_iters=5000, eval_every=250),
    "2b":    dict(batch_size=4,  grad_accum=64, lr=3e-4, warmup=2000, max_iters=100_000, eval_every=1000),
}
