"""Remplace dans arabic.json les adhkar coraniques par le texte de tools/quran/simple.py
(Muṣḥaf de Médine, Complexe du Roi Fahd, converti en écriture courante).

Usage : python3 -I verses.py <sortie de simple.py> <arabic.json>
"""
import json
import sys

BASMALA = 'بِسْمِ اللَّهِ الرَّحْمَنِ الرَّحِيمِ'
# id -> (sourate, premier verset, dernier verset, basmala en tête)
VERSES = {2: (112, 1, 4, True), 27: (112, 1, 4, True), 3: (113, 1, 5, True), 28: (113, 1, 5, True),
          4: (114, 1, 6, True), 29: (114, 1, 6, True), 52: (2, 255, 255, False), 53: (2, 285, 286, False)}


def main(qf, af):
    q = {}
    for l in open(qf, encoding='utf-8'):
        s, v, t = l.rstrip('\n').split('|', 2)
        q[int(s), int(v)] = t
    a = json.load(open(af, encoding='utf-8'))
    for i, (s, v1, v2, bas) in VERSES.items():
        body = ' ۝ '.join(q[s, v] for v in range(v1, v2 + 1))
        a[str(i)] = (BASMALA + '\n' if bas else '') + body
    with open(af, 'w', encoding='utf-8') as f:
        json.dump(a, f, ensure_ascii=False, indent=0)


if __name__ == '__main__':
    main(sys.argv[1], sys.argv[2])
