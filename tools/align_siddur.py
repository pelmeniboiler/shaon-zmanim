#!/usr/bin/env python3
"""Make the siddur interlinear: split each segment's Hebrew and its Metsudah English into phrase pairs.

Sefaria serves the Metsudah linear translation a sentence at a time, without its phrase breaks. A
language model (Gemini, through the API) is shown the segment's words, numbered, and answers only
with where each phrase starts in each language: numbers, never text. Every chunk is then cut from
the segment's own words, so the pairs put back together are the segment exactly (this is checked),
and no word is added, dropped or changed; only where a phrase ends can be wrong. Parentheses and
brackets are never cut (the Ten Days' words are taken out whole by the app).

Writes "il" into each section of app/src/main/assets/siddur/*.json, beside "text" and "trans": for
each segment null, or a list of [hebrew, english] pairs, each in the segment's own markup.

    python3 tools/align_siddur.py [--models gemini-3.8-flash ...] [--only weekday-shacharit] [--redo]

The answers are cached (tools/align-cache.json, kept in git): run it again to finish what a
day's quota left, or after a refetch to align only what changed.
"""
import argparse, concurrent.futures as cf, glob, html, json, os, re, sys, threading, time, urllib.error, urllib.request

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
ASSETS = os.path.join(ROOT, 'app', 'src', 'main', 'assets', 'siddur')
CACHE = os.path.join(ROOT, 'tools', 'align-cache.json')
STYLES = ('b', 'i', 'small', 'big')


# --- Words -----------------------------------------------------------------------
def strip_footnotes(s):
    """As the app does: Sefaria's footnote markers and notes go."""
    s = re.sub(r'<sup class="footnote-marker">.*?</sup>', '', s, flags=re.S)
    out, i = [], 0
    while i < len(s):
        if s.startswith('<i class="footnote">', i):
            depth = 0
            while i < len(s):
                if s.startswith('<i', i) and i + 2 < len(s) and s[i + 2] in '> ': depth += 1
                elif s.startswith('</i>', i):
                    depth -= 1
                    if depth == 0: i += 4; break
                i += 1
            continue
        out.append(s[i]); i += 1
    return ''.join(out)


def words(s):
    """The segment's words, each a list of (text, styles) pieces: its markup undone, its style kept."""
    s = re.sub(r'</?a[^>]*>', '', s)
    out, cur, open_ = [], [], []
    for tok in re.split(r'(<[^>]+>|\s+)', s):
        if not tok: continue
        m = re.fullmatch(r'<(/?)(\w+)[^>]*>', tok)
        if m:
            name = m.group(2).lower()
            if name in STYLES:
                if m.group(1):
                    if name in open_: open_.remove(name)
                else: open_.append(name)
                continue
            if name != 'br': continue
            tok = ' '
        if tok.isspace():
            if cur: out.append(cur); cur = []
            continue
        cur.append((html.unescape(tok), tuple(t for t in STYLES if t in open_)))
    if cur: out.append(cur)
    return out


def render(ws):
    """Words back to markup, each run of a style in its tag."""
    def one(text, st):
        t = html.escape(text, quote=False)
        for tag in st: t = f'<{tag}>{t}</{tag}>'
        return t
    out = ' '.join(''.join(one(t, st) for t, st in w) for w in ws)
    for tag in STYLES:  # join a style's runs: "</b> <b>" becomes " ".
        out = out.replace(f'</{tag}> <{tag}>', ' ')
    return out


def plain(w):
    return ''.join(t for t, _ in w)


def depth_after(ws):
    """For each word, whether a parenthesis or bracket is still open after it."""
    d, out = 0, []
    for w in ws:
        for ch in plain(w):
            if ch in '([': d += 1
            elif ch in ')]': d = max(0, d - 1)
        out.append(d > 0)
    return out


# --- The model -----------------------------------------------------------------------
PROMPT = """You are aligning Hebrew prayers with their English translation (the Metsudah linear siddur) phrase by phrase, for an interlinear siddur where each Hebrew phrase is printed with its English directly beneath it.

For EACH segment below, split its Hebrew and its English into the same number of chunks, in order, so that chunk k of the English translates chunk k of the Hebrew. Chunks are contiguous runs of words. Make them as short as the translation allows: usually one to four Hebrew words. Where the English reorders words, make the chunk big enough to hold the whole reordering. Bracketed English words added by the translator go with the Hebrew they explain. A rubric (an instruction) is its own chunk with its English. If one side has a word or phrase with nothing on the other side, attach it to a neighbouring chunk.

Answer with JSON only: {"segments": [{"id": "<segment id>", "chunks": [[h, e], ...]}, ...]} with every segment, where h is the index of the first Hebrew word of a chunk and e the index of the first English word of that chunk. The first is [0, 0]; both numbers strictly increase.

%s
"""

lock = threading.Lock()
# The lite models answered too often in lockstep (word i with word i): not used, and their answers not kept.
MODELS = ['gemini-3.8-flash', 'gemini-3.7-flash', 'gemini-3.6-flash', 'gemini-3.5-flash', 'gemini-3-flash-preview',
          'gemini-flash-latest']
# Answers kept from other sources: Claude Haiku, given the same prompt by hand (--take).
KEPT = MODELS + ['claude-haiku']


def block(sid, he, en):
    return (f'SEGMENT {sid}\nHEBREW WORDS: ' + ' '.join(f'{i}:{plain(w)}' for i, w in enumerate(he)) +
            '\nENGLISH WORDS: ' + ' '.join(f'{i}:{plain(w)}' for i, w in enumerate(en)) + '\n')


class Spent(Exception): pass


def ask(model, segs):
    """segs: [(id, he, en)]. Returns {id: chunks}."""
    body = {
        'contents': [{'role': 'user', 'parts': [{'text': PROMPT % '\n'.join(block(*x) for x in segs)}]}],
        'generationConfig': {'responseMimeType': 'application/json', 'temperature': 0},
    }
    url = f'https://generativelanguage.googleapis.com/v1beta/models/{model}:generateContent'
    req = urllib.request.Request(url, data=json.dumps(body).encode(), method='POST', headers={
        'Content-Type': 'application/json', 'x-goog-api-key': 'proxy-injected'})
    try:
        with urllib.request.urlopen(req, timeout=600) as r:
            d = json.load(r)
    except urllib.error.HTTPError as e:
        msg = e.read().decode(errors='replace')
        if e.code == 429:
            if 'PerDay' in msg: raise Spent(model)
            m = re.search(r'retry in ([\d.]+)s', msg)
            time.sleep(float(m.group(1)) + 1 if m else 30)
            return None
        if e.code in (403, 404): raise Spent(model)  # not served to this key
        time.sleep(30)
        raise RuntimeError(f'{model}: {e.code} {msg[:200]}')
    txt = ''.join(p.get('text', '') for p in d['candidates'][0]['content']['parts'] if not p.get('thought'))
    return {re.sub(r'\D', '', str(x['id'])): x['chunks'] for x in json.loads(txt)['segments']}


def fix(chunks, he, en):
    """The model's starts, made valid: in range, strictly increasing, never inside parentheses."""
    hs, es = [0], [0]
    ho, eo = depth_after(he), depth_after(en)
    for c in chunks[1:]:
        try: h, e = int(c[0]), int(c[1])
        except (TypeError, ValueError, IndexError, KeyError): continue
        if not (hs[-1] < h < len(he) and es[-1] < e < len(en)): continue
        if ho[h - 1] or eo[e - 1]: continue  # a break inside ( ) or [ ]
        hs.append(h); es.append(e)
    return list(zip(hs, hs[1:] + [len(he)])), list(zip(es, es[1:] + [len(en)]))


def pairs(he, en, chunks):
    hr, er = fix(chunks, he, en)
    out = [[render(he[a:b]), render(en[c:d])] for (a, b), (c, d) in zip(hr, er)]
    # Put back together, the pairs are the segment's words exactly.
    assert [plain(w) for w in he] == [plain(w) for a, b in hr for w in he[a:b]]
    assert [plain(w) for w in en] == [plain(w) for c, d in er for w in en[c:d]]
    return out


# Words whose translation is nearly always the same: a chunk holding one should hold the other.
POINTS = re.compile('[' + chr(0x0591) + '-' + chr(0x05C7) + ']')
ANCHORS = [  # (Hebrew, unpointed, without prefixes; English, lowercase stem)
    (chr(0x05D9) * 2, ('adonoy', 'master')), ('ישראל', 'israel'), ('מלך', 'king'), ('ברוך', 'bless'), ('אבינו', 'father'),
    ('ירושלים', 'jerusalem'), ('שמים', 'heaven'), ('ארץ', 'earth'), ('עולם', 'ever'), ('שלום', 'peace'),
    ('רחמים', 'merc'), ('תורה', 'torah'), ('לב', 'heart'), ('קדוש', 'holy'), ('אמן', 'amen'), ('יום', 'day'),
]
PREFIX = re.compile('^[ובלכמשה]{0,3}')


def anchor_ok(he, en, hr, er):
    """How many anchored words land in a chunk with their English (or the chunk beside it), of how many."""
    hit = tot = 0
    eng = [' '.join(plain(w) for w in en[c:d]).lower() for c, d in er]
    for k, (a, b) in enumerate(hr):
        for w in he[a:b]:
            word = POINTS.sub('', plain(w)).strip(':,.;־')
            for heb, eng_stem in ANCHORS:
                if word == heb or PREFIX.sub('', word) == heb or (heb == ANCHORS[0][0] and word.endswith(heb)):
                    stems = eng_stem if isinstance(eng_stem, tuple) else (eng_stem,)
                    has = lambda e: any(x in e for x in stems)
                    if not any(has(e) for e in eng): continue  # the translation chose another word
                    tot += 1
                    if any(has(eng[j]) for j in (k - 1, k, k + 1) if 0 <= j < len(eng)): hit += 1
    return hit, tot


def plausible(he, en, chunks):
    """Whether an answer is worth keeping: not a lockstep of word i with word i, and its anchors in place."""
    hr, er = fix(chunks, he, en)
    if not isinstance(chunks, list): return False
    if len(hr) < 2: return True  # one pair: the segment whole, as without the interlinear
    lock = sum(1 for (a, _), (c, _) in zip(hr, er) if a == c) / len(hr)
    ratio = len(en) / max(1, len(he))
    if len(hr) > 4 and ((lock > 0.6 and not 0.85 <= ratio <= 1.2) or (lock > 0.85 and len(hr) > 8)): return False
    # A run of word i paired with word i, one word each, where the English is longer: the model gave up.
    run = best = 0
    for (a, b), (c, d) in zip(hr, er):
        run = run + 1 if a == c and b - a == 1 and d - c == 1 else 0
        best = max(best, run)
    if best >= 4 and ratio > 1.3: return False
    if hr[-1][1] - hr[-1][0] <= 1 and er[-1][1] - er[-1][0] > 6 * max(1, ratio): return False  # all left to the end
    hit, tot = anchor_ok(he, en, hr, er)
    return tot < 4 or hit / tot >= 0.5  # a translation that words it otherwise ("Yom Kippur", not "day") is no miss


# --- Translation, where Metsudah has no English (the parts from Torat Emet) ---------------------
# Claude translates them phrase by phrase: for each chunk, where it starts in the Hebrew (a number) and its
# English. The Hebrew is cut from the segment's own words, as above; the English is Claude's.
TR = 'claude'
NAME_RX = re.compile('\\b' + 'G' + 'od\\b|\\bElo' + 'h(im|eynu|einu)\\b', re.I)


def wanted_tr(h, e):
    """A prayer or reading with no English at all (a rubric alone, or one word, stays as it is)."""
    if e and e.strip(): return False
    hw = words(h)
    return len(hw) > 1 and not all('small' in st for w in hw for _, st in w)


def tr_fix(he, chunks):
    """Starts in range, strictly increasing, never inside ( ) or [ ]: a dropped start's English joins the chunk before."""
    if not isinstance(chunks, list) or not chunks: return None
    ho = depth_after(he)
    out = []
    for c in chunks:
        try: h, e = int(c[0]), str(c[1]).strip()
        except (TypeError, ValueError, IndexError, KeyError): return None
        if not e: return None
        if not out:
            if h != 0: return None
            out.append([0, e]); continue
        if not (out[-1][0] < h < len(he)) or ho[h - 1]: out[-1][1] += ' ' + e; continue
        out.append([h, e])
    return out


def tr_ok(he, chunks):
    """Whether a translation is worth keeping: whole, in English, the Name written as the siddur writes it."""
    c = tr_fix(he, chunks)
    if c is None: return False
    if len(he) > 3 and len(c) < 2: return False
    en = ' '.join(e for _, e in c)
    if NAME_RX.search(en) or re.search('[' + chr(0x0590) + '-' + chr(0x05FF) + ']', en): return False
    n = len(en.split())
    return 0.5 * len(he) <= n <= 4 * len(he) + 4


def tr_pairs(he, chunks):
    c = tr_fix(he, chunks)
    starts = [h for h, _ in c] + [len(he)]
    out = [[render(he[a:b]), html.escape(e, quote=False)] for (a, b), (_, e) in zip(zip(starts, starts[1:]), c)]
    assert [plain(w) for w in he] == [plain(w) for a, b in zip(starts, starts[1:]) for w in he[a:b]]
    return out


def wanted(h, e):
    """Interlinear where there is a prayer and its English (a rubric alone stays as it is)."""
    if not e or not e.strip(): return False
    hw = words(h)
    return len(hw) > 1 and not all('small' in st for w in hw for _, st in w) and len(words(strip_footnotes(e))) > 1


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument('--models', nargs='+', default=MODELS)
    ap.add_argument('--words', type=int, default=1500)
    ap.add_argument('--no-ask', action='store_true', help='write the assets from the cache, asking no one')
    ap.add_argument('--take', nargs=3, metavar=('SOURCE', 'INDEX', 'DIR'),
                    help='take answers made elsewhere: INDEX maps ids to segments, DIR holds {"segments": [...]} files')
    ap.add_argument('--export', metavar='DIR', help='write what is left, in batches, for Claude: DIR/index.json, DIR/in/*.json')
    ap.add_argument('--take-tr', nargs=2, metavar=('INDEX', 'DIR'), help="take Claude's translations: DIR holds {\"segments\": [...]}")
    ap.add_argument('--only')
    ap.add_argument('--redo', action='store_true')
    ap.add_argument('--limit', type=int)
    a = ap.parse_args()
    cache = {} if a.redo or not os.path.exists(CACHE) else json.load(open(CACHE))
    files = sorted(f for f in glob.glob(os.path.join(ASSETS, '*.json')) if not f.endswith('index.json'))
    if a.only: files = [f for f in files if os.path.basename(f) == a.only + '.json']
    jobs, tjobs = [], []
    data = {}
    for f in files:
        d = data[f] = json.load(open(f))
        for s in d['sections']:
            tr = s.get('trans') or []
            for i, h in enumerate(s['text']):
                e = tr[i] if i < len(tr) else ''
                if wanted(h, e):
                    jobs.append((f, s, i, h, strip_footnotes(e)))
                elif wanted_tr(h, e):
                    tjobs.append((f, s, i, h))
    if a.limit: jobs = jobs[:a.limit]
    key = lambda j: f'{j[3]}\x00{j[4]}'
    # Kept: answers from the full models (a list alone is from before the model was recorded), that pass the check.
    bad = [key(j) for j in jobs if key(j) in cache and (not isinstance(cache[key(j)], dict) or
           cache[key(j)]['m'] not in KEPT or not plausible(words(j[3]), words(j[4]), cache[key(j)]['c']) or
           (len(words(j[3])) > 3 and len(fix(cache[key(j)]['c'], words(j[3]), words(j[4]))[0]) < 2))]  # one pair: not interlinear
    bad = set(bad)
    for k in bad: del cache[k]
    if bad: print(f'{len(bad)} cached answers failed the check: asked again', file=sys.stderr)
    todo = list({key(j): j for j in jobs if key(j) not in cache}.values())
    # Batches of about 1500 words, a section's segments together.
    batches, cur, size = [], [], 0
    for j in todo:
        n = len(words(j[3])) + len(words(j[4]))
        if cur and size + n > a.words: batches.append(cur); cur, size = [], 0
        cur.append(j); size += n
    if cur: batches.append(cur)
    tkey = lambda j: f'{j[3]}\x00'
    for j in tjobs:
        k = tkey(j)
        if k in cache and not (isinstance(cache[k], dict) and cache[k]['m'] == TR and tr_ok(words(j[3]), cache[k]['c'])):
            del cache[k]
    if a.take_tr:
        idx, d = a.take_tr
        index = json.load(open(idx)); n = rej = 0
        known = {tkey(j) for j in tjobs}
        for f in sorted(glob.glob(os.path.join(d, '*.json'))):
            try: segs = json.load(open(f))['segments']
            except Exception as e: print(f'  {f}: {e}', file=sys.stderr); continue
            for x in segs:
                k = index.get(str(x.get('id')))
                if k is None or k not in known: continue
                if tr_ok(words(k.split('\x00')[0]), x.get('chunks')): cache[k] = {'m': TR, 'c': x['chunks']}; n += 1
                else: rej += 1
        json.dump(cache, open(CACHE, 'w'), ensure_ascii=False)
        print(f'took {n} translations; {rej} failed the check', file=sys.stderr)
    if a.export:
        os.makedirs(os.path.join(a.export, 'in'), exist_ok=True)
        index, batches_out, cur, size = {}, [], [], 0
        def flush():
            nonlocal cur, size
            if cur: batches_out.append(cur); cur, size = [], 0
        for kind, js in (('align', todo), ('translate', [j for j in {tkey(j): j for j in tjobs}.values() if tkey(j) not in cache])):
            for j in js:
                sid = str(len(index)); index[sid] = key(j) if kind == 'align' else tkey(j)
                he = words(j[3]); seg = {'id': sid, 'kind': kind, 'hebrew': ' '.join(f'{i}:{plain(w)}' for i, w in enumerate(he))}
                if kind == 'align': seg['english'] = ' '.join(f'{i}:{plain(w)}' for i, w in enumerate(words(j[4])))
                n = len(he)
                if cur and (size + n > a.words or cur[-1]['kind'] != kind): flush()
                cur.append(seg); size += n
            flush()
        for k, b in enumerate(batches_out):
            json.dump({'segments': b}, open(os.path.join(a.export, 'in', f'{k:03d}.json'), 'w'), ensure_ascii=False, indent=0)
        json.dump(index, open(os.path.join(a.export, 'index.json'), 'w'), ensure_ascii=False)
        print(f'exported {len(index)} segments in {len(batches_out)} batches', file=sys.stderr)
        return
    if a.take:
        src, idx, d = a.take
        index = json.load(open(idx)); n = rej = 0
        for f in sorted(glob.glob(os.path.join(d, '*.json'))):
            try: segs = json.load(open(f))['segments']
            except Exception as e: print(f'  {f}: {e}', file=sys.stderr); continue
            for x in segs:
                k = index.get(str(x.get('id')))
                if k is None or k not in {key(j) for j in jobs}: continue
                h, e = k.split('\x00')
                if plausible(words(h), words(e), x.get('chunks')): cache[k] = {'m': src, 'c': x['chunks']}; n += 1
                else: rej += 1
        json.dump(cache, open(CACHE, 'w'), ensure_ascii=False)
        print(f'took {n} answers from {src}; {rej} failed the check', file=sys.stderr)
        todo = [j for j in todo if key(j) not in cache]
    if a.no_ask or a.take or a.take_tr: batches = []
    print(f'{len(jobs)} segments, {len(todo)} to ask, in {len(batches)} requests', file=sys.stderr)
    queue = list(batches)
    retry = {}

    def worker(model):
        while True:
            with lock:
                if not queue: return
                b = queue.pop(0)
            segs = [(str(k), words(j[3]), words(j[4])) for k, j in enumerate(b)]
            try:
                got = ask(model, segs)
            except Spent:
                print(f'  {model}: spent for today (or not served)', file=sys.stderr)
                with lock: queue.append(b)
                return
            except Exception as e:
                print(f'  {model}: {str(e)[:200]}', file=sys.stderr); got = None; time.sleep(13)
            with lock:
                if got is None: queue.append(b); continue
                ok = 0
                for k, j in enumerate(b):
                    ch = got.get(str(k))
                    if isinstance(ch, list) and ch and plausible(words(j[3]), words(j[4]), ch):
                        cache[key(j)] = {'m': model, 'c': ch}; ok += 1
                    else: retry[key(j)] = retry.get(key(j), 0) + 1; queue.append([j]) if retry[key(j)] < 3 else None
                json.dump(cache, open(CACHE, 'w'), ensure_ascii=False)
                print(f'  {model}: {ok}/{len(b)}; {len(cache)} cached, {len(queue)} requests left', file=sys.stderr)
            time.sleep(13)

    with cf.ThreadPoolExecutor(len(a.models)) as ex:
        list(ex.map(worker, a.models))
    left = sum(len(b) for b in queue)
    if left: print(f'{left} segments not yet aligned: run again later (the cache keeps what is done)', file=sys.stderr)

    n = 0
    for f, d in data.items():
        for s in d['sections']:
            s['il'] = [None] * len(s['text'])
        for (ff, s, i, h, e) in jobs:
            if ff != f: continue
            ch = cache.get(f'{h}\x00{e}')
            if not isinstance(ch, dict): continue
            ch = ch['c']
            p = pairs(words(h), words(e), ch)
            if len(p) > 1: s['il'][i] = p; n += 1
        for (ff, s, i, h) in tjobs:
            if ff != f: continue
            ch = cache.get(f'{h}\x00')
            if not isinstance(ch, dict): continue
            s['il'][i] = tr_pairs(words(h), ch['c']); n += 1
        for s in d['sections']:
            if not any(s['il']): del s['il']
        with open(f, 'w') as fh:
            json.dump(d, fh, ensure_ascii=False, separators=(',', ':'))
    print(f'interlinear: {n} segments', file=sys.stderr)


if __name__ == '__main__':
    main()
