# CLAUDE.md · Trazario

App de levantamientos arquitectónicos: dibujo a mano alzada que se corrige a polígonos con cotas editables, muros con grosor y exportación DXF. Dispositivo objetivo: tableta de tinta electrónica Viwoods AiPaper (Android 13).

**Lee `docs/SIGUIENTES_PASOS.md` (estado actual, cómo compilar, calidad gráfica, Viwoods y hoja de ruta) y `HANDOFF.md` antes de cambiar nada.** Ahí están el modelo de datos, las decisiones técnicas, los bugs conocidos y el plan de migración a Kotlin.

## Reglas del proyecto
- Idioma de la interfaz, comentarios y commits: **español**.
- Unidades internas en **metros**, eje **Y hacia abajo**; arcos como **bulge** por lado (tan(θ/4), convención DXF). No cambies estas convenciones sin migrar los datos guardados.
- El formato guardado (`localStorage["trazo-levantamiento-v1"]`) debe seguir cargando: si cambias el esquema, convierte en `norm()`.
- Pantalla de tinta electrónica: sin animaciones, alto contraste, objetivos táctiles ≥ 44 px, nada que dependa solo del color o de la sombra.
- Durante el trazo nunca redibujes el plano completo: solo el segmento nuevo (ver `inkTo`).
- Nunca abras el teclado del sistema para las cotas; usa el teclado flotante.
- Lo que no se ve debe ser exacto (geometría); lo que se ve debe parecer hecho a mano.

## Estructura
- `web/index.html`: HTML y CSS de la interfaz (iconos SVG propios).
- `web/src/app.js`: toda la lógica (geometría, reconocimiento, solver, uniones, render, entrada, teclado, DXF).
- `web/dist/trazo-standalone.html`: un solo archivo igual al publicado en claude.ai. Regenéralo con el script inline de `app.js` si cambias la web.
- `tools/smoke_test.py`: prueba de humo con Playwright (usa `window.__trazo`). **Córrela después de cada cambio.**
- `tools/check_dxf.py`: valida un DXF con ezdxf.
- `tools/leer_dwg.py` y `tools/comparar_dwg_dxf.py`: validan los DWG R2000 que escribe `EscritorDwg` (los genera `DwgTest` en `android/core/build/salidas/dwg`).

## Comandos
```bash
python3 -m http.server -d web 8000
python3 tools/smoke_test.py
python3 tools/check_dxf.py salida.dxf
python3 tools/leer_dwg.py android/core/build/salidas/dwg/*.dwg
python3 tools/comparar_dwg_dxf.py android/core/build/salidas/dwg
```

## Siguiente trabajo previsto
Plan completo en `docs/MIGRACION_KOTLIN.md` (la interfaz se conserva tal cual; la web es el oráculo de paridad).
1. Extraer `web/src/core/` sin DOM (geometría, reconocimiento, solver, uniones, DXF) con pruebas por vectores JSON en `testdata/`.
2. Proyecto `android/` en Kotlin: módulo `:core` portado 1:1 y `:app` con tinta rápida de Viwoods (`ENoteSetting`, ver HANDOFF §9).
3. Bugs de HANDOFF §8, empezando por el #2 y el #4.
