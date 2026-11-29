#!/usr/bin/env python3
"""Synthesizes the original "Metronome" Hit FX ticks (accent + normal).

Nothing is sampled or copied: each tick is built from scratch out of a short
sine burst with a slightly inharmonic overtone (that gives the woody, block-like
colour), a high-passed noise transient for the click of the attack, and an
exponential decay envelope (~60 ms to -40 dB).

Uses only the Python standard library to render 16-bit mono WAV, then encodes
Ogg Vorbis (what Minecraft needs) with ffmpeg built with libvorbis.

Usage:
    python tools/gen_metronome.py [--ffmpeg PATH]
The ffmpeg path can also be set with the FFMPEG environment variable.
Output: src/main/resources/assets/venti/sounds/hitfx/metronome/metronome-{accent,tick}.ogg
"""
import argparse
import math
import os
import random
import struct
import subprocess
import tempfile
import wave
from pathlib import Path

RATE = 44100
LENGTH = 0.11  # seconds; the tail is inaudible well before this

OUT_DIR = Path(__file__).resolve().parent.parent / "src/main/resources/assets/venti/sounds/hitfx/metronome"


def tick(freq, peak, decay_ms, noise_amount, seed):
    rng = random.Random(seed)
    n = int(RATE * LENGTH)
    attack = int(RATE * 0.0006)  # 0.6 ms linear attack, avoids a DC pop
    tau = decay_ms / 1000.0 / math.log(100.0)  # time constant for -40 dB at decay_ms
    noise_tau = 0.0018
    overtone = freq * 2.76  # inharmonic partial, like a struck wood block
    out = []
    hp_prev_in = 0.0
    hp_prev_out = 0.0
    lp = 0.0
    hp_a = 0.85  # one-pole high-pass for the noise (keeps the transient bright)
    for i in range(n):
        t = i / RATE
        env = (i / attack) if i < attack else math.exp(-(t - attack / RATE) / tau)
        tone = math.sin(2 * math.pi * freq * t) + 0.35 * math.sin(2 * math.pi * overtone * t) * math.exp(-t / (tau * 0.5))
        white = rng.uniform(-1.0, 1.0)
        hp = hp_a * (hp_prev_out + white - hp_prev_in)
        hp_prev_in, hp_prev_out = white, hp
        lp += 0.55 * (hp - lp)  # tame the very top so it is not hissy
        noise = lp * noise_amount * math.exp(-t / noise_tau)
        out.append((tone * env * 0.75 + noise))
    # normalise to the requested peak and fade the last 5 ms to exact silence
    m = max(abs(s) for s in out) or 1.0
    fade = int(RATE * 0.005)
    for i in range(n):
        out[i] = out[i] / m * peak
        if i >= n - fade:
            out[i] *= (n - i) / fade
    return out


def write_wav(path, samples):
    with wave.open(str(path), "wb") as w:
        w.setnchannels(1)
        w.setsampwidth(2)
        w.setframerate(RATE)
        w.writeframes(b"".join(struct.pack("<h", int(max(-1.0, min(1.0, s)) * 32767)) for s in samples))


def encode(ffmpeg, wav, ogg):
    subprocess.run([ffmpeg, "-hide_banner", "-loglevel", "error", "-y", "-i", str(wav),
                    "-ac", "1", "-ar", str(RATE), "-c:a", "libvorbis", "-q:a", "6",
                    "-map_metadata", "-1", str(ogg)], check=True)


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--ffmpeg", default=os.environ.get("FFMPEG", "ffmpeg"))
    ap.add_argument("--wav-only", action="store_true", help="write WAVs next to the output and skip encoding")
    args = ap.parse_args()
    OUT_DIR.mkdir(parents=True, exist_ok=True)
    variants = {
        # downbeat: a little higher and louder
        "metronome-accent": tick(freq=2200.0, peak=0.95, decay_ms=65.0, noise_amount=0.55, seed=1),
        "metronome-tick": tick(freq=1760.0, peak=0.70, decay_ms=55.0, noise_amount=0.45, seed=2),
    }
    with tempfile.TemporaryDirectory() as tmp:
        for name, samples in variants.items():
            wav = (OUT_DIR if args.wav_only else Path(tmp)) / (name + ".wav")
            write_wav(wav, samples)
            if not args.wav_only:
                encode(args.ffmpeg, wav, OUT_DIR / (name + ".ogg"))
                print("wrote", OUT_DIR / (name + ".ogg"))


if __name__ == "__main__":
    main()
