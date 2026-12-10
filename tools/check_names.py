#!/usr/bin/env python3
"""Fail if any file under the repo writes the Name out (its letters are spelled here only as code points)."""
import os, re, sys
N = '[' + chr(0x0591) + '-' + chr(0x05C7) + ']*'
J = lambda w: N.join(w) + N
B = '(?<![' + chr(0x05D0) + '-' + chr(0x05EA) + '])'
PATTERNS = {
    'tetragrammaton': re.compile(J(chr(0x05D9) + chr(0x05D4) + chr(0x05D5) + chr(0x05D4))),
    'elo-him': re.compile(B + '[' + chr(0x05D5) + chr(0x05D4) + chr(0x05DC) + chr(0x05D1) + chr(0x05DE) + chr(0x05DB) + chr(0x05E9) + ']?' + N + J(chr(0x05D0) + chr(0x05DC) + chr(0x05D4)) + '[' + chr(0x05D9) + chr(0x05D5) + ']'),
    # With a qamats under the nun, or unpointed: אַדְנֵי (sockets) and אֲדֹנִי (my lord) are other words.
    'ad-nai': re.compile(B + N.join([chr(0x05D0), chr(0x05D3), chr(0x05E0)]) + '(?:' + N + chr(0x05B8) + N + ')?' + chr(0x05D9) + N + '(?![' + chr(0x05D0) + '-' + chr(0x05EA) + '])'),
    'English': re.compile('\\b' + 'G' + 'od\\b'),
    'Elo-him': re.compile('\\bElo' + 'h(im|eynu|einu)\\b', re.I),
}
# Words the rewriting must never touch (Yisrael, goel, ha'eleh, el = to): if one is changed, the rule is too wide.
STRIP = re.compile('[' + chr(0x0591) + '-' + chr(0x05C7) + ']')
NOT_NAMES = [chr(0x05D9) + chr(0x05E9) + chr(0x05E8) + chr(0x05E7) + chr(0x05DC),   # Yisrael, mangled
             chr(0x05D2) + chr(0x05D5) + chr(0x05E7) + chr(0x05DC),                  # goel, mangled
             chr(0x05D4) + chr(0x05E7) + chr(0x05DC) + chr(0x05D4) + ' ']            # ha'eleh, mangled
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
        plain = STRIP.sub('', s)
        for w in NOT_NAMES:
            if w in plain:
                bad += 1
                print(f'{os.path.relpath(p, root)}: a word that is not a Name was rewritten: {w.strip()}')
        for name, rx in PATTERNS.items():
            for m in rx.finditer(s):
                bad += 1
                if bad <= 20: print(f'{os.path.relpath(p, root)}: {name}: …{s[max(0,m.start()-15):m.end()+15]}…')
if bad: sys.exit(f'{bad} unhyphenated Names')
print('names: ok')
