# Trazario · Bitácora de cambios, decisiones y lecciones

> **Este archivo es obligatorio.** Toda cuenta (persona o Claude) que cambie algo en Trazario agrega aquí una entrada
> **al terminar**, antes de entregar. Lo más nuevo va arriba. Ver la regla completa en `CLAUDE.md`.
> Si solo investigaste o decidiste algo sin tocar código, también va aquí (como entrada sin versión).

## Estado en una línea (actualízala siempre)

**Última versión: 2.5** (versionCode 17, commit `eb3cfba`, rama `claude/project-thread-pwl56z`, 2026-12-09).
Última probada por Rafael en la Viwoods: **2.4** (dijo «casi instantáneo» de 2.3; 2.4.1 y 2.5 sin opinión aún).
`main` tiene la 2.5 y la documentación (PR #2 juntado el 2026-12-09). Trabaja desde `main`.

## Ramas

| Rama | Contiene | Estado |
|---|---|---|
| `main` | Todo: web, app Android 1.0 → 2.5 y documentación (`0086a68`) | **Al día. Parte de aquí.** |
| `claude/project-thread-jp3pe8` | Plan Kotlin, núcleo, app, 1.0 → 2.0 (`7095fab`) | Ya incluida en `main` (PR #1 sobra) |
| `claude/project-thread-ojix8t` | Lo anterior + 2.1 → 2.4.1 (`7f26b32`) | Ya incluida en `main` |
| `claude/project-thread-pwl56z` | Lo anterior + 2.5 (`eb3cfba`) | Incluida en `main` hasta `eb3cfba`; si recibe más commits, juntarlos con PR |
| `claude/project-thread-bktscd` | 2.5 + documentación de traspaso | Juntada en `main` (PR #2) |

Cada rama contiene a la anterior. **Para seguir, parte de `main`**, salvo que aquí aparezca una rama más nueva sin juntar.
Cuando crees una rama nueva, agrégala a la tabla.

## Plantilla de entrada (copia y llena)

```markdown
### X.Y · AAAA-MM-DD · versionCode N · commit abc1234 · rama claude/...
- **Qué cambió:** (para Rafael, en palabras simples)
- **Dónde:** archivos y funciones principales
- **Decisiones de Rafael:** (citas cortas; qué eligió y qué descartó)
- **Interpretaciones mías sin confirmar:** (lo que supuse)
- **Lecciones:** (qué salió mal o qué no hay que repetir)
- **Pruebas:** qué corrí y qué pasó; qué falta probar en la Viwoods
- **APK:** /mnt/project-files/apk/Trazario-{viwoods,general}-X.Y.apk
- **Pendiente para quien siga:**
```

---

## Entradas (lo más nuevo arriba)

### Documentación de traspaso · 2026-12-09 · sin versión · rama claude/project-thread-bktscd
- **Qué cambió:** se consolidó la documentación al estado 2.5 para que cualquier cuenta siga sin preguntar: `CLAUDE.md`
  con la regla obligatoria de documentar, esta bitácora, `docs/SIGUIENTES_PASOS.md` al día, `README.md` y la memoria
  del proyecto con un punto de entrada (`trazario-LEEME-PRIMERO.md`).
- **Decisión de Rafael:** «Documenta todo para que otra cuenta pueda seguir y que entienda que también tiene que
  documentar para que cualquier cuenta esté enterada de todo.»
- **Hecho:** Rafael juntó el PR #2; `main` quedó al día con la 2.5.
- **Después:** Rafael dijo que la otra cuenta le «ponía peros». Se agregó `docs/PROMPT_OTRA_CUENTA.md`: prompt listo
  para pegar (autorización, qué leer, regla de documentar) y cómo armar el entorno para la APK en otra cuenta (red con
  `dl.google.com`, SDK, firma por `TRAZARIO_FIRMA` con los archivos adjuntos en el chat, nunca en git).

### 2.5 · 2026-12-09 · versionCode 17 · `eb3cfba` · rama claude/project-thread-pwl56z
- **Qué cambió:** menú ☰ arriba a la derecha (exportar DXF/DWG/PDF, cotas, calco, encuadrar, tipo de hoja, vaciar,
  Ajustes); **Biblioteca única** (muebles por cuarto, vegetación, símbolos, anotar; en alzado: fachada, entorno,
  anotar); barra de lo elegido abajo con icono y nombre y «Más» por prioridad; vegetación en planta (capa VEGETACION);
  hojas de **planta, alzado o corte** (`Hoja.clase`) con terreno, niveles ±0.00, línea de corte (capas ALZADO, TERRENO,
  CORTES); Int/Eje/Ext se esconden al dibujar con «Línea»; Ajustes por secciones.
- **Dónde:** `Biblioteca.kt`, `PantallaPlano.kt`, `Ajustes.kt`, `Plano.kt`, `DxfNuevo.kt`; capturas `tools/capturas/`.
- **Decisiones de Rafael:** menús «nivel AAA», nada de menús típicos de IA, que no se encimen en celular; compartir y
  ocultar cotas al ☰; vegetación en planta; herramientas para alzados y cortes. **Esto reemplaza la regla vieja de
  «conservar la interfaz de la web tal cual».**
- **Lecciones:** no tocar la entrada del lápiz ni la tinta en un cambio de interfaz (se cumplió).
- **Pruebas:** `AlzadoTest`, capturas Paparazzi de celular y tableta (`/mnt/project-files/capturas/2.5/`).
- **Falta:** que Rafael la pruebe y diga si le gusta.

### 2.4.1 · 2026-12-09 · versionCode 16 · `7f26b32` · rama claude/project-thread-ojix8t
- El área de cada cuarto sale siempre que quepa (antes los cuartos chicos de 2.3 la escondían al alejar). El primer
  trazo repinta todo con M13 (quita el texto de inicio). Pruebas `AreasTest`.

### 2.4 · 2026-12-09 · versionCode 15 · `9f35d07` (+ `492965a` prueba de 9 cuartos)
- M13 «Redibujar solo lo que cambió», M14 «Mandar cada punto al instante», M15 «Guardar los trazos dibujados», espera
  de presión firme elegible (30/20/15 ms). Lápiz que no agarra vértices salvo quieto ½ s («Nunca» / «Siempre»).
  Barra de abajo agrupada con «Más».
- **Rafael:** sobre 2.3 «casi instantáneo», pidió exprimir el rendimiento sin romper nada; que el lápiz no agarre
  vértices; que la barra de abajo no se encime. Interpreté «lo de eje» como alcance y cara del muro: **sin confirmar**.

### 2.3 · 2026-12-09 · versionCode 14 · `557700a` (+ `cb1f96a` prueba con el dibujo de Rafael)
- Muros partidos en cada T y cruce (`Plano.partirEnUniones`), cuartos como caras de red plana (`Cuartos.kt`) con área,
  nombre y altura por cuarto. M11 (plano tramado a 1 bit) y M12 (quedarse en FAST) contra el refresco de todo el
  lienzo al corregir a 90°.
- **Rafael eligió** «Partir los muros en cada unión».

### 2.2 · 2026-12-09 · versionCode 13 · `c852111`
- M10 «Esperar presión firme» (3 lecturas y 30 ms): quita el punto y el parpadeo al acercar el lápiz que vio en 2.1.
- **Rafael:** «mucho mejor», el trazo se siente nativo.

### 2.1 · 2026-12-09 · versionCode 12 · `d48a926`
- Mejoras de tinta M2–M9, cada una con interruptor en Ajustes → «Lápiz y pantalla» y marca `[Mx]` en el registro.
  Guía completa: `docs/MEJORAS_TINTA_2.1.md`. Investigación: https://claude.ai/artifact/FacyqJBL2SciVQRh72e9Vf
- **Rafael** pidió hacerlas todas juntas, cada una con su interruptor y su registro.

### 2.0 · 2026-12-09 · versionCode 11 · `7095fab` (+ `56c5b6a`, `1a9b5e2`)
- PDF a escala con cuadro de datos, amueblado modular con closet de área propia, respaldo por carpeta SAF
  (Drive/OneDrive/Dropbox). Falta: recuperar una libreta desde el respaldo.

### 1.9 · 2026-12-09 · versionCode 10 · `fe4bca7`, `d08ca5f`
- Notas con foto, símbolos, ejes con globo, niveles, calco de otra hoja, **distanciómetro Leica DISTO y Bosch GLM**
  (Rafael pidió los dos). **El láser nunca se ha probado con un equipo real.**

### 1.8 · 2026-12-09 · versionCode 9 · `10132ec`
- Puertas y ventanas, locales con nombre, área y altura, cotas encadenadas y totales, DXF con PUERTAS/VENTANAS/LOCALES
  y cuadro de áreas. Rafael pidió seguir todo el plan de `SIGUIENTES_PASOS.md` (bloques 1→2→3) sin tocar el lápiz.

### 1.7 · 2026-12-09 · versionCode 8 · `ec27617`
- Muro al instante otra vez, modo FAST al trabajar y GL16 a los 900 ms quieto, grosores agrupados en un botón.
- **Rafael:** la barra de arriba nunca empuja a las de los lados; agrupar en vez de mover.

### 1.6 · 2026-12-09 · versionCode 7 · `0deea0c`
- Arregla la **regresión de 1.3–1.5**: la tinta rápida solo dibujaba un momento.
- **Lección (la más cara del proyecto):** en la Viwoods el lápiz que escribe llega como HOVER con presión, también a
  Android. Nunca usar `onHoverEvent`, `ACTION_DOWN` de Android ni HOVER_ENTER/EXIT para cortar o descartar trazos;
  la defensa anti-fantasma va solo por presión del digitalizador. Detalle en `SIGUIENTES_PASOS.md` §4.2.
- **Lección:** al soltar, `pl.up` **antes** de `finEscritura()` (onWritingEnd); al revés el muro tarda.

### 1.3 a 1.5 · 2026-12-09 · versionCode 4 a 6 · `8c13ab1`, `da4630f`, `42b3da9` (+ guía `8b9806a`)
- Toques fantasma, T que se abría como cruz, icono con fondo blanco, arrastrar vértices sin cierres, cotas ocultables,
  barra que se recoge, Ajustes estilo iOS, cota con el dedo. Rafael pidió la guía de traspaso con 11 funciones
  (`SIGUIENTES_PASOS.md`).

### 1.2 · 2026-12-09 · versionCode 3 · `985d5e7` (+ `bf7b667`, `91f78ec`)
- Tinta sin lag ni parpadeos, uniones T y cruz, «Todo el trazo | Solo este muro», elegir y borrar vértices.
- **Último comportamiento del lápiz que Rafael probó como bueno antes de 2.x.** Interpreté «puntos de anclaje» como
  vértices: sin confirmar.
- **Lección:** nunca `renderWriting` de pantalla completa ni sobre los controles flotantes; sin `invalidate` durante
  el trazo.

### 1.0 · 2026-12-08 · versionCode 1 · `64950c7` → `3f1db6d` (+ `d9c32b1`)
- Núcleo Kotlin portado 1:1 con paridad total contra la web (`8fce956`), «la medida manda», borrar por partes, muro
  interior/eje/exterior, app con libreta de inicio y tinta rápida, **DWG R2000 propio** (abrió perfecto en el AutoCAD
  de Rafael). La entrega 2 salió con versionCode 1 por error: **sube versionCode siempre**.
- **Decisiones de Rafael:** APK por sideload; DWG propio (ODA solo previa consulta); referencia interior por defecto;
  celulares y tabletas normales también; sin GitHub Actions.

### Plan de migración · 2026-12-08 · `7e8abeb`, `48fca22`, `bb67024` (PR #1)
- `docs/MIGRACION_KOTLIN.md`: la web es el oráculo de paridad, fases F0–F6, bugs #18–#24.

### Rescate de la web · 2026-12-08 · `8c50009`
- Prototipo web «Trazo» rescatado del chat de claude.ai a `main`. `HANDOFF.md` describe ese prototipo.
