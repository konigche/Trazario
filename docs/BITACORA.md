# Trazario · Bitácora de cambios, decisiones y lecciones

> **Este archivo es obligatorio.** Toda cuenta (persona o Claude) que cambie algo en Trazario agrega aquí una entrada
> **al terminar**, antes de entregar. Lo más nuevo va arriba. Ver la regla completa en `CLAUDE.md`.
> Si solo investigaste o decidiste algo sin tocar código, también va aquí (como entrada sin versión).

## Estado en una línea (actualízala siempre)

**Última versión: 2.22** (versionCode 43, `main`, 2026-12-12): **Distancia** entre dos muros o líneas paralelas (se elige uno, «Distancia», se toca el otro y se escribe la separación de cara a cara o de eje a eje). APK pendiente: Rafael lo compila en su PC. Antes, 2.21 (2026-12-11): cortes y fachadas **conectados a la planta** (se rehacen solos al abrirlos si la planta cambió; lo dibujado encima se queda) y con **muebles y escaleras** vistos (silueta en gris, tapados por muros y por lo de delante). «Corregir» del trazo a mano ya vive dentro de «Forma». Incluye 2.18.1–2.20. Sin cambios en el lápiz ni en la tinta.
También existe **2.5.1** (versionCode 21): la 2.5 exacta con número nuevo, solo para comparar en la Viwoods (no está en git).
Última probada por Rafael en la Viwoods: **2.8** (punto al acercar el lápiz, escritura fantasma, un cierre, «empeoró el rendimiento»).
`main` tiene todo hasta 2.22 (PR #3 y #4 juntados el 2026-12-12). Trabaja desde `main`.

## Ramas

| Rama | Contiene | Estado |
|---|---|---|
| `main` | Todo: web, app Android 1.0 → 2.22 y documentación | **Al día. Parte de aquí.** |
| `claude/project-thread-jp3pe8` | Plan Kotlin, núcleo, app, 1.0 → 2.0 (`7095fab`) | Incluida en `main` (PR #1) |
| `claude/project-thread-ojix8t` | Lo anterior + 2.1 → 2.4.1 (`7f26b32`) | Incluida en `main` |
| `claude/project-thread-pwl56z` | Lo anterior + 2.5 (`eb3cfba`) | Incluida en `main` |
| `claude/project-thread-bktscd` | 2.5 + documentación de traspaso | Incluida en `main` (PR #2 y #3) |
| `claude/project-thread-iiub2f` | 2.6 a 2.21 (`5a5d283`) | Incluida en `main` (PR #4, 2026-12-12) |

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

### Sin versión · 2026-12-12 · APK desde GitHub Actions
- **Qué cambió:** `.github/workflows/apk.yml`. En cada push a `main` que toque `android/` (o a mano con «Run
  workflow» en la pestaña Actions) GitHub corre las pruebas del núcleo y, si Rafael cargó los 4 secretos de la firma,
  compila las APK viwoods y general firmadas con la llave de siempre y las deja para descargar como artifact
  `Trazario-X.Y`. Sin secretos solo revisa que la app compile.
- **Decisiones de Rafael:** «Pero si lo haces tu gastas tokens y si lo hace GitHub es gratis no?» … «entonces hazlo
  desde GitHub». Esto reemplaza la regla vieja «No uses GitHub Actions» en `CLAUDE.md`.
- **Interpretaciones mías sin confirmar:** que compile en cada push a `main` (no en ramas ni PR) y que los artifacts
  duren 30 días. La repo es pública, así que cualquiera con cuenta de GitHub puede bajar esas APK (la llave no va
  dentro de la APK).
- **Lecciones:** el workflow falla a propósito si la firma no empieza con `a955066c`, para que nunca salga una APK
  con otra llave. Desde el entorno de Claude no se leen los registros de Actions, pero sí el resultado y los avisos del
  check (`gh api repos/konigche/Trazario/commits/SHA/check-runs` y `.../check-runs/ID/annotations`); por eso
  `.github/gradle.sh` deja el error de Gradle como aviso. La primera corrida falló por memoria (Kotlin compilando las
  dos variantes a la vez): se corrigió con `-Xmx4g` y compilación en el mismo proceso. Con eso la 2.22 compiló en
  GitHub (viwoods y general) y pasaron las pruebas de `:core` (corrida verde sin firma).
- **Pendiente para quien siga:** que Rafael cargue los secretos y confirme que el primer artifact se instala encima
  de la 2.21 sin desinstalar.

### 2.22 · 2026-12-12 · versionCode 43 · rama main
- **Qué cambió:**
  1. **Distancia entre dos trazos paralelos.** Eliges un muro o línea recta, tocas «Distancia» en la barra (o en el
     menú al mantener, o en Buscar: «Separar dos muros paralelos a una distancia») y tocas el otro muro o línea
     paralela, del mismo trazo o de otro. Sale el teclado con «Entre caras» (lo libre que mides en obra) y «Entre
     ejes»; si ninguno tiene grosor, un solo campo «Separación». Escribes la medida y el segundo se recorre paralelo
     a sí mismo; los muros unidos lo siguen como en «Mover». El primero no se mueve. Si no son paralelos (más de 3°),
     están sobre la misma línea o tocas el mismo muro, avisa y sigue esperando el toque bueno. Deshacer lo regresa.
  2. **Auditoría a fondo** en `docs/AUDITORIA_2026-12-12.md` (velocidad en la Viwoods, menús y orden, qué agregar).
     Solo propuestas: nada se cambió por ella.
- **Dónde:** `core/Plano.kt` (`empezarParalelo`, `elegirParalelo`, `medirParalelo`, `camposParalelo`,
  `aplicarParalelo`, `Edicion.refId/refLado`, `SENO_PARALELO`; `tipo="paralelo"` en `curVal`, `camposEd`,
  `teclado`, `applyPad`, `elegirAncla`, `textoColocar`), `app/PantallaPlano.kt` (`aDistancia`, prioridad 86, menú
  al mantener, Buscar, Biblioteca no se enciende con `paralelo:`), `app/Estilo.kt` (ícono `paralelo`).
- **Decisiones de Rafael:** «que dos trazos se puedan separar paralelamente por distancia»; «siempre se sienta rápida
  en un dispositivo de tinta eléctrica priorizando la Viwoods».
- **Interpretaciones mías sin confirmar:** se mueve el que se toca al final; la medida por defecto es libre entre
  caras (un cuarto se dibuja por su cara interior, así que adentro de un cuarto es lo dibujado); se mide sobre la
  normal del primero en el centro del segundo; hasta 3° cuenta como paralelo. Un muro tipo barra cuenta sin grosor.
- **Lecciones:** `UnionesTest` fallaba en un entorno limpio porque escribía en `/tmp/uni` sin crearla; ya la crea.
  En este entorno no hay SDK de Android (dl.google.com bloqueado) ni llave, así que `:app` no se compiló aquí:
  revisar que compile antes de firmar.
- **Pruebas:** `:core:test` 169 de 169 (nuevo `ParaleloTest`, 3 casos: muros sueltos de cara a cara y de eje a eje
  con deshacer; lados opuestos de un cuarto y un muro suelto al revés; rechazo de no paralelos, el mismo muro, cero
  y Escape). No toca el lápiz ni la tinta. Falta en la Viwoods: que el toque al segundo muro se sienta inmediato.
- **APK:** pendiente; Rafael lo compila en su PC con su propia llave (`TRAZARIO_FIRMA` apuntando a su
  `firma.properties`, luego `gradlew :app:assembleViwoodsRelease`). No pedir la llave por chat.
- **Pendiente para quien siga:** compilar `:app`, firmar y probar; luego el orden de la auditoría (2.23 M24/M25 por
  defecto) cuando Rafael lo apruebe.

### Sin versión · 2026-12-12 · `main` al día con la 2.21
- **Qué cambió:** se juntó todo en `main`: la rama `claude/project-thread-iiub2f` (2.6 a 2.21, PR #4) y la de
  documentación `claude/project-thread-bktscd` (PR #3). El PR #3 decía que `main` estaba en 2.5; se juntó sin tomar su
  texto (ya era viejo) y se corrigieron la tabla de ramas, `CLAUDE.md`, `SIGUIENTES_PASOS.md` §2.1 y
  `PROMPT_OTRA_CUENTA.md`.
- **Decisiones de Rafael:** «Primero pasa todo a main».
- **Pendiente para quien siga:** trabaja desde `main`.

### 2.21 · 2026-12-11 · versionCode 42 · commit aa302d2 · rama claude/project-thread-iiub2f
- **Qué cambió:**
  1. **Cortes y fachadas en vivo.** Al hacerlos desde la planta (línea de corte → «Dibujar corte», o Hojas → Agregar
     alzado «desde la planta») quedan **conectados**: cada vez que abres el corte o la fachada, si la planta cambió
     (muros, puertas, ventanas, alturas, muebles o la línea de corte), se rehace solo y avisa «Al día con la planta».
     Lo que dibujes encima en el corte (notas, líneas, niveles) se queda. Si la planta no cambió no hace nada.
  2. **Muebles y escaleras en cortes y fachadas.** Cada pieza sale con una silueta sencilla y reconocible: mesa con
     cubierta y patas, silla con respaldo, sofá con asiento, respaldo y brazos, cama con cabecera, excusado con tanque,
     cocina a .90, refrigerador 1.80, closet 2.40, auto con llantas y cabina, etc. La escalera sale con sus peldaños
     (de lado, el dentado; de frente, una huella tras otra). Solo se ve lo que no tapan los muros ni lo que está más
     cerca, y lo que tapa un mueble se borra de los muros de atrás (ventanas, aristas). Van en gris, sin cotas, y no
     se pueden elegir (salen de la planta). DXF/DWG: capa MOBILIARIO.
  3. **Muro curvo en corte o fachada**: antes salía una arista cada 5 cm (una mancha negra); ahora es un solo paño.
  4. **Menús:** «Corregir» (trazo a mano alzada) ya no se repite junto a «Forma»: está dentro de Forma como
     «Corregir (automático)», arriba de la lista.
- **Dónde:** `core/Volumenes.kt` (nuevo: alturas y cajas por pieza, `de(e)`, el elemento «visto» `VISTA` con sus
  líneas en el texto, `trazosVisto`), `core/Escaleras.kt` (`peldanos`), `core/Proyeccion.kt` (`Muestras`, `muebles`,
  `recortar`, `fuenteDe`, `firma`, `generar`, `sincronizar`; `mismoPano` junta los pedazos de un muro curvo),
  `core/Formato.kt` (Hoja: `origen`, `fuente`, `auto`, `autoElems`, `firma`; el mueble «vista» se lee sin catálogo y
  con texto largo), `core/Muebles.kt` (`trazos` de «vista»), `core/Plano.kt` (`hitElem`: «vista» no se elige),
  `app/MainActivity.kt` (`alDiaConLaPlanta` al abrir la hoja), `app/PantallaPlano.kt` (`agregarHoja` conecta,
  `avisoAlAbrir`, Corregir dentro de Forma).
- **Decisiones de Rafael:** «No mostraba el trazo del piso… Ya lo corregiste porque ya lo muestra» (confirmado: el
  firme de 2.18.1 resolvió el corte). «Los cortes también deben mostrar los muebles y también sean en vivo, si se
  modifica la planta también cortes, fachadas, etc., todo esté conectado.» Regla maestra (va en `CLAUDE.md`): «TODO
  absolutamente todo… super optimizado para Viwoods, eso es lo primero… interfaz de primer nivel y no andes repitiendo
  menús o poniendo menús feos y sobrepuestos… El estándar de app debe ser SUPERIOR».
- **Interpretaciones mías sin confirmar:** «en vivo» = se rehace **al abrir** el corte o la fachada, no mientras
  dibujas la planta (así no cuesta nada en la Viwoods al trazar; rehacer tarda unos ms y solo si la planta cambió). Lo
  que salió de la planta se rehace aunque lo hayas borrado o movido en el corte; lo que dibujaste encima se queda; al
  rehacerse se vacía deshacer de esa hoja. Los cortes hechos antes de 2.21 no están conectados (hay que sacarlos de
  nuevo). Alturas de muebles típicas de México; la vegetación, tapetes, pasto y regaderas no salen; la escalera se ve
  maciza desde el piso; ventanas y puertas no dejan ver a través (los muros tapan entero).
- **Lecciones:** `Formato.leerElemento` descarta muebles que no están en el catálogo y corta el texto a 2000: un
  elemento nuevo que viaje en el archivo necesita su excepción ahí (lo detectó la captura, no las pruebas: ahora
  `Version221Test` lo guarda y lo lee). Los muebles como líneas de la hoja salían con cotas por todos lados: por eso
  van como un elemento por mueble.
- **Pruebas:** `:core:test` 166 pruebas, 0 fallas (nuevo `Version221Test`: corte con mesa .76, refri 1.80 y peldaños;
  fachada con auto y sin la mesa de adentro; en vivo: sin cambios no rehace, una nota en la planta no rehace, quitar
  el refri o mover un muro sí, lo dibujado encima se queda, ids sin repetir, guardar y leer). Capturas en
  `/mnt/project-files/capturas/2.21/`. APK firmadas y verificadas. Falta: que Rafael lo pruebe en la Viwoods.
- **APK:** /mnt/project-files/apk/Trazario-{viwoods,general}-2.21.apk
- **Pendiente para quien siga:** su registro con `[Vigía]` (traba con muebles); M24/M25 por defecto; si quiere ver a
  través de ventanas en fachadas o la escalera con hueco debajo en el corte.

### 2.20 · 2026-12-11 · versionCode 41 · commit 6e7427b · rama claude/project-thread-iiub2f
- **Qué cambió:**
  1. **Formas chicas bien reconocidas.** Antes un cuadro chico salía círculo o polígono raro (el reconocimiento busca
     esquinas, y en un cuadro de 1–3 cm las esquinas de la mano son redondas). Ahora, cuando el resultado es dudoso
     (cerrado y chico, mezcla de arcos y rectas, o puro arco), se prueba cuál de **círculo, cuadrilátero o triángulo**
     ajusta mejor al trazo completo (mínimos cuadrados) y gana el que ajusta. Cuarto grande dibujado normal: no cambia.
     Interruptor: Ajustes → Dibujo → **«Reconocer formas chicas»** (encendido).
  2. **«Volver geometría»** (botón **Forma** en la barra del trazo elegido, también en «Más», en el menú de mantener y
     en Buscar): lista de formas parecidas, de la más a la menos: Cuadrado, Rectángulo, Círculo, Triángulo (cerrados);
     Recta y Arco (abiertos); **Como lo dibujé** (la línea original, a mano alzada). Al elegir, el trazo cambia de forma
     y conserva grosor, referencia, nombre y altura (y vanos si tiene los mismos lados). Se deshace normal.
- **Dónde:** `core/FormasCerradas.kt` (nuevo: `lazo`, `ajustes`, `elegir`: círculo Kasa, rectángulo de área mínima
  refinado, triángulo de área máxima refinado; error / √área), `core/Reconocimiento.kt` (`recognize(..., formas)` →
  `ajustarCerrada`), `core/Plano.kt` (bloque «2.20: volver geometría»: `crudos` guarda los últimos 40 trazos tal como se
  dibujaron, solo en memoria; `alternativas()`, `volverGeometria()`), `core/Modelo.kt` + `Formato.kt` (`Prefs.formas`),
  `app/Ajustes.kt`, `app/PantallaPlano.kt` (aForma, popover «forma»), `app/Estilo.kt` (iconos geometria, circulo,
  cuadrado, rectangulo, triangulo, trazolibre).
- **Decisiones de Rafael:** «cuadros chicos salen círculo»; «quizás cuando toque de nuevo, salga volver geometría y salga
  una lista de geometrías similares».
- **Interpretaciones mías sin confirmar:** el interruptor va **encendido por defecto** también en la Viwoods: no toca el
  camino del lápiz ni la tinta (solo corre al soltar, ~1 ms por trazo en JVM); si Rafael nota algo raro, se apaga ahí.
  La lista se ofrece con un botón «Forma» (no con un segundo toque, para no chocar con elegir lado). «Como lo dibujé»
  solo aparece para trazos hechos en esta sesión (el trazo original no se guarda en el archivo). Un cuadro grande que
  sale con 5 lados rectos se deja así (para no estropear cuartos); se arregla con Forma → Rectángulo.
- **Lecciones:** antes de tocar umbrales, medir con un banco: `FormasSinteticas` (1 280 trazos de 32 a 380 px con temblor,
  esquinas redondas, giro y cierre imperfecto). `FormasBancoTest` imprime aciertos (con `-Dformas=no` mide lo de antes);
  `FormasDiagTest` imprime los cuantiles de error. Cuadro: error ≤ .022 (95 %); círculo ≥ .034 (5 %).
- **Pruebas:** banco 39.1 % → **95.9 %** de aciertos, 1.08 ms por trazo. `:core:test` 163 pruebas, 0 fallas (nuevo
  `Version220Test`: cuadros de 45 px 12/12 contra 2/12 antes; lista y cambio cuadro → círculo → cuadrado con deshacer;
  línea abierta ofrece recta, arco y como lo dibujé). Captura t39 (`/mnt/project-files/capturas/2.20/forma.png`). APK
  firmadas y verificadas. Falta: que Rafael dibuje cuadros, triángulos y círculos chicos en la Viwoods.
- **APK:** /mnt/project-files/apk/Trazario-{viwoods,general}-2.20.apk
- **Pendiente para quien siga:** respuesta de Rafael sobre el corte sin nivel (2.18.1); su registro con `[Vigía]` para la
  traba con muebles (si el arreglo toca la tinta: solo, con M26); proponerle M24 y M25 por defecto.

### 2.19 · 2026-12-11 · versionCode 40 · rama claude/project-thread-iiub2f
- **Qué cambió:**
  1. **Escaleras** en Biblioteca → pestaña **Escaleras**: recta (1.00 × 3.92), en L (2.68 × 2.96), en U (2.10 × 2.96) y
     caracol (Ø 1.80). Se toca donde arranca. Se dibujan como en México: huellas, flecha con círculo en el arranque y
     «SUBE», línea de corte en zigzag a 1.10 m, y lo que queda arriba del corte (huellas y flecha) en discontinua.
  2. **Fácil de editar:** «Medidas» abre el teclado con Ancho, Largo, Peraltes, Altura (piso a piso, 2.62 de inicio) y
     Tramo (ancho de cada tramo en L y en U). Con 2.62 m salen 15 peraltes de 17.5 cm (máximo 18 cm) y huella de 28 cm.
     La barra dice «Escalera en L · 15 peraltes de 17.5 cm · huella 28 cm» y avisa «incómoda» si no cumple 2p + h entre
     60 y 66 cm, peralte ≤ 18 o huella ≥ 25 (caracol: huella ≥ 20 a 60 % del radio). Girar, Duplicar, Borrar como
     cualquier mueble; **Voltear** la hace girar hacia el otro lado (espejo).
  3. **Debajo de la escalera** (botón «Debajo»): Nada, Bodega, Medio baño, Cava, Clóset, Lavado, Alacena. Se marca con
     contorno discontinuo y su nombre donde ya hay altura libre (≥ 1.10 m bajo la losa de 15 cm): en la recta, del
     peralte que da esa altura hasta arriba; en L, el tramo de arriba y el descanso; en U, el segundo tramo; en caracol,
     el nombre en la parte alta.
  4. DXF y DWG: capa nueva **ESCALERAS**. Buscar → «Escalera».
- **Dónde:** `core/Escaleras.kt` (nuevo: tipos, medidas, `info`, `texto`, `trazos`), `core/Muebles.kt` (`ESCALERAS`
  con claves `esc_*` y `esc_*_izq`, `campos`, `capa`, `trazos`), `core/Formato.kt` (`valor`, `peraltes`, `tramo` en la
  escalera), `core/Plano.kt` (campos esc/alt/tra del teclado de mueble, `voltearEscalera`, `usoEscalera`, texto),
  `core/DxfNuevo.kt` (capa), `app/Biblioteca.kt` (pestaña), `app/PantallaPlano.kt` (aVoltearEsc, aDebajo, popover
  «debajo», Buscar), `app/Estilo.kt` (iconos escalera, debajo).
- **Modelo (para quien siga):** la escalera es un `Elemento` «mueble» con clave `esc_<tipo>[_izq]`; `valor` = altura a
  salvar (0 = 2.62), `x2` = peraltes (0 = automático), `y2` = ancho de tramo (0 = automático), `texto` = uso debajo.
  Arranca en y = +fondo/2 (local) y sube hacia −y. Los archivos viejos no cambian.
- **Decisiones de Rafael:** «un sistema fácil de escaleras, muy fácil, pero potente y versátil, que pueda hacer muchos
  tipos y dimensiones pero extremadamente fácil de editar… Y bonito»; «si debajo de la escalera se usa, que pueda poner
  un baño… bodegas, baños, cavas… y señalar súper fácil».
- **Interpretaciones mías sin confirmar:** los cuatro tipos (no hay de abanico/compensada ni con dos descansos); altura
  de inicio 2.62 (2.50 + losa .12); corte de planta a 1.10 m; altura libre útil 1.10 m; en la U ambos tramos con la
  misma huella (el descanso del lado de llegada queda más hondo); la escalera no se pega al muro al ponerla; Voltear =
  espejo; los usos de la lista.
- **Lecciones:** `DwgTest` compara la lista de capas: al agregar una capa hay que agregarla ahí también.
- **Pruebas:** `:core:test` 158 pruebas, 0 fallas (nuevo `Version219Test`: las cuatro con uso, 15 peraltes de 17.5 y
  huella 28, guardar y leer, teclado de peraltes y altura, voltear, uso y deshacer). DXF revisado con `check_dxf.py`
  (466 polilíneas y 7 textos en ESCALERAS). Capturas t37 (pestaña Escaleras) y t38 (escalera en L con bodega y el menú
  Debajo). APK firmadas y verificadas.
- **APK:** /mnt/project-files/apk/Trazario-{viwoods,general}-2.19.apk
- **Pendiente para quien siga:** que Rafael la pruebe; 2.20 reconocimiento de formas con «Volver geometría» (con
  interruptor); su respuesta sobre el corte sin línea de piso.

### 2.18.1 · 2026-12-11 · versionCode 39 · rama claude/project-thread-iiub2f
- **Qué cambió:**
  1. **Barra contra el muro, a escuadra y desde su cara.** Antes un lado convertido en barra se unía con el muro vecino
     en inglete (45°) y su punta llegaba al eje del muro. Ahora la barra no cuenta como muro para las caras: el muro
     vecino termina a escuadra en la línea de la barra (con su remate) y la barra va de cara a cara de los muros. Una
     barra que sale de un muro en T empieza en la cara de ese muro; una línea dibujada sobre el eje (o sobre la cara de
     fuera) de un muro paralelo se recorre sola para empezar en la cara de adentro. Dos barras seguidas (cocina en L)
     sí van en inglete entre ellas. Una barra ya no abre la cara del muro al que llega.
  2. **Mantener presionado un muro elige solo ese tramo** («Solo este muro») y el menú que sale trae las opciones de
     ese lado (Mover, Dividir, Convertir, Altura, Grosor…). Mesa, isla y columna, y los trazos a mano alzada, se siguen
     eligiendo completos.
  3. **Corte con el piso:** el corte sacado de la planta trae el firme (10 cm) entre los muros cortados, bajo el ±0.00,
     además de la línea de terreno N.T. ±0.00 y los niveles que ya traía.
  4. **DXF y DWG:** la barra sale como contorno cerrado en la capa MOBILIARIO; ya no sale como muro.
- **Dónde:** `core/Muros.kt` (`cara`: barra con grosor cero; `soloBarras`), `core/Plano.kt` (`barraContorno`,
  `apoyoBarra`, `pintarUsos` usa el contorno; `inkShape` salta los lados barra y pone el remate del muro; `patchT` y
  `limpiarCruces` ignoran barras), `core/DxfNuevo.kt` (huecos en los lados barra, contorno en MOBILIARIO, remates),
  `core/Proyeccion.kt` (`FIRME`), `app/PantallaPlano.kt` (`plano.alMantener` → `elegirAlcance("uno")`).
- **Decisiones de Rafael:** «cuando se vuelve mesa un muro cuando hay otro muro no queda en uniones de 90 grados, sino
  de 45 y eso es imposible»; «una meseta pegada al muro nunca está en eje al muro, siempre empieza en la cara»;
  «cuando mantengo la selección de un muro o trazo quiero que salgan las opciones de ese muro, no de todo»; «los cortes
  no ponen nivel de piso, la línea nunca aparece en corte».
- **Interpretaciones mías sin confirmar:** que «mesa» y «meseta» son la barra (cubierta de cocina); que la barra ya no
  reduce el área del cuarto (va sobre el piso); firme de 10 cm. **Corte:** en mis pruebas (núcleo y capturas de la
  app) la línea N.T. ±0.00 y los niveles sí salen; no reproduje que «nunca aparezca». Le pregunté a Rafael cómo hizo
  ese corte (desde la línea con «Dibujar corte», o una hoja de corte en blanco, que no trae terreno).
- **Lecciones:** con muros en referencia interior (lo normal), la línea dibujada ya es la cara: las pruebas de la barra
  deben usar muros por el eje para notar si empieza en el eje o en la cara.
- **Pruebas:** `:core:test` 156 pruebas, 0 fallas (nuevo `Version2181Test`: lado del cuarto como barra a escuadra entre
  las caras; barra sobre el eje de un muro y península en T desde la cara; DXF con MOBILIARIO). `ProyeccionTest`
  cuenta el firme. Capturas: t24 (mantener → «lado 1 de 4» y sus opciones), t36 (hoja de corte con N.T. y niveles).
  APK firmadas y verificadas (a955066c…cb985e).
- **APK:** /mnt/project-files/apk/Trazario-{viwoods,general}-2.18.1.apk
- **Pendiente para quien siga:** la respuesta de Rafael sobre el corte; 2.19 escaleras; 2.20 reconocimiento.

### 2.18 · 2026-12-10 · versionCode 38 · rama claude/project-thread-iiub2f
- **Qué cambió:**
  1. **Ventanas:** «Alféizar» ahora se llama **Antepecho** (del piso a donde empieza la ventana) y «Dintel» se llama
     **Cerramiento** en ventanas (del piso a donde acaba; arriba de eso hay muro hasta el techo). Escribir **0** en
     cualquiera de los dos = no tiene (la ventana llega al piso o al techo); se respeta en el corte, la fachada y en
     Áreas y muros. Las corredizas (puerta y ventana) tienen **Hojas** (1 a 12; antes siempre 2) y en la planta se ven
     sus hojas en rieles alternados.
  2. **Puertas:** el botón «Medidas» de puertas y ventanas ahora dice **«Medidas y alturas»** (la altura de la puerta ya
     existía ahí, escondida).
  3. **Convertir** (barra de lo elegido): Muro, **Muro bajo** (sin rayado, con su altura; 1.00 m), **Barra** (ancho,
     altura .90 y a qué distancia de la línea empieza; crece hacia dentro desde la línea dibujada, con desfase negativo
     hacia fuera), y si el trazo es cerrado **Isla** (.90), **Mesa** (.75) o **Columna**. Con «Solo este muro» se
     convierte solo ese lado. Isla, mesa y columna no cuentan como cuarto ni salen en el corte o la fachada; la barra
     no cuenta como muro en Áreas y muros. Al convertir sale el teclado de su altura.
  4. **Columna** directa: una forma cerrada chica (≤ 1.20 m por lado) muestra «Columna» en la barra (elemento
     estructural, relleno negro).
  5. **Dividir** un muro donde se tocó (o a la mitad): cada parte con su grosor, altura y uso.
  6. **Mover** un muro entero: «Mover» abre el teclado (+/− con el sentido escrito en el título) o, con el muro elegido
     con «Solo este muro», se arrastra con el lápiz o el dedo. Los muros vecinos rectos se alargan o acortan para
     seguirlo; al arrastrar se pega a los vértices de otros trazos y a los ejes (alinear a un eje).
  7. **Altura** del lado o del trazo (y grosor/ancho y desfase de la barra) desde la barra.
  8. **Corte y fachada a la vista:** botón **Corte** en el riel (tableta, en planta). Hojas abre con «Corte y fachada de
     esta planta»: Trazar una línea de corte, Sacar un corte de la planta (si hay líneas), Sacar una fachada de la planta.
     Agregar corte sin líneas ofrece trazarla. Al poner una línea de corte, el aviso dice «toca “Dibujar corte”».
  9. **Revisión de herramientas escondidas:** las nuevas salen en la barra, en «Más», en el menú al mantener y en
     Buscar (Convertir, Mover un muro entero, Dividir un muro). Lo que seguía escondido: la altura de la puerta (ahora
     «Medidas y alturas») y el corte (solo en Biblioteca → Anotar; ahora riel y Hojas).
  10. El control de pestañas del teclado da a cada opción el ancho de su texto cuando no caben iguales (Ancho ·
      Posición · Antepecho · Cerramiento · Hojas se enciman si no).
- **Dónde:** `core/Modelo.kt` (`Vano.hojas/flags`, `Forma.usos/alts/desfs`, `Forma.OBJETOS/USOS/alturaUso`),
  `core/Formato.kt` (campos nuevos solo si no están vacíos, leídos con valor por defecto), `core/Muros.kt` (`ejes`: la
  barra), `core/Plano.kt` (bloque «2.18» al final: `convertir`, `medirUso`, `dividirLado`, `moverLadoGeo`,
  `medirMover`, `empezarLado/arrastrarLado`, `pintarUsos`; `hojasCorredizas`; campos alf/din/hoj; `estadoUi` con
  `usoSel/cerrado/chico/ladoRecto`; aviso del corte en `ponerLineal`), `core/Proyeccion.kt` (`alturaLado`, sin
  objetos, banderas), `core/Cuantificacion.kt`, `app/PantallaPlano.kt` (botones aConvertir/aColumna/aMover/aDividir/
  aAltura, popover «convertir», bCorte en el riel, Buscar), `app/Hojas.kt` (sección de corte y fachada),
  `app/Estilo.kt` (iconos convertir, dividir, mover, columna, altura), `app/Controles.kt` (`Segmentado.bordes`).
- **Decisiones de Rafael:** «A la ventana… cerramiento si tiene, antepecho si tiene… si es corrediza, de cuántas hojas»;
  «veo que tiene alfeizar y dintel no sé si es lo mismo, si sí cámbiale el nombre» (le expliqué que no son lo mismo y
  se renombraron a Antepecho y Cerramiento); «que pueda dividir el muro… quizás uno sea barra… con altura y medidas de
  anchura y dónde empieza a partir del eje»; «un cuadrado pequeño… opción de elemento estructural»; «mover esa línea
  sin tener que estar moviendo los vértices uno por uno. Si está unida a otros que se adapten»; «jamás vi cómo agregar
  una línea de corte o fachada»; «todo super fácil… sin estar rebuscando».
- **Interpretaciones mías sin confirmar:** la barra crece hacia dentro desde la línea dibujada (el desfase la recorre);
  alturas por defecto muro bajo 1.00, barra .90, isla .90, mesa .75; la barra no cuenta en el área de muros pero sí
  recorta el cuarto; isla, mesa y columna fuera de cuartos y de corte/fachada; corrediza sin dato = 2 hojas; «chica»
  para Columna = ≤ 1.20 m; Mover y Dividir toman el lado tocado aunque esté elegido todo el trazo; botón Corte solo en
  tableta (en celular: Hojas, Biblioteca → Anotar y Buscar); con un lado elegido («Solo este muro»), el lápiz puesto sobre
  ese lado lo arrastra en vez de empezar un trazo (lejos de sus vértices).
- **Lecciones:** `segPts` da 2 puntos en un lado recto: para la etiqueta a media pared hay que calcular el punto medio.
  Tocar un lado ya elegido lo suelta (las pruebas no deben volver a tocarlo). Maven Central puede dar 429: compilar
  siempre con `-Ptrazario.espejo=true` (también para Paparazzi).
- **Pruebas:** `:core:test` 154 pruebas, 0 fallas (nuevo `Version218Test`: barra/isla/columna y cuartos, dividir y muro
  bajo, mover un lado entero con el teclado y con el lápiz, ventana con antepecho/cerramiento/hojas). Capturas
  Paparazzi nuevas t31–t35 (muro elegido, Convertir, cocina con barra/isla/columna, Hojas, teclado de ventana)
  revisadas. APK firmadas y verificadas (a955066c…cb985e). Falta en la Viwoods: convertir, mover y dividir con el
  lápiz; ver que el arrastre de un muro no se sienta lento.
- **APK:** /mnt/project-files/apk/Trazario-{viwoods,general}-2.18.apk
- **Pendiente para quien siga:** el registro de 2.17.1/2.18 con `[Vigía]` (traba con muebles; si el arreglo toca la
  tinta, solo y con M26). 2.19 escaleras fáciles con uso bajo la escalera (baño, bodega, cava). 2.20 reconocimiento de
  formas (cuadros chicos salen círculo) con «Volver geometría» y lista de formas parecidas, con interruptor.

### 2.17.1 · 2026-12-10 · versionCode 37 · rama claude/project-thread-iiub2f
- **Qué cambió:**
  1. **Vigía de trabas** (Ajustes → Diagnóstico → «Vigilar trabas», prendido): un hilo aparte manda un latido a la
     pantalla cada 250 ms; si no lo atiende en 600 ms anota `[Vigía] la pantalla se trabó N ms (qué hacía el lápiz;
     memoria) en: <pila>` y luego `[Vigía] se destrabó tras N ms`. Solo trabaja con la hoja abierta y con uso en los
     últimos 20 s; si no, duerme (no gasta batería). No toca la tinta ni el panel.
  2. **Por qué se cerró la vez anterior:** al abrir, `[Cierre anterior] fecha: motivo · descripción · memoria` (Android
     11+ lo guarda: ANR, error, falta de memoria…); en un ANR, también dónde estaba la pantalla. Una sola vez por cierre.
  3. **Arreglo: el menú al mantener ya no sale a media línea.** La palma (o un dedo) quieta 0.55 s mientras se dibujaba
     abría el menú de lo que hubiera debajo (un mueble), repintaba el plano y el resto de la tinta pasaba al hilo de la
     pantalla. Ahora no se arma con el lápiz dibujando o visto hace menos de 0.8 s, ni con un segundo dedo.
  4. **Marca** `[Vigía] el plano se pintó a media línea (…) desde: <pila>` si algo repinta el plano con la tinta rápida
     en curso (hasta 10 por sesión).
  5. **Batería:** al salir de la app, `[Batería] N min en pantalla: batería A % → B %, procesador X s (Y % de un
     núcleo)`; también en Medir rendimiento (renglón 7). El repaso de M13 ya no se reintenta para siempre cada 0.8 s si
     un gesto se queda abierto (máximo 40 vueltas).
- **Dónde:** `app/Vigia.kt` (nuevo: `Vigia.uso/activo/vigilar/anotar/pilaCorta/cierreAnterior/inicioSesion/finSesion`),
  `app/PlanoView.kt` (`onAttachedToWindow`, `estadoParaVigia`, `lapizOcupado`, `tareaMantener`, `vigilarMantener`,
  marca en `alPintar`, `repaso` con tope, renglón 7 de Medir), `app/MainActivity.kt` (`cierreAnterior`, `onPause/onResume`),
  `app/PantallaPlano.kt` (`pausar/reanudar`), `app/Lapiz.kt` (`AjustesLapiz.vigia`), `app/Ajustes.kt`.
- **Lo que dijeron los registros de Rafael (2.17, Viwoods, 94bcb2f0 y 934b00e0):** con M25 prendida, la línea que
  cruzó los muebles (15:27:29) duró 4.8 s con 3097 puntos y la pantalla fue en promedio 905 ms atrás (máx 1.5 s;
  lápiz→panel 171 ms, normal 2 ms). La siguiente (15:27:34) llegó a «se pegó al eje guía» pero nunca escribió su renglón
  «Trazo…»: la pantalla se congeló al soltar; el hilo del digitalizador siguió vivo (anotó 4 bajadas del lápiz) y a los
  ~20 s Android cerró la app sin `CIERRE` (no fue un error de Kotlin: ANR o similar). Tras reabrir, un trazo que empezó
  0.14 s después de otro esperó 1.1 s. En el núcleo (JVM) la misma escena (cuarto, cama, sofá, comedor, línea de 3000
  puntos) suelta en 4–8 ms: la traba está del lado de Android (pintado, panel o algo que no se ve en el registro). Por
  eso el vigía antes de tocar la tinta. M25 sí funciona: arrastre por zonas mediana 38 ms contra 104 completo; M24 en
  Medir: 65 → 8.6 ms, mismo dibujo.
- **Decisiones de Rafael:** pidió «rendimiento de batería… sin perjudicar el rendimiento general de la app» y que se
  optimice el trazo con muebles («tendremos que inventar algo para optimizar los trazados y puedan convivir con los
  muebles»).
- **Interpretaciones mías sin confirmar:** que el menú a media línea sea una de las causas (no hay renglón `[M4]` en
  esas líneas, así que puede no serlo); vigía prendido por defecto; 600 ms como umbral de traba.
- **Lecciones:** un cierre sin `CIERRE` en el registro no es un error de Kotlin: hay que leer
  `getHistoricalProcessExitReasons` al abrir. El renglón «Trazo…» se escribe al terminar de pintar al soltar: si falta,
  la pantalla se quedó en el soltar. «Nativo inicio» solo se anota en los primeros 6 trazos.
- **Pruebas:** compila; APK firmadas y verificadas (a955066c…cb985e). Sin cambios en el núcleo. Falta en la Viwoods:
  repetir la línea que cruza los muebles y mandar el registro (debe traer `[Vigía]` y, si se cierra, `[Cierre anterior]`).
- **APK:** /mnt/project-files/apk/Trazario-{viwoods,general}-2.17.1.apk
- **Pendiente para quien siga:** con el registro del vigía, arreglar la causa real (sola y con interruptor M26 si toca
  la tinta). Proponer a Rafael prender M24 y M25 por defecto (sus números lo respaldan). Luego 2.18 (plan en el hilo:
  ventanas con antepecho/cerramiento/hojas, altura de puerta a la vista, mover muro entero, dividir muro, convertir
  formas a muro bajo/barra/isla/mesa/estructural, corte y fachada a la vista), 2.19 escaleras, 2.20 reconocimiento.

### 2.17 · 2026-12-10 · versionCode 36 · rama claude/project-thread-iiub2f
- **Qué cambió:**
  1. **Corte desde la planta:** con una línea de corte elegida en planta sale «Dibujar corte» en la barra (y en el menú
     al mantener). Crea la hoja «Corte A-A′» con: los muros que cruza la línea con su grosor achurado (si pasa por una
     puerta, solo el pedazo sobre el dintel; por una ventana, antepecho, vidrio y pedazo de arriba), la losa (12 cm)
     sobre ellos, lo que se ve más allá (aristas de los muros y sus puertas y ventanas), el terreno y los niveles ±0.00
     y +altura. Mira hacia donde apuntan las flechas de la línea (Voltear la cambia); a la derecha del que mira, x crece.
  2. **Fachada desde la planta:** Hojas → Agregar alzado → «Empieza con: La fachada de la planta / En blanco». La
     principal se ve desde abajo del plano; posterior desde arriba; laterales derecha e izquierda. Dibuja el contorno de
     cada paño visible con su altura, las aristas y las puertas y ventanas de esas caras.
  3. **Agregar corte** ahora abre una página: «Desde la planta» (una fila por cada línea de corte) o «En blanco».
     También en Buscar: «Corte o fachada desde la planta».
  4. **Trazo doble:** «Corregir» en un trazo a mano alzada guarda tu línea (`Forma.mano`, `manoIdx`) y la pinta
     acomodada a cada lado exacto: las caras y el achurado siguen tu mano, las cotas y la exportación DXF/DWG son exactas.
     Si cambias una medida, tu línea se estira con el lado. Lados curvos o con vanos, o donde la línea se aparta más de
     30 cm (o 20 % del lado), se pintan exactos. Interruptor: Ajustes → Dibujo → «Conservar mi trazo al corregir».
- **Dónde:** `core/Proyeccion.kt` (nuevo: `corte`, `fachada`, `vistaDeNombre`; rayos cada 2 cm a la primera cara de
  muro), `core/Plano.kt` (`usaMano`, `manoLado`, `conMano`, `asignarMano`, `corregirLibre`, `fillShape`, `inkShape`;
  margen de zonas M13/M25 para trazos con mano), `core/Modelo.kt` (`Forma.mano`, `manoIdx`, `Prefs.trazoDoble`),
  `core/Formato.kt` (con defecto; archivos viejos abren igual), `app/PantallaPlano.kt` (`aDibujarCorte`,
  `dibujarCorte`, `agregarHoja` con proyección, `basePlanta`), `app/Hojas.kt` (`elegirCorte`, `desdePlanta`),
  `app/Ajustes.kt`. Pruebas: `ProyeccionTest` (2), `TrazoDobleTest` (1).
- **Decisiones de Rafael:** «Dale inicia con todo lo planeado. Que quede profesional, y con buena interfaz». Sobre la
  mano alzada (2.15): «¿cómo se puede corregir y seguir midiendo conservando la línea original de trazo?».
- **Interpretaciones mías sin confirmar:** altura de muro 2.50 m si el local no la dice; losa de 12 cm; dintel 2.10 y
  alféizar 0.90 por defecto; fachada principal = vista desde abajo del plano; el corte y la fachada se generan una vez
  (no se actualizan solos si cambias la planta: se vuelve a pedir); trazo doble solo al «Corregir» (los trazos que se
  corrigen al soltar siguen con el temblor de siempre); se ignoran muebles y muros sin grosor.
- **Lecciones:** las cotas automáticas de cada línea del alzado salen todas (se ve cargado); si Rafael lo pide, generar
  con cotas ocultas o solo las generales. Al partir un trazo corregido (uniones) cada pedazo busca su parte de la línea.
- **Pruebas:** `:core:test` 150 pruebas, 0 fallas. Imágenes del núcleo y capturas de la interfaz en
  `/mnt/project-files/capturas/2.17/` (corte-A/B, fachada-principal/posterior, doble-0/1/2, t28–t30). APK firmadas.
  Falta en la Viwoods: generar un corte y una fachada de una planta real y ver si sirven de base; corregir un trazo a
  mano alzada y ver si se ve como lo dibujó.
- **APK:** /mnt/project-files/apk/Trazario-{viwoods,general}-2.17.apk
- **Pendiente para quien siga:** que Rafael pruebe M25 (2.16.1) y mande registro; según lo que diga de cortes y
  fachadas: actualizar al cambiar la planta, plantas altas (apilar niveles), escaleras, cotas generales en el corte.

### 2.16.1 · 2026-12-10 · versionCode 35 · rama claude/project-thread-iiub2f
- **Qué cambió:** solo **M25 «Arrastrar y elegir por zonas»** (Ajustes → Pantalla de tinta, apagada). Al mover un
  vértice, una puerta/ventana o un mueble, cada cuadro repinta solo donde estaba y donde está lo que se mueve (antes,
  toda la pantalla en cada cuadro). Al elegir algo (tocar o mantener), solo se repintan las marcas de lo que se elige y
  de lo que se suelta. El primer cuadro del arrastre y el soltar siguen pintando todo. Sin cambios en el lápiz ni en
  la tinta rápida.
- **Dónde:** `core/Plano.kt` (`zonasM25`, `pintarPedido`, `zonasArrastre`, `zonasEleccion`, `cajasSeleccion`,
  `recordarPintado`, `motivoM25`; `zonasCambiadas` con parámetros opcionales que por defecto dejan M13 igual),
  `app/Lapiz.kt` (`zonasArrastre`, `m25`), `app/PlanoView.kt` (`alPintar`, medición de cada cuadro, paso 6 de
  «Medir rendimiento»), `app/Medidor.kt` (`cuadro`, `finArrastre`, renglones nuevos de «Uso real»). Prueba nueva
  `ZonasM25Test` (2 escenarios). Detalle en `MEJORAS_TINTA_2.1.md` fila 25.
- **Decisiones de Rafael:** «Dale inicia con todo lo planeado» (plan 2.16 → 2.16.1 → 2.17). Regla suya vigente: lo de
  rendimiento en APK aparte, con interruptor y apagado en la Viwoods hasta que lo pruebe.
- **Interpretaciones mías sin confirmar:** el tope del 55 % de pantalla para pasar a pintar todo; sin repaso de 1.5 s
  tras los cuadros del arrastre (al soltar se pinta todo); con repaso tras un toque por zonas (como M13).
- **Lecciones:** (1) el pase sin pintar (`Grabador`) mide el texto distinto que la pantalla: para comparar cotas entre
  ese pase y el pintado real no se usa el ancho, o toda cota parece «cambiada». (2) La cadena de cotas de un lado con
  vanos va ~36 px más afuera que el margen de M13 (M13 lo tapa con su repaso; M25 lo incluye). (3) `elegirEn` ya pinta:
  no volver a llamar `render()` después o se pierde la comparación. (4) Con el dedo y «dibujar con el dedo» apagado,
  solo los vértices se arrastran; puertas y muebles se mueven con el lápiz (así era desde antes; no se cambió).
- **Pruebas:** `:core:test` 147 pruebas, 0 fallas. `ZonasM25Test`: 24 cuadros por escenario, 15–18 por zonas, 0 píxeles
  distintos contra pintar todo; área media 25 % (vértice de esquina ~48 %, puerta ~22 %, mueble ~12 %, elegir un muro
  3–27 %). APK firmadas. Falta en la Viwoods: prender M25, mover vértices, puertas y muebles, y mandar el registro
  (renglones `[M25]`) y «Medir rendimiento» (paso 6 y «Uso real») para comparar con M25 apagada.
- **APK:** /mnt/project-files/apk/Trazario-{viwoods,general}-2.16.1.apk
- **Pendiente para quien siga:** si Rafael la aprueba, prenderla por defecto. Sigue 2.17: corte y fachada automáticos
  desde la planta y «trazo doble».

### 2.16 · 2026-12-10 · versionCode 34 · rama claude/project-thread-iiub2f
- **Qué cambió:**
  1. **Medir lado por lado:** el teclado de un lado tiene la tecla «›» (abajo a la derecha, junto a ✓): acepta la medida
     y abre el lado siguiente del mismo trazo. Así se mide un cuarto entero sin tocar el plano entre lado y lado.
  2. **Cuarto y muro por medidas:** Biblioteca → Anotar → «Por medidas»: Cuarto (3×3 cerrado con la esquina donde
     tocas) y Muro recto (3 m a la derecha). Se abre el teclado del primer lado; con «›» se siguen los demás.
     También en Buscar («Cuarto por medidas», «Muro por medidas», «Puerta», «Ventana», «Hueco (vano)»).
  3. **Mantener el dedo = menú de lo que hay abajo:** 550 ms quieto sobre un muro, vano, punto, pieza o cuarto lo elige
     y abre junto al dedo un menú con todas las acciones de la barra de lo elegido (Borrar en rojo al final). Solo dedo,
     nunca el lápiz.
  4. **Dos dedos deshacen, tres rehacen:** toque rápido (menos de 320 ms, sin mover ni hacer zoom). Si se movió, es
     zoom/paneo normal y la vista vuelve a donde estaba. Interruptor en Ajustes → Dibujo → «Deshacer con dos dedos»
     (prendido por defecto; `Prefs.gestos`).
  5. **Áreas y muros (cuantificación):** Exportar → «Áreas y muros» (y Buscar). Tabla de locales (área, perímetro,
     altura) y muros por grosor (largo, m² bruto, m² de vanos, m² neto), con totales y «Tabla CSV» Guardar/Compartir
     (abre en Excel o Google Sheets).
  6. **Planta nueva con copia de muros:** en Hojas → Agregar planta, «Empieza con: Calco gris / Copia de los muros».
     La copia trae los muros de la planta de abajo sin vanos, nombres ni alturas, y sus ejes.
  7. **Libreta nueva con plantilla:** al crear una libreta pregunta «¿Con qué hojas empieza?»: Solo una planta; Casa de
     un nivel (planta, fachadas principal y posterior, Corte A-A′); Casa de dos niveles (planta baja y alta, azotea,
     fachadas, cortes A-A′ y B-B′); Local u oficina (planta, fachada principal, Corte A-A′).
- **Dónde:** `core/Plano.kt` (`EstadoTeclado.siguiente`, tecla «next», `porMedidas`, `elegirEn`, `toqueVariosDedos`),
  `core/Cuantificacion.kt` (nuevo), `core/Modelo.kt`/`Formato.kt` (`Prefs.gestos` con defecto), `app/Teclado.kt`,
  `app/PlanoView.kt` (`vigilarMantener`, solo dedo), `app/PantallaPlano.kt` (popover «contexto» y «cuantificar»,
  `agregarHoja(copiar)`), `app/Cuantificar.kt` (nuevo), `app/Hojas.kt`, `app/Biblioteca.kt`, `app/Ajustes.kt`,
  `app/PantallaLibretas.kt` (`elegirPlantilla`), `app/Exportar.kt` (mime csv). Pruebas: `Version216Test` (5).
- **Decisiones de Rafael:** «Dale inicia con todo lo planeado. Que quede profesional, y con buena interfaz» (aprobó el
  plan 2.16 → 2.16.1 → 2.17 del documento de ideas). Antes: «cuando haya una selección deben aparecer en los menús
  convenientes todas las opciones que permite esa edición»; «práctico, minimal y facilísimo».
- **Interpretaciones mías sin confirmar:** el contenido de cada plantilla; la Azotea con calco de la planta baja; la
  copia de muros sin vanos; 2.50 m de altura de muro cuando el local no tiene; 550 ms para «mantener»; 320 ms para el
  toque de dos dedos; CSV con coma y punto decimal (Excel en español de México lo abre bien; si Rafael usa coma decimal
  habría que cambiar a punto y coma); tamaño inicial 3×3 / 3 m del «por medidas».
- **Lecciones:** `Divisor` es una rayita vertical (para barras); para renglones de tabla usar una `View` de 1 px.
  Nada de esto toca el camino del lápiz ni la tinta rápida: mantener y los gestos son solo de dedo (`TOOL_TYPE_FINGER`),
  así que no lleva interruptor M; el de dos dedos sí tiene interruptor normal por si estorba.
- **Pruebas:** `:core:test` 145 pruebas, 0 fallas. APK firmadas (SHA-256 a955066c…cb985e). Capturas Paparazzi de
  tableta en `/mnt/project-files/capturas/2.16/` (t23-siguiente, t24-contexto, t25-cuantificar, t26-planta-nueva,
  t27-por-medidas). Falta en la Viwoods: que mantener con el dedo no choque con «dibujar con el dedo» (con dedo
  dibujando, moverse más de 12 dp cancela), y que el toque de dos dedos no se confunda con la palma.
- **APK:** /mnt/project-files/apk/Trazario-{viwoods,general}-2.16.apk
- **Pendiente para quien siga:** 2.16.1 = R2/R3 (arrastre y toques repintando por zonas) **sola**, con interruptor M25
  (`m25`), marca `[M25]` en el registro y renglón en «Medir rendimiento». 2.17 = corte y fachada automáticos desde la
  planta, y «trazo doble» (ver documento de ideas). M24 sigue esperando el renglón 2b de Rafael.

### 2.15 · 2026-12-10 · versionCode 33 · commit 336fa3f · rama claude/project-thread-iiub2f
- **Qué cambió:**
  1. **Cotas de cómo se divide un lado con vanos:** cada tramo de la cadena (esquina→vano, ancho del vano, entre dos
     vanos, vano→esquina) se toca y abre el teclado con esa medida. Entre dos vanos se mueve el de después; el ancho
     deja fijo el borde de inicio; la posición se mide desde la esquina tocada.
  2. **Huecos y vanos desde la Biblioteca:** pestaña nueva «Vanos» (primera en planta): Puerta, Puerta doble, Puerta
     corrediza, Ventana, Ventana corrediza y «Hueco (vano)». Se elige y se toca el muro: queda centrado donde tocaste y
     se abre el teclado con su ancho. El tipo «Vano» ahora se llama «Hueco (vano)».
  3. **Soldar:** al arrastrar cualquier vértice (también de un cuarto cerrado o uno de en medio) cerca de un vértice de
     otro trazo (18 px), se pega a él y se dibuja un doble círculo que avisa. Al soltar, si son puntas, se unen como
     antes (soldar o T).
  4. **Desoldar («Separar»):** con un punto elegido, «Separar» abre el cuarto en ese punto o parte el trazo en dos.
     Las puntas nuevas quedan «sueltas» (`Forma.suelto`): no se vuelven a unir solas hasta que se arrastran.
  5. **Barra de lo elegido completa:** Separar (punto), Corregir (mano alzada), Cambiar (puerta↔ventana↔hueco, en el
     mismo lugar) y Grosor (muro elegido). Todo también en «Más» si no cabe.
  6. **Trazo a mano alzada (0 %):** ya no se ve segmentado. Se guarda como `Forma.libre`, se pinta como una sola línea
     continua (antes cada pedacito era un lado con remate propio), se mide con su largo total «≈ 5.21 m» en vez de una
     cota por pedacito, solo muestra sus puntas para arrastrar, la goma lo quita completo, y «Corregir» lo vuelve
     geometría limpia (con la corrección de Ajustes, o 50 % si está en 0).
- **Dónde:** `core/Plano.kt` (`EtiquetaTramo`, `tramos`, `tramoDe`, `hitTramo`, `abrirTramo`, campo «sep» con
  `Edicion.vanoRef`; `ponerVanoEn` y `colocando = "vano:<tipo>"`; `imanVertice`, `puntoParaSoldar`, `pintarIman`;
  `separarPunto`; `corregirLibre`; `inkLibre`, `cotaLibre`, `verticeCerca`; `computeAttNuevo` respeta `suelto`;
  `weld` no junta libre con corregido; `cambiarTipoVano`; `EstadoUi.puedeSeparar`, `esLibre`), `core/Modelo.kt`
  (`Forma.libre`, `Forma.suelto`; «Hueco (vano)»), `core/Formato.kt` (`libre`, `suelto` con defecto),
  `core/Reconocimiento.kt` (`Reconocido.libre`; Douglas-Peucker a 0.75 px), `app/Biblioteca.kt` (pestaña Vanos),
  `app/PantallaPlano.kt` (botones y popover «tipovano»), `app/Estilo.kt` (iconos hueco, separar, corregir, grosor).
- **Decisiones de Rafael (sus palabras):** «Cuando inserto una ventana o puerta ya no puedo editar las cotas o medidas
  de cómo se divide, sino solo la medida general». «Agrega inserción de vanos en el muro, o huecos». «Cuando tengo dos
  vértices separados y quiero correrlos para soldarlos no se puede. Tampoco se puede viceversa desoldar». «Cuando haya
  una selección deben aparecer en los menús convenientes todas las opciones que permite esa edición». «El trazo a mano
  alzada está como segmentado, se ve feo, ¿cómo se puede corregir y seguir midiendo conservando la línea original?».
  Pidió también ideas de interfaz y herramientas: documento «Trazario: ideas de interfaz y herramientas»
  (https://claude.ai/artifact/U4HBxPum35De2NLwTmSHB9).
- **Interpretaciones mías sin confirmar:** que «soldar» sea arrastrar y pegar (no un botón); que al separar se abra el
  cuarto (en vez de duplicar el punto); que al cambiar el ancho del vano quede fijo su borde de inicio; que entre dos
  vanos se mueva el de después; que la mano alzada se mida por su largo total y no por lados; el nombre «Hueco (vano)».
  El «trazo doble» (ver la línea original y medir la corregida) quedó como propuesta en el documento, sin hacer.
- **Lecciones:** la cadena de cotas de vanos se pintaba pero nunca se registraba como tocable: lo que se ve y parece
  cota debe poder tocarse. Con el lápiz, agarrar un vértice sigue pidiendo dejarlo quieto (Ajustes → Lápiz → «Mover
  vértices con el lápiz»); no se tocó la entrada del lápiz.
- **Pruebas:** `:core:test` 140 pruebas, 0 fallas (`Version215Test`: tramo esquina→vano, tramo entre vanos y ancho,
  hueco desde la biblioteca, punta que se suelda, esquina de cuarto que se pega, separar sin volver a pegarse, separar
  abre el cuarto, mano alzada continua y corregir). APK firmadas (a955066c…cb985e). Capturas en
  `/mnt/project-files/capturas/2.15/`. **Falta en la Viwoods:** que el arrastre con el círculo de aviso no se sienta
  más lento (es el mismo repintado que ya tenía el arrastre) y probar todo con lápiz y dedo.
- **APK:** `/mnt/project-files/apk/Trazario-{viwoods,general}-2.15.apk`
- **Pendiente para quien siga:** trazo doble; M24 según «Medir rendimiento»; R2/R3.

### 2.14 · 2026-12-10 · versionCode 32 · commit 6574344 · rama claude/project-thread-iiub2f
- **Qué cambió (lo que pidió Rafael con el registro de 2.13.1):**
  1. **Escalímetro:** en tableta vuelve a la esquina de abajo a la izquierda (desde 2.11 estaba un renglón más arriba
     para dejar lugar a la isla de modos, que ya no existe en tableta). En celular sigue arriba de las barras.
  2. **Menú sin repetir:** en tableta el último botón de arriba es **Ajustes** (engrane) y abre Ajustes directo. El
     tipo de hoja (Planta/Alzado/Corte) salió del menú y vive en el botón con el nombre de la hoja; «Vaciar la hoja» se
     fue a la Goma; cotas, áreas y calco quedan solo en Vista; Orto, Eje guía e Imán solo en el riel. En el celular el
     Menú se queda (no caben Vista, Exportar ni el nombre de la hoja) con una entrada «Hojas y plantas».
  3. **Ajustes en páginas:** Dibujo (corrección del trazo, dibujar con el dedo, animaciones), Lápiz, Pantalla de tinta
     (modo de tinta y los interruptores M), Distanciómetro, Respaldo, Diagnóstico (registro y «Medir rendimiento»).
  4. **Plantas:** el botón con el nombre de la hoja abre «Hojas»: Plantas, Alzados y Cortes de la libreta; tocar una la
     abre. «Agregar planta» ofrece Planta alta, Segundo nivel, Tercer nivel, Cuarto nivel, Azotea, Sótano, Mezzanine;
     la planta nueva arranca con la planta abierta como calco gris. «Agregar alzado» ofrece las cuatro fachadas;
     «Agregar corte» nombra solo Corte A-A′, B-B′…
  5. **Goma:** segundo toque a la Goma (como el Lápiz) abre qué borra: **Por partes** (como antes), **Recortar** (solo
     puntas que se pasan, como TRIM) y **Trazo completo**, más «Vaciar la hoja». Se guarda en `Prefs.modoGoma`.
  6. **«El borrador no siempre funciona a la primera»:** tres causas encontradas y corregidas: (a) con el lápiz rápido
     las muestras quedan separadas y la goma podía saltarse una línea delgada entre una y otra; ahora borra a lo largo
     del segmento entre muestras, cada 6 px; (b) con un menú abierto el primer toque de la goma solo cerraba el menú;
     ahora cierra el menú y borra; (c) sin registro no había forma de saber qué pasó: ahora cada gesto de goma que no
     borra nada deja `[Goma] gesto sin borrar: N puntos, el trazo más cercano a X px` (30 primeros).
  7. **«La corrección de trazo… nunca queda en 0»:** era cierto: en 0 % el reconocedor igual enderezaba esquinas,
     ajustaba arcos y aplicaba Orto. Ahora 0 % = **a mano alzada**: solo quita puntos sobrantes (Douglas-Peucker a
     1.5 px), sin arcos ni Orto, y cierra el cuarto si las puntas casi se tocan. De 5 % en adelante, como antes. El
     deslizador dice «0 % · a mano alzada» y en los extremos «A mano alzada» / «Geometría limpia».
  8. **M24 «Copia rápida al tramar» (apagada):** ver abajo.
- **Lo que dijo la medición de Rafael (2.13.1, tres corridas de «Medir rendimiento» y el uso real):**
  - Pintar el plano completo: 103–124 ms con tramado, 16–27 ms sin él. El cálculo del tramado en 8 núcleos ya es
    5.8–6.7 ms (27–48 ms en uno), así que **~80–100 ms son la copia del bitmap** (`getPixels`/`setPixels`).
  - Teoría R6 (avisar a Android solo de un rectángulo): **no se sostiene**, 14–18 ms contra 15–16 ms.
  - Capa rápida, costo por área: 24×24 px 2.6–2.9 ms, 300×300 px 19.3–19.8 ms, franja de todo el alto 13–14.7 ms.
  - Uso real: toques mediana 105–125 ms; trazos por zonas mediana 73 ms; trazo que empieza < 0.9 s tras otro espera
    mediana 83–101 ms (p90 183–196); después de 1.7 s, 14–16 ms.
  - La sesión 2.11.1 con M19 en el mismo registro: retraso medio 438 ms (máx 801), confirma el desastre del eje guía.
- **M24:** si lo que cambió es más de la mitad de la pantalla, se copia la memoria del bitmap de un jalón
  (`copyPixelsToBuffer`/`FromBuffer`) y se trama en formato crudo (rojo y azul cambiados; blanco y negro iguales).
  Mismo dibujo (prueba `TramaTest.crudoIgualQueArgb` y paso 2b de «Medir rendimiento», que lo compara en la tableta).
  Interruptor en Ajustes → Pantalla de tinta → Ajustes finos. **Apagada** por la regla de Rafael (lo nuevo en la
  Viwoods, apagado hasta que él lo pruebe).
- **Dónde:** `core/Plano.kt` (`borrarParte` con `modoGoma`, `ultGoma`, borrar a lo largo del segmento,
  `alGomaVacia`, `distanciaTrazoPx`, `popVisible` ya no se traga la goma); `core/Reconocimiento.kt` (`manoAlzada`,
  `simplificar`); `core/Modelo.kt` + `Formato.kt` (`Prefs.modoGoma`, con defecto); `core/Trama.kt` (`crudo`,
  `cambiarRojoAzul`); `app/Hojas.kt` (nuevo: `PanelHojas`, `PanelGoma`); `app/Ajustes.kt` (`PanelAjustes` en
  páginas, `PanelMenu` sin tipo de hoja ni vaciar); `app/Lapiz.kt` (`SeccionLapiz.armar(parte)`, M24);
  `app/PantallaPlano.kt` (Goma con segundo toque, `panelHojas`, `agregarHoja`, `bMenu` = Ajustes en tableta,
  `margenInferior`); `app/MainActivity.kt` (`irAHoja`); `app/Tramado.kt` (`completoCrudo`); `app/PlanoView.kt`
  (`[Goma]`, paso 2b de `medir`). Pruebas: `Version214Test` (goma rápida, goma vacía avisa, trazo completo, prefs con
  defecto, 0 % = mano alzada), `TramaTest.crudoIgualQueArgb`; `ReconocimientoMejoradoTest.cuartoEnDConCorreccionCero`
  ahora usa 5 % (en 0 % ya no se corrige a propósito).
- **Decisiones de Rafael (sus palabras):** «Se movió de lugar el escalímetro que dice 1m, ya no está en la esquina
  inferior izquierda». «En menú estás repitiendo planta baja, planta alzado corte y ya está en un botón dedicado,
  elimínalo y cámbialo a ajustes, y agrupa ajustes; vaciar hoja puede ir en borrador así como está lápiz, puedes meter
  trim ahora en borrador. Creo que cota ver ocultar cotas, etc. igual lo estás repitiendo, vamos a organizar el menú
  ajustes». «El botón que dice planta está bien planteado… pero estaría bien que pueda agregar planta alta… de una
  forma práctica, entendible y profesional». «Checa si la corrección de trazo funciona, parece que siempre está muy
  fuerte y nunca queda en 0 o mano alzada». «El borrador no siempre funciona a la primera».
- **Interpretaciones mías sin confirmar:** los nombres de plantas y fachadas; que la planta nueva lleve calco de la
  abierta; los tres modos de la goma y que «Recortar» sea el TRIM que pidió; que 0 % ignore también el Orto; que en el
  celular el Menú se quede; que M24 vaya apagada.
- **Lecciones:** antes de culpar al tramado, medir: el cálculo ya era barato y lo caro era la copia. Sin el renglón
  `[Medir]` habríamos seguido optimizando la parte equivocada.
- **Pruebas:** `:core:test` 132 pruebas, 0 fallas. APK viwoods y general compiladas y firmadas (certificado
  a955066c…cb985e verificado con apksigner). Capturas Paparazzi en `/mnt/project-files/capturas/2.14/` (Ajustes,
  Hojas, Goma, Dibujo). **Falta en la Viwoods:** la goma a la primera (mandar registro con `[Goma]` si falla), 0 % en
  el deslizador, agregar Planta alta y cambiar entre hojas, y «Medir rendimiento» con el renglón 2b; si 2b ahorra
  50 ms o más, prender M24 y volver a medir.
- **APK:** `/mnt/project-files/apk/Trazario-{viwoods,general}-2.14.apk`
- **Pendiente para quien siga:** según 2b, prender M24 por defecto; luego R2/R3 (arrastre y toques por zonas).

### 2.13.1 · 2026-12-10 · versionCode 31 · rama claude/project-thread-iiub2f
- **Qué cambió:** nueva prueba **«Medir rendimiento»** en Ajustes → Diagnóstico. En unos 10 s, con el plano abierto,
  mide en la propia tableta:
  1. Pintar el plano completo, con y sin tramar, y cuántos cuadros por segundo da hoy un arrastre.
  2. El tramado en uno y en todos los núcleos, y comprueba que den los mismos píxeles.
  3. La teoría R6: cuadros de Android avisando de toda la vista contra un rectángulo de 300×300, con `FrameMetrics`;
     la prueba dice sola si ayuda (más de 30 % menos).
  4. Cuánto tarda la capa rápida en aceptar 24×24, 300×300 y una franja de todo el alto.
  5. El uso real desde que se abrió la app: toques, trazos, y la espera del trazo siguiente si empieza antes de 0.9 s
     o después de 1.7 s.

  Todo sale en una tarjeta arriba de la pantalla y en el registro con `[Medir]`.
- **Dónde:** `PlanoView.medir`, `Medidor.resumenUso` (guarda los tiempos de la sesión), `Rendimiento.kt`
  (`PanelMedicion`), `PantallaPlano.abrirMedicion`, `Ajustes.kt` (`alMedir`), captura `t15` en `CapturasTest`.
- **Decisiones de Rafael:** «¿La teoría hay forma de medirla?» y «la 2.14, ¿hay forma de medirlo o que agregues una
  herramienta para medirlo y que sepamos si funciona o no?».
- **Interpretaciones mías sin confirmar:**
  - El corte de «sí ayuda» en 30 %.
  - Que la tarjeta ocupe el 42 % de arriba, para dejar plano libre a la prueba de la capa rápida.
  - Que la capa rápida se mida por lo que tarda la llamada: si el panel trabaja después de aceptar el envío, eso no
    lo ve. Para la tinta física, video en cámara lenta.
- **Lecciones:** la prueba de la capa rápida manda el mismo plano que ya se ve, recortado alrededor de los menús y de
  la tarjeta, así que no cambia nada en pantalla.
- **Pruebas:** compilan las dos APK, firma verificada; captura Paparazzi `t15` revisada. No se puede correr la medición
  fuera de la Viwoods.
- **APK:** `/mnt/project-files/apk/Trazario-{viwoods,general}-2.13.1.apk`.
- **Pendiente:** que Rafael la corra con su plano y mande el resultado. Con eso se decide la 2.14 (R2 y R3), y se
  vuelve a medir con la misma prueba.

### 2.13 · 2026-12-10 · versionCode 30 · rama claude/project-thread-iiub2f
- **Qué cambió:** las dos primeras recomendaciones del análisis (`docs/ANALISIS_VIWOODS_2026-12-10.md`), cada una con
  interruptor en Ajustes → Lápiz y pantalla:
  - **M22 «Tramar con todos los núcleos»:** el blanco y negro del plano se calcula en 8 partes a la vez, con los mismos
    píxeles.
  - **M23 «Esperar con el lápiz cerca»:** el repaso del plano y el refresco de calidad esperan mientras el
    digitalizador ve el lápiz.
- **Dónde:** `core/Trama.kt` (nuevo; el tramado sale de `Tramado.kt` para poder probarlo), `TramaTest`, `Tramado.kt`,
  `Lapiz.kt` (`m22`, `m23`), `PlanoView.kt` (`lapizCerca`, `esperarPorLapiz`).
- **Decisiones de Rafael:** pidió el análisis antes de probar. En la tarjeta **eligió «2.13: tramado y lápiz cerca»**
  (2026-12-10).
- **Interpretaciones mías sin confirmar:** las ganancias son estimadas. Toques de ~120 a ~50 ms y tramado de 80–140 a
  20–40 ms, pero no se midió en la Viwoods. Los 500 ms para decidir «lápiz cerca» también son míos.
- **Pruebas:** `:core:test` 126 pasan (`TramaTest`: paralelo = un núcleo en 4 tamaños, incluido 1920×2500). Compilan
  las dos APK, firma a955066c…cb985e. Falta: que Rafael trace y toque, y mande el registro; comparar `[M11] plano
  tramado en …` y «al soltar» contra 2.12.2.
- **APK:** `/mnt/project-files/apk/Trazario-{viwoods,general}-2.13.apk`.
- **Pendiente:** 2.14 con R2 y R3 (arrastrar, colocar y tocar por zonas).

### Análisis de lag en la Viwoods (sin versión) · 2026-12-10 · rama claude/project-thread-iiub2f
- **Qué es:** análisis completo pedido por Rafael antes de probar 2.12.2: `docs/ANALISIS_VIWOODS_2026-12-10.md`.
- **Decisiones de Rafael:** «antes de que yo lo pruebe des un análisis completo… no inventes, investiga, y si tienes
  alguna teoría respaldarla y explicámela».
- **Hallazgos medidos con su registro del 2026-12-09:**
  - Tinta del lápiz al panel: 2–5 ms por punto.
  - «Al soltar» subió de 26–48 ms (2.1/2.2) a 120–170 ms desde 2.3, por el tramado completo de M11 (79–240 ms).
  - Un trazo que empieza menos de 0.9 s después del anterior tiene un retraso máximo de 54 ms de mediana (p90 146 ms);
    pasada 1.7 s, el retraso es de 10 ms.
- **Visto en el código:** cada cuadro de un arrastre (vértice, vano o mueble) repinta y trama la pantalla entera.
- **Recomendaciones, en orden:**
  - R1a: tramado en 8 núcleos, mismos píxeles.
  - R4: no hacer los trabajos de fondo con el lápiz cerca.
  - R2/R3: arrastrar, colocar y tocar por zonas.
  - R1b: dibujar el plano ya en blanco y negro.
  - R5: que la tinta arranque sin esperar al hilo principal (cambio de lápiz, va aparte).
  - R6: invalidar por rectángulos (teoría).
  - R7: biblioteca por páginas en tinta.
- **Pendiente:** que Rafael elija si se arranca con 2.13 (R1a + R4).

### 2.12.2 · 2026-12-10 · versionCode 29 · rama claude/project-thread-iiub2f
- **Qué cambió:** 2.12.1 + **solo M21** «Eje guía con marcas chicas» (Ajustes → Lápiz y pantalla, encendida). En tinta
  electrónica, en vez de la línea punteada de lado a lado: un cuadro de 12 dp en el vértice con el que te alineas y una
  rayita de 16 dp donde el lápiz entró a la guía. Se borran al cambiar de guía y al soltar; al soltar el trazo se pega.
- **Dónde:** `Lapiz.kt` (`guiaMarcas`, `m21`), `Plano.kt` (`prepararGuias` sin listas, guarda los vértices en pares;
  `guiaRefV/H`, `guiaPunta`, `refDe` solo al cambiar la guía), `PlanoView.kt` (`mostrarMarcas`), `GuiasTest.guiaDiceSuVertice`.
- **Decisiones de Rafael:** «Pero como vamos a resolver el eje en Viwoods? Para que no cause lag?». Le puse a elegir
  marcas chicas (recomendada), guía al detenerse 1 s, o solo pegar al soltar.
  **Rafael eligió «Marcas chicas»** en la tarjeta (2026-12-10).
- **Interpretaciones mías sin confirmar:** el tamaño de las marcas (cuadro de 12 dp, rayita de 16 dp).
- **Lecciones:** el costo en la capa rápida va por área: un rect de 20 × 20 px cuesta lo que un punto de tinta; una
  franja de toda la pantalla, no. Las marcas se mandan una por una, nunca la caja que las junta.
- **Pruebas:** `:core:test` 125 pasan. Compilan las dos APK, firma a955066c…cb985e. Falta: Rafael traza con el Eje guía
  encendido en la Viwoods (que no se frene, que los cuadros se borren al soltar) y manda el registro (`[M21]`).
- **APK:** `/mnt/project-files/apk/Trazario-{viwoods,general}-2.12.2.apk`.

### 2.12.1 · 2026-12-10 · versionCode 28 · rama claude/project-thread-iiub2f
- **Qué cambió:** 2.12 + **solo M20** «Guía sin pintar al trazar» (Ajustes → Lápiz y pantalla, encendida). En la Viwoods
  el eje guía ya no dibuja la línea punteada mientras el lápiz toca, ni la calcula: el trazo hace exactamente lo mismo
  que en 2.8.1. Al soltar, el trazo igual se pega a la línea de los vértices. En Android normal no cambia nada.
  Con M20 apagada vuelve la guía de 2.12, pero al soltar ya no tapa las islas.
- **Dónde:** `Lapiz.kt` (`guiaSinPintar`, `m20`), `Plano.kt` (`guiaEnVivo`, `alPegarGuia`, `alinearConGuias` sin listas,
  `cercano` sin crear arreglos por punto), `PlanoView.kt` (`aplicarAjustesNucleo`, `mostrarGuia`), `GuiasTest`.
- **Decisiones de Rafael:** «Con los Ejes activos la viwoods es imposible trazar, por esa razón te dije que hay que
  inventar en base a investigación cómo funciona de forma correcta en Viwoods e reader. Está terrible.» y después
  «Siento que fuimos 5 pasos atrás con la optimización, solo agregaste todo y no cuidaste la optimización en viwoods.
  Debiste investigar y cuidar al máximo lo que teníamos».
- **Revisión de 2.8.1 → 2.12 (qué corre mientras el lápiz toca):** lo único nuevo en el camino del trazo era M19
  (2.9, encendida de fábrica): al bajar el lápiz juntaba todos los vértices en listas; en cada punto buscaba guía;
  y cada vez que la guía cambiaba mandaba tiras de **todo el alto o todo el ancho** de la pantalla por la capa rápida
  y volvía a pintar toda la tinta del trazo. Además esas tiras se reenviaban enteras al soltar, encima de las islas.
  Las islas, la biblioteca, Buscar, el Imán y las animaciones (apagadas siempre en tinta) no corren durante el trazo:
  sus cambios solo repintan un botón cuando su valor cambia de verdad.
- **Interpretaciones mías sin confirmar:** que la lentitud que siente Rafael viene del eje guía (encendido de fábrica
  desde 2.9) y no de las islas; si con 2.12.1 sigue lento con el Eje guía apagado, hay que comparar su registro con
  2.8.1. Que pegar al soltar sin ver la guía le sirve; si no, la siguiente idea es mostrar la guía solo al detener el
  lápiz ~1 s (como la línea recta de Supernote), en otra APK aparte.
- **Lecciones:** M19 rompió la regla «nada se pinta encima mientras el lápiz toca» y salió encendida de fábrica sin que
  Rafael la probara. Toda función nueva en el camino del lápiz: interruptor propio, apagada en tinta hasta su prueba, y
  sin crear objetos por punto. Ver `SIGUIENTES_PASOS.md` §4.1.
- **Pruebas:** `:core:test` 124 pasan (nueva `sinGuiaEnVivoIgualSePega`: ninguna llamada a pintar guía durante el
  trazo y el trazo se pega al soltar). Compilan las dos APK, firma a955066c…cb985e. Falta: Rafael traza en la Viwoods
  con el Eje guía encendido y manda el registro (buscar `[M20]` y los tiempos «al soltar»).
- **APK:** `/mnt/project-files/apk/Trazario-{viwoods,general}-2.12.1.apk`.
- **Pendiente:** si sigue lento, comparar con 2.8.1 trazo por trazo; guía al detenerse (idea, sin hacer).

### 2.12 · 2026-12-10 · versionCode 27 · rama claude/project-thread-iiub2f
- **Qué cambió:** islas más chicas y menos invasivas. Botones de 48 dp **solo con icono** (Orto, Eje guía, Imán,
  Acercar, Alejar, Encuadrar y el resto); al **mantener** un botón aparece su nombre en el aviso. El panel de grosor,
  línea y tipos de línea (Int/Eje/Ext) ya no vive abajo: **se abre tocando otra vez el Lápiz** (y el Lápiz muestra el
  grosor actual en una marca chica; «—» si es línea). Orto, Eje guía e Imán pasan al riel (tableta: Lápiz, Mano, Goma |
  Biblioteca, Nota, Eje | Orto, Guía, Imán); apagados se ven con una diagonal, no en bloque negro. La isla de modos de
  abajo se quitó en tableta; en celular sigue en el botón Modos.
- **Dónde:** `Islas.kt` (`BotonIsla.conNombre`, `marca`, `apagado`; isla con pad 4), `PantallaPlano.kt` (riel,
  `herramientas[0].alTocar`, popover «muro», `alMantener` → `nombreDe`), `Ajustes.kt` (`PanelMuro.arriba`, `tituloRef`).
- **Decisiones de Rafael:** «Siento que quedó muy grande y muy invasivo los menús… haciendo un poco más pequeño los
  iconos, y quitándole algunos textos como orto, eje guía e iman… Línea y tipos de línea y todo ese menú puede
  permanecer en el de lápiz le das otro click y se abre… Acercar y alejar igual sin texto, encuadrar igual».
- **Interpretaciones mías sin confirmar:** que el nombre al mantener basta como ayuda; Orto/Guía/Imán en el riel (no
  en una isla aparte); el tamaño de 48 dp (respeta el mínimo de 44 dp de la tinta).
- **Lecciones:** en `PanelMuro`, las propiedades que usa `init` tienen que declararse antes del `init` (si no, Kotlin
  las vuelve a poner en null después).
- **Pruebas:** `:core:test` 123 pasan; compilan las dos APK, firma verificada; capturas Paparazzi revisadas
  (`/mnt/project-files/diseno/menus-islas-2.12-capturas.png`). Falta verla en la Viwoods.
- **APK:** `/mnt/project-files/apk/Trazario-{viwoods,general}-2.12.apk`.
- **Pendiente:** Rafael reportó que con el Eje guía encendido «la viwoods es imposible trazar» → ver 2.12.1 (M20).

### 2.11.1 · 2026-12-10 · versionCode 26 · rama claude/project-thread-iiub2f
- **Qué cambió:** el icono «Un muro de 15» también en la Viwoods. Rafael: «Pusiste el mismo iconos para Viwoods? Parace que no».
- **Dónde:** `app/src/viwoods/res/mipmap-*/ic_launcher_viwoods.png` (fuente `diseno/icono/muro15-viwoods-768.png`).
- **Lecciones:** la variante viwoods usa un icono **plano** propio (`manifestPlaceholders["icono"]` en `build.gradle.kts`,
  porque su lanzador ponía las capas adaptables sobre fondo negro). Al cambiar el icono hay que regenerar los dos:
  mipmaps adaptables de `main` y el plano de `viwoods` (cuadro redondeado blanco con borde gris y el dibujo al centro).
- **Pruebas:** compilan las dos APK, firma verificada. Falta que Rafael vea el icono en el lanzador de la Viwoods.
- **APK:** `/mnt/project-files/apk/Trazario-{viwoods,general}-2.11.1.apk`.

### 2.11 · 2026-12-10 · versionCode 25 · rama claude/project-thread-iiub2f
- **Qué cambió:**
  - **Menús en islas** (la propuesta que Rafael aprobó): (1) arriba a la izquierda Libretas, el nombre de la hoja (al
    tocarlo: tipo de hoja y vaciar), Deshacer y Rehacer; (2) arriba a la derecha Buscar, Vista, Exportar y Menú (Menú
    queda con Hoja y Ajustes; en celular trae todo); (3) riel de herramientas a la izquierda: Lápiz, Mano, Goma |
    Biblioteca, Nota, Eje (en alzado, Terreno); (4) modos abajo a la izquierda: Orto, Eje guía, Imán, grosor e
    Int/Eje/Ext; (5) la barra de lo elegido arriba de esa fila, al centro; (6) Alejar, Acercar y Encuadrar abajo a la
    derecha. Botones de 64 dp con nombre (52 en celular); lo activo relleno en negro. En celular: Libretas, Deshacer,
    Rehacer | Buscar, Menú arriba; abajo Lápiz, Mano, Goma, Biblioteca y Modos (tarjeta con Orto, Eje guía, Imán y grosor).
  - **Buscar:** escribes «sofá», «dxf», «grosor», «comoda» (sin acento) y sale la herramienta, la opción o cualquiera de
    las piezas de la biblioteca que sirven en esa hoja; un toque la usa. Aquí sí abre el teclado del sistema (es texto).
  - **Imán** (nuevo, encendido): las puntas sueltas de un trazo nuevo se pegan al vértice o muro cercano (`snapEnds`). Se
    apaga en la isla de modos o en Ajustes → Dibujo. Se guarda en `Prefs.iman` (archivos viejos: encendido).
  - **Icono nuevo**: propuesta A «Un muro de 15» (muro rayado con cota y «15» a mano), con fondo blanco y versión monocroma.
  - **Animaciones** (pedidas por Rafael: «animaciones hermosas tipo apple para los android normales… de primer nivel»):
    paneles que aparecen con resorte, botones que se hunden al tocarlos, la herramienta activa da un saltito, la barra de
    lo elegido sube, avisos y teclado flotante aparecen suaves, zoom y Encuadrar animados. **Nunca en la Viwoods**
    (`Estilo.tintaElectronica`) y se apagan en Ajustes → Dibujo → Animaciones (`Prefs.animaciones`).
- **Dónde:** `app/.../Islas.kt` (nuevo: BotonIsla, TituloHoja, Isla, DivisorIsla, Animar, PanelBuscar, Comando),
  `PantallaPlano.kt` (armarHerramientas, onMeasure/onLayout, comandos(), filasModos(), zoomSuave, encuadrar),
  `Ajustes.kt` (PanelMenu con `secciones`, PanelMuro con filas arriba, interruptores Imán y Animaciones, Aviso animado),
  `Controles.kt` (Control se hunde al tocar), `Estilo.kt` (iconos buscar, vista, exportar, orto, guía, imán),
  `core/Modelo.kt` y `Formato.kt` (Prefs.iman y Prefs.animaciones), `Plano.kt` (snapEnds respeta el imán),
  `diseno/icono/generar-muro15.mjs` + SVG/PNG, mipmaps de `res/`, `tools/capturas/CapturasTest.kt` (capturas nuevas).
- **Decisiones de Rafael:** «Si me gusta hazlo» (menús en islas). Del icono no eligió letra: usé la A, que recomendé;
  sin confirmar. «Estás contemplando animaciones hermosas tipo apple para los android normales? De primer nivel. Si».
- **Interpretaciones mías sin confirmar:** en el riel puse **Nota** y **Eje** en lugar de «Cota» y «Texto» de la
  maqueta, porque la app no tiene herramienta de cota libre ni de texto suelto (las cotas salen solas). «Recoger la
  barra» ya no existe: las islas siempre se ven. En tableta de menos de 820 dp el grosor y la referencia van en un solo botón.
- **Lecciones:** Paparazzi no corre animaciones: las capturas ponen `Animar.permitidas = false` o los paneles salen
  transparentes. Un `requestLayout` dentro de la maquetación se pierde: el nombre de la hoja se fija también al crear.
  La escala gráfica deja siempre lugar a la barra de lo elegido para no repintar el plano cuando aparece.
- **Pruebas:** `:core:test` 123 sin fallas (nueva `ImanTest`). Capturas Paparazzi de tableta (incluida una con la vista de
  tinta) y celular revisadas a ojo: nada se encima. Falta en la Viwoods: que las islas no parpadeen al acercar el lápiz
  (la tinta rápida las excluye igual que antes, por `zonas()`), y en un Android normal que las animaciones se sientan fluidas.
- **APK:** `/mnt/project-files/apk/Trazario-{viwoods,general}-2.11.apk` (firma a955066c…cb985e verificada).
- **Pendiente para quien siga:** herramienta de cota libre y de texto (para cumplir la maqueta); inercia al soltar el
  paneo con el dedo en Android normal; quitar el título «Línea de referencia» de la tarjeta de grosor cuando se dibuja
  con línea (viene de antes).

### Propuestas para aprobar (sin versión) · 2026-12-10 · rama claude/project-thread-iiub2f
- **Qué es:** dos imágenes para que Rafael elija antes de programar nada.
  - **Menús en islas, como Shapr3D** (`diseno/propuestas/menus-islas.html`, imagen en
    `/mnt/project-files/diseno/menus-islas-propuesta.png`): (1) arriba a la izquierda Libretas, nombre y tipo de hoja,
    deshacer y rehacer; (2) arriba a la derecha Buscar, Vista, Exportar y Menú; (3) riel de herramientas a la izquierda
    (Lápiz, Mano, Goma, Biblioteca, Cota, Texto); (4) modos abajo a la izquierda (Orto, Eje guía, Imán, grosor,
    Int/Eje/Ext); (5) barra de lo elegido abajo al centro; (6) zoom y Encuadrar abajo a la derecha. En celular, herramientas
    abajo al pulgar y «Modos» agrupa los interruptores. Botones de 64 dp con nombre; lo activo relleno en negro.
  - **Tres ideas de icono** (`diseno/propuestas/icono-tres-ideas.html`, imagen en
    `/mnt/project-files/diseno/icono-tres-ideas.png`): A «Un muro de 15» (muro rayado con cota 15), B «Del trazo al
    muro» (línea a mano que se vuelve muro), C «Esquina con cota» (L de muro con cota y abatimiento de puerta).
- **Decisiones de Rafael:** pidió «los menús… como el Shapr3D que se vea ordenado y bonito» y «Cambia el icono solo con
  una línea de 15 o dame alguna idea mejor». Falta que elija.
- **Interpretaciones mías sin confirmar:** «una línea de 15» = un muro de 15 cm. «Buscar», «Cota», «Texto» e «Imán» en
  los menús son propuestas; hoy no existen como botones sueltos (Imán sería el pegado a vértices/guías).
- **Pendiente para quien siga:** cuando Rafael elija, programar el icono con `diseno/icono/generar.mjs` (trazo a mano real)
  y los menús en `PantallaPlano.kt` con capturas Paparazzi en celular y tableta. Los menús nuevos deben quedar en las
  zonas excluidas de la tinta rápida (`zonasCopia`).

### 2.10 · 2026-12-10 · versionCode 24 · rama claude/project-thread-iiub2f
- **Qué cambió:** la Biblioteca pasa de 58 piezas y 19 símbolos a **212 piezas y 52 símbolos** (264 en total).
  - Planta, por cuarto: Recámara 21, Sala 20, Comedor 14, Cocina 23, Baño 16, Closet 9, Vestíbulo 7, Terraza 12,
    Cochera 10 y tres cuartos nuevos: **Oficina** 12, **Lavado** 10 y **Gimnasio** 6 (litera, cuna, tocador, escritorio
    en L, sofá en L, pianos, chimenea, tapete, mesas de 2 a 10, mesa ovalada, barra con bancos, cava, gabinetes 30/45/90 y
    esquinero, tarja doble, parrillas 4 y 5, horno, lavavajillas, refri dúplex, campana, isla con tarja, excusado
    suspendido, lavabo doble, pedestal, ovalín, mingitorio, bidet, regaderas, tina exenta, hidromasaje, vestidor en L,
    mesas de juntas, recepción, lavadora/secadora, lavadero, tendedero, sombrilla, hamaca, jacuzzi, fogatero, pickup,
    bicicleta, cajones de estacionamiento normal y para discapacidad, caminadora, elíptica, etc.).
  - Vegetación: Árboles 7, Jardín 9 y el grupo nuevo **Exterior** 5 (alberca, fuente, andador de piedras, macetero,
    jardinera redonda).
  - Alzado: la pestaña Fachada ahora tiene títulos **Puertas** 6, **Ventanas** 7 y **Fachada** 7 (puerta de vidrio,
    corrediza de vidrio, portón seccional y de herrería, ventana fija, de baño, abatible, proyectante, ventanal,
    barandal de vidrio, toldo, escalones, lámpara de muro, celosía, bajada pluvial). Entorno: **Personas y autos** 5
    y **Vegetación** 6 (persona sentada, niño, auto, bicicleta, árbol alto, pino, maceta).
  - Símbolos nuevos: eléctrico (contacto doble, con tierra, 220 V, apagador de escalera y doble, arbotante, spot,
    colgante, ventilador, TV, datos, teléfono, timbre, interfón, detector de humo, medidor), hidráulico (llave de
    paso, válvula check, bajada pluvial, sube tubería, tinaco, cisterna, medidor, bomba), grupos nuevos **Gas** y
    **Clima**, y en Anotar: nivel de piso, pendiente y columna redonda.
  - Nombres de cuarto que ahora abren su grupo: lavandería/cuarto de lavado/servicio → Lavado; despacho/oficina →
    Oficina; gym → Gimnasio; estancia/cuarto de TV → Sala.
- **Dónde:** `core/.../CatalogoMas.kt` (nuevo, todos los dibujos nuevos), `Muebles.kt` (las ayudas de dibujo pasaron de
  `private` a `internal`; ESPACIOS/VEGETACION/ALZADO suman las listas nuevas; `ALZADO_FACHADA = 3` dice cuántos grupos
  de ALZADO van en la pestaña Fachada; `seApoya` usa `CatalogoMas.alzadoSinApoyo`: ventanas, toldos y lámparas quedan
  donde se tocan), `Elementos.kt` (33 símbolos más al final de `Simbolos.TODOS`), `Biblioteca.kt` (Fachada y Entorno
  muestran varios grupos con título).
- **Decisiones de Rafael:** «Agrega muchísimo más biblioteca de muebles, y de toda la galería, que haya muchísimo donde escoger».
- **Interpretaciones mías sin confirmar:** qué piezas y medidas estándar (México) elegí; los dibujos son esquemáticos en
  el estilo de los de antes. Los textos dentro de las piezas solo usan letras de Windows-1252 (el DXF va en esa página):
  por eso el cajón para discapacidad dice «D» y la alberca lleva ondas en vez de «≈».
- **Lecciones:** ninguna clave vieja cambió (los archivos de antes abren igual; hay prueba). ALZADO cambió de 2 a 5
  grupos: quien use `ALZADO[i]` debe usar `ALZADO_FACHADA`.
- **Pruebas:** `:core:test` 121 pruebas sin fallas. Nueva `CatalogoTest`: claves únicas, ninguna pieza con números
  raros ni fuera de su caja (también con otras medidas), claves viejas presentes, alias de cuartos, y una hoja de
  muestra con todas las piezas (`/mnt/project-files/muestras/biblioteca-2.10.png`) que revisé a ojo. Falta ver en la
  Viwoods que la Biblioteca con más piezas abre y se desplaza fluida.
- **APK:** `/mnt/project-files/apk/Trazario-{viwoods,general}-2.10.apk` (firma a955066c…cb985e verificada).
- **Pendiente para quien siga:** imagen de menús estilo Shapr3D para aprobar; tres propuestas de icono; que Rafael
  pruebe 2.8.1/2.9 (punto al acercar, escritura fantasma, guía) y 2.10 (Biblioteca).

### 2.9 · 2026-12-10 · versionCode 23 · rama claude/project-thread-iiub2f
- **Qué cambió:**
  1. **Orto al arrastrar un vértice:** si el lado hacia un vértice vecino queda a menos de 12 px de ser horizontal,
     vertical, o a escuadra/paralelo con el lado siguiente del vecino (sirve en cuartos girados), el vértice se pega
     ahí y se ve una guía punteada con un cuadrito en el vecino. Con los dos vecinos pegados queda en el cruce (esquina
     a 90° exacta). Se apaga con **Orto** (Ajustes). No toca la tinta.
  2. **M19 «Eje guía al trazar»** (Ajustes → Lápiz y pantalla, encendida): al bajar el lápiz se guardan, ordenadas, las
     x y y en pantalla de los vértices visibles y del punto de arranque; en cada punto se busca la más cercana por
     búsqueda binaria (entra a 8 px, sale a 14 px). Si hay alineación sale una línea punteada vertical u horizontal.
     En Viwoods se pinta en el bitmap de la capa rápida y se manda solo la tira (recortada alrededor de los menús); al
     quitarla se repone la tira desde el plano y se repinta la tinta que la cruzaba. Al soltar, cada vértice del trazo a
     menos de 10 px de la línea de un vértice existente se pega a ella, y los lados rectos verticales/horizontales que
     salen de él se mueven juntos.
- **Dónde:** `Plano.ortoVertice`, `guias`, `pintarGuias`, `prepararGuias`, `cercano`, `guiaEn`, `quitarGuias`,
  `alinearConGuias`, `alGuia`, `ejeGuia`; `PlanoView.mostrarGuia`, `pincelGuia`; `AjustesLapiz.ejeGuia` (`m19`).
- **Decisiones de Rafael:** «Cuando toco el vértice quiero que en algún momento se alinee con el otro vértice para que
  quede en 90° modo orto y que se pueda desactivar»; «si quiero trazar una nueva línea salga un eje guía … bien
  optimizado … respuesta casi inmediata». En el mismo mensaje pidió: icono nuevo («solo con una línea de 15 o dame
  alguna idea mejor»), «muchísimo más biblioteca de muebles y de toda la galería», ideas AAA y menús «como el Shapr3D».
- **Interpretaciones mías sin confirmar:** que «se pueda desactivar» es con el Orto que ya existe; que las guías son
  verticales/horizontales de pantalla (no a lo largo de muros girados); «una línea de 15» = un muro de 15 cm.
- **Lecciones:** la guía durante el trazo no puede invalidar la vista: va por la capa rápida igual que la tinta.
- **Pruebas:** 119 pruebas de `:core` pasan. Nueva `GuiasTest` (esquina que se pega a 90° con dos guías, cuarto
  girado 0.5 rad, nada con Orto apagado, trazo que se pega a la x de un vértice y la guía que aparece y se quita).
  **Falta en la Viwoods:** que la guía salga sin retraso, que desaparezca limpia y que el trazo no se sienta más lento.
  Marca `[M19] eje guía: vertical/horizontal` (5 primeras).
- **APK:** `/mnt/project-files/apk/Trazario-{viwoods,general}-2.9.apk`.
- **Pendiente para quien siga:** 2.10 biblioteca grande; imagen de los menús tipo Shapr3D (islas en las esquinas,
  herramientas según lo elegido, esquina de modos con estado, iconos rellenos) para que Rafael la apruebe antes de
  programarla; tres propuestas de icono; Rafael no ha dicho si 2.8.1 quitó el punto.

### 2.8.1 · 2026-12-09 · versionCode 22 · rama claude/project-thread-iiub2f (y 2.5.1, versionCode 21)
- **Qué cambió (solo esto, encima de 2.8):** **M18 «Tocar solo con presión»** (Ajustes → Lápiz y pantalla, encendida,
  solo Viwoods, necesita M10). El «bajó el lápiz» (ACTION_DOWN) y los movimientos del digitalizador sin trazo abierto
  ya no empiezan el trazo al instante: pasan por la presión firme de M10 (3 lecturas y 30 ms). Si se levanta antes,
  se descarta sin pintar ni llegar al núcleo. Apagada = 2.8.
- **También:** `Trazario-*-2.5.1.apk` = `origin/main` (2.5) exacto con versionCode 21 y versionName 2.5.1, compilado
  desde un worktree sin commit, para que Rafael compare encima de su instalación sin desinstalar (sus libretas se
  quedan; la 2.5 lee los archivos de la 2.8: `Formato` ignora la clave `areas`).
- **Decisiones de Rafael:** tras probar 2.8: «Cuando acercas el lápiz ahora aparece un punto antes de tocar, es
  incómodo, ya se había resuelto»; «tiene cierres inesperados, me pasó al momento de seleccionar una línea»; con M17
  apagada el punto **no** desaparece; «empeoró el rendimiento, a veces borra, o no quiere borrar, también tarda mucho
  en ocasiones. Y ya tuve algunas escrituras fantasmas sin tocar la pantalla a poca distancia».
- **Lo que dice su registro (2026-12-09, 2.5 a las 15:34 contra 2.8 a las 18:08 y 18:14):**
  - Al soltar, mediana 124 ms en las dos; retraso del lápiz igual. El tramado M11 de pantalla completa (1920×2500)
    cuesta 120–200 ms cada vez y viene desde 2.3: es lo más caro que hay.
  - El cierre (~18:10) no dejó línea `CIERRE`: no fue una excepción de Java de la app (probable cierre del sistema,
    **sin confirmar**). En el registro no aparece ninguna sesión de 2.6 ni de 2.7.
  - Hay trazos que empiezan con ACTION_DOWN del digitalizador con presión 0 (`Nativo inicio … p=0`), que se saltaban
    M10: M10 solo actuaba cuando el trazo empezaba por HOVER_MOVE (10 confirmaciones en 114 trazos de 2.5). Trazos
    cortos con tinta: 22 de 114 en 2.5, 24 de 68 en 2.8. El ruido del lápiz que se acerca llega con presión de
    350–416 (de 1024), así que el umbral de 6 no lo separa: lo separa el tiempo sostenido de M10.
  - M17 sí deja el panel en GL16 (`real 3`) y la tinta salió por la capa rápida (lápiz→panel ~2 ms).
- **Interpretaciones mías sin confirmar:** que el punto y la escritura fantasma son esas bajadas sin presión; que los
  toques reales con el lápiz duran más de 30 ms (como ya exige M10 a los trazos que empiezan por HOVER_MOVE).
- **Lecciones:** antes de culpar al código nuevo, comparar el registro por sesión (versión, tiempos al soltar, trazos
  cortos con tinta). Una bajada del digitalizador no prueba que el lápiz toque: solo la presión sostenida.
- **Pruebas:** 116 pruebas de `:core` pasan (nueva `EleccionFuzzTest`: toca 1, 2 y 3 veces cada punto y cada lado de
  varios planos, con arcos, muros, cuartos y cruces, y pide el estado y alarga: sin cierres). Compila y firma. **Falta
  en la Viwoods:** que no salga el punto ni la escritura fantasma, que los toques para elegir sigan funcionando y que
  el trazo no pierda el arranque. Marcas `[M18] bajada del lápiz con presión N` y `[M10] punto fantasma evitado (se
  levantó antes de la presión firme)`.
- **APK:** `/mnt/project-files/apk/Trazario-{viwoods,general}-2.8.1.apk`; comparación `Trazario-*-2.5.1.apk`.
- **Pendiente para quien siga:** si con 2.5.1 Rafael también ve el punto o la lentitud, no es por 2.6–2.8. Revisar
  «a veces borra, o no quiere borrar» contra el recorte de la goma (2.6: si el gesto empieza en una colita, solo
  recorta colitas). Acelerar el tramado M11 (getPixels/setPixels de 19 MB por pasada).

### 2.8 · 2026-12-09 · versionCode 20 · rama claude/project-thread-iiub2f
- **Qué cambió (solo esto, encima de 2.7):** **M17 «Como las apps nativas»** (Ajustes → Lápiz y pantalla, encendida de
  fábrica, solo Viwoods). El lápiz ya no cambia el modo de la pantalla: el panel se queda en GL16 (el de fábrica, el
  de los botones nítidos) y la tinta y el muro salen por la capa rápida de Viwoods (`renderWriting`), que es rápida
  por sí sola. Así trabajan WiNote y el SDK no oficial. Los gestos del dedo (mover, zoom) y arrastrar un vértice
  siguen pidiendo FAST mientras duran, y a los 900 ms quieto se vuelve a GL16 (M12 no aplica con M17). Apagada = 2.7
  exacto.
- **Por qué (investigación, no suposición):**
  1. El SDK no oficial (`vw_ink_sdk_unofficial` 0.2.0) y su app de ejemplo logran latencia de app nativa **sin llamar
     nunca** `setPictureMode`: su `setDisplayMode` es opcional y el ejemplo no lo usa.
  2. ForestNote documenta que la capa de escritura de Viwoods se compone **encima** de las vistas de Android: la tinta
     no depende del modo global.
  3. En Trazario, `setPictureMode` entró en 1.7 junto con el arreglo del orden al soltar (muro antes de
     `onWritingEnd`), así que nunca se probó por separado si FAST hacía falta para el lápiz. En 1.2 (la tinta que
     Rafael aprobó «sin lag ni parpadeos») no se cambiaba el modo.
  4. Lo gris de los botones viene de FAST: con M12 el panel se quedaba en FAST siempre, y cada repintado de un menú
  salía en 1 bit. M16 lo arreglaba cambiando de modo y por eso parpadeaba.
- **Dónde:** `PlanoView.comoNativas`, `modoRapido(porLapiz)`, `quedarseRapido`, `empezarEscritura`, `iniciarTinta`;
  `AjustesLapiz.comoNativas` (`m17`); `EnoteViwoods.metodos()` (lista al registro los métodos de `ENoteSetting` con
  Mode/Refresh/Region/Rect/AutoDraw/Epd/Waveform/Update, para seguir investigando).
- **Decisiones de Rafael:** preguntó «¿Por qué en las apps nativas no sucede? Ahí sí puedo escribir muy bien sin
  parpadeos y con los botones nítidos, ¿no podemos igualarlo o mejorarlo?». Sigue en pie su regla de 2.7: no cambiar
  el modo del panel por la interfaz.
- **Interpretaciones mías sin confirmar:** que la capa rápida se ve igual de rápida con el panel en GL16 en la AiPaper
  de 10.65" (está probado en la AiPaper Mini y en Trazario 1.2–1.6, no en 2.x); que el regreso a GL16 tras mover el
  plano con el dedo no se nota (el lienzo ya es de 1 bit con M11).
- **Lecciones:** si dos cambios entran juntos (1.7: orden al soltar + FAST), luego no se sabe cuál de los dos servía.
- **Pruebas:** 115 pruebas de `:core` pasan; compila y firma (certificado a955066c…). **Falta en la Viwoods:** que la
  tinta y el muro salgan igual de rápido, que los botones se vean nítidos y que nada parpadee al acercar o alejar el
  lápiz. En el registro: `[M17] como las apps nativas…` (con la lista de métodos) al abrir y `[M17] el lápiz no cambia
  el modo (panel en N, real M)` en los 3 primeros trazos (real debería ser 3).
- **APK:** `/mnt/project-files/apk/Trazario-viwoods-2.8.apk` y `Trazario-general-2.8.apk` (la general no cambia).
- **Pendiente para quien siga:** si el dedo al mover el plano parpadea al volver a GL16, mandar el movimiento por la
  capa rápida en vez de FAST. Siguiente experimento posible, aparte y con interruptor: la vista previa del firmware
  (`addAutoDrawRect`, «MIPI auto-draw» del SDK no oficial), que dibuja la tinta sin pasar por la app.

### 2.7 · 2026-12-09 · versionCode 19 · rama claude/project-thread-iiub2f
- **Qué cambió:**
  1. **Se quitó M16 «Menús nítidos»** por completo: `PlanoView.kt` y `Lapiz.kt` quedaron idénticos a 2.5. El panel se
     porta como en 2.5 (los botones siguen viéndose como en modo rápido).
  2. **Alargar (extend):** con un trazo elegido (o la punta elegida), «Alargar» lleva cada punta suelta, en su dirección,
     hasta el primer muro o línea de enfrente (máx. 30 m) y la deja unida en T (el muro de enfrente se parte ahí).
  3. **Redondear (fillet con radio):** con un punto elegido que es esquina de dos lados rectos, «Redondear» abre el
     teclado flotante con «Radio»; los lados se acortan hasta las tangentes y entre ellas va un arco (bulge). Si no
     cabe, avisa con el radio máximo. Funciona en trazos abiertos y cuartos cerrados.
  4. **Esquina (fillet 0):** con la punta suelta de un trazo elegida, si hay otra punta suelta a menos de 2 m, «Esquina»
     lleva las dos al cruce de sus lados (alarga o recorta) y las suelda en un solo trazo.
  5. **Diagonal:** con un punto de un cuarto de 4 lados elegido, «Diagonal» abre el teclado (o recibe el láser) con la
     diagonal de ese punto al opuesto; los 4 lados conservan su medida, cambian los ángulos. Quedan fijos ese punto y
     la dirección de su lado. Si es imposible, avisa entre qué medidas debe estar.
- **Dónde:** `Plano.alargar`, `puntasAlargables`, `destinoAlargar`, `esEsquinaRecta`, `pedirRadio`, `redondear`,
  `parejaEsquina`, `unirEsquina`, `pedirDiagonal`, `aplicarDiagonal`; teclado tipos `"radio"` y `"diag"`; `EstadoUi`
  (`puedeAlargar`, `puedeRedondear`, `puedeEsquina`, `puedeDiagonal`); botones en la barra de lo elegido
  (`PantallaPlano`) e iconos `alargar`, `redondear`, `esquina`, `diagonal` (`Estilo`).
- **Decisiones de Rafael:** de M16: «Es justo lo que no quería, que cuando se acerque haya parpadeo y cuando se aleje
  también, por eso te dije que solo afecte al lienzo. Si no se puede déjalo como estaba.» → se quitó. De lo propuesto:
  «implementa lo que me dices» (alargar, redondear/esquina y diagonal, con los gestos propuestos en 2.6).
- **Interpretaciones mías sin confirmar:** diagonal solo en cuartos de 4 lados (con más lados una diagonal no basta);
  la esquina busca pareja a menos de 2 m y cruce a menos de 5 m.
- **Lecciones:** M16 (pasar a GL16 y volver a FAST) hace parpadear el panel cada vez que el lápiz se acerca y se
  aleja. **No cambiar el modo del panel para la interfaz.** Si se vuelve a intentar que los botones se vean mejor,
  que sea sin tocar el modo (por ejemplo, botones dibujados ya en blanco y negro puros), con interruptor.
- **Pruebas:** 115 pruebas de `:core` pasan. Nueva `EmpalmeTest` (alargar con deshacer, redondear en L con línea y
  muro, radio que no cabe, redondear esquina de cuarto, esquina con puntas cortas y pasadas, diagonal que deja a
  escuadra un rombo y diagonal imposible); PNG en `/tmp/empalme`.
- **APK:** `/mnt/project-files/apk/Trazario-viwoods-2.7.apk` y `Trazario-general-2.7.apk` (misma firma). **No usar
  la 2.6** (trae M16).
- **Pendiente para quien siga:** que Rafael pruebe alargar, redondear, esquina y diagonal; diagonal en cuartos de
  más lados (pediría elegir el segundo punto); mostrar la diagonal medida como cota.

### 2.6 · 2026-12-09 · versionCode 18 · rama claude/project-thread-iiub2f
- **Qué cambió:**
  1. **Recortar con la goma (como TRIM de AutoCAD).** Si la goma empieza sobre una «colita» (la punta de un trazo que
     se pasa de otro muro), en todo ese gesto solo quita colitas: cruzándola, pasándola a lo largo o con un garabato,
     el muro que cruza se queda. Al recortar las dos puntas de una L, los dos trazos se sueldan y la esquina queda
     limpia. Si la goma empieza sobre un muro normal, borra por partes como siempre. Aviso la primera vez.
  2. **Áreas ocultables** como las cotas: ☰ → Vista → «Áreas». Ocultas, al tocar un trazo o un cuarto se ve la suya.
     El nombre y la altura del local siempre se ven. El DXF, DWG y PDF no cambian (llevan sus áreas siempre).
  3. **M16 «Menús nítidos»** (quitada en 2.7: parpadeaba) (Ajustes → Lápiz y pantalla, encendida de fábrica, solo Viwoods): con M12 el panel se
     quedaba en modo rápido y los botones se veían grises. Ahora, 900 ms quieto, pasa a GL16, repinta **solo los
     menús** y a los 450 ms vuelve a modo rápido. El lienzo no se invalida. Apagada = 2.5 exacto.
  4. **Cotas más rápidas:** `chocaEtiqueta` (dónde poner cada cota sin encimarla) descarta por distancia antes de
     muestrear y ya no arma listas. Mismo dibujo exacto (`HuellaPintadoTest`: huella SHA-256 de todas las
     operaciones de dibujo idéntica antes y después en 9 escenas y zooms).
- **Dónde:** `Plano.borrarParte`, `esColita`, `hitColita`, `tocaOtro`, `alternarAreas`, `areaDe`, `chocaEtiqueta`;
  `Borrador.tramo` (sale de `recortar`); `Prefs.areas` (+ `Formato`); `PlanoView.nitidezPronto`/`pasadaNitida`;
  `PantallaPlano.alMenusNitidos`/`invalidarTodo`; `AjustesLapiz.menusNitidos` (`m16`); `PanelMenu` (interruptor Áreas).
- **Decisiones de Rafael:** «cuando un trazo se pase de línea pueda hacer TRIM como autocad pero de una forma fácil,
  con el borrador»; «el área está todo el tiempo activo, no se oculta como las cotas»; «dejar más HD los botones de
  menú … y el lienzo siga funcionando igual … ten mucho cuidado de no romper nada»; optimizar «algo verídico sin
  suponer». También pidió alargar (extend) y empalme (fillet) «solo que no sé de qué forma»: se le propuso la forma,
  **sin implementar** hasta que elija.
- **Interpretaciones mías sin confirmar:** que «ocultar el área» deja visibles el nombre y la altura del local; que
  lo gris de los botones viene de M12 (panel fijo en FAST) y no del dibujo de los botones.
- **Lecciones:** `weld(q)` recorre `shapes`: si `q` sigue en la lista, en la segunda pasada se suelda consigo mismo y
  duplica un vértice. Sacar la pieza antes de soldarla. (`soltarVertice` llama `weld(s)` con `s` aún en la lista: revisar.)
- **Pruebas:** 110 pruebas de `:core` pasan. Nuevas: `RecorteTest` (4: punta con línea y muro en 4 gestos, L,
  cruz, borrar por partes igual), `AreasOcultasTest`, `HuellaPintadoTest`, `BancoSoltarTest`. Banco (JVM, mediana de
  60 casas de 9 cuartos, soltar por zonas): **11.89 → 9.65 ms** por casa (−19 %; el 6.º trazo 2.72 → 2.00 ms);
  pintar en caliente 2.77 → 0.73 ms. Perfil: `chocaEtiqueta` pasó de 575 a 62 muestras. **Falta en la Viwoods:**
  M16 (que los menús se vean nítidos y el lienzo no parpadee; marca `[M16]`), y el recorte con el lápiz real.
- **APK:** `/mnt/project-files/apk/Trazario-viwoods-2.6.apk` y `Trazario-general-2.6.apk` (misma firma).
- **Compilado en:** entorno de nube de esta cuenta (red sin restricción), SDK en `~/android-sdk`, firma en `~/firma/`
  con `TRAZARIO_FIRMA` (Rafael la adjunta en cada sesión nueva; nunca a git ni a project-files).
- **Pendiente para quien siga:** alargar y empalme según lo que elija Rafael; que pruebe M16 y el recorte; revisar
  `soltarVertice` + `weld`; candidato medido pero no tocado: `Js.sin` (StrictMath) es lo que más tarda al soltar
  (ruido del trazo a mano); cambiarlo a `Math.sin` movería el temblor en el último decimal y rompería la paridad.

### Documentación de traspaso · 2026-12-09 · sin versión · rama claude/project-thread-bktscd
- **Qué cambió:** se consolidó la documentación al estado 2.5 para que cualquier cuenta siga sin preguntar: `CLAUDE.md`
  con la regla obligatoria de documentar, esta bitácora, `docs/SIGUIENTES_PASOS.md` al día, `README.md` y la memoria
  del proyecto con un punto de entrada (`trazario-LEEME-PRIMERO.md`).
- **Decisión de Rafael:** «Documenta todo para que otra cuenta pueda seguir y que entienda que también tiene que
  documentar para que cualquier cuenta esté enterada de todo.»
- **Pendiente:** juntar las ramas en `main` (PR de esta rama) cuando Rafael lo apruebe.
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
