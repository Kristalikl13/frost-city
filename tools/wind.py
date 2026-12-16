"""Звук ветра: три петли (лёгкий ветер, сильный, метель) — шум с порывами и завыванием. python3 tools/wind.py"""
import os
import subprocess

import numpy as np
from scipy import signal

SR = 44100
OUT = os.path.join(os.path.dirname(__file__), "..", "src", "main", "resources", "assets", "frostcity", "sounds")


def smooth_noise(n, rate, rng):
    k = max(2, int(n * rate / SR))
    pts = rng.normal(0, 1, k + 3)
    x = np.linspace(0, k, n)
    i = np.floor(x).astype(int)
    t = x - i
    t = t * t * (3 - 2 * t)
    return pts[i] * (1 - t) + pts[i + 1] * t


def band(x, lo, hi, order=2):
    b, a = signal.butter(order, [lo / (SR / 2), hi / (SR / 2)], "band")
    return signal.lfilter(b, a, x)


def wind(seconds, level, seed):
    rng = np.random.default_rng(seed)
    n = int(SR * (seconds + 2))
    white = rng.normal(0, 1, n)
    brown = np.cumsum(white)
    brown = signal.lfilter([1, -1], [1, -0.995], brown)
    brown /= np.abs(brown).max() + 1e-9
    gust = 0.55 + 0.45 * np.tanh(smooth_noise(n, 0.25 + 0.15 * level, rng) * (0.9 + 0.4 * level))
    gust2 = 0.6 + 0.4 * smooth_noise(n, 1.2, rng)
    rumble = band(brown, 40, 260) * (0.8 + 0.2 * level)
    hiss = band(white, 900 + 300 * level, 5000 + 1500 * level, 2) * (0.05 + 0.06 * level)
    out = rumble * gust + hiss * gust * gust2
    # завывание: узкие полосы с плавающей частотой
    if level >= 1:
        for f0, amp in ((420, 0.35), (690, 0.22), (980, 0.12)):
            fm = f0 * (1 + 0.18 * smooth_noise(n, 0.3, rng))
            phase = np.cumsum(2 * np.pi * fm / SR)
            tone = np.sin(phase) * band(white, 200, 2000) * 0.15 + np.sin(phase) * 0.02
            env = np.clip(smooth_noise(n, 0.18, rng) * 0.8 + 0.1 * level, 0, 1) ** 2
            out += tone * env * amp * level
    out = out[SR:-SR]
    # петля: перекрёстное затухание конца в начало
    f = SR * 1
    out[:f] = out[:f] * np.linspace(0, 1, f) + out[-f:] * np.linspace(1, 0, f)
    out = out[:-f]
    out /= np.abs(out).max() + 1e-9
    return (out * (0.55 + 0.15 * level)).astype(np.float32)


def save(x, name):
    os.makedirs(OUT, exist_ok=True)
    raw = "/tmp/" + name + ".f32"
    x.tofile(raw)
    subprocess.run(["ffmpeg", "-y", "-loglevel", "error", "-f", "f32le", "-ar", str(SR), "-ac", "1", "-i", raw, "-c:a", "libvorbis", "-q:a", "4",
                    os.path.join(OUT, name + ".ogg")], check=True)


if __name__ == "__main__":
    save(wind(24, 0, 1), "wind_light")
    save(wind(24, 1, 2), "wind_strong")
    save(wind(24, 2, 3), "wind_blizzard")
    print("wind ok", sorted(os.listdir(OUT)))
