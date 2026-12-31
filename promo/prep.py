"""Turns the json of score.py and scene.py into plain text for Promo.kt."""
import json, glob, os
os.chdir(os.path.dirname(os.path.abspath(__file__))); e = json.load(open('out/events.json'))
open('out/events.txt', 'w').write(''.join(f'{t} {d} {v}\n' for t, d, v in e['hits']) + ''.join(f'{t} pillow 1\n' for t in e['pillow']))
with open('out/zones.txt', 'w') as o:
    for f in glob.glob('out/raw/zones_*.json'):
        for k, z in json.load(open(f)).items():
            for d, (x, y, r, depth) in z.items(): o.write(f'{k} {d} {x} {y} {r} {depth}\n')
