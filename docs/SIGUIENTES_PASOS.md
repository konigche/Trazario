# Trazario · Guía para continuar el proyecto

> Estado al 12 de diciembre de 2026, versión **2.22** (versionCode 43, rama `main`) de la app Android. El detalle de cada versión está en `docs/BITACORA.md`.
> Escrita para que otra cuenta (persona o Claude) tome el repo completo sin preguntar nada.
> Léela después de `docs/BITACORA.md` (historial, ramas, decisiones y lecciones) y junto con `HANDOFF.md`
> (modelo de datos de fondo) y `docs/MIGRACION_KOTLIN.md` (plan del port).
>
> **Regla obligatoria (ver `CLAUDE.md`):** al terminar cualquier cambio, documenta en `docs/BITACORA.md` y corrige
> aquí lo que haya quedado viejo. Un cambio sin documentar no está terminado.

---

## 0. Cómo usar esta guía

1. Lee `docs/BITACORA.md`, luego §1 (estado) y §2 (cómo se trabaja). Con eso ya puedes compilar y entregar.
2. Antes de tocar la interfaz, lee §3 (calidad gráfica). Antes de tocar entrada o pintado, lee §4 (Viwoods).
3. Las 11 funciones de §6 ya están hechas (1.8 a 2.0). Lo que sigue está en §6.1 «Siguiente trabajo».
4. Reglas que no se negocian: §2.6.
5. Al terminar: §2.7 (documentar).

---

## 1. Estado actual

### 1.1 Qué es

App de levantamientos arquitectónicos. Se dibuja a mano alzada con el lápiz; al soltar, el trazo se vuelve polígono de rectas y curvas con muros con grosor, cotas editables con un teclado flotante y exportación a DXF y DWG. **Se ve dibujada a mano pero por dentro es exacta como un CAD.** Dispositivo principal: tableta de tinta electrónica **Viwoods AiPaper** (Android 13). También funciona en tabletas y celulares Android normales.

### 1.2 Dónde está cada cosa

| Ruta | Qué es |
|---|---|
| `web/` | Prototipo web original ("Trazo"). Es el **oráculo de paridad**: el núcleo Kotlin se portó 1:1 desde `web/src/app.js`. |
| `android/core/` | Módulo JVM puro (sin Android): geometría, reconocimiento, solver, uniones, render a un `Lienzo` abstracto, DXF, DWG R2000, libretas. Todo se prueba con JUnit. |
| `android/app/` | App Android con Views propias (sin AndroidX ni Compose). Pantallas, controles, tinta rápida de Viwoods, exportar. |
| `android/app/src/viwoods/` | Recursos solo de la variante Viwoods (icono PNG de fondo blanco). |
| `testdata/` | Vectores JSON de la web para las pruebas de paridad. |
| `tools/` | Prueba de humo de la web, validadores de DXF y DWG. |
| `diseno/icono/` | Icono fuente (1024 px). |
| `docs/` | Planes y esta guía. |

Archivos clave del núcleo (`android/core/src/main/kotlin/trazario/core/`):

- `Plano.kt` (≈1 200 líneas): el estado del plano y toda la interacción. Entrada (`down/move/up`), selección (`selId`, `selLado`, `selPunto`), teclado flotante (`openPad`, `key`, `closePad`), pintado (`pintar`, `render`, `pintarPedido`), uniones (`computeAttNuevo`, `weld`, `patchT`, `limpiarCruces`), estado para la UI (`estadoUi()`, `teclado()`). Callbacks hacia la app: `alPintar`, `alPedirPintar`, `alGesto`, `alTinta`, `alCancelarTinta`, `alUi`, `alAviso`, `alGuardar`, `alPrefs`.
- `Modelo.kt`: `Pt`, `Poli`, `Forma` (pts, bulge, ths, fixed, att, refs, cara), `Union`, `Vista`, `Prefs`.
- `Formato.kt`: JSON guardado (hoja v2) y preferencias. **Todo campo nuevo se lee con valor por defecto** para que los archivos viejos sigan abriendo.
- `Reconocimiento.kt`, `Solver.kt`, `Muros.kt`, `Geometria.kt`: lo exacto.
- `DxfNuevo.kt`: DXF R12 en metros (capas MUROS, EJES, LINEAS, COTAS). `EscritorDwg.kt`: lee ese DXF y escribe DWG R2000 propio (validado en el AutoCAD de Rafael).
- `Libreta.kt`: libretas y hojas en disco, papelera.

Archivos clave de la app (`android/app/src/main/java/trazario/app/`):

- `PlanoView.kt`: el lienzo. Bitmap del plano, tinta provisional, **entrada nativa de Viwoods** con defensa contra toques fantasma, reconciliación de la capa rápida. Lo más delicado del proyecto (§4).
- `PantallaPlano.kt`: pastillas flotantes (historial, herramientas, documento, zoom, selección), popovers, teclado, aviso, maquetación.
- `Controles.kt`, `Estilo.kt` (colores, iconos SVG propios), `Ajustes.kt` (tarjetas, filas, Ajustes), `Teclado.kt`, `PantallaLibretas.kt` (inicio tipo libreta), `Tinta.kt` (puente por reflexión a `ENoteSetting` y `Registro`), `Medidor.kt` (tiempos por trazo al registro), `Exportar.kt`.

### 1.3 Lo que ya funciona (hasta 2.0; lo de 2.1 a 2.5 está abajo)

- Trazo a mano alzada → rectas y curvas, orto, corrección ajustable.
- Muros 10–30 cm, línea de referencia interior/eje/exterior (por defecto interior), por trazo o **solo un muro**.
- Uniones en L, T y cruz limpias (`patchT` + `limpiarCruces`), soldado de extremos cercanos.
- Cotas editables con teclado flotante, ancla, "la medida manda" (solo se mueve lo afectado) o Escuadra.
- Elegir y borrar vértices sin romper el polígono; borrador por partes.
- **Ocultar cotas** (botón en la pastilla de documento y en Ajustes): ocultas, al tocar un trazo se ven solo las suyas.
- **Tocar una cota con el dedo** abre el teclado (el dedo no dibuja salvo que se active en Ajustes).
- **Barra que se recoge** en tableta (queda como la del celular, con el botón de muro). Desplegada, los 7 grosores van agrupados en un botón con lista.
- **Puertas y ventanas** (1.8): tocar un muro → botón de puerta en la pastilla → tipo (puerta, doble, corrediza, ventana, ventana corrediza, vano) → ancho y distancia a la esquina en el teclado flotante. Se arrastran a lo largo del muro, se voltean (abatir hacia dentro/fuera y mano izquierda/derecha) y se borran. Ventanas con alféizar y dintel.
- **Locales** (1.8): tocar un trazo cerrado → botón de local → nombre de la lista rápida u otro, y altura de piso a plafón. El nombre, el área y la altura se ven aunque las cotas estén ocultas.
- **Cotas encadenadas y totales** (1.8): los lados con puertas o ventanas llevan una cadena de cotas más afuera; las cotas totales salen solas cuando ningún lado da el ancho o el alto completos (se apagan en Ajustes).
- **Insertar** (1.9, botón ⊕ junto al borrador): nota o foto (pin numerado; cámara o galería), eje con globo (se traza con el lápiz; letra o número solo; cotas entre ejes paralelos), nivel N.P.T. con el teclado flotante y 18 símbolos. Elegido, se arrastra con el lápiz, se gira 90°, se repite o se borra.
- **Calco** (1.9, en Ajustes): otra hoja de la libreta en gris debajo, para levantar la planta alta sobre la baja.
- **Distanciómetro láser** (1.9, en Ajustes): Leica DISTO o Bosch GLM por Bluetooth. Con una cota abierta, la medida se escribe sola y pasa al lado siguiente. **Sin probar con un láser real.**
- **PDF a escala** (2.0, Exportar → PDF a escala…): Carta, Doble carta o A3; 1:50, 1:75, 1:100 o 1:200 (propone la mayor que cabe); cuadro con proyecto, hoja, fecha, escala, levantó, barra gráfica y tabla de áreas.
- **Amueblar** (2.0, con un local elegido): catálogo por espacio (recámara, sala, comedor, cocina, baño, closet, vestíbulo, terraza, cochera). El mueble se pega al muro más cercano, gira, se repite y se mide con el teclado flotante. Los módulos de closet suman un "área de closet" aparte en el local y en el cuadro de áreas.
- **Respaldo en la nube** (2.0, en Ajustes o en el menú de la libreta): carpeta elegida con el selector de Android (Drive, OneDrive, Dropbox). Al salir de la hoja sube solo lo que cambió.
- Libretas con hojas, papelera, miniaturas.
- Exportar DXF y DWG (guardar o compartir), con capas PUERTAS, VENTANAS y LOCALES y cuadro de áreas a la derecha del plano.
- Tinta rápida de Viwoods, sin parpadeos, con defensa contra toques fantasma.

**De 2.1 a 2.5** (detalle en `docs/BITACORA.md` y `docs/MEJORAS_TINTA_2.1.md`):

- **2.1–2.4, tinta y rendimiento:** mejoras M2–M15, cada una con interruptor en Ajustes → «Lápiz y pantalla» y marca
  `[Mx]` en el registro: refresco por app, descartar gestos cancelados, ignorar la palma, botón del lápiz a elegir,
  limpiar la capa al salir, limpieza GC, presión calibrada («Probar lápiz»), recuperar la tinta rápida, **presión firme**
  (M10, quitó el punto al acercar el lápiz), plano tramado a 1 bit (M11) y quedarse en FAST (M12), redibujar por zonas
  (M13), mandar cada punto (M14), trazos guardados (M15).
- **2.3, cuartos:** cada muro se parte en cada T y cruce; cada cuarto sale con su área, nombre y altura (`Cuartos.kt`).
- **2.4:** el lápiz no agarra vértices salvo quieto ½ s («Nunca» / «Siempre» en Ajustes); barra de abajo con «Más».
- **2.4.1:** el área de cada cuarto sale siempre que quepa.
- **2.5, interfaz:** menú ☰, Biblioteca única, barra de lo elegido con nombres, vegetación, hojas de alzado y corte
  (§3.4).
- **2.6:** recortar con la goma como TRIM (si el gesto empieza en una punta que se pasa, solo quita puntas; la L
  recortada se suelda), áreas ocultables (☰ → Vista → Áreas), cotas ~19 % más rápidas al soltar con el mismo dibujo
  exacto. (M16 menús nítidos se quitó en 2.7: parpadeaba.)
- **2.11.1:** el icono nuevo también en la Viwoods (icono plano propio en `src/viwoods/res`; al cambiar el icono, regenerar los dos).
- **2.11:** menús en islas (como Shapr3D), Buscar, Imán, icono «Un muro de 15», animaciones solo en Android normal (`Islas.kt`).
- **2.12:** islas más chicas, solo iconos (nombre al mantener), grosor y línea al tocar otra vez el Lápiz, Orto/Guía/Imán en el riel.
- **2.10:** biblioteca grande: 212 piezas y 52 símbolos; cuartos nuevos Oficina, Lavado y Gimnasio; grupos Exterior, Gas y Clima (`CatalogoMas.kt`).
- **2.9:** Orto al arrastrar vértices (se pega a 90° con guía; se apaga con Orto) y M19 eje guía al trazar.
- **2.8.1:** M18 «Tocar solo con presión» (solo eso): la bajada del lápiz también espera la presión firme. 2.5.1 = 2.5 exacta para comparar.
- **2.8:** M17 «Como las apps nativas» (solo eso): el lápiz no cambia el modo del panel; botones nítidos en GL16.
- **2.7:** en la barra de lo elegido: **Alargar** (punta suelta hasta el muro de enfrente), **Redondear** (esquina con
  radio en el teclado), **Esquina** (dos puntas sueltas cercanas al cruce, soldadas) y **Diagonal** (cuarto de 4
  lados corregido con su diagonal; los lados no cambian).

### 1.4 Lo que falta confirmar en el dispositivo

Rafael probó en la Viwoods hasta 2.3/2.4: el trazo «se siente nativo» (2.2) y «casi instantáneo» (2.3). Lo siguiente
**no se ha confirmado** en el dispositivo real; pregúntale antes de darlo por bueno:

- 2.4.1, 2.5, 2.6 y 2.7 (menús nuevos, Biblioteca, alzados y cortes, recorte con la goma, alargar, redondear,
  esquina, diagonal): falta que diga si le gustan.
- M11/M12 (plano en 1 bit, quedarse en FAST) y M13–M15: si el refresco o el soltar se ven raros, apagar en el orden de
  `MEJORAS_TINTA_2.1.md`.
- **Distanciómetro láser (Leica/Bosch): nunca probado con un equipo real.**
- Recuperar una libreta desde el respaldo en la nube: no existe aún.
- Interpretaciones sin confirmar: «puntos de anclaje» = vértices (1.2); «lo de eje» = alcance y cara del muro (2.4).

Lo que sigue viene de 1.4–1.5 y Rafael ya no lo ha reportado como problema:

- Que la tinta rápida dibuje trazos largos completos (1.6 deshizo la regresión de 1.5, ver §4.2), que no vuelvan los toques fantasma y que arrastrar un vértice no cierre la app (1.4).
- Icono con fondo blanco en el lanzador de Viwoods.
- Que el muro y las cotas aparezcan "al instante" al soltar (1.4) y que la barra recogida y las cotas ocultas (1.5) se sientan bien.
- El registro (`Ajustes → Registro de diagnóstico`) ahora guarda los **cierres de la app** con su traza: pídeselo si algo falla.

---

## 2. Cómo se trabaja

### 2.1 Ramas y entregas

- `main` está al día (2.21, PR #3 y #4 juntados el 2026-12-12). Parte de `main`; la tabla de ramas vive en
  `docs/BITACORA.md` y, al crear una rama, agrégala ahí. Si la tabla marca una rama más nueva sin juntar, parte de esa.
- Cada hilo de trabajo usa su propia rama `claude/...` y abre un PR contra `main` cuando Rafael lo pida o lo apruebe.
- Commits, comentarios e interfaz **en español**.
- Rafael prefiere **pocas entregas grandes** y le cuesta aprobar permisos desde el celular: junta cambios y entrega APK completa.
- **Sube `versionCode` y `versionName` en cada APK** (`android/app/build.gradle.kts`). Si no, la Viwoods no instala encima.

### 2.2 Compilar

- **GitHub Actions (desde 2026-12-12):** `.github/workflows/apk.yml` compila en cada push a `main` que toque `android/` (o con «Run workflow»). Corre `:core:test`; si existen los secretos `TRAZARIO_JKS_BASE64`, `TRAZARIO_CLAVE`, `TRAZARIO_ALIAS` y `TRAZARIO_CLAVE_ALIAS`, arma `firma.properties` en el equipo de GitHub, compila viwoods y general, comprueba que el certificado empiece con `a955066c` y sube el artifact `Trazario-X.Y` (30 días) a la pestaña Actions. Sin secretos solo revisa que `:app` compile. Rafael carga los secretos él mismo; nunca se piden por chat. Desde este entorno no se puede leer el resultado de Actions (el proxy lo bloquea): pídele a Rafael que mire la pestaña.
- La APK se compila en la nube con `dl.google.com` permitido (2.6: entorno por defecto de la cuenta de Rafael, red
  sin restricción; también existe un entorno personal «Trazario» con ese host). SDK en `~/android-sdk` (cmdline-tools,
  `platforms;android-35`, `build-tools;35.0.0`), `android/local.properties` con `sdk.dir`. El contenedor se borra al
  terminar la sesión: el SDK se reinstala (pasos en `docs/PROMPT_OTRA_CUENTA.md`, ~2 min).
- Comando (≈1.5 min):
  ```bash
  cd android
  ./gradlew -Ptrazario.espejo=true :app:assembleViwoodsRelease :app:assembleGeneralRelease
  ```
- Sin `dl.google.com` puedes compilar y probar `:core` (solo Maven Central) y revisar tipos de `:app` contra `org.robolectric:android-all` en un proyecto Gradle aparte (ver memoria del proyecto).
- APK para Rafael: `/mnt/project-files/apk/Trazario-viwoods-X.Y.apk` (y `Trazario-general-X.Y.apk` para tabletas y
  celulares normales), una por versión desde 1.5. Las de nombre sin versión (`Trazario-viwoods.apk`) se quedaron en
  2.0: no las uses como «la última». Se instala por sideload; no va a Google Play (la tinta rápida exige `targetSdk 30`).
- Variantes: `viwoods` (targetSdk 30, tinta rápida `ENoteSetting`) y `general` (paquete `.general`).
- **Desde otra cuenta o entorno:** pasos completos (SDK, red, firma con `TRAZARIO_FIRMA`) y prompt listo en
  `docs/PROMPT_OTRA_CUENTA.md`.
- Si tu entorno no tiene `dl.google.com`, compila y prueba `:core` (solo Maven Central) y pide la APK al hilo o entorno
  «Trazario» del proyecto; o instala el SDK si tu red lo permite.

### 2.3 Firma

- Firma estable `trazario.jks` + `firma.properties` (fuera de git). `build.gradle.kts` la busca en
  `-Ptrazario.firma`, en `$TRAZARIO_FIRMA` o en `/mnt/project-files/firma/`. Desde 2.6 Rafael la adjunta en el hilo:
  se copia a `~/firma/` (permisos 600) y se exporta `TRAZARIO_FIRMA=~/firma/firma.properties`. Comprueba con
  `apksigner verify --print-certs` que el SHA-256 del certificado empiece con `a955066c`.
- **Nunca la regeneres.** Con otra firma Rafael tendría que desinstalar y perdería sus libretas.

### 2.4 Probar

```bash
cd android && ./gradlew :core:test          # ~100 pruebas: paridad, uniones, cuartos, selección, arrastre, alzado, rendimiento
python3 tools/smoke_test.py                 # si tocas la web
python3 tools/leer_dwg.py android/core/build/salidas/dwg/*.dwg
python3 tools/comparar_dwg_dxf.py android/core/build/salidas/dwg
```

Pruebas que importan y por qué:

- `UnionesTest`: 12 escenarios de L, T y cruz; escribe PNG en `/tmp/uni` para mirarlos. Si tocas `patchT` o `limpiarCruces`, **mira los PNG**.
- `ArrastreTest`: 2 400 arrastres aleatorios sin excepción. Lo que cerró la app en 1.3 era esto.
- `RendimientoTest` / `SoltarTest` / `PerfilTest`: render ≈2 ms y soltar ≈1.5 ms en JVM. Si suben, algo se rompió.
- `SeleccionTest`: lado, punto, dedo sobre cota, cotas ocultas.
- `RecorteTest` (2.6): la goma como TRIM; mira los PNG en `/tmp/recorte`.
- `EmpalmeTest` (2.7): alargar, redondear, esquina y diagonal; PNG en `/tmp/empalme`.
- `HuellaPintadoTest` (2.6): huella de todo lo que pinta el núcleo. **Si optimizas el pintado sin querer cambiar el
  dibujo, la huella debe salir igual antes y después.** `BancoSoltarTest` da la mediana de soltar para comparar.

Para cualquier función nueva: prueba en `:core` primero (es JVM puro), con el plano en código como en `SeleccionTest.plano()`.

### 2.5 Sin adb en la Viwoods

No hay `adb shell` ni `logcat`. Todo diagnóstico va a `registro.txt` (`Registro.log`, se escribe en otro hilo) y Rafael lo comparte desde Ajustes. Si agregas algo riesgoso, regístralo.

Desde 2.17.1 el registro también trae:
- `[Vigía] la pantalla se trabó N ms (… ) en: <pila>`: el hilo de la pantalla no atendió en 600 ms; la pila dice en qué
  estaba (los renglones con `*` son de Trazario). Luego `[Vigía] se destrabó tras N ms`. Interruptor: Ajustes →
  Diagnóstico → «Vigilar trabas» (`AjustesLapiz.vigia`).
- `[Cierre anterior] …`: por qué terminó el proceso la vez anterior (`ActivityManager.getHistoricalProcessExitReasons`,
  Android 11+). Un cierre sin renglón `CIERRE` no fue un error de Kotlin: búscalo aquí (ANR, memoria…).
- `[Vigía] el plano se pintó a media línea`: algo repintó con la tinta rápida en curso (la tinta pasa al hilo lento).
- `[Batería] N min en pantalla: batería A % → B %, procesador X s`: al salir de la app; también Medir rendimiento 7.

### 2.6 Reglas que no se negocian

- **Interfaz:** desde 2.5 Rafael pidió reorganizar los menús «nivel AAA» (§3.4); la regla vieja de «conservar la
  interfaz de la web tal cual» ya no aplica. Lo que sí sigue: nada se encima en celular, la barra de arriba no empuja a
  las de los lados, agrupar en vez de mover.
- **Lápiz y tinta:** un cambio a la entrada del lápiz va solo en su APK, con interruptor y marca en el registro (§4.2).
- "**No rompas lo que sirve**": cada cambio con pruebas y sin tocar lo que no hace falta.
- Unidades internas en **metros**, eje **Y hacia abajo**, arcos como **bulge** por lado.
- Formato guardado: todo campo nuevo con valor por defecto en `Formato.leer*`.
- Durante el trazo **nunca** se redibuja el plano completo.
- Nunca se abre el teclado del sistema para medidas; solo el teclado flotante.
- Lo que no se ve es exacto; lo que se ve parece hecho a mano.

### 2.7 Al terminar: documentar (obligatorio)

Antes de entregar o cerrar tu trabajo: entrada en `docs/BITACORA.md` (con la plantilla), corrige este archivo si algo
quedó viejo, actualiza la memoria del proyecto si la tienes y copia los docs a `/mnt/project-files/docs/`. Incluye
decisiones de Rafael con sus palabras, lo que interpretaste sin confirmar y las lecciones. Detalle en `CLAUDE.md`.

---

## 3. Estándares de calidad gráfica

Rafael pide "nivel Apple o superior" y "que todo se vea hermoso". En tinta electrónica eso significa **orden, aire y contraste**, no efectos.

### 3.1 Paleta y tipografía (`Estilo.kt`)

| Uso | Color |
|---|---|
| Tinta (texto, iconos, trazos) | `INK #0D0D0D` |
| Texto secundario, notas | `G1 #6B6B6B` |
| Bordes, divisores | `G2 #D6D6D6` |
| Fondos de botón apretado, separadores | `G3 #F2F2F2` |
| Deshabilitado | `#BCBCBC` |
| Peligro (borrar, hoja nueva) | `#CC0000` (en tinta electrónica se ve gris oscuro: **nunca** dependas solo del color) |

- Interfaz en tipografía del sistema; números con cifras tabulares (`tnum`). El plano usa "Architects Daughter" para que se vea a mano.
- Títulos de sección en mayúsculas pequeñas (11.5 dp, espaciado .06) como iOS; filas de 15 dp con detalle de 12.5 dp en gris.

### 3.2 Componentes

- **Pastilla**: blanca, radio 14, borde 1 dp `G2`, sombra suave (en tinta electrónica la sombra se omite sola: `Estilo.tintaElectronica`).
- **Tarjeta / popover**: radio 18, borde `G2`, padding 6 dp; filas con línea `G3` de 1 dp entre ellas; altura mínima 50 dp.
- **Botón de icono**: 44×44 dp; activo = fondo `INK` y icono blanco, radio 10; apretado = `G3`.
- **Iconos**: SVG propios en `Iconos.defs`, caja de 24, trazo 1.7, puntas y uniones redondas. Un icono nuevo se dibuja con ese mismo trazo; nada de iconos de Material.
- **Segmentado**: gris `G3` con la opción elegida en blanco.
- **Interruptor** estilo iOS, en negro.
- **Aviso**: fondo tinta, texto blanco, 2.6 s, abajo al centro.

### 3.3 Reglas

0. **La barra de arriba no empuja a las de los lados.** Si algo no cabe, se agrupa (como los grosores en un botón con lista desplegable), nunca se mueven las pastillas de los lados. Rafael lo rechazó en 1.6.

1. **Objetivos táctiles ≥ 44 dp** (en obra se usa de pie, con una mano).
2. **Sin animaciones** ni transiciones; la tinta electrónica las vuelve fantasmas.
2b. **Nunca cambies el modo del panel (FAST/GL16) para que la interfaz se vea mejor**: en 2.6 (M16) eso parpadeaba
   al acercar y alejar el lápiz y Rafael lo rechazó. Lo correcto (2.8, M17) es lo contrario: no tocar el modo con el
   lápiz y dejar el panel en GL16; la tinta va por la capa rápida.
3. Estado activo con **forma** (fondo negro, icono distinto, tachado), nunca solo con color o sombra.
4. Nada tapa el dibujo sin necesidad: popovers al costado, teclado junto a la cota, barra recogible.
5. Textos cortos, en español natural, sin jerga de programación ("Solo este muro", no "Alcance: segmento").
6. Un icono nuevo se prueba en 22 dp y en tinta electrónica (sin grises finos: trazo ≥ 1.5 en la caja de 24).
7. Cada pantalla nueva respeta el celular (`celular` = ancho < 600 dp) y la tableta angosta (≤ 820 dp).
8. Lo que se dibuja en el plano (puertas, muebles, símbolos) debe tener el mismo **trazo a mano** (`perfect-freehand`, semilla por forma) que los muros: exacto por dentro, a mano por fuera.

### 3.4 Organización de la interfaz (desde 2.5)

- **Desde 2.11, islas** (`Islas.kt`, `PantallaPlano.armarHerramientas` y `onLayout`). Tableta: (1) arriba a la izquierda Libretas, nombre de la hoja (abre tipo de hoja), Deshacer, Rehacer; (2) arriba a la derecha Buscar, Vista, Exportar, Menú (Hoja y Ajustes); (3) riel vertical a la izquierda: Lápiz, Mano, Goma | Biblioteca, Nota, Eje/Terreno; (4) abajo a la izquierda modos: Orto, Eje guía, Imán | grosor e Int/Eje/Ext (en < 820 dp, un solo botón de muro); (5) barra de lo elegido arriba de la fila de abajo; (6) abajo a la derecha Alejar, Acercar, Encuadrar (si no cabe, sube un renglón). Celular: arriba Libretas/Deshacer/Rehacer y Buscar/Menú; abajo Lápiz, Mano, Goma, Biblioteca, Modos.
- **Desde 2.12:** botones `BotonIsla` de 48 dp **solo icono** (el nombre sale en el aviso al mantener; `conNombre=true` da 64/52 dp con texto). Activo = relleno negro; interruptor apagado = diagonal sobre el icono (`apagado`); `marca` = texto chico abajo a la derecha (grosor en el Lápiz). Tableta: riel Lápiz, Mano, Goma | Biblioteca, Nota, Eje | Orto, Guía, Imán; la isla de modos de abajo ya no se usa en tableta. Grosor, línea e Int/Eje/Ext: segundo toque al Lápiz (popover «muro», `PanelMuro`).
- **Desde 2.14 (Rafael: «estás repitiendo… vamos a organizar el menú ajustes»):** nada se repite entre botones.
  - Tableta: el último botón de arriba a la derecha es **Ajustes** (engrane) y abre Ajustes directo; ya no hay menú «Hoja y Ajustes». Cotas, áreas y calco viven solo en Vista; Orto, Eje guía e Imán solo en el riel.
  - **Botón con el nombre de la hoja → `PanelHojas` (`Hojas.kt`)**: hojas de la libreta por tipo (Plantas, Alzados, Cortes), tocar una la abre (`Acciones.irAHoja`: guarda la abierta y abre la otra), «Agregar planta» (Planta alta, Segundo nivel, Tercer nivel, Cuarto nivel, Azotea, Sótano, Mezzanine; si ya existe, agrega «… 2»), «Agregar alzado» (fachadas), «Agregar corte» (Corte A-A′, B-B′…), y abajo «Esta hoja es» Planta/Alzado/Corte. Una planta nueva lleva de calco la planta abierta (o la primera).
  - **Segundo toque a la Goma → `PanelGoma`**: qué borra (Por partes / Recortar / Trazo completo, `Prefs.modoGoma`) y «Vaciar la hoja». Mismo patrón que el Lápiz: primer toque elige, segundo abre opciones.
  - **Ajustes en páginas** (`PanelAjustes.mostrar`): inicio con Dibujo, Lápiz, Pantalla de tinta, Distanciómetro, Respaldo, Diagnóstico; cada una con «‹» para volver. Dibujo = corrección del trazo (0 % = a mano alzada), dibujar con el dedo, animaciones. Lápiz = `SeccionLapiz.armar(parte = "lapiz")`; Pantalla de tinta = modo de tinta + interruptores M (`parte = "tinta"`).
  - Celular: el Menú sigue (Exportar, Vista, «Hojas y plantas», Ajustes) porque ahí no caben Vista, Exportar ni el nombre de la hoja.
  - **Desde 2.15:** toda cota visible se toca (también cada tramo de la cadena de vanos, `Plano.tramos`). Biblioteca de planta con pestaña «Vanos» (se elige y se toca el muro). Barra de lo elegido: Separar (punto), Corregir (mano alzada), Cambiar (tipo de vano), Grosor (trazo). Arrastrar un vértice cerca de otro lo pega (doble círculo de aviso). Trazos a mano alzada (`Forma.libre`): una línea continua, largo total «≈», solo sus puntas se arrastran.
  - **Desde 2.16:** mantener el dedo 550 ms sobre algo lo elige y abre el popover «contexto» junto al dedo con las mismas acciones de la barra de lo elegido (`PantallaPlano.accionesBarra`; toda acción nueva de la barra sale ahí sola). Teclado de lado con «›» (siguiente lado). Biblioteca → Anotar → «Por medidas» (`colocando="medida:cuarto|muro"`). Exportar → «Áreas y muros» (`PanelCuantificacion`, `core/Cuantificacion.kt`). Dos dedos deshacen / tres rehacen (`Prefs.gestos`). Agregar planta: «Empieza con» Calco gris / Copia de los muros. Libreta nueva: plantilla de hojas.
  - **Desde 2.17:** línea de corte elegida → «Dibujar corte» (hoja nueva con `Proyeccion.corte`). Hojas → Agregar alzado: «Empieza con» La fachada de la planta / En blanco (`Proyeccion.fachada`, lado según el nombre). Agregar corte: página «Desde la planta» / «En blanco». Ajustes → Dibujo → «Conservar mi trazo al corregir» (trazo doble, `Forma.mano`).
  - **Desde 2.18:** barra de lo elegido con **Convertir** (popover «convertir»: Muro, Muro bajo, Barra; Isla, Mesa y Columna si es cerrado; `Plano.convertir`), **Columna** (forma cerrada ≤ 1.20 m), **Mover** (teclado `tipo="mover"` o arrastre del lado elegido, `mode="lado"`), **Dividir** (`dividirLado`) y **Altura** (`medirUso`: altura, grosor/ancho, desfase). Mover y Dividir usan el lado tocado aunque esté elegido todo el trazo. Puertas y ventanas: «Medidas y alturas» (Antepecho, Cerramiento; 0 = no tiene; Hojas en corredizas). Riel de tableta en planta: … Eje, **Corte**. Hojas abre con «Corte y fachada de esta planta». `Segmentado` reparte el ancho por texto si no caben iguales. **2.18.1:** mantener el dedo sobre un muro elige solo ese lado (`elegirAlcance("uno")`). La barra no es muro para `cara()` (grosor cero): se pinta y exporta con `Plano.barraContorno` (a escuadra contra la cara del muro vecino o del anfitrión en T, inglete entre barras). **2.19:** Biblioteca de planta con pestaña **Escaleras** (`Muebles.ESCALERAS`, dibujo en `core/Escaleras.kt`); escalera elegida: Medidas (Ancho, Largo, Peraltes, Altura, Tramo), Girar, Duplicar, **Voltear** (espejo, clave `_izq`) y **Debajo** (popover «debajo», `Plano.usoEscalera`). **2.20:** trazo elegido → **Forma** (popover «forma», `Plano.alternativas`/`volverGeometria`); reconocimiento de formas chicas en `core/FormasCerradas.kt` (`Prefs.formas`, Ajustes → Dibujo). Medir cambios de reconocimiento con `FormasBancoTest` antes y después. **2.21:** cortes y fachadas conectados a su planta (`Hoja.origen/fuente/auto/autoElems/firma`; `Proyeccion.sincronizar` al abrir la hoja en `MainActivity.alDiaConLaPlanta`, nunca al dibujar); muebles y escaleras vistos con `core/Volumenes.kt` (un elemento «mueble» clave `vista` por pieza, sin cotas y sin elegir). «Corregir» del trazo libre vive dentro del popover «forma». **2.22:** **Distancia** en la barra de lo elegido (lado recto, prioridad 86, junto a Mover): `Plano.empezarParalelo` pone `colocando="paralelo:id:lado"`, el toque al otro lado recto paralelo (±3°, `SENO_PARALELO`) abre el teclado `tipo="paralelo"` (Entre caras / Entre ejes; «Separación» si ninguno tiene grosor) y se recorre el que se tocó al final con `moverLadoGeo`. `Plano.medirParalelo` da la medida. Ese «colocando» no enciende Biblioteca.
  - Escala gráfica: en tableta, esquina de abajo a la izquierda (`margenInferior = 0`); en celular, arriba de las barras de abajo.
- Hasta 2.11: botones de 64 dp (52 en celular) con nombre. En tinta electrónica las islas llevan borde negro de 1.5 dp y sin sombra.
- **Animaciones** solo por `Animar` (nunca `animate()` suelto): se apagan solas en tinta electrónica y con Ajustes → Animaciones.
- **Buscar** (`PanelBuscar` + `PantallaPlano.comandos()`): todo comando nuevo debe agregarse ahí.
- **Biblioteca** (`Biblioteca.kt`): un solo lugar para todo lo que se coloca. En planta: Muebles (por cuarto), Vegetación, Símbolos, Anotar (nota, eje, nivel, foto). En alzado/corte: Fachada (Puertas, Ventanas, Fachada) y Entorno (Personas y autos, Vegetación; más terreno y nivel) y Anotar. Las piezas nuevas de 2.10 viven en `CatalogoMas.kt`; las claves viejas nunca cambian. Se elige la pieza y luego se toca el plano; nunca se toca un polígono para «abrir» muebles.
- **Barra de lo elegido** (`BarraSeleccion`): abajo, con icono y nombre en cada acción. Si no cabe, se van a «Más» las de menor prioridad; nunca se encima con el zoom ni con la escala gráfica.
- **Hojas** con tipo: planta, alzado o corte (`Hoja.clase`). En alzado y corte no se calculan locales ni áreas.
- Capturas de referencia con Paparazzi (`tools/capturas/`): revisar celular y tableta antes de entregar.

---

## 4. Cómo manejar la Viwoods (tinta, rendimiento y batería)

### 4.1 Tinta rápida (`ENoteSetting`)

La Viwoods trae una API oculta (`android.os.enote.ENoteSetting`) que dibuja la tinta directo en el panel desde el hilo del digitalizador, sin pasar por Android. `Tinta.kt → EnoteViwoods` la llama **por reflexión** (si falta, la app sigue con la entrada normal). Exige `targetSdk 30`.

Secuencia al bajar el lápiz (`PlanoView.empezarEscritura`):
1. Si un gesto dejó el plano desplazado, `render()` primero.
2. `configurarEscritura(bitmap de pantalla, orientación, origen)` y `inicioEscritura()`.
3. Los puntos llegan por `alEntrar` en el hilo del digitalizador → arreglo `dig` → el hilo principal los pasa al núcleo (`nativoAvanzar`).
4. Al soltar: `pl.up` (el núcleo reconoce, aplica uniones y pinta) → se reconcilia la capa rápida → `finEscritura()`.

**Lecciones aprendidas (no repetir errores):**

- **Nunca** `renderWriting` de pantalla completa ni sobre los controles flotantes: parpadea todo. Recorta con `Region.Op.DIFFERENCE` alrededor de las pastillas (`zonasExcluidas`).
- **Sin `invalidate` durante el trazo.** La capa rápida conserva la tinta provisional.
- Al soltar, se reenvían por la capa rápida **solo** los rectángulos que tuvieron tinta más la zona que cambió (`zonaCambio`: caja de las formas modificadas + 64 dp, recortada alrededor de los menús). Así el muro con grosor y las cotas aparecen al instante sin refresco completo.
- **Orden al soltar:** primero `pl.up` (el núcleo pinta el muro y se manda por la capa rápida) y **después** `finEscritura()` (onWritingEnd). En 1.6 se probó al revés y el muro tardaba: onWritingEnd apaga la capa rápida y el muro esperaba al refresco lento de Android. Rafael lo notó de inmediato.
- **Modo de refresco del panel** (`ENoteSetting.setPictureMode`): FAST = 4 (1 bit, ~12 ms), GL16 = 3 (16 grises, ~300 ms, el de fábrica), GC = 17 (completo, con destello). De 1.7 a 2.7 la app ponía FAST al bajar el lápiz, al arrastrar y al mover el plano (con M12, 2.3, se quedaba en FAST siempre: por eso los botones se veían grises). **Desde 2.8 (M17) el lápiz no cambia el modo**: el panel queda en GL16 y la tinta y el muro salen por la capa rápida, que no depende del modo global (el SDK no oficial nunca llama `setPictureMode`; ForestNote: la capa de escritura se compone encima de las vistas). Solo los gestos del dedo y arrastrar vértices piden FAST mientras duran. Al pausar se deja en GL16 para no afectar a otras apps. Fuentes: guía de la API de AiPaper y `ViwoodsBackend` de ForestNote, y el SDK no oficial `vw_ink_sdk_unofficial` (todo en GitHub, usuario jdkruzr).
- Investigación de referencia (Onyx Boox, documentación no oficial de su SDK): trazo en vivo en modo A2/rápido, nunca `invalidate` por cada punto, al soltar pintar el trazo final en la vista y hacer el refresco completo (GC) solo al cambiar de página o a petición, nunca por trazo.
- **Nada se pinta encima mientras el lápiz toca** (lección de M19, 2.9 → 2.12.1): la guía punteada mandaba tiras de lado a lado de la pantalla por `renderWriting` en pleno trazo y volvía a pintar toda la tinta del trazo en cada cambio; con el Eje guía encendido (de fábrica) Rafael no podía trazar. Desde M20, en tinta electrónica, las ayudas actúan **al soltar** (como la línea recta de Supernote). Toda función nueva que corra en el camino del lápiz (`inkTo`, `alTinta`, el digitalizador) va con interruptor M propio y **apagada en tinta** hasta que Rafael la pruebe; nada de crear objetos por punto.
- Un `invalidate` 900 ms después de soltar deja el plano firme (la capa rápida termina su refresco antes).
- Al arrastrar un vértice, el render se **agrupa una vez por cuadro** (`alPedirPintar` → `postOnAnimation` → `pintarPedido`) y en modo ligero (`rapido`: trazos simples, cotas solo del trazo elegido). Un render completo por cada punto del digitalizador era lo que cerraba la app.

### 4.2 Toques fantasma y la regresión de 1.5 (lección importante)

Síntoma (1.2): la Viwoods trazaba sin que el lápiz tocara, y seguía así al reabrir la app.

**Lo que salió mal (1.3 a 1.5):** para frenar los fantasmas, el trazo rápido esperaba a que Android confirmara el toque (`ACTION_DOWN`) y se cerraba si Android decía "lápiz en el aire" (`onHoverEvent`) o si el digitalizador mandaba `HOVER_ENTER/EXIT`. En la Viwoods eso **cortaba los trazos reales**: Rafael solo dibujaba un momento y la tinta se detenía. La causa es que la Viwoods reporta el lápiz que escribe como **HOVER con presión**, tanto al oyente de `ENoteSetting` como a Android. Para Android, "hover" no quiere decir "en el aire".

**Defensa actual (1.6), que no corta trazos:**

- Para empezar se piden 2 eventos seguidos con presión > 6 (de 1024). Esto frena el ruido de presión del lápiz que se acerca. Desde 2.2 (M10) la presión debe sostenerse 3 lecturas y 30 ms; desde 2.8.1 (M18) también cuando el digitalizador manda ACTION_DOWN, que antes empezaba el trazo al instante. El ruido del lápiz que se acerca llega con presión de 350–416: lo separa el tiempo, no el umbral.
- El trazo termina con `ACTION_UP` del digitalizador o con 10 eventos seguidos sin presión.
- `HOVER_ENTER/EXIT` y los eventos de Android **no** cortan ni descartan trazos. Solo se registran los primeros hovers de Android durante un trazo, para diagnóstico.
- Al pausar la app se apaga la escritura; al volver se reconfigura.

**Reglas que salen de esto:**

1. Nunca uses los eventos de Android para decidir si el lápiz toca en la Viwoods. Usa solo la presión del digitalizador.
2. Si cambias algo de la entrada del lápiz, sube primero una APK **solo con ese cambio** y pide a Rafael que dibuje varios trazos largos y suaves antes de juntarlo con otras cosas. Las pruebas de JVM no ven este tipo de fallas.
3. Si Rafael dice "antes funcionaba bien", compara con el último commit que él probó (1.2 = `985d5e7`) y vuelve a ese comportamiento antes de inventar otra cosa.

Si reaparece: pide el registro (cada trazo anota puntos, retraso y si fue fantasma) y como paliativo apagar **Tinta rápida** en Ajustes y reiniciar la tableta.

### 4.3 Rendimiento: presupuestos

| Momento | Presupuesto |
|---|---|
| Punto de tinta (lápiz → pantalla) | lo pinta el digitalizador; la app no debe hacer nada costoso en `alEntrar` |
| Soltar → muro y cotas visibles | < 16 ms de núcleo (hoy ≈1.5 ms JVM) + reconciliación por zonas |
| Render completo | < 8 ms (hoy ≈2 ms) |
| Arrastre | 1 render ligero por cuadro como máximo |

Trucos ya hechos: caché de etiquetas de área por firma de geometría (`firmaGeo`), `polylabel` corregido, pintado de cotas solo donde hace falta, sin asignaciones en el bucle de tinta.

### 4.4 Batería

- **En reposo la app no hace nada**: sin temporizadores, sin animaciones, sin `WakeLock` ni pantalla siempre encendida.
- `actualizar()` solo vuelve a maquetar si algo cambió de lugar (teclado, popover, barra).
- El registro se escribe en un hilo de baja prioridad.
- La escritura de Viwoods se apaga en `onPause`.
- Reglas para lo nuevo: nada de sondeo; Bluetooth solo conectado mientras se usa el distanciómetro; sincronizar con la nube al cerrar la hoja o a mano, nunca en bucle; fotos comprimidas una sola vez al tomarlas.
- **Medir antes de optimizar (2.17.1):** el renglón `[Batería]` da batería y procesador por sesión. Lo que más gasta es
  redibujar: M24 (copia rápida, 65 → 9 ms por redibujado en la Viwoods de Rafael) y M25 (arrastre por zonas, 104 → 38 ms
  por cuadro) bajan el procesador sin cambiar el dibujo. El vigía duerme si no hay uso en 20 s. Tareas que se
  reintentan solas (el repaso de M13) llevan tope.

---

## 5. Arquitectura para agregar funciones

Patrón que siguen todas las funciones nuevas:

1. **Modelo** (`Modelo.kt` o un archivo nuevo en `:core`): datos en metros. Si algo cuelga de un muro, guárdalo como `(formaId, lado, t)` con `t` 0–1 a lo largo del eje, así sobrevive cuando se cambia una medida.
2. **Formato** (`Formato.kt`): agrega el campo a la hoja con valor por defecto. Sube `VERSION` solo si cambia el significado de algo existente.
3. **Núcleo** (`Plano.kt`): estado, entrada (modo nuevo como `"vert"`), pintado en `pintar()` en el orden correcto (rellenos → muros → uniones → elementos → cotas → selección), y lo que la UI necesita en `estadoUi()`.
4. **Deshacer**: todo cambio pasa por `push()` antes de mutar (como `elegirGrosor`).
5. **App**: botón o popover en `PantallaPlano`, reusando `Pastilla`, `Tarjeta`, `Ui.fila`, `Segmentado`, `Interruptor`.
6. **Exportar**: capa nueva en `DxfNuevo.kt`; el DWG la hereda porque `EscritorDwg` lee ese DXF. Para **bloques** (`INSERT`) hay que agregar el objeto `INSERT` (tipo 7) y los `BLOCK_HEADER` con nombre al escritor DWG; los bloques anónimos de cota ya existen como guía.
7. **Pruebas** en `:core` y validación con `tools/check_dxf.py` y `tools/leer_dwg.py`. Pide a Rafael que abra el DWG en su AutoCAD antes de dar por buena una capa nueva.

Capas sugeridas (todas en mayúsculas, color 7 salvo que se indique): `PUERTAS`, `VENTANAS`, `LOCALES` (nombres y áreas), `COTAS` (ya existe), `EJES` (ya existe), `NIVELES`, `SIMBOLOS`, `MOBILIARIO`, `CLOSET`, `NOTAS`.

---

## 6. Hoja de ruta: 11 funciones en 3 bloques

Cada bloque deja la app entregable. Dentro de cada bloque, el orden es el sugerido.

### Bloque 1 · Levantar completo en obra (prioridad alta)

Lo mínimo para que un levantamiento salga de la obra listo para CAD.

> **Hecho en 1.8.** Cómo quedó (difiere un poco del plan de abajo):
> - Los vanos viven dentro de la forma: `Forma.vanos: List<Vano(lado, d, ancho, tipo, abre, mano, alfeizar, dintel, hojas, flags)>` (en pantalla alfeizar = «Antepecho», dintel = «Cerramiento» en ventanas y «Altura» en puertas; flags 1 = sin antepecho, 2 = sin cerramiento), y el local es la propia forma cerrada (`Forma.nombre`, `Forma.altura`). Así el deshacer, el guardado y las copias los llevan solos. Formato: solo se escriben si no están vacíos; los archivos viejos cargan igual.
> - Desde 2.18, por lado: `Forma.usos/alts/desfs` (uso "" muro, "bajo", "barra", "isla", "mesa", "columna"; altura; desfase de la barra). Solo se guardan si alguno no está vacío; `Plano` los mantiene al insertar, borrar, separar y juntar puntos.
> - `d` es la distancia del **inicio del lado** al centro del vano: al cambiar una medida, el vano conserva su distancia a esa esquina. `vanoGeo()` (en `Vanos.kt`) lo recorre para que quepa; en lados curvos no se pinta.
> - Al partir, soldar o borrar lados, `reubicarVanos()` vuelve a colgar cada vano del lado recto paralelo que pasa por su centro (a 2 cm). Si el muro desaparece, el vano se va con él.
> - En el teclado: "Ancho", "Desde la esquina" (con "Medir desde" en la fila de ancla), "Alféizar" y "Dintel"; en un local, "Altura". Si no cabe avisa "No cabe: el muro mide X m".
> - Exportar: el escritor DWG aún no hace `INSERT`, así que el símbolo va como líneas y polilíneas sueltas (no bloque). Pasar a bloques cuando se agregue `INSERT` (§5.6).
> - Pruebas: `VanosTest` (9 pruebas; escribe `build/salidas/dwg/vanos.dxf/.dwg`, validados con `check_dxf.py`, `leer_dwg.py` y `comparar_dwg_dxf.py`).

#### 1. Puertas y ventanas
- **Uso:** tocar un muro → elegir tipo (puerta sencilla, doble, corrediza; ventana fija, corrediza, abatible) → escribir el ancho en el teclado flotante. Se coloca donde tocaste; se arrastra a lo largo del muro; una cota a la esquina más cercana.
- **Modelo:** `Abertura(id, formaId, lado, t, ancho, tipo, abre: +1/−1, mano: izq/der, alfeizar?, dintel?)`. Lista en la hoja.
- **Pintado:** recorta el muro (como los huecos de `huecosDeUniones` en `DxfNuevo`) y dibuja el abatimiento a mano (arco de 90° para puertas, doble línea para ventanas).
- **Exportar:** hueco en `MUROS` + **bloque** con su abatimiento en `PUERTAS` / `VENTANAS` (requiere `INSERT` en el DWG, §5.6).
- **Pruebas:** la abertura sigue al muro al cambiar una medida; no se sale del lado; DXF con el hueco y el bloque.

#### 2. Alturas
- **Uso:** en un local (trazo cerrado), "Altura" en la pastilla de selección → piso a plafón. En una ventana, alféizar y dintel.
- **Modelo:** `Local.altura`; `Abertura.alfeizar`, `Abertura.dintel`.
- **Exportar:** texto bajo el nombre del local ("h = 2.60") y atributos en el bloque de ventana.

#### 3. Nombre y área automática por local
- **Uso:** cada trazo cerrado es un local. Ya se pinta el área (`etiquetaArea`); agrega el nombre editable ("Recámara 1") con lista rápida (Sala, Comedor, Cocina, Recámara, Baño, Vestíbulo, Terraza, Cochera, Closet) y texto libre con el diálogo de nombre.
- **Modelo:** `Local(formaId, nombre, altura?)`.
- **Exportar:** nombre y área en `LOCALES`; **tabla de áreas** al costado del plano (texto alineado: local, área, total) en DXF/DWG y en el PDF del bloque 3.
- **Nota:** el área ya está bien calculada y en caché (`firmaGeo`); el área debe ser la **interior** (a la cara interior del muro), como se levanta.

#### 4. Cotas encadenadas y totales automáticas
- **Uso:** botón en Ajustes / pastilla de cotas: "Cotas parciales | Encadenadas | Con totales". Encadenadas: una línea de cota por fachada con todos los tramos (y aberturas) seguidos; totales: una cota exterior con el largo total.
- **Implementación:** se calcula al pintar desde la geometría (no se guarda), alineado al eje del lado; respeta "ocultar cotas".
- **Exportar:** `DIMENSION` alineadas en `COTAS` (el escritor ya sabe hacer cotas con bloque anónimo).

### Bloque 2 · Velocidad y contexto en campo (prioridad media)

Hace el levantamiento más rápido y más completo.

> **Hecho en 1.9.** Cómo quedó:
> - Notas, símbolos, ejes y niveles son `Elemento` (inmutables) en `Plano.elems` y `Hoja.elems` (`Elementos.kt`). El paso de deshacer es `Snap`: una lista de trazos (como siempre) que además lleva los elementos; en el archivo, un paso con elementos se guarda como `{"f": trazos, "e": elementos}` y uno sin ellos queda igual que antes.
> - `Plano.colocando` dice qué pone el siguiente toque ("nota", "nivel", "simbolo:<clave>") o trazo ("eje"). Se hace en `elegirConToque` y en `up()`; **no se tocó la entrada del lápiz** de `PlanoView`.
> - Símbolos: catálogo `Simbolos.TODOS` en metros (polilíneas, círculos y textos). La paleta de la app, el plano y el DXF lo dibujan del mismo catálogo. Para agregar uno basta con una entrada.
> - Fotos: `Libretas.fotos(lid)` (carpeta `fotos/` de la libreta, la comparten sus hojas y se copia al duplicar la libreta). `Fotos.guardar` endereza (EXIF), reduce a 1600 px y guarda JPEG 80. La cámara escribe por `ProveedorArchivos` (ruta `camara`, la única escribible). La Viwoods no tiene cámara: ahí solo sale "Elegir foto".
> - Distanciómetro (`Distanciometro.kt`), protocolos de la comunidad: Leica, servicio `3ab10100-f831-4395-b29d-570977d5bf94`, distancia float32 LE en metros por indicación en `…10101` (y `…1010d` en algunos modelos). Bosch GLM, servicio `02a6c0d0-0451-4000-b000-fb3210111989`, característica `02a6c0d1-…`, escribir `C0 55 02 01 00 1A` y leer `C0 55 10 06 …` con float32 LE en los bytes 7–10. Fuentes: gist ketan/054e9f4173aa53a04218fc545241f634 (Bosch) y el hilo de b4x.com 984849 (Leica). Se desconecta al pausar y se reconecta al volver. Permisos: en la variante Viwoods (targetSdk 30) ubicación precisa; en la general, BLUETOOTH_SCAN y BLUETOOTH_CONNECT. **Falta probarlo con el láser de Rafael**; el registro de diagnóstico anota cada medida ("Láser: …").
> - DXF/DWG: NOTAS (pin y número, y cuadro de notas a la derecha), SIMBOLOS, NIVELES; los ejes van en EJES en rojo con globo y sus cotas en COTAS. Pruebas: `ElementosTest` (escribe `build/salidas/dwg/elementos.dxf/.dwg`).

#### 5. Distanciómetro láser Bluetooth (Leica DISTO, Bosch GLM)
- **Uso:** "Conectar distanciómetro" en Ajustes. Con una cota abierta en el teclado flotante, medir en el láser escribe la medida sola y pasa al siguiente lado.
- **Implementación:** BLE con `BluetoothLeScanner` + GATT. Leica DISTO expone un servicio de distancia con notificaciones; Bosch GLM usa su protocolo propio sobre BLE. Haz una interfaz `Distanciometro { conectar(); alMedir: (metros) -> Unit }` y una clase por marca. Permisos `BLUETOOTH_SCAN`/`CONNECT` (Android 12+) con explicación previa.
- **Batería:** conecta solo mientras el teclado está abierto o el usuario lo pide; desconecta al pausar.
- **Pruebas:** un falso distanciómetro en `:core` que inyecta medidas al teclado (`key`).
- **Ojo:** consigue de Rafael el modelo exacto que usa antes de implementar.

#### 6. Fotos y notas ancladas a un punto
- **Uso:** herramienta "Nota": tocar un punto → texto o foto (cámara del sistema). En el plano queda un pin numerado; al tocarlo se abre.
- **Modelo:** `Nota(id, pt, texto?, foto?: nombre de archivo)`; las fotos en la carpeta de la hoja, comprimidas a 1600 px JPEG 80 una sola vez.
- **Exportar:** pin y número en `NOTAS`; un ZIP opcional con las fotos numeradas.

#### 7. Símbolos rápidos
- **Uso:** paleta de símbolos (escalera, columna, muebles fijos, contactos, apagadores, registros, salidas de agua, centros de carga). Tocar para colocar; girar con dos dedos o con 90° fijos.
- **Modelo:** `Simbolo(id, tipo, pt, rot, escala)`; catálogo en `:core` como polilíneas en metros.
- **Pintado:** a mano, como los muros. **Exportar:** bloques en `SIMBOLOS` (mismo trabajo de `INSERT` que puertas).

#### 8. Ejes y niveles; varias plantas por proyecto
- **Ejes:** líneas de eje con globo (A, B, C / 1, 2, 3) y cotas entre ejes, capa `EJES`.
- **Niveles:** marca de nivel (N.P.T. +0.00) en `NIVELES`.
- **Plantas:** una libreta = un proyecto; cada hoja puede marcarse como "Planta baja", "Planta alta"… y se puede ver la planta de abajo en gris como calco (pintar la otra hoja con alfa en el bitmap, sin tocar el modelo).

### Bloque 3 · Entrega y proyecto (prioridad normal)

> **Hecho en 2.0.** Cómo quedó:
> - PDF (`Impresion.kt` en el núcleo, `Pdf.kt` en la app): `Impresion.componer` acomoda el plano en la hoja (horizontal si el plano es más ancho) con 1 m = 1000/escala mm; `Plano.impresion = true` quita la cuadrícula y la barra de escala de pantalla. `ImpresionTest` comprueba la escala exacta.
> - Amueblado (`Muebles.kt`): cada mueble es un `Elemento` tipo `mueble` con `clave`, `ancho` y `fondo` (editables con el teclado, campos `anc`/`fon`). Catálogo `Muebles.ESPACIOS`; el dibujo es una función `(ancho, fondo) -> trazos`, así que se estira bien al cambiar medidas. `Plano.pegarAMuro` lo pega de espaldas a la cara del muro más cercano (0.7 m). El closet se hizo como módulos (closet con tubo, cajonera, entrepaños, zapatera) en vez de un polígono aparte: su área (`Plano.areaClosets`) se reporta aparte en el local y en el cuadro de áreas. DXF: `MOBILIARIO` (8) y `CLOSET` (32), como polilíneas (el DWG aún no tiene `INSERT`).
> - Respaldo (`Respaldo.kt` en el núcleo, `Nube.kt` en la app): en la carpeta elegida queda `Trazario/<Libreta>/` con `<Hoja>.dxf/.dwg/.pdf` (PDF en Doble carta a la mejor escala) y `datos/` (libreta.json, hojas JSON y fotos) para recuperar. Es incremental: `datos/respaldo/<libreta>.json` guarda la firma de lo ya escrito en ese destino; si cambia la carpeta o la versión de la app, se vuelve a escribir lo necesario. Borra solo archivos que él mismo escribió (hoja renombrada o borrada). Corre en su propio hilo al volver a la libreta y al salir de la app (`onStop`) si "Al salir de la hoja" está encendido, o a mano; nunca periódico. Falta: **recuperar una libreta desde el respaldo** (leer `datos/` con `ACTION_OPEN_DOCUMENT_TREE`). `RespaldoTest` cubre lo incremental.

#### 9. Exportar PDF a escala con cuadro de datos
- **Uso:** Exportar → PDF → escala (1:50, 1:75, 1:100) y hoja (Carta, Doble carta, A3). Cuadro de datos simple: proyecto, plano, fecha, escala, levantó.
- **Implementación:** `android.graphics.pdf.PdfDocument` con el mismo `pintar()` del núcleo a través de un `Lienzo` que escribe en el `Canvas` del PDF, con la vista fijada a la escala (1 m = 1000/escala mm). Sin cuadrícula. Tabla de áreas del bloque 1.
- **Pruebas:** medir en el PDF que 1 m a 1:100 son 10 mm.

#### 10. Respaldo en la nube (abrir en PC)
- **Uso:** "Respaldar" por libreta: sube las hojas (JSON) y el DXF/DWG/PDF a una carpeta. En la PC se abre el DWG o el PDF.
- **Implementación más sencilla y sin servidor propio:** usar el selector de documentos de Android (`ACTION_OPEN_DOCUMENT_TREE`) para que Rafael elija una carpeta de Google Drive, OneDrive o Dropbox, y escribir ahí con SAF. No requiere claves ni cuentas en la app.
- **Batería:** respaldo al salir de la hoja (si hubo cambios) o a mano; nunca periódico.

#### 11. Amueblado con muebles modulares
- **Espacios:** Sala, Comedor, Cocina, Vestíbulo, Recámara, Baño, Terraza, Cochera, Closet.
- **Uso:** con un local elegido, "Amueblar" muestra el catálogo de ese espacio (por ejemplo, Recámara: cama individual, matrimonial, queen, king, buró, cómoda, escritorio; Baño: WC, lavabo, regadera, tina; Cocina: tarja, estufa, refrigerador, alacena modular de 60 cm…). Tocar para colocar; se pega a muros y gira de 90° en 90°.
- **Closet:** marcar el área del closet (rectángulo o polígono dentro del local) con achurado propio y sus módulos (tubo, entrepaños, cajonera); el área del closet se resta o se reporta aparte en la tabla de áreas.
- **Modelo:** `Mueble(id, tipo, pt, rot, ancho, fondo)`; catálogo en `:core` con medidas estándar en metros, editables con el teclado flotante.
- **Exportar:** bloques en `MOBILIARIO`; closet en `CLOSET`.

---

### 6.1 Siguiente trabajo

- **Rendimiento en la Viwoods (2026-12-10):** ver `docs/ANALISIS_VIWOODS_2026-12-10.md`. Lo más caro hoy es el tramado completo de M11 (79–240 ms al tocar, al soltar sin zonas y en cada cuadro de arrastre) y el trabajo de fondo después de soltar, que retrasa el trazo siguiente. Orden propuesto: R1a + R4 → R2 + R3 → R1b → R5 (lápiz, sola).
- **Medición de Rafael con 2.13.1 (2026-12-10):** el cálculo del tramado ya cuesta ~6 ms en 8 núcleos, pero pintar el plano completo sigue en 103–124 ms porque ~80–100 ms son copiar el bitmap (`getPixels`/`setPixels`). M24 (2.14, apagada) lo ataca; si «Medir rendimiento» 2b dice que ahorra, prenderla por defecto. La teoría R6 no se sostuvo (14–18 ms contra 15–16 ms). La capa rápida cuesta por área (24×24 px 2.7 ms, 300×300 px 19.5 ms). R2/R3 ya están como **M25** (2.16.1, apagada): al arrastrar y al elegir se repinta solo lo que cambia (`ZonasM25Test` lo compara píxel por píxel contra pintar todo). Falta que Rafael la pruebe y mande `[M25]` y «Medir rendimiento» 6; si baja el arrastre de ~100 ms a ~30 ms por cuadro, prenderla por defecto.
- **Regla maestra de Rafael (2026-12-10):** todo optimizado para la Viwoods primero; interfaz de primer nivel; nada de menús repetidos, feos o encimados (ver `CLAUDE.md`).
- **2.18 a 2.22 hechas** (ventanas, convertir, barra, escaleras, formas, «Volver geometría» y «Distancia»). Sigue: lo que Rafael diga al probarlas, la traba con muebles (con su registro `[Vigía]`) y M24/M25 por defecto.
- **Auditoría del 2026-12-12** (`docs/AUDITORIA_2026-12-12.md`): orden propuesto 2.23 M24/M25 por defecto → 2.24 traba con muebles → 2.25 barra de lo elegido con 5 lugares fijos (Medir · Forma · Es un… · Vanos · Borrar) → 2.26 R5 sola → 2.27 R7. Ideas nuevas: Alinear, Repetir distancia, distancia a eje o punto, lados sin medir. Nada de eso está aprobado por Rafael todavía.
- **Traba con muebles (2.17, registro 94bcb2f0):** una línea que cruza los muebles iba ~0.9 s atrás del lápiz y la siguiente congeló la app al soltar (Android la cerró sin `CIERRE`). En JVM la misma escena suelta en 4–8 ms: está del lado de Android. 2.17.1 trae el vigía para ver la pila exacta; con ese registro, arreglar la causa (si toca la tinta, sola y con M26).
- **Para medir cualquier cambio de rendimiento (desde 2.13.1):** pedir a Rafael Ajustes → Diagnóstico → «Medir rendimiento» antes y después, y comparar los renglones `[Medir]` del registro. Si agregas algo que cueste en la Viwoods, agrégale su renglón a `PlanoView.medir`.

1. Que Rafael pruebe 2.8.1 (M18: sin punto ni escritura fantasma) y, si hace falta, 2.5.1 para comparar; luego M17 (tinta igual de rápida, botones nítidos, sin parpadeo; si falla, apagarla = 2.7), luego recorte con la goma, alargar, redondear, esquina y diagonal.
2. Diagonal en cuartos de más de 4 lados y la diagonal medida como cota visible.
3. Probar el distanciómetro con el láser real de Rafael (pedir modelo exacto y el registro).
4. Recuperar una libreta desde el respaldo (`datos/` con `ACTION_OPEN_DOCUMENT_TREE`).
5. `INSERT` (bloques con nombre) en el escritor DWG para puertas, ventanas, muebles y símbolos.
6. Confirmar las interpretaciones pendientes (§1.4).

---

## 7. Bugs y deudas conocidos

- `HANDOFF.md §8` y `docs/MIGRACION_KOTLIN.md` (bugs #1–#24): la mayoría resueltos en el port; revisa antes de reabrir.
- Pendiente de confirmar en el dispositivo: §1.4.
- "Puntos de anclaje" en la entrega 3 se interpretó como **vértices**; falta que Rafael lo confirme.
- El escritor DWG aún no tiene `INSERT` (bloques con nombre): puertas, muebles y símbolos salen como líneas sueltas.
- Recuperar libreta desde el respaldo: falta.
- `soltarVertice` llama `weld(s)` con `s` todavía en `shapes` (ver lección de 2.6): puede duplicar un vértice al soldar arrastrando. Sin confirmar con una prueba.

---

## 8. Contexto de Rafael

- Arquitecto; usa la Viwoods en obra y AutoCAD en la oficina.
- Habla español (México). Tono cercano, directo, sin tecnicismos.
- Pide "súper optimizado", "sin lag", "que se vea hermoso", "no rompas lo que sirve". Prueba él mismo y reporta con frases cortas; cuando algo falla, pide el registro.
- Prefiere pocas entregas grandes y le cuesta aprobar permisos desde el celular.
- Decisiones ya tomadas: APK por sideload; DWG propio (no ODA, salvo consulta); referencia interior por defecto; "la medida manda" con opción Escuadra; libreta de inicio; también tabletas y celulares normales.
