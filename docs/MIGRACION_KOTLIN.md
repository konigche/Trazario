# Trazario · Plan de migración a Android nativo (Kotlin)

> Versión 1 · 8 de diciembre de 2026 · Complementa `HANDOFF.md` (§8 bugs, §9 migración). Este documento es el plan; todavía no hay código Android.

## 0. Resumen

Vamos a rehacer Trazario como app Android nativa en Kotlin **conservando la interfaz y la interacción de la webapp tal como están**, y portando 1:1 toda su lógica (reconocimiento, solver, muros, uniones, soldado, deshacer, autoguardado y DXF R12). La razón es una sola: la tinta rápida de la Viwoods solo es accesible desde una app nativa.

Para que salga sin bugs, el plan se apoya en cuatro ideas:

1. **La webapp es el oráculo.** Primero se separa su lógica en `web/src/core/` sin DOM y sin cambiar su comportamiento. Ese núcleo genera **vectores de prueba JSON** (entrada → salida esperada) que el código Kotlin tiene que reproducir. Nada se "porta de memoria".
2. **Primero igual, después mejor.** El port reproduce también los bugs. Cuando la paridad es del 100 %, cada bug se corrige en la web y en Kotlin a la vez, con un vector que falla antes del arreglo y pasa después.
3. **La paridad visual se mide, no se mira.** El dibujo de la web se graba como **lista de órdenes de dibujo** (trazos, rellenos y textos con sus coordenadas) y se compara número por número con la de Android. Las capturas de pantalla quedan como segunda red y para revisión humana.
4. **La tinta rápida se prueba primero en la tableta real**, antes de construir la app, porque es la parte con más riesgo: depende de una API no oficial de Viwoods.

| Fase | Qué sale | Criterio para darla por terminada |
|---|---|---|
| F0 | Web como oráculo: `core/` sin DOM, grabador de dibujo, generador de vectores, CI | Prueba de humo 21/21 igual que hoy; vectores generados y versionados |
| F1 | APK de prueba de tinta en la Viwoods (en paralelo a F0) | Tabla de latencia medida en video; backend elegido |
| F2 | Módulo `:core` en Kotlin, port 1:1 | 100 % de vectores y 0 diferencias en 10 000 casos aleatorios |
| F3 | App con la misma interfaz + tinta rápida | Paridad de lista de dibujo, de maquetación y de escenarios de uso |
| F4 | Corrección de bugs de lógica (web y Kotlin) | Cada bug con su vector rojo→verde; 0 abiertos de la lista de §7 |
| F5 | Archivos, proyectos, exportar, importar desde la web | Ida y vuelta sin pérdida; DXF validado y abierto en AutoCAD |
| F6 | Prueba de campo en la Viwoods y ajuste con trazos reales | Lista de verificación en dispositivo completa; trazos reales en `testdata/` |

---

## 1. Qué significa "terminado"

La app 1.0 está lista cuando se cumplen todas estas condiciones:

- **Lógica:** el 100 % de los vectores de `testdata/` pasan en Kotlin, y la prueba diferencial aleatoria (§6.4) da 0 diferencias en 10 000 casos.
- **Interfaz:** cada control de la web existe en Android en la misma posición y con el mismo tamaño (±1 dp), con los mismos iconos, textos y estados (§5). La lista de dibujo del plano coincide con la de la web (§6.5).
- **Interacción:** los escenarios de uso (§6.6) dejan el mismo documento en las dos plataformas.
- **Tinta:** en la Viwoods, la tinta del lápiz no se queda atrás de forma visible. La medida es la latencia en video a 240 fps, comparada con la app de notas de Viwoods (objetivo: a no más de 10 ms de ella) y con la web actual en Chrome.
- **Bugs:** los bugs de lógica de §7 están cerrados, cada uno con su prueba.
- **DXF:** salida idéntica byte a byte a la de la web en los vectores, 0 errores en ezdxf y abierto al menos una vez en AutoCAD real.
- **Campo:** Rafael completó la lista de verificación en la Viwoods (§6.8) sin incidencias abiertas.

## 2. Principios

- **Mismos nombres.** Las funciones Kotlin se llaman igual que en JavaScript (`recognize`, `solveClosed`, `offsetPoly`…), para poder revisar el port lado a lado. Comentarios, interfaz y commits en español.
- **Mismas convenciones:** metros, eje Y hacia abajo, bulge por lado (tan(θ/4)), formato JSON `trazo-levantamiento-v1`.
- **Mismas unidades de pantalla.** Los umbrales del reconocimiento están en píxeles CSS. Chrome en Android usa 1 px CSS = 1 dp, así que **en Android todo se mide en dp** (nunca en píxeles físicos). Así, un trazo hecho con la misma mano da el mismo resultado en la web y en la app.
- **El núcleo no conoce Android.** `:core` es Kotlin/JVM puro: se prueba en segundos en cualquier computadora y en CI, sin emulador.
- **No se fusiona nada en rojo.** Cada PR corre la CI completa (§6.7).

## 3. Arquitectura Android

### 3.1 Estructura del repo

```
Trazario/
  web/
    src/core/          ← (F0) lógica pura en módulos ES, sin DOM
    src/app.js         ← solo interfaz web, usa core/
  testdata/            ← (F0) vectores JSON compartidos web ↔ Kotlin
    geometria/ reconocimiento/ solver/ uniones/ dxf/ dibujo/ teclado/ escenarios/ ui/ trazos-reales/
  tools/
    smoke_test.py  check_dxf.py
    gen_vectores.mjs   ← (F0) corre core/ y escribe testdata/
    grabar_ui.py       ← (F0) extrae posiciones de controles y capturas de la web
  android/
    settings.gradle.kts  gradle/libs.versions.toml
    core/              ← Kotlin/JVM puro (port 1:1)
    tinta/             ← backends de tinta rápida (Viwoods, genérico, básico)
    app/               ← interfaz (Compose) + PlanoView
  docs/MIGRACION_KOTLIN.md
```

Un solo repo, para que los vectores, la web y Android cambien juntos en el mismo PR.

### 3.2 Módulos

| Módulo | Tipo | Contenido | Depende de |
|---|---|---|---|
| `:core` | Kotlin/JVM | modelo, geometría, reconocimiento, solver, uniones, DXF, perfect-freehand, lista de dibujo, máquina de estados de la entrada y del teclado, historial | kotlinx.serialization |
| `:tinta` | Android library | interfaz `TintaRapida` y tres implementaciones (§4) | androidx.graphics:graphics-core |
| `:app` | Android app | `MainActivity`, `PlanoView` (vista propia del plano), interfaz Compose encima, archivos, exportar | `:core`, `:tinta` |

### 3.3 Decisiones técnicas

- **Lenguaje y herramientas:** Kotlin 2.x, JDK 17, Gradle con catálogo de versiones. Se fijan las versiones estables vigentes al empezar F2.
- **El plano es una `View` propia** (`PlanoView`), no Compose. La tinta rápida de Viwoods necesita un `Bitmap` y el desfase de la vista en pantalla, y necesitamos control total de `MotionEvent`. Como en la web, hay dos capas: un `Bitmap` caché con el plano completo y la vista, que durante el pan o zoom solo transforma ese bitmap (equivalente de `blit`).
- **La interfaz flotante es Compose** encima del plano: pastillas, popover, teclado flotante, aviso (toast). Sin ripple ni animaciones: tema propio con `indication = null`, y sin `AnimatedVisibility` ni transiciones. En la web el interruptor tiene una transición de 0.18 s; en Android no habrá, como pide la regla de tinta electrónica.
- **Iconos:** los `<symbol>` SVG de `index.html` se convierten a `VectorDrawable` con los mismos trazos (mismo `viewBox`, grosor 1.7, extremos redondeados). Son los mismos dibujos, no parecidos.
- **Tipografías:** la interfaz web usa `system-ui`, que en Chrome Android es Roboto, igual que en nativo. La letra de cotas **Architects Daughter** (licencia OFL) se empaqueta en el APK, y también en la web (corrige el bug #13).
- **perfect-freehand** (MIT, ~300 líneas) se porta a Kotlin dentro de `:core`, con atribución. La referencia es el código JS 1.2.2 que usamos hoy; el port de Dart (`perfect_freehand`) sirve como segunda referencia. Se valida con vectores generados por la librería JS.
- **Serialización:** kotlinx.serialization con un lector tolerante que hace lo mismo que `norm()` (convierte `th` a `ths`, rellena `fixed`, `att` y `seed`) y además **valida**: longitudes de arreglos coherentes y números finitos (bug nuevo #23).
- **minSdk 29**, por el renderizado de baja latencia de `graphics-core`. Dos variantes de compilación (§4.4): `viwoods` (targetSdk 30) y `general` (targetSdk actual).

### 3.4 Mapa del port (JS → Kotlin)

Todo lo que hoy vive en `web/src/app.js` y no toca el DOM pasa a `:core`. Paquete base: `trazario.core`.

| Archivo Kotlin | Funciones JS | Notas |
|---|---|---|
| `modelo/Forma.kt`, `modelo/Documento.kt` | estructura `shapes`, `nextId`, `norm`, `sample` | `Pt(x, y)` inmutable; `Forma` con `pts`, `bulge`, `ths`, `fixed`, `seed`, `att`. Unión como `sealed`: `EnLado(end, host, seg, t)` / `EnVertice(end, host, v)` |
| `geom/Geometria.kt` | `D`, `tr`, `rot`, `segN`, `segAB`, `thAt`, `hasWall`, `arcInfo`, `segPts`, `dense`, `inPoly`, `areaOf`, `interLines`, `pointAt`, `nearOnSeg`, `offsetPoly`, `segLen`, `reversed`, `endDir`, `angOf` | |
| `reconocimiento/Reconocedor.kt` | `resample`, `pathLen`, `atLen`, `bulgeOf`, `smooth`, `splitRuns`, `recognize`, `mergeCollinear`, `orthoSnap` | `recognize(puntosPantalla, vista, k, orto)`: hoy lee `prefs` y `view` globales; aquí van como parámetros. Tabla de §6.3 del HANDOFF en `ParametrosCorreccion(k)` |
| `medidas/Solver.kt` | `solveClosed`, `setLen`, `setAng` | Devuelven si se pudo aplicar (hoy `setAng` lo ignora, bug #20) |
| `uniones/Uniones.kt` | `computeAtt`, `follow`, `weld`, `snapEnds`, `hostTh`, `tAtt` | `snapEnds` recibe la tolerancia en metros (`22 / z`) |
| `dxf/Dxf.kt` | `buildDXF`, `polyGaps`, `dim`, `polyTo`, `lineTo`, `textTo` | Texto CRLF idéntico byte a byte |
| `dibujo/PerfectFreehand.kt` | `getStroke` de perfect-freehand | |
| `dibujo/Plano.kt` | `render`, `fillShape`, `inkShape`, `inkPath`, `inkPoly`, `noise`, `fillOutline`, `patchT`, `drawDims`, rejilla de puntos, barra de escala, texto de hoja vacía | Dibujan sobre la interfaz `Lienzo` (§6.5), no sobre `Canvas` |
| `vista/Vista.kt` | `toS`, `toW`, `zoomAt`, `fit` | |
| `entrada/Entrada.kt` | `pointerdown/move/up`, `endPtr`, `erase`, `hitLabel`, `hitShape`, umbral de toque de 7 px, modos `draw/pan/pinch/drag/erase`, rechazo de palma | Máquina de estados pura que recibe eventos abstractos (id, tipo lápiz/dedo/ratón, botón, x, y, presión) y devuelve acciones. Así los escenarios se prueban sin Android |
| `edicion/SesionCota.kt` | `openPad`, `curVal`, `setupPad`, `applyPad`, `bake`, `key`, `closePad`, cambio de pestaña y de ancla | Máquina de estados del teclado flotante: textos, valor "fresco", aplicación en vivo desde la base |
| `edicion/ColocarTeclado.kt` | `placePad` | Función pura: geometría + tamaño del teclado → posición y desplazamiento del plano |
| `edicion/Historial.kt` | `commit`, `undo`, `redo` (100 pasos) | Compara documentos por estructura, no por texto JSON |
| `edicion/Acciones.kt` | borrar, quitar selección, grosor del lado o del trazo, hoja nueva | |
| `PlanoView`, Compose, archivos (en `:app`) | `resize`, `blit`, `gesture`, `ui()`, `toast`, DXF a archivo, preferencias | Lo único que se escribe de nuevo |

### 3.5 Trampas de paridad JavaScript → Kotlin

Estas diferencias rompen la paridad sin que nadie lo note. Cada una tiene su función auxiliar en `:core` (`Js.kt`) y su prueba:

| Trampa | Dónde aparece | Cómo se resuelve |
|---|---|---|
| `Math.round(4.5)` da 5 en JS; `kotlin.math.round(4.5)` da 4 (redondeo al par) | `minRun = Math.round(lerp(3,6,k))` con k = 0.5 da 5 | `jsRound(x) = floor(x + 0.5)`. Prohibido `round()` en `:core` (regla de lint) |
| `toFixed` redondea el valor binario exacto y conserva el signo de −0.00 | cotas en pantalla y todo el DXF: `(2.675).toFixed(2)` da `"2.67"`, `(-0.00001).toFixed(4)` da `"-0.0000"` | `jsToFixed(x, n)` con `BigDecimal(x).setScale(n, HALF_UP)` más el signo de JS; vectores con casos frontera |
| `String.format` usa el idioma del sistema: en español de España, `1,5` | DXF y etiquetas | Nunca `String.format` sin `Locale.ROOT`; se usa `jsToFixed` |
| `String(1)` da `"1"`, pero en Kotlin `1.0.toString()` da `"1.0"` | códigos de grupo y valores del DXF (`40, 1`) | `jsNumToString`; el DXF dorado lo detecta |
| `x \|\| 0` trata 0, `NaN` y `undefined` como falsos | `s.bulge[i]\|\|0`, `e.pressure\|\|.5` (una presión 0 se vuelve 0.5) | Se replica a propósito y se comenta |
| Arreglos con huecos y `undefined` | `st[i]` en `recognize`, `cl[k?k-1:1]??0` en `splitRuns` | Se usan valores explícitos y se cubren con vectores de los bordes |
| `n>>1`, `Math.sign(0)`, `Math.max()` sin argumentos (−∞) | `recognize`, `placePad` | Equivalentes explícitos |
| `Math.sin`, `atan2` y `hypot` pueden diferir en el último bit entre V8 y la JVM | todo | Tolerancias (§6.2) y detección de casos frágiles (§6.3) |
| `parseFloat("1.")`, `parseFloat("-")` | teclado | `jsParseFloat` con las mismas reglas |
| El orden de `shapes` cambia con `weld` (el soldado se agrega al final) | orden de dibujo, ids | Se replica igual |

## 4. Tinta rápida

### 4.1 Lo que se sabe hoy (diciembre de 2026)

- **Viwoods no publica un SDK.** Todo lo disponible es ingeniería inversa de la comunidad, sobre todo del desarrollador jdkruzr:
  - Guía original de `ENoteSetting` (la que cita el HANDOFF): `initWriting`, `setPictureMode(4)`, `setWritingJavaBitmap` + `renderWriting(Rect)`, `onWritingStart/End`, y `setWritingEnabled(false)` en `onPause`.
  - [ViwoodsAppDev](https://github.com/jdkruzr/ViwoodsAppDev): documenta los modos de refresco (−1 nulo, 0 auto, 1 DU, 2 A2, **3 GL16** por defecto, **4 FAST** para lápiz, **17 GC** limpieza completa) y una segunda vía, "AutoDraw" del controlador T1000, donde el firmware dibuja la tinta solo. Sus notas se contradicen en algunos puntos: por ejemplo, la guía dice evitar `setAllRegionUnAutoDraw` y este repo dice que es el paso clave. Requiere `persist.sys.focusmonitor.config=1`, que viene puesto de fábrica; sin él aparece el error −22.
  - [vw_ink_sdk_unofficial](https://github.com/jdkruzr/vw_ink_sdk_unofficial) (agosto de 2026): una biblioteca Java que envuelve todo lo anterior (`ViwoodsInkController`, `startWithResult()`, `renderNow(Rect)`, `refreshBitmap()`, `stop()`, `enableNativePreview(...)`) con eventos directos del digitalizador. Está validada **solo en la AiPaper Mini, firmware 3.14.5**. No declara licencia.
  - [ForestNote](https://github.com/jdkruzr/ForestNote) (Kotlin, Apache 2.0, archivado en septiembre de 2026): app real que usa ese SDK en producción, con detección de backend al iniciar (Viwoods, Onyx Boox o genérico) y un interruptor para apagar la vía rápida. Es el mejor ejemplo de arquitectura a seguir.
- **Restricciones de desarrollo en la Viwoods:** el `adb shell` está deshabilitado y SELinux bloquea logcat. Las APK se instalan copiándolas a `/sdcard/Download/` (sideload), y los registros se escriben a un archivo.
- **La API exige `targetSdk 30`** (la app corre como `untrusted_app_30`). Una app así no puede publicarse en Google Play, que pide un targetSdk reciente. Es válida para instalar directamente.
- **Android estándar:** `androidx.graphics:graphics-core` 1.0.4 (estable) trae `CanvasFrontBufferedRenderer` y `LowLatencyCanvasView` para pintar en el búfer frontal; `View.requestUnbufferedDispatch()` entrega cada muestra del lápiz sin esperar al cuadro. Jetpack Ink 1.0.0 (estable desde diciembre de 2025) tiene `InProgressStrokesView`, pero impone su propio pincel y no lo necesitamos. En tinta electrónica el cuello de botella es el controlador de la pantalla, no la GPU, así que estas APIs ayudan en tabletas LCD, no en la Viwoods.

### 4.2 Diseño

```kotlin
interface TintaRapida {
    val nombre: String                       // "viwoods", "frontal", "basica"
    fun iniciar(vista: View, bitmap: Bitmap): Resultado   // nunca lanza: devuelve el motivo si falla
    fun inicioTrazo(p: PuntoLapiz)
    fun segmento(a: PuntoLapiz, b: PuntoLapiz)           // pinta solo el segmento nuevo (como inkTo)
    fun finTrazo()
    fun cancelar()                                       // palma detectada o dos dedos
    fun pausar(); fun reanudar(); fun detener()
}
```

- **`TintaViwoods`:** reflexión propia sobre `android.os.enote.ENoteSetting`, siguiendo el SDK no oficial y ForestNote como referencia. Mientras no tengamos permiso o una licencia clara, no se copia código del SDK. Hay que respetar `setWritingEnabled(false)` en `onPause`, reiniciar en `onResume`, volver a `setPictureMode(3)` al salir, `onWritingEnd()` al levantar y el redibujo "bonito" unos 900 ms después, sin `invalidate()` durante el trazo.
- **`TintaFrontal`:** `LowLatencyCanvasView` de graphics-core, para tabletas LCD.
- **`TintaBasica`:** dibujo directo en la vista. Es el respaldo que siempre funciona.
- **Elección:** al iniciar se prueba Viwoods → frontal → básica, y se registra cuál quedó. En Ajustes, una fila nueva en el mismo estilo del popover (§5.3) permite forzar la básica si la rápida falla tras una actualización de firmware.
- **Entrada:** `MotionEvent` con todo el historial (`getHistoricalX/Y/Pressure`), `requestUnbufferedDispatch`, `TOOL_TYPE_STYLUS` y `TOOL_TYPE_ERASER` (la goma del lápiz activa el borrador). El rechazo de palma usa `FLAG_CANCELED` (Android 13) y la misma regla de la web: mientras el lápiz dibuja, se ignora el toque. Sin predicción de movimiento en tinta electrónica, porque deja fantasmas.
- **Refresco:** FAST mientras se dibuja o se hace pan/zoom; GL16 para el plano terminado; una limpieza GC al encuadrar (⊡), al abrir un proyecto y cada cierto número de redibujos, para quitar el fantasma acumulado.

### 4.3 Fase F1: prueba en la tableta

Una APK pequeña (`android/tinta-prueba/`) con tres botones (Viwoods, AutoDraw y básica) y un lienzo:

1. Instalarla por sideload en la Viwoods de Rafael (AiPaper de 10.65", que nadie ha validado públicamente) y anotar el firmware.
2. Grabar con un teléfono en cámara lenta (240 fps) el mismo trazo rápido en cada modo, en la app de notas de Viwoods y en la web actual en Chrome. Contar los cuadros entre la punta y la tinta.
3. Probar el ciclo de vida: pausar y volver, bloquear la pantalla, abrir otra app de notas a la vez (el −22), rotar la pantalla y abrir el popover encima del lienzo.
4. Resultado: una tabla de latencias en `docs/` y la elección del backend. Si ninguna vía rápida funciona en la AiPaper de 10.65", se replantea antes de invertir en F3. La app nativa seguiría siendo más rápida que Chrome por quitar el navegador, pero menos que la de notas.

### 4.4 Variantes y distribución

- `viwoodsRelease`: targetSdk 30, con `TintaViwoods`. Se instala por sideload desde GitHub Releases, que compila la CI firmada.
- `generalRelease`: targetSdk actual, sin APIs ocultas. Sirve para cualquier tableta y, si algún día se quiere, para Google Play.

## 5. Interfaz: se conserva tal cual

Rafael pidió conservar toda la interfaz desarrollada. La regla es que **cada elemento de `web/index.html` tiene su gemelo en Android, con la misma posición, tamaño, icono, texto, estado y comportamiento.** No se rediseña nada. Solo cambia lo que en Android no existe o no tiene sentido (§5.4), y cada uno de esos cambios está listado.

### 5.1 Inventario (medidas en dp = px CSS)

| Elemento | Web | Detalle que se replica |
|---|---|---|
| Lienzo | `#cv` pantalla completa | Fondo blanco, rejilla de puntos de 2 px `#cfcfcf` cada 1 m (o 5 m si z < 25), barra de escala abajo a la izquierda, texto de hoja vacía en Architects Daughter |
| Pastilla historial | `#pHist` arriba a la izquierda (12, 12) | ↶ ↷ de 44×44, deshabilitados en `#bcbcbc` |
| Pastilla de herramientas | `#pTop` centrada arriba | Lápiz, Mover, Borrador · separador · Línea, 10, 12, 15, 20, 25, 30 con la muestra de achurado de alto creciente; activo en negro con texto blanco; con desplazamiento horizontal si no cabe |
| Pastilla documento | `#pDoc` arriba a la derecha | Ajustes y Exportar |
| Pastilla zoom | `#pZoom` abajo a la derecha | − ⊡ + |
| Pastilla de selección | `#pSel` abajo al centro | "Muro 15 cm · cerrado · 4 lados", borrar, quitar selección |
| Popover de ajustes | `.pop` 340 dp, radio 18 | Deslizador "Corrección del trazo" de 0 a 100 en pasos de 5 con extremos "Respeta tu mano" y "Geometría limpia"; Orto; Dibujar con el dedo; sección "Pantalla de tinta" con consejo; "Hoja nueva" en rojo |
| Teclado flotante | `.pad` 280 dp, radio 20 | Asa con título "Lado i de n · muro x cm" y ✕; pestañas Longitud/Ángulo o Cuerda/Flecha; valor de 32 dp con fondo negro cuando está "fresco" y unidad; "Queda fijo: Inicio/Final"; cuadrícula 4×4 de teclas de 50 dp (✓ ocupa dos filas); se arrastra por el asa |
| Aviso | `.toast` abajo al centro, 76 dp | Fondo negro, texto blanco, 2.6 s |
| Pastillas | `.pill` | Fondo blanco 96 %, borde `#d6d6d6`, radio 14, botones de 44 dp con radio 10. La sombra suave se conserva; en tinta electrónica el borde es lo que da el contorno |
| Pantalla angosta | `@media (max-width:820px)` | Historial y documento bajan a 68 dp; el popover a 124 dp. Según la densidad que reporte la AiPaper, en vertical puede caer en esta variante: se mide en F1 |

Comportamientos que se replican (lista completa en los escenarios de §6.6): toque de menos de 7 px selecciona o deselecciona; tocar una cota abre el teclado; el primer dígito reemplaza el valor; ✓ o Enter confirma; ✕ o Esc cancela y restaura; tocar el lienzo con el teclado abierto confirma; los botones de grosor cambian solo el lado en edición o todo el trazo seleccionado; Hoja nueva se puede deshacer; un dedo arrastra y dos hacen zoom salvo con "Dibujar con el dedo"; botón derecho o central y rueda con ratón; teclado físico (números, coma o punto, ±, retroceso, Enter, Esc, Ctrl+Z, Ctrl+Shift+Z, Supr); y el teclado del sistema nunca aparece.

### 5.2 Cómo se garantiza que es igual

- **Maquetación medida:** `tools/grabar_ui.py` abre la web con Playwright en varios tamaños (1100×820 como la prueba de humo, uno angosto de 800 de ancho y los de la AiPaper en vertical y horizontal, medidos en dp en F1 porque dependen de la densidad que reporte el firmware) y en cada estado (normal, con selección, con popover, con teclado sobre una cota recta y sobre un arco). Guarda la caja de cada control en `testdata/ui/*.json`. Una prueba de Compose verifica en Android cada caja con ±1 dp.
- **Iconos:** prueba que compara el `pathData` de cada `VectorDrawable` con el SVG de origen.
- **Textos:** todos los textos visibles salen de `index.html` a un `strings.xml` generado por la misma herramienta, y la prueba falla si alguien cambia uno a mano.
- **Capturas:** las mismas escenas, capturadas en la web con Playwright y en Android con Roborazzi, se juntan lado a lado en un informe HTML (`tools/out/paridad.html`) para revisión humana en cada PR que toque la interfaz. La comparación automática por píxel solo se aplica al plano (§6.5), porque el antialiasing de las letras de interfaz siempre difiere un poco.

### 5.3 Añadidos mínimos (mismo estilo, sin rediseño)

Son necesarios en nativo. Se proponen en el estilo exacto de lo que ya existe:

- En el popover de Ajustes, una fila **"Proyectos"** que abre una lista simple (bug #12) con abrir, nueva, renombrar y duplicar, en el mismo estilo de filas de 50 dp.
- En el popover, una fila **"Tinta rápida"** con un interruptor, para la variante de Viwoods (§4.2).
- El texto del consejo de "Pantalla de tinta" cambia, porque en nativo ya no aplica "pon Chrome en el refresco más rápido".

### 5.4 Lo que cambia por ser nativo

- **Exportar (⇪)** abre el diálogo de Android para guardar o compartir (Storage Access Framework y hoja de compartir) en vez de la descarga del navegador o el portapapeles.
- La letra y perfect-freehand ya no se cargan de internet: vienen dentro de la app.
- `window.__trazo` no existe; las pruebas usan `:core` directamente.

## 6. Verificación de paridad

### 6.1 Vectores de oro (`testdata/`)

En F0, `tools/gen_vectores.mjs` importa `web/src/core/` con Node y escribe archivos JSON con entrada y salida. Las pruebas Kotlin leen los mismos archivos. La CI regenera los vectores y **falla si difieren de los versionados**: así nadie cambia la web sin que la diferencia quede a la vista.

| Carpeta | Qué cubre | Casos iniciales |
|---|---|---|
| `geometria/` | `arcInfo`, `segPts`, `nearOnSeg` (rectas, arcos y extremos), `offsetPoly` (cada grosor, abiertos y cerrados, arcos, esquinas agudas que caen al punto medio), `areaOf`, `inPoly`, `reversed`, `endDir`, `angOf` | ~300 |
| `reconocimiento/` | los trazos de `smoke_test.py` (cuarto en D rápido, lento y con gancho), rectángulos, L, U, círculos, arcos sueltos, zigzag, puntos repetidos y trazos mínimos, en k = 0, 25, 50, 75 y 100, con y sin Orto, a tres zooms | ~600 |
| `solver/` | `setLen` y `setAng` en abiertos y cerrados, con ancla en Inicio y Final, con todos los lados fijos, con ninguno, imposibles (respaldo de estirar) y con arcos | ~250 |
| `uniones/` | `snapEnds`, `weld` (las cuatro orientaciones y el cierre), `computeAtt`, `follow` en cascada | ~150 |
| `teclado/` | secuencias de teclas → texto mostrado, valor fresco y documento resultante (incluye "1.", "-", "±" y retroceso en fresco) | ~120 |
| `dxf/` | documentos completos → DXF esperado, byte a byte | ~40 |
| `dibujo/` | documento + vista → lista de dibujo (§6.5) | ~60 |
| `escenarios/` | secuencias de eventos de entrada → documento final (§6.6) | ~40 |
| `perfect-freehand/` | puntos + opciones → contorno, generado con la librería JS original | ~100 |

### 6.2 Cómo se compara

- **Exacto:** la topología (número de vértices, `closed`, qué lados son arco, `fixed`, `att` con host, lado o vértice), los textos (cotas y DXF) y el número de órdenes de dibujo.
- **Con tolerancia:** coordenadas de geometría y solver con |Δ| ≤ 1·10⁻⁹ m; reconocimiento y dibujo en pantalla con |Δ| ≤ 1·10⁻⁶ (m o px).

### 6.3 Casos frágiles

Una diferencia de un bit en `Math.sin` puede hacer que un punto caiga a un lado u otro de un umbral, como en `st[i] < thr`. El generador corre cada caso también con la entrada perturbada en ±1·10⁻¹² y, si la topología cambia, lo marca `"fragil": true`. En los frágiles solo se exige que el resultado de Kotlin coincida con alguno de los dos resultados de JS. Si hay demasiados frágiles, es señal de un umbral mal puesto y se revisa.

### 6.4 Prueba diferencial aleatoria

En la CI, el generador produce 10 000 casos con semillas fijas: trazos con ruido de mano, ediciones de cotas al azar, soldados y Ts. Los corre en JS y luego en Kotlin, y compara. No se versionan (pesarían decenas de MB); se regeneran en cada corrida con la misma semilla. Además se comprueban invariantes en los dos lados:

- un polígono cerrado cierra (residuo < 1·10⁻⁹ m);
- los lados confirmados conservan su medida y los ángulos se conservan tras `solveClosed`;
- ningún número es `NaN` ni infinito;
- todo DXF abre en ezdxf con 0 errores;
- todo trazo pegado en T sigue sobre su anfitrión después de `follow`.

**Fuerza de las pruebas:** StrykerJS (pruebas de mutación) sobre `web/src/core/` usando los mismos vectores. Si los vectores detectan al menos el 80 % de los mutantes en JS, también son fuertes para Kotlin, porque son los mismos. Cobertura de `:core` con Kover: al menos 95 % de líneas.

### 6.5 Paridad visual del plano: lista de dibujo

En lugar de comparar píxeles, se compara **qué se dibuja**:

- **En la web (F0):** `render()` se ejecuta con un contexto 2D de grabación que implementa los métodos que usa (`moveTo`, `lineTo`, `quadraticCurveTo`, `arc`, `fill`, `stroke`, `fillRect`, `fillText`, `setTransform`, estilos y `setLineDash`) y anota cada llamada con sus números. No hace falta reescribir `render`.
- **En Kotlin:** `Plano.kt` dibuja sobre la interfaz `Lienzo` con los mismos métodos. En la app, `Lienzo` se implementa con `android.graphics.Canvas`; en pruebas, con un grabador.
- Se comparan las dos grabaciones orden por orden. Eso cubre el temblor con semilla, la presión simulada, el sobrepaso de esquinas, el achurado, la limpieza de T, las cotas y su posición, el texto del área, los vértices de selección y el rombo del ancla.
- El ancho de texto (`measureText`) es el único dato que depende de la plataforma. Con Architects Daughter empaquetado en ambos lados la diferencia es mínima, y se acepta con 1 px de tolerancia.
- Para cerrar el círculo, se rasteriza el plano de cada escena en los dos lados y se compara con SSIM ≥ 0.98. Si falla, el informe lado a lado muestra dónde.

### 6.6 Escenarios de uso

Un escenario es una secuencia de eventos (lápiz baja en (x, y) con presión p, se mueve, sube; dedo; tecla 7; botón ✓…) más el estado inicial y el final esperado. Se corren en la web con Playwright, con eventos reales de puntero, y en `:core` con la máquina de estados de entrada. Una parte también corre en Android instrumentado (emulador en CI) inyectando `MotionEvent` reales en `PlanoView`. Escenarios mínimos:

1. Los cuatro bloques de `smoke_test.py`.
2. Toque contra trazo (umbral de 7 px), seleccionar, volver a tocar y deseleccionar.
3. Abrir una cota, teclear, cambiar de pestaña, cambiar el ancla, convertir a curva, ±, retroceso, ✓, ✕, Enter, Esc y tocar el lienzo para confirmar.
4. Deshacer y rehacer tras cada tipo de acción, incluidos 101 pasos (el límite de 100).
5. Borrador en arrastre (un solo paso de deshacer).
6. Pan, pellizco, rueda y botones de zoom; encuadrar.
7. Palma: el dedo toca mientras el lápiz dibuja.
8. "Dibujar con el dedo" encendido y apagado.
9. Arrastre de vértice con trazos pegados.
10. Hoja nueva y deshacer.

### 6.7 Integración continua (GitHub Actions)

En cada PR:

1. `smoke_test.py` contra `web/index.html` y `web/dist/trazo-standalone.html`.
2. `gen_vectores.mjs` y diferencia contra `testdata/` (falla si cambió algo no versionado).
3. `./gradlew :core:test` (vectores, aleatorios e invariantes) y Kover.
4. Pruebas de Compose y Roborazzi de `:app`, más maquetación contra `testdata/ui/`.
5. Pruebas instrumentadas en emulador (escenarios con `MotionEvent`).
6. `check_dxf.py` sobre los DXF que produce Kotlin.
7. Compilar las APK `viwoods` y `general` y adjuntarlas como artefacto.

Semanalmente, o a mano: StrykerJS y la prueba aleatoria ampliada a 100 000 casos.

### 6.8 En la Viwoods (manual, no automatizable)

Lista de verificación por versión, en `docs/verificacion-dispositivo.md`: tinta en cada herramienta y grosor; latencia comparada con la app de notas; fantasma tras 50 trazos; pausar y volver; batería tras una hora; exportar, abrir el DXF en la computadora y en AutoCAD; y un levantamiento real de un departamento de punta a punta.

**Grabación de trazos reales (bug #16):** la versión de prueba tiene un interruptor que guarda cada trazo crudo (puntos en dp, presión, tiempo, vista y k) en un archivo. Esos trazos pasan a `testdata/trazos-reales/` con el resultado que Rafael espera ("esto era un rectángulo"). Desde ese momento, el reconocimiento se ajusta y se prueba con la mano real en la tableta real.

## 7. Bugs: qué pasa con cada uno

Los de interfaz también se corrigen, pero sin cambiar el diseño. Además de los 17 del HANDOFF, al revisar el código para este plan aparecieron siete más (#18 a #24). El #18 está medido; los demás salen de leer el código.

| # | Problema | Decisión | Cómo se corrige y se prueba |
|---|---|---|---|
| 1 | Con corrección al 0 % sale una curva o un vértice de más. **Hoy pasa también con trazo rápido** (cuarto en D a k = 0: 5 vértices en vez de 4) | Corregir en F4 | Tras `splitRuns`, unir tramos vecinos si juntos se ajustan a una sola recta o arco dentro de la tolerancia. Vector: cuarto en D rápido y lento a k = 0 → 4 vértices y 1 curva |
| 2 | Al arrastrar un vértice, los lados siguen en negritas | Corregir | Los dos lados del vértice pasan a "~" si su longitud cambió más de 1 mm. Escenario 9 |
| 3 | Al soltar un vértice arrastrado no se pega ni se suelda | Corregir | Al soltar se aplica la misma lógica de `snapEnds` y `weld` al vértice (si es extremo) y `computeAtt` |
| 4 | El área (m²) puede quedar encima de un muro interior | Corregir sin cambiar el estilo del texto | Posición por "polo de inaccesibilidad" (algoritmo polylabel): el punto del interior más lejos de cualquier lado propio y de cualquier trazo que cruce el cuarto. Vector con el plano de ejemplo |
| 5 | Un trazo con los dos extremos pegados solo sigue al primero | Corregir | `follow`: si hay dos uniones, el inicio traslada y el final mueve solo el último punto, igual que en `snapEnds`. Vector: muro entre dos paredes paralelas que se separan |
| 6 | Unión en L con la esquina de un cuarto: el DXF no recorta la esquina | Corregir | Extender `polyGaps` a uniones en vértice: las caras del muro que llega se cortan contra las caras exteriores del anfitrión |
| 7 | No hay hueco en T si el anfitrión es un arco | Corregir | Hueco por ángulo sobre el arco y recálculo del bulge de cada pedazo |
| 8 | Al soldar queda un vértice de más en la junta colineal | Corregir | `mergeCollinear` solo en la junta, si los dos lados son rectos y del mismo grosor; el lado unido queda confirmado solo si ambos lo estaban |
| 9 | El recorte de ganchos puede quitar un remate corto legítimo | Corregir | Un gancho exige además un regreso brusco (giro > 120°). Un remate a 90° se conserva. Vectores con remate y con gancho a cada k |
| 10 | Editar el ángulo puede pasar varias medidas a "~" | Corregir | Orden de intentos: lados libres → solo los dos vecinos → todos. Solo pasan a "~" los que cambian más de 1 mm |
| 11 | El borrador borra el trazo completo | Se conserva en 1.0 (es el comportamiento actual de la interfaz) | Borrar un solo lado queda como mejora posterior; necesita decidir cómo se ve. Decisión abierta (§9) |
| 12 | Un solo documento; el deshacer no persiste | Corregir en F5 | Proyectos como archivos JSON; historial de deshacer guardado junto al proyecto (100 pasos) |
| 13 | Letra y perfect-freehand desde CDN | Corregir en F0 (web) y por diseño en Android | Empaquetados |
| 14 | `window.__trazo` en producción | Web: solo si `?debug`. Android: no aplica | |
| 15 | Cotas DXF no asociativas; cotas de arco como TEXT; sin `$INSUNITS` | Se conserva en 1.0 (R12 no lo permite) | Ya está en la hoja de ruta del HANDOFF (§10, #12). Se documenta en la exportación |
| 16 | Parámetros ajustados con trazos sintéticos | Corregir en F6 | Grabación de trazos reales (§6.8) |
| 17 | Retraso de tinta en Chrome | Es el motivo de la migración | §4 |
| 18 | **Nuevo.** La cara de un muro curvo se exporta con un arco equivocado: `offsetPoly` mueve los extremos sobre el círculo correcto pero conserva el bulge original. En el plano de ejemplo, el centro se desplaza 11 cm y la flecha se desvía 1 cm en el DXF y en pantalla | Corregir | Recalcular el bulge de cada cara con el ángulo que subtienden sus nuevos extremos desde el centro original: `bu' = tan(θ'/4)`. Invariante: todo punto de la cara está a R ± grosor/2 del centro |
| 19 | **Nuevo.** El respaldo "estirar" de `setLen` en cerrados ignora el ancla | Corregir | Respetar "Queda fijo" también en el respaldo |
| 20 | **Nuevo.** `setAng` en un cerrado que no puede cerrar no hace nada y no avisa: el teclado muestra un ángulo que el plano no tiene | Corregir | `solveClosed` devuelve el resultado; el valor se marca como no aplicado y aparece el aviso (toast) existente "No cierra con esa medida" |
| 21 | **Nuevo.** Tocar una cota borra la pila de rehacer aunque no cambies nada | Corregir | Guardar el paso de deshacer con el primer cambio real, no al abrir |
| 22 | **Nuevo.** Si un extremo toca dos trazos a la vez (por ejemplo, una esquina compartida), `computeAtt` elige el primero de la lista, y la lista cambia de orden al soldar: el trazo puede pasar a seguir a otro anfitrión | Corregir | Preferencia determinista: vértice antes que lado, luego el muro más grueso, luego el id menor. Vector que lo fija |
| 23 | **Nuevo.** `norm()` no valida: un dato corrupto (arreglos de distinto largo, `NaN`) rompe el dibujo | Corregir | Lector que valida y repara o rechaza con un mensaje |
| 24 | **Nuevo.** Una presión 0 se toma como 0.5 (`pressure \|\| .5`) | Se conserva en el port (solo afecta al grosor de la tinta provisional) | Comentado en `Js.kt` |

**Regla para F4:** el bug se corrige en `web/src/core/` y en `:core` en el mismo PR, con un vector que falla antes del arreglo y pasa después. La web sigue siendo el oráculo y queda corregida también.

## 8. Fases en detalle

### F0 · La web como oráculo
1. Mover la lógica pura de `app.js` a `web/src/core/*.js` (módulos ES), con `prefs` y `view` como parámetros. `app.js` importa de ahí y no cambia nada visible.
2. Empaquetar Architects Daughter y perfect-freehand 1.2.2 en `web/vendor/` (bug #13). Regenerar `dist/trazo-standalone.html`.
3. Contexto de grabación para `render()` y `tools/gen_vectores.mjs`.
4. `tools/grabar_ui.py` (maquetación y capturas).
5. Workflow de GitHub Actions con la prueba de humo y la diferencia de vectores.
6. Ampliar `smoke_test.py` con los escenarios de §6.6 que hoy no cubre.

**Salida:** la prueba de humo pasa 21/21 como hoy (verificado el 8 de diciembre de 2026 en Chromium) y la web se ve y se comporta igual.

### F1 · Prueba de tinta en la Viwoods (en paralelo a F0)
Lo de §4.3. Rafael solo tiene que instalar una APK y grabar un video con el teléfono.

### F2 · `:core` en Kotlin
1. Esqueleto Gradle, `Js.kt` con sus pruebas y el lector de vectores.
2. Portar en este orden, cada uno en verde antes de seguir: geometría → solver → uniones → reconocimiento → DXF → perfect-freehand → dibujo → teclado → entrada → historial.
3. Prueba aleatoria e invariantes.

**Salida:** 100 % de vectores, 0 diferencias en 10 000 casos y cobertura ≥ 95 %.

### F3 · App con la misma interfaz
1. `PlanoView` con caché de bitmap, pan y zoom, y `Lienzo` sobre `Canvas`.
2. Interfaz Compose según el inventario de §5.1: maquetación verificada contra `testdata/ui/`.
3. `:tinta` con el backend elegido en F1.
4. Escenarios instrumentados en emulador.
5. Primera APK para Rafael.

**Salida:** paridad de lista de dibujo, maquetación y escenarios; Rafael confirma en la tableta que "es la misma app, pero rápida".

### F4 · Bugs de lógica
Los de §7 con decisión "Corregir", en el orden que sugiere el HANDOFF: #2 y #4 primero, luego #18 (afecta al DXF), #5, #3, #10, #1, #9, #8, #6, #7, #19 a #23.

### F5 · Archivos y exportación
- Proyectos en `filesDir/proyectos/<id>.json`, en el formato v1 envuelto (`{"formato":"trazo-levantamiento-v1","nombre":…,"doc":{…},"historial":[…]}`), con escritura atómica (archivo temporal y renombrado) en cada cambio, como el autoguardado de hoy.
- Importar de la web: si Rafael tiene planos en la web que quiera conservar, se añade a la web una opción "Copiar proyecto" que copia el JSON, y la app lo importa. Si no, se omite.
- Exportar DXF con Storage Access Framework y compartir. Nombre `levantamiento-dd-mm-aaaa.dxf` como hoy.
- Abrir en AutoCAD real (pendiente desde el HANDOFF §6.6).

### F6 · Campo
Levantamiento real con la lista de §6.8, trazos grabados, ajuste de parámetros con esos trazos y versión 1.0.

## 9. Decisiones abiertas para Rafael

1. **Distribución.** La tinta rápida obliga a targetSdk 30, así que la variante Viwoods no puede ir a Google Play. Recomendación: instalar desde GitHub Releases (sideload) y tener la variante general por si algún día se publica.
2. **Borrador por lado (#11).** Recomendación: en 1.0 queda como hoy (borra el trazo completo); borrar un lado se diseña después.
3. **Área del cuarto.** Hoy se calcula sobre el eje del muro, no sobre la cara interior (área útil). Recomendación: conservar el eje en 1.0 por paridad y decidir después si se muestra el área útil.
4. **Proyectos y "Tinta rápida" en Ajustes (§5.3).** Son los únicos añadidos a la interfaz, en el mismo estilo. Confirmar que está bien ponerlos ahí.

## 10. Riesgos

| Riesgo | Efecto | Mitigación |
|---|---|---|
| La API de Viwoods no funciona en la AiPaper de 10.65" o cambia con el firmware | Sin tinta rápida | F1 antes que nada; tres backends con detección; interruptor en Ajustes; registro a archivo |
| Diferencias numéricas JS/JVM | Resultados distintos en casos límite | Tolerancias, casos frágiles (§6.3), trampas de §3.5 |
| La interfaz "casi igual" se cuela | Rafael no reconoce su app | Maquetación medida a ±1 dp, iconos del mismo SVG, informe lado a lado |
| Sin `adb` ni logcat en la Viwoods | Depurar en la tableta es lento | Registro a archivo en `Download/Trazario/`; versión de prueba con trazos grabados; casi toda la lógica se prueba en la computadora |
| Licencia del SDK no oficial sin declarar | No se puede copiar su código | Reflexión propia; ForestNote (Apache 2.0) como referencia |

## 11. Fuentes

- SDK no oficial de tinta Viwoods: https://github.com/jdkruzr/vw_ink_sdk_unofficial
- Notas de ingeniería inversa (modos de refresco, AutoDraw T1000): https://github.com/jdkruzr/ViwoodsAppDev
- ForestNote, app Kotlin con backends Viwoods, Boox y genérico (Apache 2.0): https://github.com/jdkruzr/ForestNote
- Guía original de `ENoteSetting`: https://gist.github.com/jdkruzr/47b6af0eacc34f81ec0ed43ee39a1dd4
- androidx.graphics (búfer frontal, `LowLatencyCanvasView`): https://developer.android.com/jetpack/androidx/releases/graphics
- Jetpack Ink: https://developer.android.com/jetpack/androidx/releases/ink
- perfect-freehand (MIT): https://github.com/steveruizok/perfect-freehand · port de Dart: https://github.com/adil192/perfect-freehand-dart
