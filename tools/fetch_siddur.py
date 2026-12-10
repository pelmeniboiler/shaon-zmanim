#!/usr/bin/env python3
"""Fetch the weekday siddur (Siddur Ashkenaz, the Metsudah siddur, 1981, CC-BY, via Sefaria)
into app/src/main/assets/siddur/{shacharit,mincha,maariv}.json.

The Name is never written out (the house rule, see README): every form is rewritten as the
siddurim do, and this file spells the forms it looks for only as code points.

    python3 tools/fetch_siddur.py
"""
import json, os, re, sys, time, urllib.parse, urllib.request

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
OUT = os.path.join(ROOT, 'app', 'src', 'main', 'assets', 'siddur')
BOOK = 'Siddur Ashkenaz'
VERSION = 'The Metsudah siddur, 1981'
EN_VERSION = 'Translation based on the Metsudah linear siddur, by Avrohom Davis, 1981'
SERVICES = {'shacharit': 'Weekday, Shacharit', 'mincha': 'Weekday, Minchah', 'maariv': 'Weekday, Maariv'}

def get(url):
    for attempt in range(4):
        try:
            req = urllib.request.Request(url, headers={'User-Agent': 'shaon-zmanim-build'})
            with urllib.request.urlopen(req, timeout=30) as r:
                return json.load(r)
        except Exception:
            time.sleep(2 ** attempt)
    print(f'skipped (not served): {url}', file=sys.stderr)
    return {}

# --- The Name -----------------------------------------------------------------------
NIKUD = '[' + chr(0x0591) + '-' + chr(0x05C7) + ']*'
def letters(word):
    """A pattern for WORD's letters with any points or cantillation between them."""
    return NIKUD.join(re.escape(c) for c in word) + NIKUD

YUD, HE, VAV, ALEF, LAMED, MEM, DALET, NUN, SHIN, QOF = (chr(0x05D9), chr(0x05D4), chr(0x05D5), chr(0x05D0),
    chr(0x05DC), chr(0x05DE), chr(0x05D3), chr(0x05E0), chr(0x05E9), chr(0x05E7))
TSERE = chr(0x05B5)
# The four letters (any pointing) and Ad-nai written out: as the siddurim print them, יי / ה׳.
TETRA = re.compile(letters(YUD + HE + VAV + HE))
ADNAI = re.compile('(?<![' + chr(0x05D0) + '-' + chr(0x05EA) + '])' + letters(ALEF + DALET + NUN + YUD) + '(?![' + chr(0x05D0) + '-' + chr(0x05EA) + '])')
# Elo-him and every suffix: the he becomes a qof (א-ל-ה → א-ל-ק), its points kept.
ELOH = re.compile('(' + NIKUD.join([ALEF, LAMED]) + NIKUD + ')' + HE + '(?=' + NIKUD + '[' + YUD + VAV + '])')
# Kel with a tsere (the preposition is segol), standing alone or after a prefix letter.
KEL = re.compile('(?<![' + chr(0x05D0) + '-' + chr(0x05EA) + '])([' + chr(0x05D5) + chr(0x05D4) + chr(0x05DC) + chr(0x05D1) + ']' + NIKUD + ')?' + ALEF + '(' + NIKUD + TSERE + NIKUD + ')' + LAMED + '(?=' + NIKUD + '(?![' + chr(0x05D0) + '-' + chr(0x05EA) + ']))')
# Sha-dai.
SHADAI = re.compile('(' + SHIN + NIKUD + ')' + DALET + '(' + NIKUD + YUD + NIKUD + ')(?![' + chr(0x05D0) + '-' + chr(0x05EA) + '])')

def hyphenate(s):
    s = TETRA.sub(YUD + YUD, s)
    s = ADNAI.sub(YUD + YUD, s)
    s = ELOH.sub(lambda m: m.group(1) + QOF, s)
    s = KEL.sub(lambda m: (m.group(1) or '') + QOF + m.group(2) + LAMED, s)
    s = SHADAI.sub(lambda m: m.group(1) + QOF + m.group(2), s)
    return s

# English: the same rule in every language.
EN_NAME = re.compile(r'\b' + 'G' + r'o(d)\b')
EN_ELOH = re.compile(r'\b(E)' + 'lo' + 'h' + r'(im|eynu|einu|ai)\b', re.I)
def hyphenate_en(s):
    s = EN_NAME.sub('G-d', s)
    return EN_ELOH.sub(lambda m: m.group(1) + 'lok' + m.group(2), s)

def leaves(node, path):
    title = node.get('title') or next(t['text'] for t in node['titles'] if t.get('primary') and t['lang'] == 'en')
    he = next((t['text'] for t in node.get('titles', []) if t['lang'] == 'he' and t.get('primary')), node.get('heTitle', title))
    if node.get('nodes'):
        for c in node['nodes']:
            yield from leaves(c, path + [(title, he)])
    else:
        yield path + [(title, he)]

def flatten(x):
    if isinstance(x, list):
        for y in x: yield from flatten(y)
    elif x: yield x

def main():
    index = get('https://www.sefaria.org/api/v2/index/' + urllib.parse.quote(BOOK))
    weekday = next(n for n in index['schema']['nodes'] if n.get('title') == 'Weekday' or any(t['text'] == 'Weekday' for t in n.get('titles', [])))
    os.makedirs(OUT, exist_ok=True)
    for key, ref in SERVICES.items():
        service = next(n for n in weekday['nodes'] if any(t['text'] == ref.split(', ')[1] for t in n.get('titles', [])))
        sections = []
        for path in leaves(service, []):
            tref = ', '.join([BOOK, 'Weekday'] + [p[0] for p in path])
            data = get('https://www.sefaria.org/api/v3/texts/' + urllib.parse.quote(tref) + '?version=' + urllib.parse.quote('hebrew|' + VERSION))
            vs = data.get('versions') or []
            text = [hyphenate(t) for t in flatten(vs[0]['text'])] if vs else []
            if not text: continue
            # The English of the Metsudah linear siddur, segment for segment: shown under its Hebrew.
            en = get('https://www.sefaria.org/api/v3/texts/' + urllib.parse.quote(tref) + '?version=' + urllib.parse.quote('english|' + EN_VERSION))
            evs = en.get('versions') or []
            trans = [hyphenate_en(hyphenate(t)) for t in flatten(evs[0]['text'])] if evs else []
            if len(trans) != len(text):
                print(f'  English not aligned ({len(trans)} vs {len(text)}): {tref}', file=sys.stderr)
                trans = []
            sections.append({'path': [hyphenate(p[1]) for p in path[1:]] or [hyphenate(path[0][1])],
                             'en': [hyphenate_en(p[0]) for p in path[1:]] or [hyphenate_en(path[0][0])],
                             'text': text, 'trans': trans})
            print(key, tref, len(text), file=sys.stderr)
        with open(os.path.join(OUT, key + '.json'), 'w', encoding='utf-8') as f:
            json.dump({'source': f'{BOOK}: {VERSION}; English: {EN_VERSION}. CC-BY, via Sefaria (sefaria.org)', 'sections': sections}, f, ensure_ascii=False, separators=(',', ':'))

if __name__ == '__main__':
    main()
