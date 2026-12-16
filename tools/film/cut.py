"""Монтаж автосъёмки: заставка (1×) + основная часть, ускоренная обратно в SLOW раз, без скрытых пауз; музыка мода; главы и кадры."""
import os
import subprocess
import sys

RAW, MARKS, START = "raw.mkv", "run/film_marks.txt", "ffmpeg_start.txt"
MUSIC = "src/main/resources/assets/frostcity/sounds"
t0 = int(open(START).read().strip())
marks = []
for line in open(MARKS, encoding="utf-8"):
    ts, what = line.rstrip("\n").split("|", 1)
    marks.append(((int(ts) - t0) / 1000.0, what))


def first(prefix):
    return next(((t, w) for t, w in marks if w == prefix or w.startswith(prefix + "|")), (None, None))


ts_title, _ = first("TITLE_START")
te_title, _ = first("TITLE_END")
t_main, w_main = first("MAIN_START")
t_end, _ = first("END")
if t_main is None:
    sys.exit("нет отметки MAIN_START")
slow = int(w_main.split("|")[1]) if "|" in w_main else 1
t_end = t_end or max(t for t, _ in marks)

# основная часть без скрытых пауз (телепорты, подгрузка мира)
hides, cur = [], None
for t, w in marks:
    if t < t_main:
        continue
    if w == "HIDE_START":
        cur = t
    elif w == "HIDE_END" and cur is not None:
        hides.append((cur, t)); cur = None
spans, a = [], t_main
for h0, h1 in hides:
    if h0 > a:
        spans.append((a, h0))
    a = max(a, h1)
if t_end > a:
    spans.append((a, t_end))

segs = []                                            # (начало, конец, во сколько ускорить)
if ts_title is not None and te_title is not None and te_title - ts_title > 4:
    segs.append((ts_title + 3.0, te_title, 1))
segs += [(x, y, slow) for x, y in spans if y - x > 0.2]
dur = sum((y - x) / k for x, y, k in segs)
print(f"slow={slow}, сегментов={len(segs)}, длительность≈{dur:.1f} c")

# музыка: треки мода (music_*.ogg) друг за другом с перекрёстным затуханием; нет треков — тишина
import glob
order = sorted(os.path.splitext(os.path.basename(p))[0] for p in glob.glob(f"{MUSIC}/music_*.ogg"))
tracks = []
while order and sum(60 for _ in tracks) < dur + 10:
    tracks.append(order[len(tracks) % len(order)])
inputs = ["-i", RAW]
for tr in tracks:
    inputs += ["-i", f"{MUSIC}/{tr}.ogg"]
if not tracks:
    inputs += ["-f", "lavfi", "-t", f"{dur + 1:.2f}", "-i", "anullsrc=r=44100:cl=stereo"]
    tracks = ["silence"]

f = []
for i, (x, y, k) in enumerate(segs):
    f.append(f"[0:v]trim={x:.3f}:{y:.3f},setpts=(PTS-STARTPTS)/{k},fps=30,format=yuv420p[v{i}]")
f.append("".join(f"[v{i}]" for i in range(len(segs))) + f"concat=n={len(segs)}:v=1:a=0[v]")
prev = "[1:a]"
for j in range(2, len(tracks) + 1):
    f.append(f"{prev}[{j}:a]acrossfade=d=3[m{j}]")
    prev = f"[m{j}]"
f.append(f"{prev}atrim=0:{dur:.3f},afade=t=in:d=1,afade=t=out:st={max(0, dur - 3):.3f}:d=3,volume=0.8[a]")
cmd = ["ffmpeg", "-y", "-loglevel", "warning"] + inputs + ["-filter_complex", ";".join(f), "-map", "[v]", "-map", "[a]",
       "-c:v", "libx264", "-preset", "veryfast", "-crf", "24", "-c:a", "aac", "-b:a", "128k", "-movflags", "+faststart", "film.mp4"]
subprocess.run(cmd, check=True)


def final_time(t):
    """Время в итоговом ролике для отметки t сырой записи."""
    out = 0.0
    for x, y, k in segs:
        if t >= y:
            out += (y - x) / k
        elif t > x:
            out += (t - x) / k
            break
        else:
            break
    return out


os.makedirs("frames", exist_ok=True)
with open("chapters.txt", "w", encoding="utf-8") as fo:
    fo.write("0:00 Главное меню\n")
    k = 0
    for t, w in marks:
        if not w.startswith("SCENE|") or t < t_main:
            continue
        rel = final_time(t)
        _, chapter, title = w.split("|", 2)
        fo.write(f"{int(rel // 60)}:{int(rel % 60):02d} {(chapter + ' — ') if chapter else ''}{title}\n")
        k += 1
        subprocess.run(["ffmpeg", "-y", "-loglevel", "error", "-ss", f"{rel + 3:.2f}", "-i", "film.mp4", "-frames:v", "1", "-q:v", "4",
                        f"frames/{k:02d}.jpg"])
print(open("chapters.txt", encoding="utf-8").read())
