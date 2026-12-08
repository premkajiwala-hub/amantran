#!/usr/bin/env python3
"""Builds the name-spelling model in android/app/src/main/assets/indicxlit/ from AI4Bharat's
official IndicXlit v1.0 release (English letters -> 21 Indian scripts; MIT, (c) 2022 AI4Bharat).

    pip install torch numpy           (torch 1.13 or newer; fairseq is not needed)
    python tools/indicxlit/export_onnx.py [--zip indicxlit-en-indic-v1.0.zip]

Without --zip it downloads the release file (127 MB). Both the zip and the checkpoint inside it
are checked against their SHA-256 before anything is written. Writes, full precision (float32,
nothing compressed, so its answers are the official model's):

  indicxlit-encoder.onnx  src [1, S] int64 (__<lang>__, the letters, </s>) -> cross_k, cross_v
                          [6, 1, 4, S, 64], each decoder layer's keys and values over the word
  indicxlit-decoder.onnx  one decoding step with its own self-attention cache: token [B, 1],
                          pos [1] (the step, from 0), self_k/self_v [6, B, 4, T, 64], cross_k,
                          cross_v -> logp [B, 806] log-probabilities, new_k/new_v [6, B, 4, T+1, 64]
  indicxlit-vocab.txt     "s<TAB>symbol" for the 54 source ids, then "t<TAB>symbol" for the 806
                          target ids, in id order

The checkpoint's weights are loaded into the small PyTorch modules below, which follow fairseq's
TransformerEncoder/Decoder as IndicXlit configures them (pre-norm, layernorm_embedding,
sinusoidal positions from padding_idx + 1, embeddings scaled by sqrt(256), GELU). The module
layout follows scripts/export_indicxlit.py in wasi-master/wmkeyboard-data (MIT, (c) 2026 Wasi
Master). tools/indicxlit/compare_official.py checks the result against the official engine.
"""
import argparse
import hashlib
import math
import os
import tempfile
import urllib.request
import zipfile

import torch
import torch.nn as nn
import torch.nn.functional as F

URL = "https://github.com/AI4Bharat/IndicXlit/releases/download/v1.0/indicxlit-en-indic-v1.0.zip"
ZIP_SHA256 = "31dabc448c14dfac03015763d35cc4c895d8ee2b831fe23c64a5c5aea4f169ca"
CHECKPOINT_SHA256 = "2f03fe0dfb2edc40f3c11f9293c4feda4fa8ed5366fec2981391606f224a09f7"
# fairseq adds a token per language after the dictionary's entries, in lang_list.txt's order.
LANGS = "en as bn brx gom gu hi kn ks mai ml mni mr ne or pa sa sd si ta te ur".split()
PAD, EOS = 1, 2
LAYERS, HEADS, HEAD_DIM, WIDTH, FFN = 6, 4, 64, 256, 1024
HERE = os.path.dirname(os.path.abspath(__file__))
OUT = os.path.join(HERE, "..", "..", "android", "app", "src", "main", "assets", "indicxlit")


def sha256(path):
    h = hashlib.sha256()
    with open(path, "rb") as f:
        for block in iter(lambda: f.read(1 << 20), b""):
            h.update(block)
    return h.hexdigest()


def load_dict(lines):
    syms = ["<s>", "<pad>", "</s>", "<unk>"]
    syms += [line.rstrip("\n").rsplit(" ", 1)[0] for line in lines]
    return syms + [f"__{lang}__" for lang in LANGS]


def sinusoidal(num, dim):
    half = dim // 2
    step = math.log(10000) / (half - 1)
    freqs = torch.exp(torch.arange(half, dtype=torch.float) * -step)
    table = torch.arange(num, dtype=torch.float).unsqueeze(1) * freqs.unsqueeze(0)
    table = torch.cat([torch.sin(table), torch.cos(table)], dim=1)
    table[PAD] = 0
    return table


class Attention(nn.Module):
    def __init__(self):
        super().__init__()
        self.k_proj, self.v_proj, self.q_proj, self.out_proj = (nn.Linear(WIDTH, WIDTH) for _ in range(4))

    def heads(self, x, proj):
        return proj(x).view(x.shape[0], x.shape[1], HEADS, HEAD_DIM).transpose(1, 2)

    def attend(self, q, k, v):
        a = torch.softmax(q @ k.transpose(-1, -2), dim=-1) @ v
        return self.out_proj(a.transpose(1, 2).reshape(q.shape[0], q.shape[2], WIDTH))

    def query(self, x):
        return self.heads(x, self.q_proj) * HEAD_DIM ** -0.5


class EncoderLayer(nn.Module):
    def __init__(self):
        super().__init__()
        self.self_attn = Attention()
        self.self_attn_layer_norm = nn.LayerNorm(WIDTH)
        self.fc1, self.fc2 = nn.Linear(WIDTH, FFN), nn.Linear(FFN, WIDTH)
        self.final_layer_norm = nn.LayerNorm(WIDTH)

    def forward(self, x):
        y = self.self_attn_layer_norm(x)
        a = self.self_attn
        x = x + a.attend(a.query(y), a.heads(y, a.k_proj), a.heads(y, a.v_proj))
        return x + self.fc2(F.gelu(self.fc1(self.final_layer_norm(x))))


class DecoderLayer(nn.Module):
    def __init__(self):
        super().__init__()
        self.self_attn = Attention()
        self.self_attn_layer_norm = nn.LayerNorm(WIDTH)
        self.encoder_attn = Attention()
        self.encoder_attn_layer_norm = nn.LayerNorm(WIDTH)
        self.fc1, self.fc2 = nn.Linear(WIDTH, FFN), nn.Linear(FFN, WIDTH)
        self.final_layer_norm = nn.LayerNorm(WIDTH)


class Encoder(nn.Module):
    def __init__(self, vocab):
        super().__init__()
        self.embed_tokens = nn.Embedding(vocab, WIDTH, padding_idx=PAD)
        self.layernorm_embedding = nn.LayerNorm(WIDTH)
        self.layers = nn.ModuleList(EncoderLayer() for _ in range(LAYERS))
        self.layer_norm = nn.LayerNorm(WIDTH)
        self.register_buffer("pos", sinusoidal(256, WIDTH), persistent=False)


class Decoder(nn.Module):
    def __init__(self, vocab):
        super().__init__()
        self.embed_tokens = nn.Embedding(vocab, WIDTH, padding_idx=PAD)
        self.layernorm_embedding = nn.LayerNorm(WIDTH)
        self.layers = nn.ModuleList(DecoderLayer() for _ in range(LAYERS))
        self.layer_norm = nn.LayerNorm(WIDTH)
        self.output_projection = nn.Linear(WIDTH, vocab, bias=False)
        self.register_buffer("pos", sinusoidal(256, WIDTH), persistent=False)


class EncoderGraph(nn.Module):
    """The encoder, and every decoder layer's cross-attention keys and values over its output."""

    def __init__(self, enc, dec):
        super().__init__()
        self.enc, self.dec = enc, dec

    def forward(self, src):
        e = self.enc
        x = math.sqrt(WIDTH) * e.embed_tokens(src) + e.pos[2:2 + src.shape[1]].unsqueeze(0)
        x = e.layernorm_embedding(x)
        for layer in e.layers:
            x = layer(x)
        x = e.layer_norm(x)
        ks = [l.encoder_attn.heads(x, l.encoder_attn.k_proj) for l in self.dec.layers]
        vs = [l.encoder_attn.heads(x, l.encoder_attn.v_proj) for l in self.dec.layers]
        return torch.stack(ks), torch.stack(vs)


class DecoderStep(nn.Module):
    def __init__(self, dec):
        super().__init__()
        self.dec = dec

    def forward(self, token, pos, self_k, self_v, cross_k, cross_v):
        d = self.dec
        x = math.sqrt(WIDTH) * d.embed_tokens(token) + d.pos[pos + 2].unsqueeze(0)
        x = d.layernorm_embedding(x)
        new_k, new_v = [], []
        for i, layer in enumerate(d.layers):
            a = layer.self_attn
            y = layer.self_attn_layer_norm(x)
            k = torch.cat([self_k[i], a.heads(y, a.k_proj)], dim=2)
            v = torch.cat([self_v[i], a.heads(y, a.v_proj)], dim=2)
            new_k.append(k)
            new_v.append(v)
            x = x + a.attend(a.query(y), k, v)
            c = layer.encoder_attn
            x = x + c.attend(c.query(layer.encoder_attn_layer_norm(x)), cross_k[i], cross_v[i])
            x = x + layer.fc2(F.gelu(layer.fc1(layer.final_layer_norm(x))))
        x = d.layer_norm(x[:, 0, :])
        return torch.log_softmax(d.output_projection(x), dim=-1), torch.stack(new_k), torch.stack(new_v)


def main():
    p = argparse.ArgumentParser()
    p.add_argument("--zip", help="indicxlit-en-indic-v1.0.zip, already downloaded")
    p.add_argument("--out", default=OUT)
    a = p.parse_args()
    zip_path = a.zip
    if zip_path is None:
        zip_path = os.path.join(tempfile.mkdtemp(), "indicxlit-en-indic-v1.0.zip")
        print("downloading", URL)
        urllib.request.urlretrieve(URL, zip_path)
    if sha256(zip_path) != ZIP_SHA256:
        raise SystemExit(f"{zip_path} is not the official release file")
    work = tempfile.mkdtemp()
    with zipfile.ZipFile(zip_path) as z:
        src = load_dict(z.read("corpus-bin/dict.en.txt").decode("utf-8").splitlines(True))
        # Every Indian language's dictionary is the same file.
        tgt = load_dict(z.read("corpus-bin/dict.gu.txt").decode("utf-8").splitlines(True))
        ckpt = os.path.join(work, "indicxlit.pt")
        with open(ckpt, "wb") as f:
            f.write(z.read("transformer/indicxlit.pt"))
    if sha256(ckpt) != CHECKPOINT_SHA256:
        raise SystemExit("unexpected checkpoint inside the release zip")
    try:
        state = torch.load(ckpt, map_location="cpu", weights_only=False)["model"]
    except TypeError:  # torch before 1.13.1 has no weights_only
        state = torch.load(ckpt, map_location="cpu")["model"]
    skip = ("version", "_float_tensor")
    enc, dec = Encoder(len(src)), Decoder(len(tgt))
    for module, prefix in ((enc, "encoder."), (dec, "decoder.")):
        module.load_state_dict({k[len(prefix):]: v for k, v in state.items() if k.startswith(prefix) and not any(s in k for s in skip)})
    enc.eval()
    dec.eval()

    os.makedirs(a.out, exist_ok=True)
    example = torch.tensor([[src.index("__gu__"), 5, 6, 7, EOS]])
    torch.onnx.export(EncoderGraph(enc, dec).eval(), (example,), os.path.join(a.out, "indicxlit-encoder.onnx"),
                      input_names=["src"], output_names=["cross_k", "cross_v"],
                      dynamic_axes={"src": {1: "S"}, "cross_k": {3: "S"}, "cross_v": {3: "S"}}, opset_version=17)
    ck, cv = EncoderGraph(enc, dec).eval()(example)
    cache = torch.zeros(LAYERS, 2, HEADS, 3, HEAD_DIM)
    torch.onnx.export(DecoderStep(dec).eval(), (torch.tensor([[7], [8]]), torch.tensor([3]), cache, cache, ck, cv),
                      os.path.join(a.out, "indicxlit-decoder.onnx"),
                      input_names=["token", "pos", "self_k", "self_v", "cross_k", "cross_v"],
                      output_names=["logp", "new_k", "new_v"],
                      dynamic_axes={"token": {0: "B"}, "self_k": {1: "B", 3: "T"}, "self_v": {1: "B", 3: "T"},
                                    "cross_k": {3: "S"}, "cross_v": {3: "S"}, "logp": {0: "B"},
                                    "new_k": {1: "B", 3: "T1"}, "new_v": {1: "B", 3: "T1"}},
                      opset_version=17)
    with open(os.path.join(a.out, "indicxlit-vocab.txt"), "w", encoding="utf-8", newline="\n") as f:
        f.writelines(f"s\t{s}\n" for s in src)
        f.writelines(f"t\t{s}\n" for s in tgt)
    for name in ("indicxlit-encoder.onnx", "indicxlit-decoder.onnx", "indicxlit-vocab.txt"):
        path = os.path.join(a.out, name)
        print(f"{name}\t{os.path.getsize(path)}\t{sha256(path)}")


if __name__ == "__main__":
    main()
