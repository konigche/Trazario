# Trazario · Traspaso del proyecto

> Estado al 8 de diciembre de 2026. Viene de una sesión de diseño y prototipado en Claude (chat).
> El prototipo web se llama **Trazo**; el repo y el producto final, **Trazario**.
> Prototipo publicado (público): https://claude.ai/artifact/1kuw3iq68FUPAGmHPHFZ8q
>
> **Este archivo describe el prototipo web y ya no es el estado actual.** La app Android va en 2.5: para continuar lee
> primero `CLAUDE.md` (regla obligatoria de documentar), `docs/BITACORA.md` y `docs/SIGUIENTES_PASOS.md`.

---

## 1. Objetivo

Una app **sencilla y funcional para hacer levantamientos arquitectónicos** en campo, pensada sobre todo para la tableta de tinta electrónica **Viwoods AiPaper** (Android 13, lápiz con presión).

La idea central: **se ve como un dibujo a mano, pero funciona como un CAD.**

- Se dibuja a mano alzada con el lápiz.
- Al soltar, el trazo se corrige a un polígono de rectas y curvas.
- Aparecen las cotas, y al escribir la medida real la línea se corrige mientras tecleas.
- Los muros tienen grosores distintos (10, 12, 15, 20, 25, 30 cm).
- Al final se exporta a CAD: hoy DXF, y en el futuro DWG a partir de él.

Lo que **no** queremos: que se vea como un CAD (líneas perfectas y frías). La geometría es exacta por dentro; solo la forma de pintarla imita la mano.

## 2. Usuarios

- **Principal:** arquitecto o arquitecta que hace levantamientos de inmuebles existentes: va a la obra, recorre los espacios, dibuja el croquis y anota medidas tomadas con flexómetro o distanciómetro.
- **Dispositivo:** Viwoods AiPaper (10.65", Carta 1300, 2560×1920) o AiPaper Mini (8.2"). Tinta electrónica en blanco y negro, sin retroiluminación, con lápiz. También debe funcionar en cualquier tablet o navegador.
- **Contexto de uso:** de pie, en obra, con una mano ocupada. Necesita botones grandes, cero animaciones, alto contraste y nada que tape el dibujo.
- **Entrega:** el plano termina en AutoCAD u otro CAD; el DXF es el puente.

## 3. Funciones decididas

### Ya implementadas en la webapp
| Función | Detalle |
|---|---|
| Trazo a mano alzada | Lápiz con presión (Pointer Events). El dedo mueve y hace zoom, salvo que se active "Dibujar con el dedo". Rechazo de palma: mientras dibuja el lápiz, se ignora el toque. |
| Reconocimiento de forma | Esquinas (ShortStraw), rectas y curvas tangentes, cierre automático, círculos, quitar ganchos al apoyar o levantar el lápiz, unir tramos colineales y Orto (endereza a 0° y 90°). |
| Intensidad de corrección | Deslizador de 0 a 100% ("Respeta tu mano" ↔ "Geometría limpia"). Ajusta 9 parámetros a la vez (ver §6.3). |
| Aspecto de dibujo | Cada lado se pinta con perfect-freehand: un ligero temblor con semilla fija (no cambia al redibujar), presión simulada, sobrepaso en esquinas y achurado en los muros. Cotas con letra Architects Daughter. |
| Cotas | Cada lado muestra su medida. Las confirmadas salen en negritas y las estimadas con "~". Los arcos muestran ⌒ cuerda y R radio. Los cuartos cerrados muestran el área en m². |
| Teclado flotante | Aparece al tocar una cota, sin usar el teclado del sistema. Pestañas Longitud/Ángulo (o Cuerda/Flecha en arcos), control "Queda fijo: Inicio/Final", botón recta↔curva, ± y retroceso. Se puede arrastrar. Se coloca junto a la cota sin tapar el lado; si no cabe, desplaza el plano. Acepta teclado físico (números, Enter, Esc). |
| Corrección en vivo | Cada tecla recalcula la geometría desde un estado base, así que no se acumulan errores. |
| Solver con ancla | En un polígono cerrado conserva los ángulos y las medidas confirmadas, y ajusta solo los lados "~" con el ajuste mínimo (§6.4). El vértice elegido queda fijo. |
| Grosor por lado | Cada lado tiene su grosor. Con el teclado abierto, los botones de grosor cambian solo ese lado; con un trazo seleccionado, todos sus lados. |
| Soldar trazos | Si un trazo termina en el extremo de otro trazo abierto, se unen en un solo polígono; si se cierra el contorno, queda cerrado. |
| Muros en T | Un trazo que termina sobre un lado de otro queda pegado. Cuando el anfitrión se mueve, lo sigue (se proyecta sobre él). En pantalla se abre la cara del muro anfitrión. |
| Pegado a vértice | Un trazo que sale de una esquina sigue a esa esquina. |
| Selección y edición | Tocar un trazo lo selecciona, y al tocarlo otra vez se deselecciona. Los vértices del trazo seleccionado se arrastran. Al terminar un trazo nuevo **no** se selecciona (feedback del usuario). |
| Borrador | Borra el trazo completo que tocas o arrastras. |
| Deshacer/Rehacer | Hasta 100 pasos (en memoria). |
| Guardado | Automático en localStorage. |
| Exportar DXF | R12 (AC1009). 1 unidad = 1 metro. Capas MUROS, EJES, LINEAS y COTAS. Arcos con bulge nativo. Cotas como DIMENSION alineadas reales con su bloque. Las uniones en T se limpian: hueco en la cara del anfitrión y recorte del muro que llega. |
| Interfaz | Pastillas flotantes estilo Apple con iconos SVG propios, en blanco y negro para tinta electrónica. Ajustes en un popover. |

### Pedidas o decididas, aún no implementadas
- **App Android nativa en Kotlin** con la capa de tinta rápida de la Viwoods (§9). Es la prioridad para quitar el retraso.
- **Exportar DWG.** Decisión: generar DXF y convertir a DWG (ODA File Converter en escritorio, o "Guardar como" en AutoCAD). LibreDWG solo escribe DWG hasta r2000 y es GPL.

## 4. Flujo de pantallas

Es una sola pantalla: el lienzo infinito ocupa todo y las herramientas flotan encima.

```
┌───────────────────────────────────────────────────────────────┐
│ [↶][↷]      [✎][✋][⌫] │ Línea 10 12 15 20 25 30 │     [⚙][⇪] │  ← pastillas flotantes
│                                                               │
│                         LIENZO                                │
│        (puntos cada 1 m o 5 m, según el zoom)                 │
│                                                               │
│   ┌──────────────┐                                            │
│   │ teclado      │  ← aparece al tocar una cota, junto a ella │
│   │ flotante     │                                            │
│   └──────────────┘                                            │
│ ━━━ 1 m          [Muro 15 cm · cerrado · 4 lados 🗑 ✕]  [− ⊡ +]│
└───────────────────────────────────────────────────────────────┘
```

1. **Dibujar:** con la herramienta Lápiz, se apoya el lápiz y se traza. Durante el trazo solo se pinta el segmento nuevo, sin redibujar el plano. Al soltar: reconocimiento, pegado de extremos, soldado y redibujado.
2. **Tocar** (movimiento menor a 7 px): selecciona el trazo y aparece la pastilla inferior para borrarlo o quitar la selección. Sobre una cota, abre el teclado.
3. **Corregir medida:** al tocar una cota se abre el teclado. El primer dígito reemplaza el valor, que se aplica en vivo; ✓ o Enter confirma, y ✕ o Esc cancela y restaura. Tocar el lienzo con el teclado abierto equivale a confirmar.
4. **Ajustes (⚙):** corrección del trazo, Orto, dibujar con el dedo, consejo para pantalla de tinta y Hoja nueva (se puede deshacer).
5. **Exportar (⇪):** genera el DXF. En claude.ai usa la capacidad `downloads` del artefacto; fuera de ahí, `<a download>`; si todo falla, copia el DXF al portapapeles.
6. **Navegar:** un dedo arrastra, dos dedos hacen zoom, también rueda o botón derecho/central en escritorio; además están los botones − ⊡ +.

## 5. Modelo de datos

Coordenadas en **metros**, con el **eje Y hacia abajo** (como la pantalla). Al exportar a DXF se invierte Y; el signo del bulge **no** cambia (está verificado, ver §6.1).

```jsonc
// localStorage["trazo-levantamiento-v1"]
{
  "nextId": 4,
  "shapes": [
    {
      "id": 1,                       // entero único
      "closed": true,                // polígono cerrado o polilínea abierta
      "pts":   [{"x":0,"y":0}, {"x":6,"y":0}, {"x":6,"y":4.2}, {"x":0,"y":4.2}],
      "bulge": [0, -0.22, 0, 0],     // uno por lado: tan(θ/4), como LWPOLYLINE de DXF; 0 = recta
      "ths":   [0.15, 0.15, 0.15, 0.15], // grosor de muro por lado, en metros; 0 = línea simple
      "fixed": [true, true, true, true], // medida confirmada por el usuario (negritas) o estimada (~)
      "seed":  7,                    // semilla del temblor del trazo (estable entre redibujos)
      "att":   []                    // uniones calculadas (ver abajo); se recalculan en cada cambio estructural
    }
  ]
}
// Número de lados = closed ? pts.length : pts.length - 1. Lado i va de pts[i] a pts[(i+1) % n].
// att (solo en trazos abiertos), una por extremo:
//   {end:0|1, host:id, seg:j, t:0..1}   extremo sobre el lado j del trazo "host" (unión en T)
//   {end:0|1, host:id, v:k}             extremo sobre el vértice k del host
// localStorage["trazo-prefs-v1"] = {k:50, orto:true, finger:false, anc:"a"|"b"}
```

Migración: los datos viejos con `th` (grosor único por trazo) se convierten a `ths` en `norm()`.

## 6. Decisiones técnicas y por qué

### 6.1 Geometría
- **Arcos como bulge** (tan(θ/4) por lado), igual que LWPOLYLINE/POLYLINE de DXF. Así la exportación es directa y un lado puede ser recta o arco con un solo número. Convención interna: con bulge > 0, el arco se abre hacia la normal izquierda (−dy, dx) del lado, en coordenadas Y-abajo. Al invertir Y para el DXF, eso equivale al bulge positivo (antihorario) de DXF, así que **no se niega**.
- **Metros como unidad interna**, para que el DXF salga 1:1.
- **Offsets de muro** por lado con grosor propio. Las uniones se resuelven intersectando las tangentes; si la intersección cae lejos (> 4× el semigrosor), se usa el punto medio. Los arcos se desfasan como arcos concéntricos con el mismo bulge.

### 6.2 Dibujo y rendimiento (tinta electrónica)
- **Canvas en dos capas:** `buf` (fuera de pantalla) guarda el plano completo, y el canvas visible usa `{desynchronized:true, alpha:false}` (modo de baja latencia de Chrome).
- **Durante el trazo** solo se pinta el segmento nuevo con `lineTo` directo en el canvas visible, sin perfect-freehand y sin redibujar el plano. Se usa `pointerrawupdate` cuando existe, más `getCoalescedEvents()`.
- **Durante pan o zoom** se transforma la imagen ya pintada (`blit`), y se redibuja el plano una vez a los 180 ms de soltar.
- **perfect-freehand** (MIT, Steve Ruiz) se carga desde jsDelivr. Si no carga, hay un respaldo con `stroke()` simple. tldraw se descartó por su licencia: exige clave en producción y marca de agua.
- **Semilla fija por trazo**, para que el temblor sea el mismo en cada redibujo. El temblor se calcula en px de pantalla en función de la distancia en mundo: estable al hacer zoom.

### 6.3 Reconocimiento del trazo (`recognize`)
Pipeline: quitar puntos repetidos (< 1.2 px) → pasar a mundo → remuestrear a `S = L/N` → suavizar (media 1-2-1) → **esquinas con ShortStraw** (ventana w=3, umbral relativo a 2·w·S) → **dividir tramos en rectas y curvas** por el signo del giro local (`splitRuns`) → clasificar cada tramo con la sagita (recta si |h| < tol, si no bulge = h/(c/2)) → quitar ganchos (tramo inicial o final muy corto) → cierre → unir colineales → Orto.

La intensidad `k` (0..1) interpola:
| Parámetro | k = 0 | k = 1 |
|---|---|---|
| N muestras | 130 | 55 |
| umbral de esquina | 0.90 | 0.80 |
| giro mínimo de curva (τ) | 0.10 rad | 0.17 rad |
| tramo mínimo | 3 | 6 muestras |
| tolerancia de recta | 2.5% / 3 px | 7% / 7 px |
| distancia de cierre | 18 px / 4% | 34 px / 8% |
| gancho | 2% | 4.5% |
| colineal | 0.05 rad | 0.20 rad |
| Orto | 0.07 rad | 0.20 rad |

Motivo: el usuario reportó que en la Viwoods "corregía muchísimo", probablemente por dejar el lápiz quieto. Se agregaron el filtro de puntos repetidos, el suavizado, el recorte de ganchos y el deslizador.

### 6.4 Solver de medidas (`solveClosed`)
En un polígono cerrado, cada lado j tiene dirección unitaria `u_j` (fija) y longitud `l_j`. Al cambiar la longitud (o la dirección) del lado i, se busca el **cambio mínimo** en las longitudes de los lados libres que vuelve a cerrar el polígono:

```
Σ l_j·u_j = 0   →   δ = −Aᵀ(AAᵀ)⁻¹ r      (A = direcciones de los lados libres, r = residuo de cierre)
```

1. Primer intento: libres = lados **no confirmados** (`fixed=false`), excepto i.
2. Si no cierra, libres = todos excepto i; los lados que cambian pasan a "~".
3. Si tampoco, respaldo: **estirar** (mover todo lo que queda "adelante" del lado, como STRETCH).

Luego se reconstruyen los vértices caminando desde el **vértice ancla** (inicio o final del lado, según "Queda fijo"). Se conservan los ángulos: un rectángulo sigue siendo rectángulo, y al alargar el muro de arriba se alarga el de abajo. En **trazos abiertos**, la parte del lado libre se traslada rígidamente.

Motivo: el usuario pidió que "cada línea sea independiente; si se acorta, las demás se adaptan", con un punto de referencia y sin escalar desde el centro.

### 6.5 Uniones
- **Pegado al soltar** (`snapEnds`): extremos a vértices existentes (22 px); si no hay, a un punto sobre un lado (T, 17.6 px). El inicio traslada todo el trazo; el final mueve solo el último punto.
- **Soldado** (`weld`): extremo con extremo de trazos abiertos → un solo polígono (con inversión si hace falta); si los extremos coinciden, se cierra.
- **Seguimiento** (`follow`): tras editar el anfitrión, cada trazo pegado se **traslada** para que su extremo quede proyectado sobre el lado (o en el vértice). Se usa proyección, no parámetro t, para que un muro interior no se desplace cuando se alarga la pared que lo recibe. Funciona en cascada (hasta 6 niveles).
- **Limpieza en T:** en pantalla, `patchT` pinta achurado sobre la cara del anfitrión y omite la tapa del muro que llega. En el DXF, el muro que llega se recorta medio grosor del anfitrión y la cara del anfitrión se parte en polilíneas con hueco (`polyGaps`).

### 6.6 DXF
- **R12 / AC1009 con POLYLINE + VERTEX + bulge**, porque es el formato más tolerante y AutoCAD lo abre sin problema. Incluye HEADER mínimo, tablas LTYPE/LAYER/STYLE/DIMSTYLE y BLOCKS (bloques anónimos `*Dn` de cada cota).
- **Cotas DIMENSION alineadas** (70=1) con medida real, DIMRND 0.01 y DIMZIN 8. **No son asociativas:** si se mueve la geometría en AutoCAD, la cota no la sigue.
- Las cotas de arcos se exportan como TEXT (`R… C…`).
- Validado con ezdxf (0 errores). **Aún no se ha abierto en AutoCAD real.**

### 6.7 Interfaz
- Botones de 44 px como mínimo; nada depende de color o sombra para entenderse (tinta electrónica); sin animaciones salvo el interruptor (respeta `prefers-reduced-motion`).
- El teclado del sistema nunca aparece: el valor se muestra en un `<b>`, no en un `<input>`.
- Iconos propios en SVG `<symbol>` (lápiz, mano, borrador, deshacer, compartir, ajustes, etc.).

## 7. Lo que ya funciona (verificado)

Lo cubre `tools/smoke_test.py` (Playwright + ezdxf). Todo pasa en Chromium de escritorio:
- Cuarto en D (rectas + semicírculo) dibujado rápido o lento, con gancho final, reconocido como cerrado con 4 vértices y 1 curva al 50% y al 100%.
- Alargar el muro de arriba de 6 a 7.5 m: el de abajo se adapta, se conserva la escuadra y el muro en T se queda en su sitio.
- Acortar el muro izquierdo a 3 m con ancla en "Final": el vértice (0,0) queda fijo y la línea pegada al muro de abajo lo sigue.
- Tres trazos encadenados se sueldan en un cuarto cerrado; los muros nuevos en T y desde una esquina quedan pegados.
- DXF sin errores de lectura, con 5 cotas DIMENSION que miden correctamente.

**No verificado en el dispositivo real:** nada se ha probado aún en una Viwoods.

## 8. Bugs conocidos y deudas

| # | Problema | Dónde |
|---|---|---|
| 1 | Con corrección al 0% y lápiz lento con pausas, puede salir una curva de más (el test lo documenta). | `recognize` |
| 2 | Al **arrastrar un vértice**, las medidas cambian pero los lados siguen marcados como confirmados (negritas). Deberían pasar a "~". | `pointermove` modo `drag` |
| 3 | Al arrastrar un vértice no se vuelve a pegar ni a soldar. | `endPtr` modo `drag` |
| 4 | El texto del área (m²) se pone en el centroide y puede quedar encima de un muro interior. | `drawDims` |
| 5 | Un trazo con **ambos extremos pegados** a anfitriones distintos solo sigue al primero. | `follow` |
| 6 | Unión en L de un muro suelto con la esquina de un cuarto: en pantalla se ve bien, pero en el DXF la esquina del anfitrión no se recorta (los huecos solo se calculan para T sobre lado recto). | `buildDXF` / `polyGaps` |
| 7 | Los huecos en T no se calculan si el lado anfitrión es un arco. | `polyGaps` |
| 8 | Al soldar no se unen los tramos colineales en la junta (queda un vértice de más). | `weld` |
| 9 | El recorte de ganchos puede quitar un remate corto legítimo al final de un muro. Al 0% el umbral es más bajo. | `recognize` |
| 10 | Editar el **ángulo** en un polígono cerrado puede cambiar varias medidas a "~" si no hay lados libres suficientes. | `solveClosed` |
| 11 | El borrador borra el trazo completo, no un lado. | `erase` |
| 12 | Un solo documento en localStorage: no hay proyectos, niveles ni nombres. El historial de deshacer no persiste. | general |
| 13 | perfect-freehand y la fuente se cargan de CDN: sin internet se usa el trazo de respaldo y la letra cursiva del sistema. Para uso offline hay que empaquetarlas. | `index.html` / `app.js` |
| 14 | `window.__trazo` es un gancho de depuración para pruebas; quitarlo o protegerlo en producción. | `app.js` final |
| 15 | Cotas DXF no asociativas; cotas de arcos como TEXT; sin `$INSUNITS` en el HEADER (R12 no lo define). | `buildDXF` |
| 16 | Los parámetros de reconocimiento se ajustaron con trazos sintéticos, no con trazos reales de la Viwoods. | `recognize` |
| 17 | **Retraso de tinta en la Viwoods** dentro de Chrome: es estructural del navegador (§9). | plataforma |

## 9. Migración a Kotlin (Android)

> Plan detallado, con fases, verificación de paridad y decisión por bug: [`docs/MIGRACION_KOTLIN.md`](docs/MIGRACION_KOTLIN.md). Ahí también están siete bugs nuevos (#18 a #24) encontrados al revisar el código.

### Por qué
La Viwoods pinta su propia tinta rápida en una capa del sistema (WritingSurface, ~81 Hz) que solo es accesible desde una app nativa. Desde Chrome no hay forma de usarla, y en otras tabletas de tinta electrónica se reportan 200–300 ms de retraso en canvas web. Además, los ajustes de firmware 3.12+ permiten fijar el modo de refresco por app, lo cual ayuda pero no resuelve.

### API de tinta rápida de la Viwoods (no oficial)
Fuente: guía de jdkruzr, https://gist.github.com/jdkruzr/47b6af0eacc34f81ec0ed43ee39a1dd4
- Clase oculta `android.os.enote.ENoteSetting`, por reflexión con `getInstance()`.
- Requisitos: `targetSdkVersion 30`, `compileSdk ≥ 33`.
- Inicio: `setApplicationContext()` → `initWriting()` → `setPictureMode(4)` (FAST, 1 bit) → `setRenderWritingDelayCount(0)` → `setWritingEnabled(true)`. Un error −22 al habilitar es normal si otro proceso tiene la cola; se recupera solo.
- Bucle: al bajar el lápiz, `Bitmap` fuera de pantalla + `setWritingJavaBitmap()` con el offset de la vista + `onWritingStart()`. Al mover, dibujar el segmento en el bitmap y `renderWriting(Rect)` con el rectángulo sucio. Al levantar, `onWritingEnd()` y un `invalidate()` normal unos 900 ms después.
- Modos: 4 = FAST, 3 = GL16 (por defecto), 17 = GC (limpieza completa).
- **Ciclo de vida crítico:** `setWritingEnabled(false)` en `onPause()` y repetir el inicio en `onResume()`. Al salir, `setPictureMode(3)`.
- **Evitar:** `setT1000AutoDrawEnable` / `addAutoDrawRect` / `setAllRegionUnAutoDraw` (bug de firmware), `System.loadLibrary("paintworker")` a mano, `setenforce 0`, e `invalidate()` en cada movimiento.
- Probado por el autor en AiPaper Mini. Hay que confirmarlo en la AiPaper de 10.65".

### Qué conservar tal cual (portar 1:1 a Kotlin)
Es lógica pura, sin DOM, en `web/src/app.js`:

| Módulo | Funciones | Notas |
|---|---|---|
| Geometría | `arcInfo`, `segPts`, `dense`, `inPoly`, `areaOf`, `interLines`, `pointAt`, `nearOnSeg`, `offsetPoly`, `segLen`, `reversed`, `endDir`, `angOf` | Base de todo. Convención de bulge y Y-abajo. |
| Reconocimiento | `resample`, `pathLen`, `atLen`, `bulgeOf`, `smooth`, `splitRuns`, `recognize`, `mergeCollinear`, `orthoSnap` | Conservar la tabla de parámetros por intensidad (§6.3). Recibe puntos de pantalla + vista. |
| Medidas | `solveClosed`, `setLen`, `setAng` | El solver de mínimo cambio con ancla. |
| Uniones | `snapEnds`, `weld`, `computeAtt`, `follow`, `hostTh`, `tAtt` | |
| DXF | `buildDXF` (con `polyGaps` y `dim`) | Genera texto; se puede portar línea por línea. |
| Estilo de trazo | `noise`, `inkPath` (temblor, presión, sobrepaso) | Necesita un port de perfect-freehand. El algoritmo es corto; hay ports en Dart y Rust que sirven de referencia. |
| Datos | Formato JSON de §5 | Mantener compatible para importar lo hecho en la web. |

**Recomendación:** separar primero en la web un `core/` sin DOM (geometry, recognize, solver, joins, dxf) con pruebas. Luego portarlo a un módulo Kotlin puro (`:core`), con las **mismas pruebas** como vectores de prueba compartidos en JSON (entrada: trazo y parámetros; salida: shape esperado).

### Qué se rehace en nativo
- Captura del lápiz (`MotionEvent` con historial, presión, `TOOL_TYPE_STYLUS`; rechazo de palma).
- Tinta rápida con `ENoteSetting` durante el trazo; al levantar, render "bonito" con perfect-freehand en un `Canvas`/`Bitmap`.
- Interfaz: Compose o Views, con las mismas pastillas, popover y teclado flotante. Sin animaciones y con alto contraste.
- Guardado en archivos (JSON por proyecto) y exportación con Storage Access Framework o compartir.
- Gestos de pan/zoom con transformación del bitmap en caché, igual que `blit`.

### Estructura propuesta del repo
```
Trazario/
  HANDOFF.md  CLAUDE.md  README.md
  web/                 ← prototipo actual (referencia viva)
    index.html
    src/app.js
    dist/trazo-standalone.html   ← un solo archivo, igual al publicado en claude.ai
  tools/               ← smoke_test.py, check_dxf.py
  android/             ← (por crear) proyecto Gradle
    core/              ← lógica pura portada (geometría, reconocimiento, solver, uniones, DXF)
    app/               ← UI + tinta rápida Viwoods
  testdata/            ← (por crear) vectores de prueba JSON compartidos web↔Kotlin
```

## 10. Hoja de ruta e ideas (todo lo que tenemos en mente)

Orden sugerido por impacto en campo:

1. **App Android nativa con tinta rápida** (§9). Quita el retraso.
2. **Distanciómetro láser por Bluetooth** (Leica DISTO, Bosch GLM): tocas un lado, mides y la medida entra sola. En web se puede probar con Web Bluetooth en Chrome Android; en nativo, con BLE.
3. **Diagonales de comprobación:** medir una diagonal del cuarto para corregir ángulos que no están a escuadra (triangulación). Encaja con el solver: es una restricción de distancia entre dos vértices no consecutivos.
4. **Cota escrita a mano** sobre el lado (reconocer dígitos) como alternativa al teclado.
5. **Puertas y ventanas:** símbolos insertados en un muro con ancho, abatimiento y lado. Se exportan como bloques al DXF.
6. **Fotos y notas ancladas** a un punto del plano (tablero, instalación, daño).
7. **Locales:** nombre ("Recámara 1"), nivel de piso, altura de plafón; área por local en el DXF.
8. **Varios niveles o plantas** por proyecto, cada uno en su capa o archivo.
9. **Proyectos:** varios documentos, nombres, duplicar, historial persistente.
10. **Exportar PDF a escala** (1:50, 1:100) con cuadro de datos.
11. **DWG directo** (con ODA SDK, de pago, o servicio de conversión) si el flujo DXF→DWG resulta incómodo.
12. **Cotas asociativas** en el DXF (requiere R2000+ con reactores); evaluar si vale la pena.
13. **Ejes y cotas de ejes**; cotas acumuladas en fachadas largas.
14. Corregir los bugs de §8, en especial el #2 (arrastre de vértices con medidas confirmadas) y el #4 (texto del área).

## 11. Historial de feedback del usuario (para no perder contexto)

1. Quiere que se vea como dibujo natural, no como CAD, pero que funcione como CAD. Pidió base open source de calidad en trazo → perfect-freehand.
2. "Obviamente con curvas."
3. En la Viwoods hay **mucho retraso**; pidió revisar cómo optimizar trazos en Viwoods (un desarrollador lo explicó en Reddit / la guía de arriba).
4. "En Viwoods corrige muchísimo el trazo, creo que porque mantengo más tiempo el lápiz" → filtro de puntos repetidos, suavizado, ganchos e **intensidad de corrección** ajustable.
5. Teclado flotante tipo **Shapr3D**, sin el teclado completo del sistema que empuja la vista, sin tapar el trazo.
6. Interfaz con **iconos propios, preciosa, estándar Apple**.
7. "Cada línea debe ser independiente de su distancia; si se acorta, las demás se deben adaptar. Que haya un punto de anclaje de referencia, no una escala al centro." → solver + "Queda fijo".
8. "Al terminar un trazo se queda con las bolitas de editar y me impide hacer un nuevo trazo en el vértice" → ya no se selecciona solo.
9. "Cuando dos líneas no continuas están cerca de un vértice, que se suelden para formar el mismo polígono" → `weld`.
10. "El teclado flotante sale muy distante; arréglalo sin perjudicar la visión del trazo" → colocación junto a la cota.

## 12. Cómo correr y probar

```bash
# Servir la web (cualquier servidor estático; desde file:// también funciona)
cd web && python3 -m http.server 8000      # abrir http://localhost:8000

# Pruebas
pip install playwright ezdxf && playwright install chromium
python3 tools/smoke_test.py                 # web/index.html
python3 tools/smoke_test.py web/dist/trazo-standalone.html
python3 tools/check_dxf.py archivo.dxf
```

Para probar en la Viwoods: servir por HTTPS en la red local (o usar el enlace publicado) y abrirlo en Chrome. En Ajustes de la Viwoods, poner Chrome en el modo de refresco más rápido.

## 13. Fuentes
- perfect-freehand (MIT): https://github.com/steveruizok/perfect-freehand
- Licencia de tldraw (motivo para descartarlo): https://tldraw.dev/community/license
- LibreDWG (escritura DWG limitada a r2000): https://www.gnu.org/software/libredwg/
- API de tinta rápida de Viwoods (no oficial): https://gist.github.com/jdkruzr/47b6af0eacc34f81ec0ed43ee39a1dd4
- Ajustes de refresco por app en firmware Viwoods 3.12: https://ewritable.net/brands/viwoods/firmware/3-12/
- Canvas de baja latencia (`desynchronized`): https://developer.chrome.com/blog/desynchronized
