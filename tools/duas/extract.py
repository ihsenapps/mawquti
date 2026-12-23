"""Extrait les du'as (Rabbanā, Rabbī) d'un texte coranique « simple » (sourate|verset|texte).

Usage : python3 -I extract.py simple.txt rabbana.json duas.json
Le texte coranique sert seulement de source ; rien n'est cité dans l'appli.
"""
import json, re, sys

H = re.compile('[ً-ٰٟۖ-ۭـ]')


def plain(s):
    s = H.sub('', s)
    s = re.sub('[إأآٱء]', 'ا', s).replace('ى', 'ي').replace('ة', 'ه').replace('ؤ', 'و').replace('ئ', 'ي')
    return re.sub(r'\s+', ' ', s.replace(';', ' ')).strip()


def span(text, start, end=None):
    """Mots de `text` du premier mot commençant par `start` jusqu'au mot finissant par `end`."""
    w = text.split()
    pw = [plain(x) for x in w]
    st = plain(start).split()
    i = next(k for k in range(len(w)) if pw[k:k + len(st)] == st)
    j = len(w)
    if end:
        en = plain(end).split()
        j = next(k + len(en) for k in range(i, len(w)) if pw[k:k + len(en)] == en)
    return ' '.join(w[i:j])


def tidy(s):
    # en début de du'a, la chadda d'assimilation (« وَقُل رَّبِّ ») n'a plus lieu d'être
    s = re.sub('^([رل])(?:\u0651\u064e|\u064e\u0651)', '\\1\u064e', s)
    return s


# (sourate, versets, début, fin)
RABBI = [
    (2, [285], 'غفرانك', None),
    (3, [38], 'رب هب', None),
    (3, [173], 'حسبنا', None),
    (7, [151], 'رب اغفر', None),
    (7, [155, 156], 'انت ولينا', 'هدنا اليك'),
    (12, [101], 'رب قد', None),
    (17, [24], 'رب ارحمهما', None),
    (20, [25, 26, 27, 28], 'رب اشرح', None),
    (20, [114], 'رب زدني', None),
    (21, [83], 'اني مسني', None),
    (21, [87], 'لا اله', None),
    (21, [89], 'رب لا', None),
    (23, [29], 'رب انزلني', None),
    # 23:93-94 retiré à la demande (2026-12-20)
    (23, [97, 98], 'رب اعوذ', None),
    (23, [118], 'رب اغفر', None),
    (26, [83, 84, 85], 'رب هب', None),
    (26, [87, 88, 89], 'ولا تخزني', None),
    (27, [19], 'رب اوزعني', None),
    (28, [16], 'رب اني', 'فاغفر لي'),
    (28, [21], 'رب نجني', None),
    (28, [24], 'رب اني', None),
    (37, [100], 'رب هب', None),
    (46, [15], 'رب اوزعني', None),
    (66, [11], 'رب ابن', None),
    (71, [28], 'رب اغفر', None),
]

# Rabbanā : identifiant de la liste → (sourate, versets) ; certaines entrées sont ajustées
DROP = {'0400809', '003193B',   # repris dans l'entrée précédente
        '020045'}               # plainte de Mūsā et Hārūn, retirée à la demande du parent
SPECIAL = {
    '014040': ('رب اجعلني', None),          # verset complet (Ibrāhīm)
    '035034': ('الحمد لله', None),          # la phrase entière, sinon « ربنا لغفور شكور » est tronqué
    '003053': ('ربنا امنا', 'مع الشاهدين'),
    # une seule invocation sur plusieurs versets : on la garde entière
    '040007': ('ربنا وسعت', None, [7, 8, 9]),   # 40:8 « وأدخلهم » renvoie au 40:7
    '003193A': ('ربنا اننا', None),             # « فآمنا » appelle la demande qui suit

    '059010B': ('ربنا انك', None),
}


def ref(i):
    m = re.fullmatch(r'(\d{3})(\d{3})[A-C]?', i)
    if m:
        return int(m[1]), [int(m[2])]
    m = re.fullmatch(r'(\d{3})(\d{2})(\d{2})', i)
    return int(m[1]), [int(m[2]), int(m[3])]


def main(qf, rf, out):
    q = {}
    for l in open(qf, encoding='utf-8'):
        p = l.rstrip('\n').split('|')
        if len(p) == 3:
            q[(int(p[0]), int(p[1]))] = p[2]
    res = {'rabbana': [], 'rabbi': []}
    for r in json.load(open(rf, encoding='utf-8')):
        if r['id'] in DROP:
            continue
        s, vs = ref(r['id'])
        st, en, *more = SPECIAL.get(r['id'], (None, None))
        if more:
            vs = more[0]
        text = ' '.join(q[(s, v)] for v in vs)
        if st is None:
            w = plain(r['ar']).split()
            if w[0] != 'ربنا':
                w = w[w.index('ربنا'):]
            st, en = ' '.join(w[:3]), ' '.join(w[-2:])
        res['rabbana'].append({'s': s, 'v': vs, 'ar': tidy(span(text, st, en))})
    for s, vs, st, en in RABBI:
        text = ' '.join(q[(s, v)] for v in vs)
        res['rabbi'].append({'s': s, 'v': vs, 'ar': tidy(span(text, st, en))})
    json.dump(res, open(out, 'w', encoding='utf-8'), ensure_ascii=False, indent=1)


if __name__ == '__main__':
    main(*sys.argv[1:4])
