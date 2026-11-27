# minillm: language models from scratch

A complete, readable GPT-style language model in plain PyTorch. It uses the same building blocks
as Llama, Gemma and Qwen: RMSNorm, rotary position embeddings (RoPE), a SwiGLU MLP and tied
embeddings. **One codebase covers every size**, from the 0.8M-parameter models trained on this PC
to the `2b` preset (1.985B parameters), which is the same code with bigger numbers.

## Layout

Every script finds its files through [paths.py](paths.py), and a run **name** ties them together:

| Folder | Holds | Written by |
|---|---|---|
| `datasets/<name>.txt` | raw text | `make_chat_data.py`, or bring your own |
| `data/<name>/` | `train.bin`, `val.bin`, `meta.json` (the vocabulary) | `prepare.py` |
| `checkpoints/<name>/ckpt.pt` | model weights + optimizer + config | `train.py` |
| `../logs/training/<name>.txt` | training progress | `train.py` |
| `../logs/evals/` | score tables | `eval_chat.py` |

| Preset | Params | Where it trains |
|---|---|---|
| `tiny` | 0.8M (128-character context) | this PC's CPU, minutes to an hour |
| `chat` | 0.8M (256-character context) | this PC's CPU, about an hour |
| `small` | 10.7M | CPU overnight, or minutes on a GPU |
| `2b` | 1.985B | a multi-GPU cluster (see below) |

## Scripts

| Script | Does |
|---|---|
| `model.py` | the transformer (read this first) |
| `configs.py` | size presets and training settings |
| `make_chat_data.py --name chat_v2` | writes synthetic conversations to `datasets/chat_v2.txt` |
| `prepare.py <file> --name <name> [--vocab <other>]` | tokenizes text into `data/<name>` |
| `train.py --name <name> --size <preset> [--init_from <other>] [--resume]` | trains, saving to `checkpoints/<name>` |
| `eval_chat.py chat_v1 chat_v2` | tests names, sums, colours and foods; prints a side-by-side table |
| `chat.py [--name chat_v2]` | chat with a chat model |
| `sample.py --name code --prompt "def "` | continue text with any model |
| `export_android.py [--name chat_v2]` | copies a checkpoint into the Android app and writes the Kotlin test fixture |
| `count_params.py` | parameter and memory math for every preset |

## Train on your own text
```powershell
python prepare.py path\to\book.txt --name book
python train.py --name book --size tiny
python sample.py --name book --prompt "Once upon a time" --tokens 300
```

## How the chat models were made
1. **chat_v1:** 6,000 synthetic conversations (`datasets/chat_v1.txt`), 1,500 steps from scratch.
   It learned the User/Bot format, greetings, feelings, jokes and facts.
2. **chat_v2:** `chat_v1` fine-tuned on `datasets/chat_v2.txt`, which adds made-up names, long colour and
   food lists, "repeat after me", and sums that are always restated ("3 plus 4 is 7"). After 700 steps,
   additions went from 4/30 to 18/30 correct. Copying names hasn't been learned yet: the training
   kept stopping with a PyTorch crash on this PC, so it needs more steps.

The crash is an access violation inside PyTorch on this CPU (`c10.dll`), not in this code. Checkpoints
save every 100 steps, so `--resume` loses at most a few minutes.

## What changes to reach a real 2B model
1. **Tokenizer:** a 32k BPE tokenizer (`sentencepiece` or `tokenizers`) instead of characters; store
   ids as `uint32`.
2. **Data:** about 40B+ tokens (≈20 per parameter, the Chinchilla rule), e.g. FineWeb-Edu.
3. **Compute:** ≈ 6 × 2e9 × 40e9 ≈ 5e20 FLOPs, roughly 1–2 weeks on 8×H100. Training state is about
   32 GB before activations, so shard it with FSDP or DeepSpeed.
4. **Code:** add `torch.compile`, FlashAttention, FSDP and a streaming data loader.
