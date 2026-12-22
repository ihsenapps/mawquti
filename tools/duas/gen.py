"""Écrit data/DuaText.kt à partir de duas.json (sortie de extract.py).

Usage : python3 -I gen.py duas.json DuaText.kt
"""
import json, sys


def kt(s):
    return '"' + s.replace('\\', '\\\\').replace('"', '\\"').replace('$', '\\$') + '"'


def main(src, out):
    d = json.load(open(src, encoding='utf-8'))
    lines = [
        '// Fichier généré par tools/duas/gen.py : ne pas modifier à la main.',
        'package com.ihsenapps.mawquti.data',
        '',
        'object DuaText {',
    ]
    for key, pack, prefix in (('rabbana', 'Rabbana', 'a'), ('rabbi', 'Rabbi', 'b')):
        lines.append(f'    val {key}: List<Dua> = listOf(')
        seen = {}
        for x in d[key]:
            ref = f"{x['s']}:{x['v'][0]}" + (f"-{x['v'][-1]}" if len(x['v']) > 1 else '')
            n = seen[ref] = seen.get(ref, 0) + 1
            # identifiant stable : paquet + référence (+ lettre si le verset est découpé)
            id_ = f"{prefix}{ref}" + ('' if n == 1 else chr(ord('a') + n - 1))
            lines.append(f'        Dua({kt(id_)}, DuaPack.{pack}, {kt(x["ar"])}, {kt(ref)}),')
        lines.append('    )')
    lines.append('}')
    open(out, 'w', encoding='utf-8').write('\n'.join(lines) + '\n')


if __name__ == '__main__':
    main(*sys.argv[1:3])
