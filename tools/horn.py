"""Паровой гудок генератора: трёхтонный свисток (мажорный аккорд), подъём давления на старте,
шипение пара, просадка тона в конце и хвост эха над городом. python3 tools/horn.py"""
import os
import subprocess

import numpy as np
from scipy import signal

SR = 44100
OUT = os.path.join(os.path.dirname(__file__), "..", "src", "main", "resources", "assets", "frostcity", "sounds")


def horn(seconds=3.2, seed=7):
    rng = np.random.default_rng(seed)
    n = int(SR * (seconds + 2.5))
    t = np.arange(n) / SR
    att, rel = 0.35, 0.7
    # огибающая: быстрый набор, ровный гул, спад
    env = np.clip(t / att, 0, 1) ** 1.6
    env *= np.where(t < seconds, 1.0, np.clip(1 - (t - seconds) / rel, 0, 1) ** 1.3)
    # давление: тон чуть поднимается при наборе и проседает при спаде
    bend = 1 - 0.06 * np.exp(-t / 0.18) - 0.05 * np.clip((t - seconds) / rel, 0, 1)
    vib = 1 + 0.003 * np.sin(2 * np.pi * 5.3 * t) + 0.002 * np.sin(2 * np.pi * 0.7 * t)
    out = np.zeros(n)
    for f0, amp, det in ((174.6, 1.0, 0.0), (220.0, 0.8, 0.7), (261.6, 0.65, -0.5), (349.2, 0.25, 0.3)):
        f = f0 * bend * vib * (1 + det * 0.0015)
        ph = 2 * np.pi * np.cumsum(f) / SR
        tone = np.zeros(n)
        for h, ha in ((1, 1.0), (2, 0.45), (3, 0.3), (4, 0.12), (5, 0.08), (6, 0.04)):
            tone += ha * np.sin(h * ph + rng.uniform(0, 6.28))
        out += amp * tone
    out /= np.abs(out).max() + 1e-9
    # мягкая перегрузка — металлический тембр
    out = np.tanh(out * 1.8) * 0.8
    # пар: шум, сильнее на старте и в конце
    white = rng.normal(0, 1, n)
    b, a = signal.butter(2, [1500 / (SR / 2), 7000 / (SR / 2)], "band")
    steam = signal.lfilter(b, a, white)
    steam_env = 0.18 * np.clip(t / 0.05, 0, 1) * (0.5 + 0.9 * np.exp(-t / 0.4)) * np.where(t < seconds + rel, 1, np.exp(-(t - seconds - rel) / 0.2))
    steam_env += 0.25 * np.exp(-((t - seconds - 0.25) / 0.25) ** 2)
    dry = out * env + steam / (np.abs(steam).max() + 1e-9) * steam_env
    # эхо над городом: несколько отражений + диффузный хвост
    wet = np.zeros(n)
    for d, g in ((0.19, 0.35), (0.43, 0.25), (0.71, 0.16), (1.1, 0.1)):
        k = int(d * SR)
        wet[k:] += dry[:-k] * g
    tail = rng.normal(0, 1, int(SR * 2.2)) * np.exp(-np.arange(int(SR * 2.2)) / (SR * 0.55))
    b, a = signal.butter(2, 2500 / (SR / 2), "low")
    tail = signal.lfilter(b, a, tail)
    wet += signal.fftconvolve(dry, tail)[:n] * 0.012
    mix = dry * 0.8 + wet
    b, a = signal.butter(2, 60 / (SR / 2), "high")
    mix = signal.lfilter(b, a, mix)
    mix /= np.abs(mix).max() + 1e-9
    end = np.argmax(np.abs(mix[::-1]) > 1e-3)
    mix = mix[:n - end] * 0.92
    return mix


def save(x, name):
    raw = (np.clip(x, -1, 1) * 32767).astype("<i2").tobytes()
    p = os.path.join(OUT, name + ".ogg")
    subprocess.run(["ffmpeg", "-y", "-loglevel", "error", "-f", "s16le", "-ar", str(SR), "-ac", "1", "-i", "-", "-c:a", "libvorbis", "-q:a", "5", p], input=raw, check=True)
    print(name, round(len(x) / SR, 2), "s")


if __name__ == "__main__":
    save(horn(), "horn")
