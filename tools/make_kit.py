"""Builds app/src/main/assets/kit from MuldjordKit (CC-BY 4.0, DrumGizmo.org).
Usage: python make_kit.py <muldjordkit folder> <assets/kit folder>
Every hit is trimmed to its attack (latency!), balanced, lightly saturated, faded and saved as 48 kHz ogg."""
import glob, json, os, re, subprocess, sys
import numpy as np
src, out = sys.argv[1], sys.argv[2]
SR = 48000
# drum: (folder, layers, round robins, seconds, peak of the loudest layer, drive)
KIT = {
    "kickL": ("KdrumL", 5, 2, .7, .95, 2.2), "kickR": ("KdrumR", 5, 2, .7, .95, 2.2),
    "snare": ("Snare1", 6, 2, .9, .92, 2.0), "tom": ("Tom1", 5, 2, 1.5, .85, 1.7), "floor": ("Tom4", 5, 2, 1.8, .9, 1.7),
    "hat": ("HihatClosed", 5, 2, .6, .5, 1.2), "ride": ("RideR", 5, 1, 3.5, .5, 1.2),
    "crash1": ("CrashL", 4, 1, 4.0, .62, 1.3), "crash2": ("CrashR", 4, 1, 4.0, .62, 1.3),
}
def load(f):
    raw = subprocess.run(["ffmpeg", "-v", "error", "-i", f, "-ac", "2", "-ar", str(SR), "-f", "f32le", "-"], capture_output=True, check=True).stdout
    return np.frombuffer(raw, np.float32).reshape(-1, 2).astype(np.float64)
def attack(x):
    a = np.abs(x).max(1); i = int(np.argmax(a > a.max() * .06))
    return max(0, i - int(.0005 * SR))
os.makedirs(out, exist_ok=True)
for f in glob.glob(out + "/*.ogg"): os.remove(f)
index = {}
for name, (folder, layers, rr, sec, peak, drive) in KIT.items():
    files = sorted(glob.glob(f"{src}/samples/{folder}/*.flac"), key=lambda f: int(re.match(r"\d+", os.path.basename(f))[0]))
    hits = [(np.abs(x).max(), x) for x in map(load, files)]
    hits.sort(key=lambda h: h[0]); top = hits[-1][0]
    picks = np.linspace(len(hits) * .12, len(hits) - 1, layers * rr).round().astype(int)
    index[name] = []
    for n, p in enumerate(picks):
        x = hits[p][1]; x = x[attack(x):][:int(sec * SR)]
        x = np.tanh(x / np.abs(x).max() * drive) / np.tanh(drive)
        layer = n // rr
        level = (layer + 1) / layers                       # the app scales inside a layer
        x *= peak
        k = int(min(len(x), sec * SR) * .45); x[-k:] *= (np.cos(np.linspace(0, np.pi, k)) * .5 + .5)[:, None]
        x[:16] *= np.linspace(0, 1, 16)[:, None]
        fn = f"{name}_{layer}_{n % rr}.ogg"
        subprocess.run(["ffmpeg", "-v", "error", "-y", "-f", "f32le", "-ar", str(SR), "-ac", "2", "-i", "-", "-c:a", "libvorbis", "-q:a", "5", f"{out}/{fn}"], input=x.astype(np.float32).tobytes(), check=True)
        index[name].append({"file": fn, "layer": layer})
    print(name, len(files), "hits, quietest/loudest", round(hits[0][0] / top, 3), "picked", list(picks))
json.dump(index, open(out + "/kit.json", "w"), indent=1)
