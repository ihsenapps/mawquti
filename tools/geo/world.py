#!/usr/bin/env python3
"""Natural Earth 1:50m (domaine public) -> assets/world.bin, compact pour la carte de la qibla.

Format (petit-boutiste) : suite d'anneaux ; chaque anneau =
  u8 type (0 terre, 1 lac, 2 frontière), u32 n, puis n × (i16 lon×100, i16 lat×100).
Usage : world.py <dossier des .geojson> <sortie>
"""
import json, struct, sys, os

src, out = sys.argv[1], sys.argv[2]
files = [("ne_50m_land.geojson", 0), ("ne_50m_lakes.geojson", 1), ("ne_50m_admin_0_boundary_lines_land.geojson", 2)]
buf = bytearray()
rings = pts = 0

def ringsOf(geom):
    t, c = geom["type"], geom["coordinates"]
    if t == "Polygon": return c
    if t == "MultiPolygon": return [r for p in c for r in p]
    if t == "LineString": return [c]
    if t == "MultiLineString": return c
    return []

for name, typ in files:
    for f in json.load(open(os.path.join(src, name)))["features"]:
        for r in ringsOf(f["geometry"]):
            q = []
            for lon, lat, *_ in r:
                p = (round(lon * 100), round(lat * 100))
                if not q or q[-1] != p: q.append(p)
            if len(q) < 2: continue
            buf += struct.pack("<BI", typ, len(q))
            for lon, lat in q: buf += struct.pack("<hh", lon, lat)
            rings += 1; pts += len(q)

open(out, "wb").write(buf)
print(f"{rings} anneaux, {pts} points, {len(buf)/1024:.0f} Ko")
