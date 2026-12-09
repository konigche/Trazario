#!/usr/bin/env python3
"""Compara un DWG de Trazario con el DXF del que salió: mismas entidades, capas, colores y medidas.

Uso:  python3 tools/comparar_dwg_dxf.py plano.dwg plano.dxf  (o una carpeta con pares .dwg/.dxf)
Lee el DXF con ezdxf y el DWG con tools/leer_dwg.py (independiente del escritor).
"""
import math
import os
import sys

import ezdxf

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import leer_dwg as L  # noqa: E402

TOL = 1e-9


def cerca(a, b, tol=TOL):
    return abs(a - b) <= tol * max(1.0, abs(a), abs(b))


def de_dxf(e):
    t = e.dxftype()
    c = e.dxf.get("color", 256)
    capa = e.dxf.layer
    if t == "POLYLINE":
        vs = list(e.vertices)
        pts = [(v.dxf.location.x, v.dxf.location.y) for v in vs]
        bul = [v.dxf.get("bulge", 0.0) for v in vs]
        return ("POLI", capa, c, bool(e.dxf.flags & 1), pts, bul)
    if t == "LINE":
        return ("LINEA", capa, c, (e.dxf.start.x, e.dxf.start.y), (e.dxf.end.x, e.dxf.end.y))
    if t == "TEXT":
        return ("TEXTO", capa, c, (e.dxf.insert.x, e.dxf.insert.y), e.dxf.height, e.dxf.text,
                e.dxf.get("rotation", 0.0), e.dxf.get("halign", 0), (e.dxf.align_point.x, e.dxf.align_point.y))
    if t == "DIMENSION":
        return ("COTA", capa, c, e.dxf.geometry, (e.dxf.defpoint.x, e.dxf.defpoint.y),
                (e.dxf.text_midpoint.x, e.dxf.text_midpoint.y), (e.dxf.defpoint2.x, e.dxf.defpoint2.y),
                (e.dxf.defpoint3.x, e.dxf.defpoint3.y))
    return (t,)


def de_dwg(w, h, capas, bloques):
    o = w.objetos[h]
    f = o["f"]
    n = o["nombre"]
    capa = capas[w.abs_(o["hd"]["layer"], h)]
    c = f["color"]
    if n == "LWPOLYLINE":
        bul = f["bulges"] or [0.0] * len(f["pts"])
        return ("POLI", capa, c, bool(f["flag"] & 512), f["pts"], bul)
    if n == "LINE":
        return ("LINEA", capa, c, f["a"][:2], f["b"][:2])
    if n == "TEXT":
        return ("TEXTO", capa, c, f["ins"], f["height"], f["text"], math.degrees(f["rot"]), f["halign"], f.get("align", f["ins"]))
    if n == "DIMENSION_ALIGNED":
        return ("COTA", capa, c, bloques[w.abs_(o["hd"]["block"], h)], f["def"][:2], f["textmid"], f["x1"][:2], f["x2"][:2])
    return (n,)


def igual(a, b):
    if isinstance(a, (tuple, list)) and isinstance(b, (tuple, list)):
        return len(a) == len(b) and all(igual(x, y) for x, y in zip(a, b))
    if isinstance(a, float) or isinstance(b, float):
        return cerca(float(a), float(b))
    return a == b


def comparar(dwg, dxf):
    errores = []
    w = L.Dwg(open(dwg, "rb").read()).leer()
    errores += w.errores
    doc = ezdxf.readfile(dxf)
    capas = {h: o["f"]["name"] for h, o in w.objetos.items() if o["nombre"] == "LAYER"}
    bloques = {h: o["f"]["name"] for h, o in w.objetos.items() if o["nombre"] == "BLOCK_HEADER"}
    colores = {o["f"]["name"]: o["f"]["color"] for o in w.objetos.values() if o["nombre"] == "LAYER"}
    for l in doc.layers:
        if l.dxf.name == "Defpoints" and "Defpoints" not in colores:
            continue  # ezdxf la agrega al leer; no está en el archivo
        if colores.get(l.dxf.name) != l.dxf.color:
            errores.append(f"capa {l.dxf.name}: color {colores.get(l.dxf.name)} en DWG, {l.dxf.color} en DXF")
    porNombre = {v: k for k, v in bloques.items()}

    def lista(bh):
        return [de_dwg(w, x, capas, bloques) for x in w.objetos[bh].get("cadena", [])]

    pares = [("*Model_Space", list(doc.modelspace()), lista(w.hv["MODEL_SPACE_BLOCK_RECORD"][1]))]
    for b in doc.blocks:
        if b.name.startswith("*D"):
            if b.name not in porNombre:
                errores.append(f"falta el bloque {b.name}")
                continue
            pares.append((b.name, list(b), lista(porNombre[b.name])))
    total = 0
    for nombre, ents_dxf, ents_dwg in pares:
        a = [de_dxf(e) for e in ents_dxf]
        if len(a) != len(ents_dwg):
            errores.append(f"{nombre}: {len(a)} entidades en DXF y {len(ents_dwg)} en DWG")
            continue
        for i, (x, y) in enumerate(zip(a, ents_dwg)):
            total += 1
            if not igual(x, y):
                errores.append(f"{nombre}[{i}]: DXF {x} / DWG {y}")
    return errores, total


def main():
    args = sys.argv[1:]
    if len(args) == 1 and os.path.isdir(args[0]):
        d = args[0]
        pares = [(os.path.join(d, f), os.path.join(d, f[:-4] + ".dxf")) for f in sorted(os.listdir(d)) if f.endswith(".dwg")]
    else:
        pares = [(args[0], args[1])]
    malos = 0
    for dwg, dxf in pares:
        err, total = comparar(dwg, dxf)
        print(f"{os.path.basename(dwg)}: {'OK' if not err else str(len(err)) + ' diferencias'} ({total} entidades)")
        for e in err[:15]:
            print("   ", e)
        malos += bool(err)
    sys.exit(1 if malos else 0)


if __name__ == "__main__":
    main()
