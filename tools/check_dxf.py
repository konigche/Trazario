#!/usr/bin/env python3
"""Revisa un DXF exportado por Trazo: lo lee con ezdxf, reporta errores y cuenta entidades por capa.

Uso:  pip install ezdxf && python3 tools/check_dxf.py levantamiento.dxf
"""
import sys
from collections import Counter
from ezdxf import recover

if len(sys.argv) < 2:
    sys.exit(__doc__)
doc, auditor = recover.readfile(sys.argv[1])
print(f"Versión: {doc.dxfversion}  errores: {len(auditor.errors)}  arreglos: {len(auditor.fixes)}")
for e in auditor.errors:
    print("  ERROR", e.message)
msp = doc.modelspace()
for k, v in sorted(Counter(f"{e.dxftype()} @ {e.dxf.layer}" for e in msp).items()):
    print(f"  {v:4d}  {k}")
for dim in msp.query("DIMENSION"):
    print(f"  cota medida = {dim.get_measurement():.3f} m")
sys.exit(1 if auditor.errors else 0)
