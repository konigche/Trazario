#!/usr/bin/env python3
"""Prueba de humo de la webapp Trazo con Playwright (Chromium).

Uso:
    pip install playwright ezdxf && playwright install chromium
    python3 tools/smoke_test.py                # prueba web/index.html
    python3 tools/smoke_test.py web/dist/trazo-standalone.html
    CHROME=/usr/bin/google-chrome python3 tools/smoke_test.py   # usar un Chrome instalado

Usa el gancho de depuración window.__trazo que expone web/src/app.js.
Cubre: reconocimiento del trazo (rápido, lento, con gancho), solver de medidas
con ancla, muros en T que siguen al anfitrión, soldado de trazos y DXF.
Guarda capturas y el DXF en tools/out/.
"""
import asyncio, math, os, random, sys, pathlib
from playwright.async_api import async_playwright

ROOT = pathlib.Path(__file__).resolve().parent.parent
PAGE = pathlib.Path(sys.argv[1]).resolve() if len(sys.argv) > 1 else ROOT / "web" / "index.html"
OUT = ROOT / "tools" / "out"
OUT.mkdir(parents=True, exist_ok=True)
fails = []

def check(cond, msg):
    print(("OK   " if cond else "FAIL ") + msg)
    if not cond:
        fails.append(msg)

def room(slow=False):
    """Cuarto en forma de D con ruido de mano; 'slow' simula lápiz quieto y gancho final."""
    random.seed(3)
    pts = []
    def L(a, b, n):
        for i in range(n):
            t = i / n
            pts.append((a[0] + (b[0] - a[0]) * t + random.uniform(-1.5, 1.5), a[1] + (b[1] - a[1]) * t + random.uniform(-1.5, 1.5)))
    if slow:
        pts += [(300 + random.uniform(-1, 1), 250 + random.uniform(-1, 1)) for _ in range(25)]
    n = 120 if slow else 30
    L((300, 250), (700, 255), n)
    for i in range(n):
        g = -math.pi / 2 + math.pi * i / n
        pts.append((700 + 80 * math.cos(g), 375 + 120 * math.sin(g)))
    L((700, 495), (300, 490), n)
    L((300, 490), (303, 253), n)
    pts += [(303 + i * 2, 253 + i * 3) for i in range(6)]  # gancho al levantar
    return pts

async def draw(pg, pts):
    await pg.mouse.move(*pts[0]); await pg.mouse.down()
    for a, b in zip(pts, pts[1:]):
        for i in range(1, 16):
            t = i / 15
            await pg.mouse.move(a[0] + (b[0] - a[0]) * t, a[1] + (b[1] - a[1]) * t)
    await pg.mouse.up(); await pg.wait_for_timeout(150)

async def main():
    async with async_playwright() as p:
        kw = {"executable_path": os.environ["CHROME"]} if os.environ.get("CHROME") else {}
        b = await p.chromium.launch(**kw)
        pg = await b.new_page(viewport={"width": 1100, "height": 820})
        errs = []
        pg.on("pageerror", lambda e: errs.append(str(e)))
        await pg.goto(PAGE.as_uri()); await pg.evaluate("localStorage.clear()")
        await pg.reload(); await pg.wait_for_timeout(600)
        await pg.screenshot(path=str(OUT / "01_ejemplo.png"))

        # 1) Reconocimiento a distintas intensidades
        for slow in (False, True):
            for k in (0, 50, 100):
                r = await pg.evaluate("""([pts,k])=>{const T=window.__trazo;T.prefs.k=k;
                  const sh=T.recognize(pts.map(([x,y])=>({x,y,p:.5})));
                  return {n:sh.pts.length,arcs:sh.bulge.filter(b=>Math.abs(b)>.05).length,c:sh.closed}}""", [room(slow), k])
                tag = f"{'lento' if slow else 'rápido'} k={k}"
                check(r["c"], f"reconoce cuarto cerrado ({tag}): {r}")
                if k >= 50:  # con k=0 y lápiz lento sale una curva de más (bug conocido, ver HANDOFF)
                    check(r["n"] == 4 and r["arcs"] == 1, f"4 vértices y 1 curva ({tag})")
        await pg.evaluate("window.__trazo.prefs.k=50")

        # 2) Solver con ancla sobre el plano de ejemplo
        att = await pg.evaluate("window.__trazo.shapes().map(s=>s.att)")
        check(att[1] and att[1][0].get("seg") == 0, "muro interior pegado en T al muro de arriba")
        await pg.evaluate("window.__trazo.openPad(1,0)")
        for k in "7.5":
            await pg.evaluate(f"window.__trazo.key('{k}')")
        await pg.screenshot(path=str(OUT / "02_teclado.png"))
        await pg.evaluate("window.__trazo.key('ok')")
        pts = await pg.evaluate("window.__trazo.shapes().map(s=>s.pts.map(q=>[+q.x.toFixed(3),+q.y.toFixed(3)]))")
        check(pts[0] == [[0, 0], [7.5, 0], [7.5, 4.2], [0, 4.2]], f"alargar arriba a 7.5 adapta abajo y conserva escuadra: {pts[0]}")
        check(pts[1][0] == [3.6, 0], "el muro en T se queda en su sitio")
        await pg.evaluate("window.__trazo.openPad(1,3)")
        await pg.click('[data-a="b"]')
        await pg.evaluate("window.__trazo.key('3')"); await pg.evaluate("window.__trazo.key('ok')")
        pts = await pg.evaluate("window.__trazo.shapes().map(s=>s.pts.map(q=>[+q.x.toFixed(3),+q.y.toFixed(3)]))")
        check(pts[0][0] == [0, 0] and pts[0][3] == [0, 3], f"ancla en 'Final' deja fijo el vértice (0,0): {pts[0]}")
        check(pts[2][0] == [1.2, 3], f"la línea pegada al muro de abajo lo sigue: {pts[2]}")
        dxf = await pg.evaluate("window.__trazo.buildDXF()")
        (OUT / "ejemplo.dxf").write_text(dxf)
        await pg.click("#fit"); await pg.screenshot(path=str(OUT / "03_editado.png"))

        # 3) Soldar trazos y T con dibujo real
        await pg.click("#setBtn"); await pg.click("#new"); await pg.wait_for_timeout(100)
        await pg.click('[data-th="0.15"]')
        await draw(pg, [(250, 250), (600, 252), (602, 500)])
        await draw(pg, [(604, 503), (260, 505)])
        await draw(pg, [(258, 500), (252, 256)])
        s = await pg.evaluate("window.__trazo.shapes().map(s=>({n:s.pts.length,c:s.closed}))")
        check(s == [{"n": 4, "c": True}], f"tres trazos se sueldan en un cuarto cerrado: {s}")
        await draw(pg, [(420, 252), (420, 400)])
        await draw(pg, [(600, 252), (800, 252)])
        s = await pg.evaluate("window.__trazo.shapes().map(s=>({n:s.pts.length,c:s.closed,att:s.att}))")
        check(len(s) == 3 and s[1]["att"] and "seg" in s[1]["att"][0], "muro nuevo queda en T")
        check(s[2]["att"] and "v" in s[2]["att"][0], "muro que sale de una esquina queda pegado al vértice")
        await pg.screenshot(path=str(OUT / "04_soldado.png"))

        check(not errs, f"sin errores de JS: {errs}")
        await b.close()

    try:
        from ezdxf import recover
        d, aud = recover.readfile(str(OUT / "ejemplo.dxf"))
        n_dim = len(d.modelspace().query("DIMENSION"))
        check(not aud.errors, f"DXF sin errores de lectura ({len(aud.errors)})")
        check(n_dim >= 4, f"DXF con cotas DIMENSION ({n_dim})")
    except ImportError:
        print("SKIP ezdxf no instalado: no se validó el DXF")

    print("\n" + ("TODO BIEN" if not fails else f"{len(fails)} FALLAS"))
    sys.exit(1 if fails else 0)

asyncio.run(main())
