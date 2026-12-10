#!/usr/bin/env python3
"""Fetch the weekday siddur, Nusach Sefard (Siddur Sefard, the Metsudah siddur, 1981, CC-BY, via Sefaria)
into app/src/main/assets/siddur/, a file for each part of the book.

The Name is never written out (the house rule, see README): every form is rewritten as the
siddurim do, and this file spells the forms it looks for only as code points.

    python3 tools/fetch_siddur.py
"""
import json, os, re, sys, time, urllib.parse, urllib.request

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
OUT = os.path.join(ROOT, 'app', 'src', 'main', 'assets', 'siddur')
BOOK = 'Siddur Sefard'
VERSION = 'The Metsudah siddur, 1981'
VERSION_TE = 'Torat Emet 357'
EN_VERSION = 'Translation based on the Metsudah linear siddur, by Avrohom Davis, 1981'
# What a weekday can call for, in order of the book (Shabbat and Yom Tov themselves are left out: the
# phone is put away; Holidays is here for Chol HaMoed's Musaf, and what is done before Shabbat and Pesach). Each top-level node becomes one file, its leaves the sections.
PARTS = ['Upon Arising', 'Weekday Shacharit', 'Additional Prayers', 'Weekday Mincha', 'Weekday Maariv',
         'Kiddush Levanah', 'Bedtime Shema', 'Birchat HaMazon', 'Blessings', 'Shabbat Eve Mincha',
         'Motzaei Shabbat', 'Shaking Lulav', 'Rosh Chodesh', 'Sukkot', 'Chanukah', 'Purim', 'Fast Days',
         'Torah Readings', 'Priestly Blessing', 'Holidays', 'Shabbat Candle Lighting', 'Eruv Tavshilin', 'Nissan']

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
# Points and cantillation (not maqaf, paseq or sof pasuq, which end a word).
MARKS = '[' + chr(0x0591) + '-' + chr(0x05BD) + chr(0x05BF) + chr(0x05C1) + chr(0x05C2) + chr(0x05C4) + chr(0x05C5) + chr(0x05C7) + ']'
NIKUD = MARKS + '*'
LETTER = '[' + chr(0x05D0) + '-' + chr(0x05EA) + ']'
# A word starts here: no letter, and no point (a point belongs to the letter before it), just behind.
START = '(?<!' + LETTER + ')(?<!' + MARKS + ')'
# A word ends here: its last points taken, no letter follows.
END = '(?=' + MARKS + '*+(?!' + LETTER + '))'
def letters(word):
    """A pattern for WORD's letters with any points or cantillation between them."""
    return NIKUD.join(re.escape(c) for c in word) + NIKUD

YUD, HE, VAV, ALEF, LAMED, MEM, DALET, NUN, SHIN, QOF = (chr(0x05D9), chr(0x05D4), chr(0x05D5), chr(0x05D0),
    chr(0x05DC), chr(0x05DE), chr(0x05D3), chr(0x05E0), chr(0x05E9), chr(0x05E7))
TSERE = chr(0x05B5)
# Up to three prefix letters (and, the, to, in, from, as, that: וּבֵ, וְהָ, וּמֵהָ) at the start of a word.
PREFIX = '((?:[' + VAV + HE + LAMED + chr(0x05D1) + MEM + chr(0x05DB) + SHIN + ']' + NIKUD + '){0,3})'
# The four letters (any pointing) and Ad-nai written out: as the siddurim print them, יי.
TETRA = re.compile(letters(YUD + HE + VAV + HE))
# Only with a qamats under the nun (or unpointed): אַדְנֵי (sockets) and אֲדֹנִי (my lord) are other words.
QAMATS = chr(0x05B8)
ADNAI = re.compile(START + PREFIX + NIKUD.join([ALEF, DALET, NUN]) + '(?:' + MARKS + '*' + QAMATS + MARKS + '*)?' + YUD + END)
# Elo-him and every suffix: the he becomes a qof, its points kept.
ELOH = re.compile(START + PREFIX + '(' + ALEF + NIKUD + LAMED + NIKUD + ')' + HE + '(?=' + NIKUD + '[' + YUD + VAV + '])')
# Kel with a tsere (the preposition is segol), a whole word, after at most a prefix.
KEL = re.compile(START + PREFIX + ALEF + '(' + NIKUD + TSERE + NIKUD + ')' + LAMED + END)
# Sha-dai, a whole word.
SHADAI = re.compile(START + PREFIX + '(' + SHIN + NIKUD + ')' + DALET + '(' + NIKUD + YUD + ')' + END)

def hyphenate(s):
    s = TETRA.sub(YUD + YUD, s)
    s = ADNAI.sub(lambda m: (m.group(1) or '') + YUD + YUD, s)
    s = ELOH.sub(lambda m: (m.group(1) or '') + m.group(2) + QOF, s)
    s = KEL.sub(lambda m: (m.group(1) or '') + QOF + m.group(2) + LAMED, s)
    s = s.replace(ALEF + LAMED + ' ' + MEM + LAMED + ALEF + ' ', QOF + LAMED + ' ' + MEM + LAMED + ALEF + ' ')  # an unpointed title: El Maleh
    s = SHADAI.sub(lambda m: (m.group(1) or '') + m.group(2) + QOF + m.group(3), s)
    return s

# English: the same rule in every language.
EN_NAME = re.compile(r'\b' + 'G' + r'o(d)\b')
EN_ELOH = re.compile(r'\b(E)' + 'lo' + 'h' + r'(im|eynu|einu|ai)\b', re.I)
# The prayer's name, as its own text writes it (קֵל מָלֵא רַחֲמִים).
EN_KEL = re.compile(r'\bEl (Maleh|Malei|Male)\b')
def hyphenate_en(s):
    s = EN_KEL.sub(lambda m: 'Kel ' + m.group(1), s)
    s = EN_NAME.sub('G-d', s)
    return EN_ELOH.sub(lambda m: m.group(1) + 'lok' + m.group(2), s)

def en_title(n):
    return n.get('title') or next(t['text'] for t in n['titles'] if t.get('primary') and t['lang'] == 'en')

def he_title(n):
    return next((t['text'] for t in n.get('titles', []) if t['lang'] == 'he' and t.get('primary')), n.get('heTitle', en_title(n)))

def leaves(node, path):
    path = path + [node]
    if node.get('nodes'):
        for c in node['nodes']:
            yield from leaves(c, path)
    else:
        yield path

def flatten(x):
    if isinstance(x, list):
        for y in x: yield from flatten(y)
    elif isinstance(x, str): yield x   # empty ones too: they keep the English in step with the Hebrew

def text(tref, version):
    data = get('https://www.sefaria.org/api/v3/texts/' + urllib.parse.quote(tref) + '?version=' + urllib.parse.quote(version))
    vs = data.get('versions') or []
    return list(flatten(vs[0]['text'])) if vs else []

def slug(s):
    return re.sub(r'[^a-z0-9]+', '-', s.lower()).strip('-')

def main():
    index = get('https://www.sefaria.org/api/v2/index/' + urllib.parse.quote(BOOK))
    os.makedirs(OUT, exist_ok=True)
    book = []
    for part in PARTS:
        top = next(n for n in index['schema']['nodes'] if en_title(n).strip() == part.strip())
        sections = []
        for path in leaves(top, []):
            tref = ', '.join([BOOK] + [en_title(n) for n in path])
            he = [hyphenate(t) for t in text(tref, 'hebrew|' + VERSION)]
            source = 'metsudah'
            if not any(he):
                # What the Metsudah siddur doesn't have (Hallel, Musaf, the festivals' additions…): Torat Emet's text.
                he = [hyphenate(t) for t in text(tref, 'hebrew|' + VERSION_TE)]
                source = 'torat-emet'
            if not any(he):
                print(f'  no text: {tref}', file=sys.stderr)
                continue
            en = [hyphenate_en(hyphenate(t)) for t in text(tref, 'english|' + EN_VERSION)] if source == 'metsudah' else []
            if len(en) != len(he):
                print(f'  English not aligned ({len(en)} vs {len(he)}): {tref}', file=sys.stderr)
                en = []
            names = path[1:] or path
            sections.append({'id': slug(' '.join(en_title(n) for n in names)),
                             'he': ' · '.join(hyphenate(he_title(n)) for n in names),
                             'en': ' · '.join(hyphenate_en(en_title(n).strip()) for n in names),
                             'source': source, 'text': he, 'trans': en})
            print(part, '|', tref, len(he), file=sys.stderr)
        name = slug(part)
        with open(os.path.join(OUT, name + '.json'), 'w', encoding='utf-8') as f:
            json.dump({'part': name, 'he': hyphenate(he_title(top)), 'en': en_title(top).strip(), 'sections': sections},
                      f, ensure_ascii=False, separators=(',', ':'))
        book.append({'part': name, 'he': hyphenate(he_title(top)), 'en': en_title(top).strip(),
                     'sections': [{'id': x['id'], 'he': x['he'], 'en': x['en']} for x in sections]})
    with open(os.path.join(OUT, 'index.json'), 'w', encoding='utf-8') as f:
        json.dump({'source': f'{BOOK}, via Sefaria (sefaria.org): {VERSION}, with the English {EN_VERSION} (CC-BY); '
                             f'what it lacks from {VERSION_TE} (CC-BY-NC).', 'parts': book},
                  f, ensure_ascii=False, separators=(',', ':'))

def rehyphenate():
    """Apply the rule again to the files already fetched (after a change to the rule)."""
    def walk(x):
        if isinstance(x, str): return hyphenate(x)
        if isinstance(x, list): return [walk(y) for y in x]
        if isinstance(x, dict): return {k: (walk(v) if k in ('text', 'he', 'sections', 'parts') else v) for k, v in x.items()}
        return x
    for f in sorted(os.listdir(OUT)):
        path = os.path.join(OUT, f)
        data = json.load(open(path, encoding='utf-8'))
        with open(path, 'w', encoding='utf-8') as fh:
            json.dump(walk(data), fh, ensure_ascii=False, separators=(',', ':'))

if __name__ == '__main__':
    rehyphenate() if sys.argv[1:] == ['--again'] else main()
