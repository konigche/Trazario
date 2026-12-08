# Trazario

Croquis de levantamiento arquitectónico que se ve dibujado a mano y funciona como CAD.

- Dibujas con el lápiz; al soltar, el trazo se vuelve rectas y curvas exactas.
- Tocas una cota, escribes la medida real en un teclado flotante y la línea se corrige mientras tecleas. Las demás medidas se adaptan conservando ángulos, desde el extremo que elijas como fijo.
- Muros de 10 a 30 cm por lado, uniones en T y trazos que se sueldan solos.
- Exporta DXF (metros, capas MUROS / EJES / LINEAS / COTAS, cotas reales de AutoCAD).

Pensada para la Viwoods AiPaper (tinta electrónica). Hoy es una webapp; el siguiente paso es la app Android nativa en Kotlin.

```bash
python3 -m http.server -d web 8000   # http://localhost:8000
python3 tools/smoke_test.py          # pruebas (Playwright + ezdxf)
```

Documentación completa: [HANDOFF.md](HANDOFF.md).
