# Réduit cities_haystack.txt d'al-azan (GeoNames, CC-BY 4.0) : on garde le nom principal
# et les variantes en alphabet latin, pour une recherche hors ligne en français.
# Sortie : nom|variantes séparées par ;|lat|lng|code pays
import sys, unicodedata
def latin(s):
    return all(c.isascii() or unicodedata.name(c, '').startswith('LATIN') or not c.isalpha() for c in s)
def norm(s):
    return ''.join(c for c in unicodedata.normalize('NFD', s.lower()) if not unicodedata.combining(c))
src, dst = sys.argv[1], sys.argv[2]
out = []
for line in open(src, encoding='utf-8'):
    parts = line.rstrip('\n').split('|')
    if len(parts) != 4: continue
    names, lat, lng, cc = parts
    ns = names.split(',')
    main = ns[0]
    seen = {norm(main)}; alts = []
    for n in ns[1:]:
        n = n.strip()
        if not n or not latin(n) or len(n) > 40 or n.isupper(): continue
        k = norm(n)
        if k in seen: continue
        seen.add(k); alts.append(n)
    out.append(f"{main}|{';'.join(alts)}|{float(lat):.4f}|{float(lng):.4f}|{cc}")
open(dst, 'w', encoding='utf-8').write('\n'.join(out) + '\n')
print(len(out), 'villes')
