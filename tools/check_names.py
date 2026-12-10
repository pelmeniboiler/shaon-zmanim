#!/usr/bin/env python3
"""Fail if any file under the repo writes the Name out (its letters are spelled here only as code points)."""
import os, re, sys
N = '[' + chr(0x0591) + '-' + chr(0x05C7) + ']*'
J = lambda w: N.join(w) + N
B = '(?<![' + chr(0x05D0) + '-' + chr(0x05EA) + '])'
PATTERNS = {
    'tetragrammaton': re.compile(J(chr(0x05D9) + chr(0x05D4) + chr(0x05D5) + chr(0x05D4))),
    'elo-him': re.compile(B + '[' + chr(0x05D5) + chr(0x05D4) + chr(0x05DC) + chr(0x05D1) + chr(0x05DE) + chr(0x05DB) + chr(0x05E9) + ']?' + N + J(chr(0x05D0) + chr(0x05DC) + chr(0x05D4)) + '[' + chr(0x05D9) + chr(0x05D5) + ']'),
    'ad-nai': re.compile(B + J(chr(0x05D0) + chr(0x05D3) + chr(0x05E0) + chr(0x05D9)) + '(?![' + chr(0x05D0) + '-' + chr(0x05EA) + '])'),
    'English': re.compile('\\b' + 'G' + 'od\\b'),
    'Elo-him': re.compile('\\bElo' + 'h(im|eynu|einu)\\b', re.I),
}
SKIP = {'.git', 'build', '.gradle', '.idea'}
bad = 0
root = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
for d, dirs, files in os.walk(root):
    dirs[:] = [x for x in dirs if x not in SKIP]
    for f in files:
        if not f.endswith(('.json', '.kt', '.kts', '.xml', '.md', '.py', '.yml', '.txt', '.html')): continue
        p = os.path.join(d, f)
        try: s = open(p, encoding='utf-8').read()
        except UnicodeDecodeError: continue
        for name, rx in PATTERNS.items():
            for m in rx.finditer(s):
                bad += 1
                if bad <= 20: print(f'{os.path.relpath(p, root)}: {name}: …{s[max(0,m.start()-15):m.end()+15]}…')
if bad: sys.exit(f'{bad} unhyphenated Names')
print('names: ok')
