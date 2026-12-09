# Trazario · Plan de migración a Android nativo (Kotlin)

> **Versión 2** · 8 de diciembre de 2026 · Incluye las decisiones y pedidos de Rafael de ese mismo día. Complementa `HANDOFF.md` (§8 bugs, §9 migración). Este documento es el plan; todavía no hay código Android.

## 0. Resumen

Trazario pasa a ser una app Android nativa en Kotlin. **La interfaz, el teclado flotante inspirado en Shapr3D y el trazo que parece de lápiz pero es recto se conservan tal como están**, y la lógica se porta 1:1: reconocimiento, solver, muros, uniones, soldado, deshacer, autoguardado y DXF R12. La meta principal es que en la Viwoods **la tinta no tenga retraso, igual que en las apps nativas**, y que la app funcione también en tabletas y celulares normales.

Lo nuevo de la versión 2, pedido por Rafael:

| Pedido | Dónde |
|---|---|
| Borrar por partes sin romper el polígono | §6.2 |
| Línea de referencia del muro: interior, eje o exterior, como en ArchiCAD | §6.3 |
| Al cambiar una medida, que solo se muevan los vértices afectados (hoy se mueve el lado paralelo) y que el ancla funcione | §6.1 |
| Inicio tipo libreta para guardar los dibujos | §5.3 |
| Exportación nativa a DWG | §6.4 |
| Tabletas normales y celulares, súper optimizada para Viwoods | §4 y §5.4 |
| Calidad de app de primer nivel (Apple o mejor) e icono de la app | §5 y §5.6 |

Para que salga sin bugs, el plan se apoya en cuatro ideas:

1. **La webapp es el oráculo.** Primero se separa su lógica en `web/src/core/` sin DOM y sin cambiar su comportamiento. Ese núcleo genera **vectores de prueba JSON** (entrada → salida esperada) que el código Kotlin tiene que reproducir.
2. **Primero igual, después mejor.** El port reproduce la web exactamente. Luego, cada corrección y cada función nueva se hace en la web y en Kotlin a la vez, con una prueba que falla antes y pasa después.
3. **La paridad visual se mide, no se mira.** El dibujo se graba como **lista de órdenes de dibujo** y se compara número por número entre web y Android.
4. **La tinta rápida se prueba primero en la Viwoods real**, antes de construir la app.

| Fase | Qué sale | Criterio para darla por terminada |
|---|---|---|
| F0 | Web como oráculo: `core/` sin DOM, grabador de dibujo, generador de vectores, CI | Prueba de humo 21/21 igual que hoy; vectores versionados |
| F1 | APK de prueba de tinta en la Viwoods (en paralelo a F0) | Latencia medida en video, igual a la de WiNote; backend elegido |
| F2 | Módulo `:core` en Kotlin, port 1:1 | 100 % de vectores y 0 diferencias en 10 000 casos aleatorios |
| F3 | App con la misma interfaz + tinta rápida + libreta | Paridad de dibujo, maquetación y escenarios; APK en la tableta |
| F4 | Solver nuevo, borrar por partes, línea de referencia y bugs de lógica | Cada cambio con su vector rojo→verde; 0 bugs abiertos de §8 |
| F5 | DWG nativo, archivos, exportar | DWG y DXF abiertos en AutoCAD; ida y vuelta sin pérdida |
| F6 | Prueba de campo en la Viwoods y ajuste con trazos reales | Lista de verificación en dispositivo completa |

---

## 1. Qué significa "terminado"

La app 1.0 está lista cuando se cumple todo esto:

- **Lógica:** el 100 % de los vectores de `testdata/` pasan en Kotlin, y la prueba diferencial aleatoria (§7.4) da 0 diferencias en 10 000 casos.
- **Interfaz:** cada control de la web existe en Android en la misma posición y tamaño (±1 dp), con los mismos iconos, textos y estados. Los añadidos (§5.3) siguen el mismo lenguaje visual. La lista de dibujo del plano coincide con la de la web (§7.5).
- **Interacción:** los escenarios de uso (§7.6) dejan el mismo documento en las dos plataformas.
- **Tinta:** en la Viwoods, la latencia medida en video a 240 fps es igual a la de la app de notas de Viwoods (WiNote), con no más de 1 cuadro de diferencia. En celular y tableta LCD, se usa el búfer frontal de Android (§4.5).
- **Fluidez:** cada tecla del teclado flotante redibuja la geometría en menos de 16 ms y el reconocimiento al soltar tarda menos de 30 ms en la Viwoods (§4.7).
- **Bugs:** todos los de §8 marcados "Corregir" están cerrados con su prueba.
- **CAD:** DXF idéntico byte a byte al de la web; DXF y DWG con 0 errores en los validadores y abiertos en AutoCAD real.
- **Campo:** Rafael completó la lista de verificación en la Viwoods (§7.8) sin incidencias abiertas.

## 2. Principios

- **Mismos nombres.** Las funciones Kotlin se llaman igual que en JavaScript (`recognize`, `solveClosed`, `offsetPoly`…), para revisar el port lado a lado. Comentarios, interfaz y commits en español.
- **Mismas convenciones:** metros, eje Y hacia abajo, bulge por lado (tan(θ/4)). El formato `trazo-levantamiento-v1` se sigue leyendo siempre. Los campos nuevos (§6.5) se agregan con conversión en `norm()`.
- **Mismas unidades de pantalla.** Los umbrales del reconocimiento están en píxeles CSS. Chrome en Android usa 1 px CSS = 1 dp, así que **en Android todo se mide en dp**. Un trazo hecho con la misma mano da el mismo resultado en la web y en la app.
- **El núcleo no conoce Android.** `:core` es Kotlin/JVM puro: se prueba en segundos en cualquier computadora y en CI.
- **Nada se fusiona en rojo.** Cada PR corre la CI completa (§7.7).

## 3. Arquitectura Android

### 3.1 Estructura del repo

```
Trazario/
  web/
    src/core/          ← (F0) lógica pura en módulos ES, sin DOM
    src/app.js         ← solo interfaz web, usa core/
  testdata/            ← vectores JSON compartidos web ↔ Kotlin
    geometria/ reconocimiento/ solver/ uniones/ borrar/ dxf/ dwg/ dibujo/ teclado/ escenarios/ ui/ trazos-reales/
  tools/
    smoke_test.py  check_dxf.py  check_dwg.py
    gen_vectores.mjs   ← corre core/ y escribe testdata/
    grabar_ui.py       ← posiciones de controles y capturas de la web
  android/
    core/              ← Kotlin/JVM puro (port 1:1 + DWG)
    tinta/             ← backends de tinta (Viwoods, búfer frontal, básico)
    app/               ← interfaz (Compose) + PlanoView + libreta
    tinta-prueba/      ← APK de la fase F1
  diseno/icono/        ← icono de la app (SVG fuente)
  docs/MIGRACION_KOTLIN.md
```

Un solo repo, para que los vectores, la web y Android cambien juntos en el mismo PR.

### 3.2 Módulos

| Módulo | Tipo | Contenido |
|---|---|---|
| `:core` | Kotlin/JVM | modelo, geometría, reconocimiento, solver, uniones, borrar, DXF, DWG, perfect-freehand, lista de dibujo, máquinas de estado de entrada y teclado, historial |
| `:tinta` | Android library | interfaz `TintaRapida` y sus backends (§4) |
| `:app` | Android app | `MainActivity`, `PlanoView`, interfaz Compose, libreta, archivos, exportar |

### 3.3 Decisiones técnicas

- **Herramientas:** Kotlin 2.x, JDK 17, Gradle con catálogo de versiones. compileSdk 36 (lo que usa el SDK de Viwoods).
- **El plano es una `View` propia** (`PlanoView`). La tinta de Viwoods necesita un `Bitmap` y el origen de la vista en pantalla, y necesitamos control total de la entrada. Como en la web, hay dos capas: un bitmap con el plano completo y la vista, que en pan o zoom solo transforma ese bitmap.
- **La interfaz flotante son `View` propias** encima del plano (se cambió Compose por Views el 8 de diciembre: sin AndroidX, menos dependencias de Google y se puede revisar que compila sin el SDK). Sin ripple ni animaciones. El módulo `:tinta` quedó dentro de `:app`.
- **Iconos:** los `<symbol>` SVG de `index.html` se convierten a `VectorDrawable` con los mismos trazos. Los iconos nuevos se dibujan con el mismo grosor de 1.7, extremos redondeados y cuadrícula de 24.
- **Tipografías:** interfaz en Roboto, que es lo que hoy muestra Chrome en la Viwoods. **Architects Daughter** (licencia OFL) para cotas, empaquetada en el APK y también en la web (corrige el #13).
- **perfect-freehand** (MIT) se porta a Kotlin dentro de `:core`, con atribución, y se valida con vectores generados por la librería JS 1.2.2.
- **Serialización:** kotlinx.serialization con un lector tolerante que hace lo mismo que `norm()` y además valida (bug #23).
- **minSdk 29.** Dos variantes (§4.6): `viwoods` (targetSdk 30) y `general` (targetSdk actual).

### 3.4 Mapa del port (JS → Kotlin)

Todo lo que hoy vive en `web/src/app.js` y no toca el DOM pasa a `:core`, paquete `trazario.core`.

| Archivo Kotlin | Funciones JS | Notas |
|---|---|---|
| `modelo/Forma.kt`, `modelo/Documento.kt` | `shapes`, `nextId`, `norm`, `sample` | `Pt(x, y)` inmutable. Unión como `sealed`: `EnLado(end, host, seg, t)` / `EnVertice(end, host, v)` |
| `geom/Geometria.kt` | `D`, `tr`, `rot`, `segN`, `segAB`, `thAt`, `hasWall`, `arcInfo`, `segPts`, `dense`, `inPoly`, `areaOf`, `interLines`, `pointAt`, `nearOnSeg`, `offsetPoly`, `segLen`, `reversed`, `endDir`, `angOf` | |
| `reconocimiento/Reconocedor.kt` | `resample`, `pathLen`, `atLen`, `bulgeOf`, `smooth`, `splitRuns`, `recognize`, `mergeCollinear`, `orthoSnap` | `recognize(puntos, vista, k, orto)`: hoy lee `prefs` y `view` globales; aquí son parámetros |
| `medidas/Solver.kt` | `solveClosed`, `setLen`, `setAng` | En F4 se agrega el solver nuevo (§6.1) |
| `uniones/Uniones.kt` | `computeAtt`, `follow`, `weld`, `snapEnds`, `hostTh`, `tAtt` | |
| `edicion/Borrar.kt` | `erase` | En F4, borrar por partes (§6.2) |
| `dxf/Dxf.kt` | `buildDXF`, `polyGaps`, `dim` | Texto CRLF idéntico byte a byte |
| `dwg/Dwg.kt` | nuevo | §6.4 |
| `dibujo/PerfectFreehand.kt` | `getStroke` | |
| `dibujo/Plano.kt` | `render`, `fillShape`, `inkShape`, `inkPath`, `inkPoly`, `noise`, `fillOutline`, `patchT`, `drawDims` | Dibujan sobre la interfaz `Lienzo` (§7.5) |
| `vista/Vista.kt` | `toS`, `toW`, `zoomAt`, `fit` | |
| `entrada/Entrada.kt` | `pointerdown/move/up`, `endPtr`, `hitLabel`, `hitShape`, umbral de 7 px, modos, rechazo de palma | Máquina de estados pura con eventos abstractos, para probar escenarios sin Android |
| `edicion/SesionCota.kt` | `openPad`, `setupPad`, `applyPad`, `bake`, `key`, `closePad` | Máquina de estados del teclado flotante |
| `edicion/ColocarTeclado.kt` | `placePad` | Función pura |
| `edicion/Historial.kt` | `commit`, deshacer, rehacer (100 pasos) | Compara documentos por estructura |

### 3.5 Trampas de paridad JavaScript → Kotlin

Cada una tiene su función auxiliar en `:core/Js.kt` y su prueba:

| Trampa | Dónde aparece | Cómo se resuelve |
|---|---|---|
| `Math.round(4.5)` da 5 en JS; `kotlin.math.round(4.5)` da 4 (redondeo al par) | `minRun = Math.round(lerp(3,6,k))` con k = 0.5 | `jsRound(x) = floor(x + 0.5)`. Prohibido `round()` en `:core` (regla de lint) |
| `toFixed` redondea el valor binario exacto y conserva el signo de −0.00 | cotas y DXF: `(2.675).toFixed(2)` da `"2.67"`, `(-0.00001).toFixed(4)` da `"-0.0000"` | `jsToFixed(x, n)` con `BigDecimal` exacto y el signo de JS |
| `String.format` usa el idioma del sistema (`1,5` en español de España) | DXF y etiquetas | Nunca `String.format` sin `Locale.ROOT` |
| `String(1)` da `"1"`, pero en Kotlin `1.0.toString()` da `"1.0"` | códigos del DXF | `jsNumToString` |
| `x \|\| 0` trata 0, `NaN` y `undefined` como falsos | `s.bulge[i]\|\|0`, `e.pressure\|\|.5` | Se replica a propósito y se comenta |
| Arreglos con huecos | `st[i]` en `recognize`, `cl[k?k-1:1]??0` | Valores explícitos y vectores de los bordes |
| `Math.sin`, `atan2` y `hypot` pueden diferir en el último bit | todo | Tolerancias (§7.2) y casos frágiles (§7.3) |
| `parseFloat("1.")`, `parseFloat("-")` | teclado | `jsParseFloat` |
| `weld` agrega el trazo soldado al final de la lista | orden de dibujo | Se replica igual |

## 4. Tinta sin retraso

### 4.1 Qué hace WiNote y por qué Chrome nunca podrá igualarlo

La investigación de la comunidad (jdkruzr, agosto de 2026, con WiNote 1.6.5 descompilada) muestra que la app de notas de Viwoods **no usa un pincel especial del sistema**. Pinta con `Canvas` y `Paint` normales en un bitmap, y el sistema le da un **transporte de baja latencia**: recibe los puntos del digitalizador antes que Android y manda a la pantalla solo el rectángulo que cambió, en modo rápido de 1 bit. Ese transporte es la clase oculta `android.os.enote.ENoteSetting`, y Chrome no tiene forma de usarla. Por eso la tinta en la web se queda atrás, por mucho que se optimice.

### 4.2 La vía rápida comprobada

[vw_ink_sdk_unofficial](https://github.com/jdkruzr/vw_ink_sdk_unofficial) 0.2.0 y la app [ForestNote](https://github.com/jdkruzr/ForestNote) 1.8 lograron latencia de app nativa desde una APK normal instalada a mano, sin root. La secuencia:

1. Registrar un oyente con `ENoteSetting.setWritingInputlistener(...)` (por reflexión).
2. Habilitar la escritura.
3. Darle al sistema los bitmaps de primer plano y de fondo (`setWritingJavaBitmap` y `setWritingJavaBackgroundBitmap`) con el origen de la vista en pantalla.
4. Al bajar el lápiz: `onWritingStart()`.
5. Los puntos llegan **en el hilo del propio digitalizador**, antes que a Android. Un `ACTION_HOVER_MOVE` (7) con presión es un movimiento del trazo.
6. Se pinta el segmento nuevo en el bitmap en ese mismo hilo.
7. Se manda el rectángulo cambiado con `renderWriting(Rect)`, con margen de 12 px y en lotes de 2.
8. Al levantar: se envía lo pendiente y `onWritingEnd()`.

**Validación pública:** solo la AiPaper Mini, firmware 3.14.5 (`mp1V9`), con 61 trazos y 3 350 puntos sin errores. **La AiPaper de 10.65" no está validada por nadie**, y por eso F1 va primero.

### 4.3 Lecciones de ForestNote que aplicamos

- **Origen congelado por trazo.** Leer `getLocationOnScreen()` desde el hilo del digitalizador produjo saltos fantasma de 112 px. El origen de la vista se lee solo en el hilo de interfaz y se congela durante cada trazo.
- **Filtro de picos.** Un salto de más de 72 px se retiene un evento y se descarta si el siguiente punto regresa a menos de 24 px. No agrega retraso a los puntos normales.
- **Las pastillas y el teclado flotante se excluyen.** El sistema dibuja tinta en toda la zona registrada; un toque del lápiz sobre un botón no debe pintar. Cada pastilla visible registra su rectángulo de exclusión. Cuando el popover o la libreta cubren el plano, la entrada directa se suspende.
- **Entrada y pantalla son responsabilidades separadas.** Si la vista normal de Android y la capa de Viwoods se pelean por el mismo bitmap, la hoja parpadea o desaparece. El plano siempre se reconcilia desde un solo bitmap canónico.
- **Botón y goma del lápiz.** `TOOL_TYPE_ERASER` o el botón primario del lápiz activan el borrador mientras se presionan.
- **Ciclo de vida.** Detener en `onPause` (suelta el oyente y quita las regiones), volver a iniciar en `onResume`, y `refreshBitmap()` si la vista cambia de tamaño o se mueve.
- **Todo falla en silencio hacia el respaldo.** Si la reflexión falla tras una actualización de firmware, la app sigue funcionando con la entrada normal de Android y avisa en Ajustes.

### 4.4 Cómo encaja con Trazario

Durante el trazo se pinta una línea simple de 1 bit con grosor según la presión, como hoy hace `inkTo`. Es lo que la pantalla rápida muestra mejor. Al levantar el lápiz:

1. Reconocimiento, pegado y soldado en `:core` (menos de 30 ms).
2. Se redibuja **solo el rectángulo afectado** (el trazo nuevo y los que se pegaron) con el estilo de lápiz bonito, en modo de escala de grises (GL16). Nunca la pantalla completa.
3. La línea provisional se reemplaza en ese mismo refresco, sin parpadeo de pantalla completa.

**Modos de refresco:** FAST (4) mientras se dibuja, se arrastra un vértice o se hace pan/zoom; GL16 (3) para el plano en reposo; GC (17), que limpia los fantasmas, al encuadrar (⊡), al abrir una hoja y cada 40 trazos, nunca a mitad de un gesto.

### 4.5 Celulares y tabletas normales

- `LowLatencyCanvasView` de `androidx.graphics:graphics-core` 1.0.4: pinta el trazo en el búfer frontal, sin esperar al siguiente cuadro.
- `View.requestUnbufferedDispatch()` para recibir cada muestra del lápiz.
- `MotionEventPredictor` (`androidx.input`) solo en pantallas LCD/OLED; en tinta electrónica deja fantasmas.
- Detección al iniciar: Viwoods → búfer frontal → dibujo directo, que es el respaldo que siempre funciona.

### 4.6 Variantes y distribución

- `viwoods`: targetSdk 30 (lo exige la vía rápida: la app corre como `untrusted_app_30`). Se instala desde un archivo APK; no puede ir a Google Play. **Rafael lo aprobó.**
- `general`: targetSdk actual, sin APIs ocultas, para cualquier tableta o celular, y para Google Play si algún día se quiere.
- La CI compila las dos y publica las APK en GitHub Releases. En la Viwoods no hay `adb shell` ni logcat: se instala copiando la APK y los registros se escriben en `Download/Trazario/`.

**Licencia:** el SDK no oficial aún no declara licencia, así que no se copia su código. Escribimos nuestro propio puente por reflexión siguiendo la secuencia pública de §4.2, con ForestNote (Apache 2.0) como referencia de arquitectura. Se puede pedir al autor que publique una licencia; eso no bloquea el plan.

### 4.7 Presupuesto de rendimiento

| Operación | Meta en la Viwoods | Cómo se logra y se mide |
|---|---|---|
| Punto del lápiz → tinta en pantalla | igual que WiNote | Hilo del digitalizador; video a 240 fps |
| Soltar → plano corregido | < 30 ms de cálculo + un refresco parcial | Rectángulo afectado, sin pantalla completa |
| Tecla del teclado flotante → geometría | < 16 ms | El resto del plano en caché; solo se redibuja el trazo editado y sus pegados; refresco parcial rápido (DU) |
| Pan y zoom | sin saltos | Transformar el bitmap en caché; redibujo único al soltar |
| Abrir una hoja con 200 trazos | < 300 ms | Microbenchmarks de `:core` con `androidx.benchmark` |

### 4.8 Fase F1: prueba en la tableta

Una APK pequeña (`android/tinta-prueba/`) con un lienzo y cuatro modos: entrada directa de Viwoods, solo transporte de Viwoods con `MotionEvent`, vista previa del firmware (AutoDraw) y dibujo básico. Rafael:

1. La instala desde un archivo y anota modelo y firmware.
2. Graba con el teléfono en cámara lenta (240 fps) el mismo trazo rápido en cada modo, en WiNote y en la web actual.
3. Prueba pausar y volver, bloquear la pantalla, abrir WiNote a la vez y rotar.

Contamos cuadros entre punta y tinta en cada video. El resultado es una tabla en `docs/` y la elección del backend. Si ninguna vía rápida funciona en la AiPaper de 10.65", lo sabremos antes de construir la app y se replantea con Rafael.

## 5. Interfaz

La interfaz actual se conserva: posiciones, tamaños, iconos, textos, estados y comportamiento. Rafael pidió nivel Apple o mejor, así que los añadidos usan exactamente el mismo lenguaje: pastillas blancas con borde `#d6d6d6`, radio 14, botones de 44 dp, iconos de línea de 1.7, negro sobre blanco y nada que dependa solo del color.

### 5.1 Inventario (medidas en dp = px CSS)

| Elemento | Web | Detalle que se replica |
|---|---|---|
| Lienzo | `#cv` | Fondo blanco, rejilla de puntos `#cfcfcf` cada 1 m (5 m si z < 25), barra de escala, texto de hoja vacía en Architects Daughter |
| Pastilla historial | `#pHist` (12, 12) | ↶ ↷ de 44×44; deshabilitados en `#bcbcbc` |
| Pastilla de herramientas | `#pTop` centrada | Lápiz, Mover, Borrador · Línea, 10, 12, 15, 20, 25, 30 con muestra de achurado |
| Pastilla documento | `#pDoc` arriba a la derecha | Ajustes y Exportar |
| Pastilla zoom | `#pZoom` abajo a la derecha | − ⊡ + |
| Pastilla de selección | `#pSel` abajo al centro | "Muro 15 cm · cerrado · 4 lados", borrar, quitar selección |
| Popover de ajustes | `.pop` 340 dp, radio 18 | Corrección del trazo (0 a 100, pasos de 5), Orto, Dibujar con el dedo, Pantalla de tinta, Hoja nueva |
| Teclado flotante (Shapr3D) | `.pad` 280 dp, radio 20 | Asa arrastrable con título y ✕; pestañas Longitud/Ángulo o Cuerda/Flecha; valor de 32 dp con fondo negro cuando está "fresco"; "Queda fijo"; teclas de 50 dp con ✓ de dos filas; colocación junto a la cota sin tapar el lado |
| Aviso | `.toast` | Fondo negro, texto blanco, 2.6 s |
| Pantalla angosta | `max-width: 820px` | Historial y documento bajan a 68 dp; el popover a 124 dp |

Comportamientos que se replican: toque de menos de 7 px selecciona o deselecciona; tocar una cota abre el teclado; el primer dígito reemplaza el valor; ✓ o Enter confirma; ✕ o Esc cancela; tocar el lienzo con el teclado abierto confirma; los botones de grosor cambian el lado en edición o todo el trazo seleccionado; Hoja nueva se puede deshacer; un dedo mueve y dos hacen zoom salvo con "Dibujar con el dedo"; teclado físico; y el teclado del sistema nunca aparece.

### 5.2 Cómo se garantiza que es igual

- **Maquetación medida:** `tools/grabar_ui.py` abre la web en varios tamaños (1100×820, angosto de 800, y los de la AiPaper medidos en F1) y en cada estado. Guarda la caja de cada control en `testdata/ui/*.json`, y una prueba de Compose verifica cada caja con ±1 dp.
- **Iconos:** cada `VectorDrawable` se compara con su SVG de origen.
- **Textos:** salen de `index.html` a `strings.xml` con la misma herramienta.
- **Capturas lado a lado:** web (Playwright) y Android (Roborazzi) en un informe HTML para revisión humana en cada PR que toque la interfaz.

### 5.3 Añadidos (mismo estilo)

**Libreta de inicio.** Es la pantalla al abrir la app:

- **Libretas** como portadas en cuadrícula, una por obra (por ejemplo "Casa Roma 42"), con nombre, fecha y número de hojas.
- Dentro de una libreta, sus **hojas** (planta baja, planta alta, azotea…) en miniatura, dibujadas con el mismo trazo de lápiz.
- "+ Nueva libreta" y "+ Nueva hoja". Mantener presionado abre un menú con Renombrar, Duplicar, Exportar (DXF o DWG, una hoja o la libreta completa) y Borrar.
- **Papelera de 30 días:** nada se pierde por un toque equivocado.
- En el plano, un botón nuevo en la pastilla de historial, a la izquierda de ↶, con el icono de libreta: vuelve a la libreta. El autoguardado ocurre en cada cambio, como hoy.
- Las hojas también resuelven la idea de varios niveles (HANDOFF §10, #8).

**Línea de referencia del muro** (§6.3). Tres botones con icono, en la pastilla de herramientas después de los grosores: un corte de muro con la línea en la cara interior, en el eje o en la cara exterior. Funcionan igual que los grosores: aplican al trazo nuevo, al lado en edición o al trazo seleccionado. En trazos abiertos, la pastilla de selección agrega "⇄ Cambiar cara".

**Teclado flotante:** se agrega una fila "Ajuste: Vértice · Escuadra" debajo de "Queda fijo" (§6.1). Mismo control segmentado pequeño.

**Ajustes:** fila "Tinta más rápida de Viwoods (recomendado)", solo en la variante `viwoods`. El consejo de "Pantalla de tinta" se actualiza, porque ya no aplica lo de Chrome.

### 5.4 Celulares y tabletas normales

- **Tableta (≥ 820 dp):** igual que hoy.
- **Angosta (600 a 820 dp):** la variante actual de la web.
- **Celular (< 600 dp):** las 13 opciones de la pastilla de herramientas no caben en 360 dp. Quedan Lápiz, Mover, Borrador y un botón con el grosor y la referencia actuales, que abre un popover con las opciones de muro, en el mismo estilo de Ajustes. Si la cota está muy abajo, el teclado flotante se ancla abajo de la pantalla y el plano se desplaza para que el lado quede visible.
- **Sin lápiz:** si Android no reporta un lápiz, "Dibujar con el dedo" arranca encendido y el pan pasa a dos dedos.
- Todo objetivo táctil sigue siendo de al menos 44 dp.

### 5.5 Detalles visuales que se corrigen (sin cambiar el diseño)

Están en tu captura del 8 de diciembre:

- Las cotas verticales se leen en direcciones distintas según hacia dónde se dibujó el lado ("4.20" y "2.40" en tu captura). Todas se leerán de abajo hacia arriba, como en un plano (#25).
- El área (26.51 m²) cae encima del muro curvo: hoy se coloca en el promedio de los puntos del contorno, y el arco tiene muchos más puntos. Se colocará en el punto del interior más alejado de cualquier muro (#4 y #26).
- El fondo blanco de una cota puede tapar líneas de otros trazos. La cota se desplaza si choca con otra o con un muro ajeno (#30).

### 5.6 Icono de la app

Fuente en `diseno/icono/` (SVG). Mismo lenguaje que la interfaz: negro sobre papel blanco, un cuarto dibujado con el trazo de lápiz recto, un muro con achurado y una cota. Se exporta como icono adaptable de Android (fondo, primer plano y versión monocromática para los iconos temáticos de Android 13) y se revisa en tamaño pequeño en la pantalla de tinta.

## 6. Funciones nuevas y cambios de lógica

### 6.1 Cambiar una medida: solo se mueve lo afectado

**Lo que pasa hoy (lo reproduje en la web):**

- En el cuarto de ejemplo, al cambiar el lado de abajo a 5.00 con "Queda fijo: Inicio", **el lado de arriba también pasa de 6.00 a 5.00** y pierde las negritas, aunque estaba confirmado. Es el "lado paralelo" que reportas (#29).
- "Queda fijo" se recuerda de una edición a otra sin avisar. Y si fijas el "Final" de un muro pegado en T, **el extremo pegado se despega**: en la prueba, la línea pegada al muro de abajo lo atravesó (de y = 4.20 a 5.30) y perdió su unión (#28).

**Lo nuevo: la medida manda.** Es como trabaja un levantamiento real: las medidas tomadas con el flexómetro son la verdad, y la forma se adapta a ellas.

- **Ajuste "Vértice" (por defecto).** Al cambiar un lado, el vértice fijo no se mueve y el otro extremo se desliza sobre la dirección del lado. Solo cambia lo que toca ese vértice:
  - si el lado siguiente no está confirmado ("~"), absorbe el cambio y cambia su medida o su ángulo;
  - si está confirmado, conserva su medida y el cambio pasa al siguiente lado "~";
  - si todo está confirmado, se busca la forma con todas las medidas exactas que mueva lo menos posible los vértices. Un rectángulo de 6 × 4.20 al que le pones 7.50 arriba se vuelve un trapecio de 7.50 arriba y 6.00 abajo, porque eso es lo que dicen las medidas.
  - Las medidas confirmadas **nunca** cambian solas.
- **Ajuste "Escuadra".** Conserva los ángulos (el comportamiento de hoy, que es correcto cuando sabes que el cuarto es a escuadra), pero tampoco toca las medidas confirmadas: solo ajusta lados "~". Si no hay forma, avisa con "No cierra con esa medida" y no cambia nada.
- **Ancla inteligente.** Si un extremo está pegado (T o vértice), ese extremo es el fijo automáticamente y la otra opción aparece deshabilitada con la etiqueta "pegado". Sin uniones, "Queda fijo" arranca en Inicio en cada edición. El rombo negro del ancla sigue indicando cuál es.
- **Muro entre dos muros** (ambos extremos pegados): su medida la dan los muros que une. Al tocar su cota aparece "Va de muro a muro: cambia la medida del cuarto" y no se edita.

**Cómo se calcula.** Es un solver de restricciones pequeño y determinista. Las incógnitas son los vértices. Las restricciones exactas son las medidas confirmadas, la medida y dirección del lado editado, el vértice fijo y las uniones. El objetivo es mover los vértices lo mínimo (en "Escuadra", además, no cambiar ángulos). Se resuelve con Gauss-Newton amortiguado y multiplicadores de Lagrange, con un número fijo de iteraciones para que la web y Kotlin den lo mismo. La misma maquinaria permite después las **diagonales de comprobación** (HANDOFF §10, #3), que son el método profesional para fijar ángulos en obra: una diagonal es solo una restricción más.

**Pruebas:** vectores con rectángulos, L, cuartos con arco, todos confirmados, ninguno, mezclas y muros en T. Invariantes: ninguna medida confirmada cambia; el vértice fijo no se mueve; ningún extremo pegado se despega.

### 6.2 Borrar por partes

- **Tocar un lado con el borrador borra solo ese pedazo**: el tramo entre los dos cruces más cercanos con otros muros o líneas. Si no hay cruces, el lado completo. Es como "Recortar" en AutoCAD o "Dividir" en ArchiCAD.
- **El polígono sigue enlazado:**
  - en un cuarto cerrado, el resto queda como **un solo trazo abierto**, con todas sus esquinas y uniones;
  - si el pedazo está en medio de un trazo abierto, quedan dos trazos;
  - si se borra el tramo de en medio de un lado, el lado se parte en dos y los extremos nuevos quedan exactos sobre la línea original.
- Un trazo nuevo que conecte los dos extremos sueltos se suelda y vuelve a cerrar el cuarto (`weld`), con las medidas intactas.
- Las uniones en T que estaban sobre el pedazo borrado se sueltan y el trazo queda donde estaba. Las demás se recalculan.
- **Arrastrar el borrador** borra cada pedazo que cruza, en un solo paso de deshacer.
- **Borrar un trazo completo:** doble toque con el borrador, o el botón de basura de la pastilla de selección, como hoy.

**Pruebas:** vectores con cada caso (lado de cerrado, de abierto, en medio, entre cruces, con T encima, con arco) e invariantes: lo que no se tocó conserva sus coordenadas exactas, medidas y confirmaciones.

### 6.3 Línea de referencia del muro: interior, eje o exterior

Como en ArchiCAD, la línea que dibujas y cuyas medidas escribes puede ser la cara interior del muro, su eje o la cara exterior. Como los levantamientos normalmente se miden por dentro, **por defecto es Interior**. Se puede combinar por lado.

- **Cuarto cerrado:** "interior" es hacia adentro del polígono. Con Interior, el muro crece hacia afuera y **las cotas y el área son las medidas interiores**, que es lo que mediste. Con Exterior, el muro crece hacia adentro.
- **Trazo abierto:** el lado se deduce de hacia dónde gira el trazo (una L o una U gira hacia su interior). En una línea recta suelta no hay forma de saberlo, así que se usa Eje hasta que el trazo se suelde a un cuarto o lo cambies con "⇄ Cambiar cara".
- **Al soldar** varios trazos en un cuarto, la referencia se resuelve con la orientación del polígono cerrado: lo que era "interior" queda adentro.
- **Muros en T:** el muro que llega se recorta contra la cara real del anfitrión, esté donde esté su línea de referencia.
- **DXF y DWG:** las caras de cada muro en MUROS, el eje real (centro del muro) en EJES y las cotas sobre la línea de referencia en COTAS.
- **Datos viejos:** los planos guardados sin este campo se leen como Eje, así que se ven exactamente igual que hoy.

### 6.4 Exportación nativa a DWG

**Lo que encontré:**

| Opción | Costo | Ventajas | Problemas |
|---|---|---|---|
| **Escritor DWG propio en Kotlin (formato R2000 / AC1015)** | gratis | Sin licencias; total control; R2000 lo abre cualquier AutoCAD desde el 2000 | Más trabajo: el DWG es binario a nivel de bits. Nuestro conjunto de entidades es pequeño (capas, polilíneas con arcos, líneas, textos, cotas alineadas y bloques) |
| ODA Drawings SDK (el estándar de la industria, base de BricsCAD y otros) | US$3 000 el primer año, US$2 250 cada renovación (membresía Commercial, hasta 100 copias) | Cualquier versión de DWG; muy probado; tiene Android | Costo anual; SDK de C++ pesado |
| LibreDWG (GNU) compilado para Android | gratis | Escribe R2000 bien; otras apps de topografía lo usan en producción | Licencia GPLv3: obliga a que toda la app sea GPL y a dar el código a quien la reciba |

**Recomendación: escritor propio R2000**, basado en la especificación abierta del formato DWG que publica la ODA. Encaja con el resto del plan porque se verifica sin depender de nadie:

- Cada DWG que produce `:core` se lee en la CI con dos lectores independientes: LibreDWG `dwgread` (solo como herramienta de prueba, sin enlazarlo a la app) y el convertidor gratuito de la ODA, convirtiéndolo a DXF.
- El DXF resultante se compara con nuestro DXF: mismas entidades, capas y coordenadas.
- Antes de 1.0, se abre en AutoCAD real (y en BricsCAD si está a la mano).

**Rafael eligió el escritor propio** (8 de diciembre). Si en F5 resultara demasiado frágil, el respaldo es el ODA SDK, previa consulta.

**Cómo quedó (8 de diciembre):** `EscritorDwg` en `:core` convierte el mismo DXF que exporta la app en un DWG R2000 (polilíneas como LWPOLYLINE, cotas alineadas reales con su bloque `*D`, unidades en metros). Compilar LibreDWG aquí no fue posible, así que la verificación es propia:

- `tools/leer_dwg.py`: lector independiente del escritor, escrito a partir de la especificación. Revisa CRC de cada sección y objeto, que cada objeto consuma exactamente sus bits, el mapa de objetos, y que cada handle apunte a un objeto del tipo correcto (cadenas de entidades, capas, bloques, diccionarios, layouts). Lee sin errores los DWG 2000 guardados por AutoCAD de las muestras de LibreDWG.
- `tools/comparar_dwg_dxf.py`: compara entidad por entidad el DWG con el DXF del que salió (ezdxf).
- El cargador DWG de ezdxf revisa además el CRC del encabezado y de las variables.
- Rafael abrió el DWG de prueba en su AutoCAD sin que pidiera reparar (8 de diciembre); desde entonces `EscritorDwg.LISTO = true` y la app ofrece DWG.

### 6.5 Cambios al formato de datos

Se agrega, convirtiendo en `norm()` sin romper lo guardado:

- `ref` por lado: `"i"` interior, `"c"` eje, `"e"` exterior. Si falta, es `"c"`.
- `o` por lado (calculado): −1, 0 o +1, hacia qué lado de la línea crece el muro.
- Una libreta es una carpeta con un `libreta.json` (nombre, fechas, orden de hojas) y un `hoja-<id>.json` por hoja, en el formato de hoy más el historial de deshacer (bug #12).
- Escritura atómica (archivo temporal y renombrado) en cada cambio.
- Importar desde la web: si Rafael tiene planos en la web que quiera conservar, se agrega a la web la opción "Copiar hoja (JSON)" y la libreta la importa.

## 7. Verificación de paridad

### 7.1 Vectores de oro (`testdata/`)

`tools/gen_vectores.mjs` importa `web/src/core/` con Node y escribe archivos JSON con entrada y salida esperada. Las pruebas Kotlin leen los mismos archivos. La CI regenera los vectores y **falla si difieren de los versionados**.

| Carpeta | Qué cubre | Casos iniciales |
|---|---|---|
| `geometria/` | `arcInfo`, `segPts`, `nearOnSeg`, `offsetPoly` (cada grosor y referencia), `areaOf`, `inPoly`, `reversed`, `endDir`, `angOf` | ~300 |
| `reconocimiento/` | los trazos de `smoke_test.py`, rectángulos, L, U, círculos, arcos, zigzag, puntos repetidos, en k = 0, 25, 50, 75 y 100, con y sin Orto, a tres zooms | ~600 |
| `solver/` | `setLen` y `setAng` actuales; en F4, el solver nuevo en Vértice y Escuadra | ~400 |
| `uniones/` | `snapEnds`, `weld`, `computeAtt`, `follow` en cascada | ~150 |
| `borrar/` | §6.2 | ~100 |
| `teclado/` | secuencias de teclas → texto, valor fresco y documento | ~120 |
| `dxf/`, `dwg/` | documentos completos → archivo esperado | ~40 cada uno |
| `dibujo/` | documento + vista → lista de dibujo | ~60 |
| `escenarios/` | secuencias de eventos → documento final | ~50 |
| `perfect-freehand/` | puntos + opciones → contorno | ~100 |

### 7.2 Cómo se compara

- **Exacto:** la topología (vértices, `closed`, qué lados son arco, `fixed`, `att`, `ref`), los textos (cotas, DXF) y el número de órdenes de dibujo.
- **Con tolerancia:** coordenadas de geometría y solver |Δ| ≤ 1·10⁻⁹ m; reconocimiento y dibujo |Δ| ≤ 1·10⁻⁶.

### 7.3 Casos frágiles

Una diferencia de un bit puede hacer que un punto caiga a un lado u otro de un umbral. El generador corre cada caso también con la entrada perturbada en ±1·10⁻¹² y, si la topología cambia, lo marca `"fragil": true`. En esos casos basta con que Kotlin coincida con alguno de los dos resultados de JS. Muchos frágiles indican un umbral mal puesto.

### 7.4 Prueba diferencial aleatoria e invariantes

En la CI, 10 000 casos con semillas fijas (trazos con ruido de mano, ediciones, borrados, soldados, Ts) se corren en JS y en Kotlin y se comparan. Además se comprueba en los dos lados:

- todo polígono cerrado cierra (residuo < 1·10⁻⁹ m);
- ninguna medida confirmada cambia sin que el usuario la edite;
- ningún extremo pegado se despega al editar;
- no hay `NaN` ni infinitos;
- toda cara de muro curvo está a R ± grosor del centro (bug #18);
- todo DXF abre en ezdxf y todo DWG en los dos lectores, con 0 errores.

**Fuerza de las pruebas:** StrykerJS (pruebas de mutación) sobre `web/src/core/` con los mismos vectores, meta ≥ 80 % de mutantes detectados. Cobertura de `:core` con Kover ≥ 95 %.

### 7.5 Paridad visual del plano: lista de dibujo

- **En la web:** `render()` corre con un contexto 2D de grabación que anota cada llamada (`moveTo`, `lineTo`, `quadraticCurveTo`, `arc`, `fill`, `stroke`, `fillText`, estilos…) con sus números. No hay que reescribir `render`.
- **En Kotlin:** `Plano.kt` dibuja sobre la interfaz `Lienzo`; en la app es un `Canvas`, en pruebas es un grabador.
- Se comparan las dos grabaciones orden por orden: temblor con semilla, presión simulada, sobrepaso de esquinas, achurado, uniones en T, cotas, área, selección y ancla.
- El ancho de texto se acepta con 1 px de tolerancia (misma fuente empaquetada en ambos lados).
- Además, se rasteriza cada escena en los dos lados y se compara con SSIM ≥ 0.98.

### 7.6 Escenarios de uso

Secuencias de eventos (lápiz baja, se mueve, sube; dedo; teclas; botones) con estado inicial y final esperado. Corren en la web con Playwright, en `:core` con la máquina de estados, y una parte en emulador con `MotionEvent` reales. Mínimos: los cuatro bloques de `smoke_test.py`; toque contra trazo; teclado completo; deshacer y rehacer de cada acción (101 pasos); borrador; pan, pellizco y zoom; palma; dibujar con el dedo; arrastre de vértice; hoja nueva; y, desde F4, el ancla con uniones, Vértice contra Escuadra, borrar por partes y referencias.

### 7.7 Integración continua (GitHub Actions)

En cada PR:

1. `smoke_test.py` contra `web/index.html` y `web/dist/trazo-standalone.html`.
2. `gen_vectores.mjs` y diferencia contra `testdata/`.
3. `./gradlew :core:test` (vectores, aleatorios, invariantes) y Kover.
4. Pruebas de Compose, Roborazzi y maquetación contra `testdata/ui/`.
5. Escenarios en emulador.
6. `check_dxf.py` y `check_dwg.py` sobre lo que produce Kotlin.
7. Compilar las APK `viwoods` y `general`.

Semanalmente: StrykerJS y la prueba aleatoria ampliada a 100 000 casos.

### 7.8 En la Viwoods (manual)

Lista por versión en `docs/verificacion-dispositivo.md`: tinta con cada herramienta y grosor, latencia contra WiNote, fantasma tras 50 trazos, pausar y volver, batería tras una hora, exportar y abrir DXF y DWG en AutoCAD, y un levantamiento real de punta a punta.

**Trazos reales (bug #16):** la versión de prueba puede guardar cada trazo crudo (puntos en dp, presión, tiempo, vista y k). Esos trazos pasan a `testdata/trazos-reales/` con lo que Rafael quiso dibujar ("esto era un rectángulo"). Desde ahí, el reconocimiento se ajusta con tu mano en tu tableta.

## 8. Bugs: qué pasa con cada uno

Los 17 del HANDOFF, siete encontrados al revisar el código (#18 a #24) y seis más encontrados con tu captura y al reproducir lo que reportaste (#25 a #30). Todos se corrigen en la web y en Kotlin a la vez.

| # | Problema | Decisión | Cómo se corrige y se prueba |
|---|---|---|---|
| 1 | Con corrección al 0 % sale un vértice o una curva de más; **también con trazo rápido** (cuarto en D a k = 0: 5 vértices en vez de 4) | Corregir | Unir tramos vecinos si juntos se ajustan a una recta o arco. Vector: cuarto en D a k = 0 → 4 vértices y 1 curva |
| 2 | Al arrastrar un vértice, los lados siguen en negritas | Corregir | Pasan a "~" si su medida cambió más de 1 mm |
| 3 | Al soltar un vértice arrastrado no se pega ni se suelda | Corregir | `snapEnds`, `weld` y `computeAtt` al soltar |
| 4 | El área (m²) puede quedar encima de un muro | Corregir | Punto interior más lejano de cualquier muro (algoritmo polylabel) |
| 5 | Un trazo con los dos extremos pegados solo sigue al primero | Corregir | El inicio traslada, el final mueve solo el último punto |
| 6 | Unión en L con la esquina de un cuarto: el DXF no la recorta | Corregir | Huecos también en uniones de vértice |
| 7 | No hay hueco en T si el anfitrión es un arco | Corregir | Hueco por ángulo y bulge recalculado |
| 8 | Al soldar queda un vértice de más en la junta colineal | Corregir | `mergeCollinear` en la junta |
| 9 | El recorte de ganchos puede quitar un remate legítimo | Corregir | Un gancho exige un regreso brusco (> 120°) |
| 10 | Editar el ángulo puede pasar varias medidas a "~" | Corregir | Lo resuelve el solver nuevo (§6.1) |
| 11 | El borrador borra el trazo completo | **Corregir (pedido de Rafael)** | Borrar por partes (§6.2) |
| 12 | Un solo documento; el deshacer no persiste | Corregir | Libreta (§5.3) e historial en cada hoja |
| 13 | Letra y perfect-freehand desde CDN | Corregir | Empaquetados |
| 14 | `window.__trazo` en producción | Web: solo con `?debug` | |
| 15 | Cotas DXF no asociativas; arcos como TEXT; sin `$INSUNITS` | Se conserva en DXF R12 | El DWG R2000 sí lleva unidades en metros |
| 16 | Parámetros ajustados con trazos sintéticos | Corregir en F6 | Trazos reales (§7.8) |
| 17 | Retraso de tinta en Chrome | Motivo de la migración | §4 |
| 18 | La cara de un muro curvo sale con un arco equivocado. En el plano de ejemplo, el centro se desplaza 11 cm y la flecha 1 cm, en el DXF y en pantalla (medido) | Corregir | Bulge de cada cara recalculado con el ángulo real desde el centro |
| 19 | El respaldo "estirar" de `setLen` ignora el ancla | Corregir | Lo reemplaza el solver nuevo |
| 20 | `setAng` en un cerrado que no cierra no avisa | Corregir | Aviso "No cierra con esa medida" |
| 21 | Tocar una cota borra la pila de rehacer | Corregir | Guardar el paso con el primer cambio real |
| 22 | Si un extremo toca dos trazos, el anfitrión depende del orden de la lista, que cambia al soldar | Corregir | Preferencia: vértice, luego muro más grueso, luego id menor |
| 23 | `norm()` no valida datos corruptos | Corregir | Lector que valida y repara |
| 24 | Una presión 0 se toma como 0.5 | Se conserva | Solo afecta a la tinta provisional |
| 25 | Las cotas verticales se leen en direcciones distintas según el sentido del trazo (en tu captura) | Corregir | Siempre de abajo hacia arriba |
| 26 | El área se coloca en el promedio de los puntos del contorno, cargado hacia los arcos (en tu captura) | Corregir | Junto con el #4 |
| 27 | Líneas a mano un poco combadas se vuelven arcos (en tu captura, "⌒1.09 R2.86") | Corregir | Un arco exige más evidencia: flecha mayor y curvatura constante. Se ajusta con tus trazos reales |
| 28 | "Queda fijo" se recuerda sin avisar, y fijar el extremo libre despega el extremo pegado (reproducido) | Corregir | Ancla inteligente (§6.1) |
| 29 | Cambiar un lado cambia el lado paralelo confirmado (reproducido) | Corregir | Solver nuevo (§6.1) |
| 30 | El fondo blanco de una cota puede tapar otras líneas | Corregir | Las cotas se desplazan si chocan |

**Regla para F4:** cada corrección va en `web/src/core/` y en `:core` en el mismo PR, con un vector que falla antes y pasa después.

## 9. Fases en detalle

**F0 · La web como oráculo**
1. Mover la lógica pura de `app.js` a `web/src/core/*.js`, sin cambio visible.
2. Empaquetar Architects Daughter y perfect-freehand. Regenerar `dist/trazo-standalone.html`.
3. Contexto de grabación para `render()` y `tools/gen_vectores.mjs`.
4. `tools/grabar_ui.py`.
5. GitHub Actions con prueba de humo y diferencia de vectores.

Salida: la prueba de humo pasa 21/21, como hoy (verificado el 8 de diciembre en Chromium).

**F1 · Tinta en la Viwoods** (en paralelo a F0): §4.8.

**F2 · `:core` en Kotlin:** esqueleto, `Js.kt`, y el port en este orden, cada parte en verde antes de seguir: geometría → solver → uniones → reconocimiento → DXF → perfect-freehand → dibujo → teclado → entrada → historial. Salida: 100 % de vectores y 0 diferencias en 10 000 casos.

**F3 · App:** `PlanoView`, interfaz Compose según §5, `:tinta` con el backend de F1, libreta, diseño para celular, icono y escenarios en emulador. Primera APK para Rafael.

**F4 · Lógica nueva y bugs:** solver "la medida manda" y ancla inteligente (#28, #29, #10, #19), borrar por partes (#11), línea de referencia, y luego #2, #4/#26, #18, #25, #27, #5, #3, #1, #9, #8, #6, #7, #20 a #23 y #30.

**F5 · DWG y archivos:** escritor R2000 con sus validadores, exportar con el diálogo de Android (guardar o compartir), papelera e importación desde la web.

**F6 · Campo:** levantamiento real con la lista de §7.8, trazos grabados, ajuste final y versión 1.0.

## 10. Decisiones

**Ya tomadas por Rafael (8 de diciembre):**

- Instalar desde un archivo APK y no desde Google Play.
- Borrar por partes, sin romper el polígono.
- Línea de referencia interior, eje o exterior, por defecto interior.
- Al cambiar una medida, que solo se adapte lo afectado o una opción profesional: "la medida manda" (§6.1).
- Libreta de inicio.
- Celulares y tabletas normales, súper optimizada para Viwoods.
- Conservar la interfaz, el teclado tipo Shapr3D y el trazo de lápiz recto.
- El área se mide sobre la línea de referencia; con referencia interior es el área interior.
- Icono de la app en el mismo estilo.
- **DWG:** escritor propio R2000 en Kotlin, gratuito (§6.4). El ODA SDK queda solo como respaldo si en F5 el escritor propio resultara frágil.

No quedan decisiones abiertas para empezar F0 y F1.

## 11. Riesgos

| Riesgo | Efecto | Mitigación |
|---|---|---|
| La vía rápida no funciona en la AiPaper de 10.65" o cambia con el firmware | Sin tinta de app nativa | F1 antes que nada; respaldo automático; interruptor en Ajustes; registro a archivo |
| Diferencias numéricas JS/JVM | Resultados distintos en casos límite | Tolerancias, casos frágiles, trampas de §3.5 |
| El escritor DWG propio produce archivos que AutoCAD "repara" | DWG poco confiable | Dos lectores independientes en CI, AutoCAD antes de 1.0, ODA SDK como respaldo |
| El solver nuevo sorprende en casos raros | Formas inesperadas | Ajuste "Escuadra" disponible, invariantes, vectores, aviso cuando no hay solución |
| La interfaz "casi igual" se cuela | No reconoces tu app | Maquetación medida a ±1 dp, iconos del mismo SVG, informe lado a lado |
| Sin `adb` ni logcat en la Viwoods | Depurar en la tableta es lento | Registros a archivo; casi toda la lógica se prueba en la computadora |

## 12. Fuentes

- SDK no oficial de tinta Viwoods: https://github.com/jdkruzr/vw_ink_sdk_unofficial
- ForestNote, app Kotlin con backends Viwoods, Boox y genérico (Apache 2.0); investigación de agosto de 2026 en `docs/research/viwoods-native-ink-2026-08.md` y `winote-pen-rendering.md`: https://github.com/jdkruzr/ForestNote
- Notas de ingeniería inversa (modos de refresco, AutoDraw T1000): https://github.com/jdkruzr/ViwoodsAppDev
- Guía original de `ENoteSetting`: https://gist.github.com/jdkruzr/47b6af0eacc34f81ec0ed43ee39a1dd4
- androidx.graphics (búfer frontal, `LowLatencyCanvasView`): https://developer.android.com/jetpack/androidx/releases/graphics
- Membresía ODA y precios: https://www.opendesign.com/oda-membership
- Especificación abierta del formato DWG (ODA): https://opendesign.com/files/guestdownloads/OpenDesign_Specification_for_.dwg_files.pdf
- LibreDWG (escritura R2000, GPLv3): https://www.gnu.org/software/libredwg/manual/LibreDWG.html
- LibreDWG en producción para DWG R2000 (GoSurvey #600): https://github.com/chetjones003/GoSurvey/issues/600
- perfect-freehand (MIT): https://github.com/steveruizok/perfect-freehand
