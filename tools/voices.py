"""Голоса улиц: гул толпы (петля) и кашель больного. python3 tools/voices.py"""
import os
import subprocess

import numpy as np
from scipy import signal

SR = 44100
OUT = os.path.join(os.path.dirname(__file__), "..", "src", "main", "resources", "assets", "frostcity", "sounds")


def bp(x, lo, hi, order=2):
    b, a = signal.butter(order, [lo / (SR / 2), hi / (SR / 2)], "band")
    return signal.lfilter(b, a, x)


def voice(n, rng):
    """Невнятная речь: голосовой источник (пила с дрожью тона) через плавающие форманты, слоги 3–6 в секунду, паузы."""
    t = np.arange(n) / SR
    f0 = rng.uniform(95, 230) * (1 + 0.08 * np.sin(2 * np.pi * rng.uniform(0.2, 0.6) * t + rng.uniform(0, 6)))
    ph = np.cumsum(f0) / SR
    src = 2 * (ph % 1) - 1
    src += rng.normal(0, 0.15, n)
    out = np.zeros(n)
    seg = int(SR * 0.08)
    for i in range(0, n, seg):
        j = min(n, i + seg)
        f1, f2 = rng.uniform(300, 850), rng.uniform(900, 2300)
        out[i:j] = bp(src[max(0, i - 400):j], f1 * 0.8, f1 * 1.25)[-(j - i):] + 0.6 * bp(src[max(0, i - 400):j], f2 * 0.85, f2 * 1.2)[-(j - i):]
    syl = rng.uniform(3, 6)
    env = np.clip(np.sin(2 * np.pi * syl * t + rng.uniform(0, 6)), 0, 1) ** 0.7
    phrase = (np.sin(2 * np.pi * rng.uniform(0.08, 0.2) * t + rng.uniform(0, 6)) > -0.3).astype(float)
    phrase = np.convolve(phrase, np.ones(2000) / 2000, "same")
    return out * env * phrase


def murmur(seconds=14, seed=3):
    rng = np.random.default_rng(seed)
    n = int(SR * seconds)
    mix = np.zeros(n)
    for k in range(14):
        v = voice(n, rng)
        mix += v / (np.abs(v).max() + 1e-9) * rng.uniform(0.3, 1.0) * (0.5 if k > 8 else 1)
    # дальний гул и шаги по снегу
    mix += bp(rng.normal(0, 1, n), 120, 500) * 0.3
    mix = bp(mix, 90, 4200)
    # бесшовная петля: перекрёстное затухание конца в начало
    fade = int(SR * 1.5)
    w = np.linspace(0, 1, fade)
    head = mix[:fade] * w + mix[-fade:] * (1 - w)
    mix = np.concatenate([head, mix[fade:-fade]])
    return mix / (np.abs(mix).max() + 1e-9) * 0.8


def cough(seed=9):
    rng = np.random.default_rng(seed)
    parts = []
    for k, (dur, amp) in enumerate(((0.22, 1.0), (0.16, 0.8), (0.2, 0.65))):
        n = int(SR * dur)
        t = np.arange(n) / SR
        env = (1 - np.exp(-t / 0.006)) * np.exp(-t / (dur * 0.35))
        noise = rng.normal(0, 1, n)
        body = bp(noise, 280, 1500) + 0.5 * bp(noise, 1800, 3400)
        f0 = 140 + rng.uniform(-15, 15)
        rasp = np.sign(np.sin(2 * np.pi * f0 * t)) * 0.25 * np.exp(-t / 0.05)
        parts.append((body / (np.abs(body).max() + 1e-9) + rasp) * env * amp)
        parts.append(np.zeros(int(SR * rng.uniform(0.07, 0.14))))
    x = np.concatenate(parts + [np.zeros(int(SR * 0.1))])
    b, a = signal.butter(2, 3000 / (SR / 2), "low")
    x = signal.lfilter(b, a, x)
    return x / (np.abs(x).max() + 1e-9) * 0.9


def save(x, name):
    raw = (np.clip(x, -1, 1) * 32767).astype("<i2").tobytes()
    p = os.path.join(OUT, name + ".ogg")
    subprocess.run(["ffmpeg", "-y", "-loglevel", "error", "-f", "s16le", "-ar", str(SR), "-ac", "1", "-i", "-", "-c:a", "libvorbis", "-q:a", "4", p], input=raw, check=True)
    print(name, round(len(x) / SR, 2), "s")


if __name__ == "__main__":
    save(murmur(), "murmur")
    save(cough(), "cough")
