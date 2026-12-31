"""Score of the promo video: writes out/events.json (every blow, used by the animation) and out/sound.wav.
150 BPM, so at 30 fps a beat is exactly 12 frames. Drums are the app's own samples, guitar and bass are synthesised here."""
import json, subprocess, os, numpy as np
from scipy.signal import butter, sosfilt, lfilter, fftconvolve
os.chdir(os.path.dirname(os.path.abspath(__file__)))
SR = 48000; BEAT = .4; BAR = 1.6; BARS = 18; N = int(SR * BARS * BAR); rng = np.random.default_rng(7)
KIT = '../app/src/main/assets/kit/'
kit = json.load(open(KIT + 'kit.json')); pcm = {}
def load(f):
    if f not in pcm:
        w = subprocess.run(['ffmpeg', '-v', 'error', '-i', KIT + f, '-f', 'f32le', '-ac', '2', '-ar', str(SR), '-'], capture_output=True, check=True).stdout
        pcm[f] = np.frombuffer(w, np.float32).reshape(-1, 2)
    return pcm[f]

ev = []                                   # (seconds, drum, velocity)
def hit(bar, step, d, v=.85): ev.append((round(bar * BAR + step * BAR / 16, 4), d, v))
def pat(bar, d, s, v=.85):
    for i, c in enumerate(s.replace(' ', '')):
        if c != '.': hit(bar, i, d, {'x': v, 'X': min(1, v + .15), 'o': v * .6}[c])

# bars 0-1: a silent room, a stick on a pillow. bar 2: the phone. bar 3: the kit appears blow by blow
pillow = [(1, 0), (1, 4), (1, 8), (1, 10), (1, 12)]
for s, d in ((0, 'snare'), (3, 'hat'), (6, 'tom'), (8, 'floor'), (10, 'crash1'), (12, 'snare'), (13, 'snare'), (14, 'tom'), (15, 'floor')): hit(3, s, d, .7 + s * .018)
# bars 4-7: groove
for b in range(4, 8):
    pat(b, 'hat', 'x.x. x.x. x.x. x.x.', .7); pat(b, 'snare', '.... X... .... X...')
    pat(b, 'kickR', ('x..x ..x. x..x ..x.', 'x..x ..x. x.x. ..xx')[b % 2])
hit(4, 0, 'crash1', 1); hit(6, 0, 'crash2', .95)
for s, d in ((12, 'snare'), (13, 'snare'), (14, 'tom'), (15, 'floor')): hit(7, s, d, .95)
# bars 8-11: double kick, ride
for b in range(8, 12):
    pat(b, 'ride', 'x.x. x.x. x.x. x.x.', .75); pat(b, 'snare', '.... X... .... X...')
    pat(b, 'kickR', 'x.x. x.x. x.x. x.x.', .8); pat(b, 'kickL', '.x.x .x.x .x.x .x.x', .75)
hit(8, 0, 'crash2', 1); hit(10, 0, 'crash1', 1)
ev = [e for e in ev if not (abs(e[0] - 11.75 * BAR) < .001 or e[0] > 11.75 * BAR and e[0] < 12 * BAR and e[1] in ('ride', 'snare'))]
for s, d in ((12, 'snare'), (13, 'tom'), (14, 'tom'), (15, 'floor')): hit(11, s, d, .95)
# bars 12-13: half time, air
for b in (12, 13): pat(b, 'hat', 'x... x... x... x...', .5); pat(b, 'snare', '.... .... x... ....', .75); pat(b, 'kickR', 'x... .... ..x. ....', .7)
# bar 14: the big fill, bar 15: hits together, bar 16: the last crash
for s, d in enumerate(['snare'] * 4 + ['tom'] * 4 + ['floor'] * 4 + ['snare', 'tom', 'floor', 'floor']): hit(14, s, d, .75 + s * .016)
pat(14, 'kickR', 'x.x. x.x. x.x. x.x.', .75)
for s in (0, 3, 6, 10, 12): hit(15, s, 'crash1' if s % 4 else 'crash2', 1); hit(15, s, 'kickR', .95); hit(15, s, 'snare', .9)
for d in ('crash1', 'crash2', 'kickR', 'floor'): hit(16, 0, d, 1)
ev.sort()
json.dump({'pillow': [b * BAR + s * BAR / 16 for b, s in pillow], 'hits': ev}, open('out/events.json', 'w'))

# ---------- drums, mixed like core/Mixer.kt ----------
dr = np.zeros((N + SR * 4, 2)); turn = {}; RING = ('ride', 'crash1', 'crash2'); last = {}
for t, d, v in ev:
    layers = max(x['layer'] for x in kit[d]) + 1; same = [x for x in kit[d] if x['layer'] == min(int(v * layers), layers - 1)]
    n = turn[d] = turn.get(d, -1) + 1; s = load(same[n % len(same)]['file']); i = int(t * SR)
    s = s * (.18 + .82 * v ** 1.5); nxt = min([e[0] for e in ev if e[1] == d and e[0] > t], default=99)
    k = int((nxt - t) * SR); g = np.ones(len(s)); fall = .99997 if d in RING else .9992
    if k < len(s): g[k:] = fall ** np.arange(len(s) - k)
    dr[i:i + len(s)] += (s * g[:, None])[:len(dr) - i] * {'hat': .75, 'ride': .8, 'crash1': .8, 'crash2': .8}.get(d, 1.1)

# ---------- the pillow: a dull thump ----------
th = np.zeros(N + SR * 4)
for i, (b, s) in enumerate(pillow):
    n = int(.35 * SR); x = np.arange(n) / SR; f = 70 * np.exp(-x * 14) + 52
    w = np.sin(2 * np.pi * np.cumsum(f) / SR) * np.exp(-x * 17) + .35 * sosfilt(butter(2, 900, 'low', fs=SR, output='sos'), rng.normal(size=n)) * np.exp(-x * 38)
    k = int((b * BAR + s * BAR / 16) * SR); th[k:k + n] += w * .55

# ---------- guitar and bass ----------
def pluck(f, dur, mute):
    n = int(dur * SR); p = SR / f; k = int(p); b = np.zeros(n); e = rng.uniform(-1, 1, k); b[:k] = e - np.roll(e, k // 7)
    a = np.zeros(k + 2); a[0] = 1; q = p - k; damp = .962 if mute else .9965
    a[k] = -damp * (1 - q) ; a[k + 1] = -damp * q
    return lfilter([1.0], a, b) * np.exp(-np.arange(n) / SR * (9 if mute else .7)) * np.minimum(1, (n - np.arange(n)) / 400)
E2 = 73.42                                # drop D
note = lambda s: E2 * 2 ** (s / 12)
riffs = {'a': [(0, 0, 1), (3, 0, 1), (6, 0, 1), (8, 0, 1), (11, 3, 0), (14, 5, 0)], 'b': [(0, 0, 1), (3, 0, 1), (6, 0, 1), (8, 0, 1), (10, 6, 0), (14, 5, 1), (15, 3, 1)]}
gt = []                                   # bar, step, semitone, muted, length in steps
for b in range(4, 8):
    r = riffs['ab'[b % 2]]
    for i, (s, n, m) in enumerate(r): gt.append((b, s, n, m, (r[i + 1][0] if i + 1 < len(r) else 16) - s))
for b, root in zip(range(8, 12), (0, 0, 3, 5)):
    for s in range(0, 16): gt.append((b, s, root + (1 if s in (6, 7) and root == 0 else 0), 1, 1)) if s not in (12, 13) else None
    gt.append((b, 12, root + 3, 0, 2))
for b, root in ((12, 0), (13, -4 + 12 - 5)): gt.append((b, 0, root, 0, 16))
for s in (0, 3, 6, 10, 12): gt.append((15, s, {0: 0, 3: 3, 6: 5, 10: 6, 12: 5}[s], 0, 3))
gt.append((16, 0, 0, 0, 32))
def lay(det, seed):
    global rng
    rng = np.random.default_rng(seed); o = np.zeros(N + SR * 4)
    for b, s, n, m, l in gt:
        i = int((b * BAR + s * BAR / 16) * SR + rng.integers(0, 260)); d = l * BAR / 16 + .02
        x = sum(pluck(note(n + iv) * det, d, m) * g for iv, g in ((0, 1), (7, .8), (12, .6)))
        o[i:i + len(x)] += x[:len(o) - i]
    x = sosfilt(butter(2, 110, 'high', fs=SR, output='sos'), o); x = np.tanh(x * 7); x = np.tanh(sosfilt(butter(1, 700, 'high', fs=SR, output='sos'), x) * 1.6 + x * 1.4)
    x = sosfilt(butter(4, 4600, 'low', fs=SR, output='sos'), x); return sosfilt(butter(2, 85, 'high', fs=SR, output='sos'), x) - .35 * sosfilt(butter(1, [350, 750], 'band', fs=SR, output='sos'), x)
L, R = lay(1.0015, 1), lay(.9985, 2)
bs = np.zeros(N + SR * 4); rng = np.random.default_rng(3)
for b, s, n, m, l in gt:
    i = int((b * BAR + s * BAR / 16) * SR); x = pluck(note(n) / 2 * (2 if note(n) / 2 < 30 else 1), l * BAR / 16 + .02, m); bs[i:i + len(x)] += x[:len(bs) - i]
bs = sosfilt(butter(4, 1100, 'low', fs=SR, output='sos'), np.tanh(bs * 3))
# half-time bars: the guitar steps back
env = np.ones(N + SR * 4); a, z = int(12 * BAR * SR), int(14 * BAR * SR); env[a:z] = .45

room = sosfilt(butter(2, 240, 'low', fs=SR, output='sos'), rng.normal(size=N + SR * 4)) * .012
room[int(4 * BAR * SR):] = 0
x = dr * 1.0; g = .20 * env
x[:, 0] += L * g + R * g * .15; x[:, 1] += R * g + L * g * .15; x += (bs * .28 * env)[:, None] + th[:, None] + room[:, None]
# riser into bar 4 and a sub drop on it
n = int(1.6 * SR); u = np.arange(n) / n; ri = sosfilt(butter(2, 2500, 'high', fs=SR, output='sos'), rng.normal(size=n)) * u ** 3 * .16; x[int(2.95 * BAR * SR):][:n] += ri[:, None]
q = np.arange(int(1.2 * SR)) / SR; sub = np.sin(2 * np.pi * np.cumsum(38 + 45 * np.exp(-q * 4)) / SR) * np.exp(-q * 3) * .5
for b in (4, 16): x[int(b * BAR * SR):][:len(sub)] += sub[:, None]
ir = rng.normal(size=(int(.9 * SR), 2)) * np.exp(-np.arange(int(.9 * SR)) / SR * 6)[:, None]; ir[:int(.012 * SR)] = 0
wet = np.stack([fftconvolve(dr[:, c] + th * .4, ir[:, c])[:len(x)] for c in (0, 1)], 1); x += wet * (.10 / np.sqrt((ir ** 2).sum(0)))
x = x[:N]; x = np.tanh(x * 1.5) / 1.1; f = int(1.4 * SR); x[-f:] *= np.linspace(1, 0, f)[:, None] ** 1.3
x *= .89 / abs(x).max()
from scipy.io import wavfile
wavfile.write('out/sound.wav', SR, (x * 32767).astype(np.int16))
rms = lambda a, b: 20 * np.log10(np.sqrt((x[int(a * BAR * SR):int(b * BAR * SR)] ** 2).mean()) + 1e-9)
print(len(ev), 'hits', N / SR, 's; rms dB:', *[f'{a}-{b}:{rms(a, b):.1f}' for a, b in ((0, 1), (1, 2), (3, 4), (4, 8), (8, 12), (12, 14), (14, 16), (16, 18))])
