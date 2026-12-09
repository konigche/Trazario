# Mejoras de tinta electrónica · Trazario 2.1 a 2.6

> Cubre M2–M16 (2.1 a 2.6; M16 se quitó en 2.7). Si agregas una mejora de tinta, súmala a esta tabla con su interruptor, su marca en el
> registro y cómo se nota si falla, y anótala en `docs/BITACORA.md` (regla obligatoria de `CLAUDE.md`).

Salen de la investigación del 2026-12-09 («Trazario en tinta electrónica: investigación y plan de optimización»,
https://claude.ai/artifact/FacyqJBL2SciVQRh72e9Vf). Rama `claude/project-thread-ojix8t`, hecha sobre 2.0 (7095fab).
APK: `/mnt/project-files/apk/Trazario-viwoods-2.2.apk` y `Trazario-general-2.2.apk` (2.1 sin M10 también está) (misma firma que 2.0: se instala encima).

**Cada mejora tiene su interruptor** en Ajustes → *Lápiz y pantalla* (todas encendidas de fábrica) y **deja su marca en el
registro** (`[M2]` … `[M9]`). Si algo falla en la Viwoods: se apaga esa sola, se manda el Registro de diagnóstico y se
busca su etiqueta. Con todo apagado, la app se comporta como 2.0.

Sin probar aún en la Viwoods real: compila, las 82 pruebas del núcleo pasan (3 nuevas en `CancelarTest`).

| # | Interruptor | Qué cambia | Dónde | Marca en el registro | Si falla, se nota así |
|---|---|---|---|---|---|
| 1 | — | Nada: se sigue con la tinta rápida por `ENoteSetting` (la vía buena). | — | — | — |
| 2 | Refresco solo de Trazario | El modo rápido (4) y el de calidad (3) se piden con `setAppModeAbility`+`setAppMode(paquete, modo)` en vez de `setPictureMode` global. Si falla, vuelve solo al global. | `PlanoView.fijarModo`, `EnoteViwoods.modoApp` | `[M2] modo por app: sí/no`, `[M2] modo pedido 4, real N` (las 8 primeras) | Más lag al dibujar o el plano tarda en verse fino: si `real` no coincide con lo pedido, la Viwoods no aplica el modo por app a la capa rápida. |
| 3 | Descartar gestos cancelados | `ACTION_CANCEL` y `FLAG_CANCELED` (Android 13) tiran el trazo y los toques en vez de confirmarlos. Nuevo `Plano.cancelar(id)` en `:core`. | `PlanoView.onTouchEvent`, `digitalizador`, `nativoFin`; `Plano.cancelar` | `[M3] ACTION_CANCEL descartado`, `[M3] FLAG_CANCELED descartado`, `[M3] el digitalizador canceló el trazo` | Trazos que desaparecen al soltar: buscar `[M3]` justo antes. |
| 4 | Ignorar la palma | Un dedo que baja mientras el lápiz dibuja, o hasta 800 ms después de ver el lápiz (aire o apoyado, Viwoods o Android), se ignora entero. | `PlanoView.esPalma`, `lapizVistoMs` | `[M4] dedo ignorado (palma): …` (40 primeras) | El zoom o mover con el dedo no responde cuando el lápiz está cerca. |
| 5 | Botón del lápiz a elegir | Botón apretado al dibujar: Borrador / Mover el plano / Nada. Clic en el aire: Nada, Deshacer, Rehacer, Borrador sí/no, Mano sí/no, Orto sí/no, Encuadrar. Punta de goma: igual que el botón. Apagado = 2.0 (botón y goma borran). Clic de fábrica: Nada. | `PlanoView.accionLapiz`, `clicEnElAire`; `PantallaPlano.clicBoton` | `[M5] botón apretado … → acción`, `[M5] clic del botón en el aire (N ms) → acción` | Clics que no llegan (no hay `[M5] clic`) o acciones de más. El clic se lee solo de Android (HOVER con botones 32→0), nunca corta un trazo. |
| 6 | Limpiar la tinta al salir | Antes de soltar la capa rápida se le manda un cuadro transparente (al volver a Libretas, al pausar, al abrir Probar lápiz). Al perder el foco la ventana (cortina, diálogo del sistema) la tinta rápida se pausa y vuelve al recuperarlo. | `PlanoView.limpiarCapa`, `onWindowFocusChanged`; `MainActivity.cerrarHoja`; `PantallaPlano.pausar` | `[M6] capa rápida limpiada (motivo)`, `[M6] tinta rápida en pausa / de vuelta` | Un destello al salir, o la tinta rápida que no vuelve tras bajar la cortina (falta `de vuelta`). |
| 7 | Limpieza profunda | Una pasada GC (modo 17, 350 ms, luego GL16) al abrir la hoja / volver a ella y al Encuadrar. Nunca durante un trazo. | `PlanoView.limpiezaProfunda`; botón Encuadrar | `[M7] limpieza GC (motivo)`, `[M7] … omitida` | Destello negro al abrir o encuadrar (es lo esperado, uno solo). Si destella más, apagarla. |
| 8 | Presión calibrada | Ajustes → *Probar lápiz*: muestra en vivo lo que mandan Viwoods y Android (acción, presión, herramienta, botones, inclinación, distancia, cancelados, palma) y «Medir aire (5 s)» calcula el umbral contra la escritura fantasma (presión máxima en el aire + 4, nunca menos de 6). Apagado = 6 fijo como 2.0. | `Lapiz.kt` (`PruebaLapiz`), `AjustesLapiz.umbralActivo` en `digitalizador` | `[M8] Probar lápiz abierto/cerrado: …`, `[M8] Aire: máx … → umbral sugerido N`, `[M8] Umbral calibrado: N` | Trazos que no empiezan o empiezan tarde: el umbral quedó alto; apagar o recalibrar. |
| 9 | Recuperar la tinta rápida | Huella del equipo y firmware al iniciar (modelo, `Build.DISPLAY`, versiones Wacom/onda/T1000, modo real). Si `renderWriting` falla 5 veces seguidas se reinicia la tinta rápida (hasta 3 veces; luego queda la normal de Android). | `Huella`, `PlanoView.recuperarTinta`, `EnoteViwoods.pintar` | `[M9] Huella: …`, `[M9] ENote renderWriting falló`, `[M9] … reinicio N` | Si aparece `reinicio`, hay un problema del firmware: mandar el registro. |
| 10 (2.2) | Esperar presión firme | Arregla lo que vio Rafael en 2.1: al acercar el lápiz salía un punto que desaparecía y el plano parpadeaba (un trazo de presión breve en el aire que la app daba por toque, pintaba y luego repintaba con cambio de modo). Ahora la presión debe sostenerse 3 lecturas y 30 ms (`AjustesLapiz.FIRME_MS`); los puntos de la espera se guardan y el trazo empieza donde tocó. Si cae antes, se tira sin pintar ni avisar a la interfaz. Apagado = 2.1 (2 lecturas). | `PlanoView.candidatoDigital`, `descartarCandidato` | `[M10] punto fantasma evitado (…): N lecturas en X ms, presión máx P`, `[M10] trazo confirmado tras X ms` | Trazos que empiezan tarde o toques con el lápiz que no eligen: subir o bajar `FIRME_MS` según las presiones del registro. |
| 11 (2.3) | Plano en blanco y negro | Lo que vio Rafael en 2.2: al corregir una línea a 90° se refrescaba todo el lienzo. Causa: el modo rápido (FAST, 1 bit) muestra los grises como negro/blanco y GL16 los repinta grises; al pasar de uno a otro cambiaban todos los grises del plano (cuadrícula, rayado, bordes suavizados). Ahora el bitmap de pantalla se trama a 1 bit (Bayer 4×4) después de cada repintado, y los dos modos muestran los mismos píxeles: solo cambia lo nuevo. El DXF, DWG y PDF no se tocan. | `Tramado.aplicar`, `PlanoView.tramar` (en `alPintar`, dentro del candado) | `[M11] plano tramado en X ms (W×H)` (5 primeras y las que pasen de 120 ms) | Lag al arrastrar vértices o mover el plano (ver los ms); grises que se ven punteados (es lo esperado). |
| 12 (2.3) | Quedarse en modo rápido | Con M11 encendida, a los 900 ms quieto ya no se pasa a GL16: el panel se queda en FAST (el plano ya es 1 bit). Tras la limpieza GC (M7) vuelve a FAST. Al pausar la app sigue dejando GL16 para las demás. | `PlanoView.calidad`, `quedarseRapido`, `finGC` | `[M12] quieto: se queda en modo rápido` (3 primeras) | Sombras que se acumulan (Encuadrar limpia); si molesta, apagar M12 y dejar M11. |
| 13 (2.4) | Redibujar solo lo que cambió | Al soltar, el núcleo calcula los rectángulos que cambiaron (cada lado nuevo o cambiado con su banda y sus cotas, las cotas que se movieron, las cotas totales si cambian y las etiquetas de los cuartos) y repinta solo ahí, en un recorrido con el recorte de su unión. Solo esas zonas se traman (M11) y se copian a la capa rápida; 1.5 s después, quieto, se repasa el plano completo (con 1 bit no cambia ningún píxel). Si cambió la selección o la vista, se pinta todo. `PinturaParcialTest` compara píxel por píxel con el pintado completo. | `Plano.zonasCambiadas`, `pintarZonas`, `LienzoAndroid.clipRects`, `PlanoView.alPintar`/`repaso`, `Tramado.aplicar(b, zonas)` | `…; al soltar X ms [M13] por zonas (N, P % de la pantalla)` | Restos de cotas o etiquetas viejas durante 1.5 s: apagarla y mandar el registro. |
| 14 (2.4) | Mandar cada punto al instante | Cada segmento del trazo sale por `renderWriting` en cuanto llega (antes, de dos en dos). | `PlanoView.refrescarPanel` | `lápiz→panel X ms` en cada trazo | Trazo entrecortado o más lento: apagarla (vuelve a lotes de 2). |
| 15 (2.4) | Guardar los trazos dibujados | El contorno a mano (ruido + PerfectFreehand) de cada lado se guarda por forma, zoom, grosor y semilla, y se dibuja desplazado; el centro de cada cuarto se guarda por contorno. La semilla de cada lado sale de su punto de inicio, no de su número, para que partir un muro no cambie el trazo del resto. En una casa de 9 cuartos el núcleo pasó de 10–25 ms a ~1–2 ms por soltar (JVM). | `Plano.inkPath`/`contornoTinta`/`semillaLado`, `Cuartos.centroDe` | — | Muros que se ven cortados o fuera de lugar al mover el plano: apagarla. |
| 16 (2.6, **quitada en 2.7**) | Menús nítidos | **Rafael: parpadeaba al acercar y al alejar el lápiz. No volver a cambiar el modo del panel para la interfaz.** Con M12 el panel se quedaba en FAST y los botones y menús (Views con grises) se veían grises y punteados. Ahora, 900 ms quieto (y tras cada cambio de la interfaz), pasa a GL16, invalida **solo** los menús visibles (`alMenusNitidos`, recursivo) y a los 450 ms vuelve a FAST. El lienzo no se invalida (y ya es de 1 bit). Si el lápiz baja antes, `empezarEscritura` vuelve a FAST como siempre. Nunca con lápiz, dedo, gesto o candidato de presión. Solo actúa con M11 y M12 encendidas. | `PlanoView.nitidezPronto`, `pasadaNitida`, `volverRapido`; `PantallaPlano.actualizar`, `alMenusNitidos` | `[M16] menús nítidos: pasada GL16 solo en los menús` (5 primeras), `[M16] no se pudo pasar a GL16` | El lienzo destella o se ve un refresco entero al quedar quieto, o el primer punto del trazo tarda: apagarla. |
| — (2.4) | Espera de presión firme | Elegir 30 (de fábrica), 20 o 15 ms para M10. | `AjustesLapiz.firmeMs` | `[M10] trazo confirmado tras X ms` | Si vuelven los puntos al acercar el lápiz, regresar a 30. |
| — (2.4) | Mover vértices con el lápiz | «Manteniendo el lápiz» (de fábrica): sobre un vértice del trazo elegido el lápiz dibuja; solo lo agarra si se queda quieto ½ s (aviso «Vértice agarrado»). «Nunca»: solo el dedo. «Siempre»: como antes. El dedo agarra el vértice del trazo elegido aunque no dibuje. | `Plano.down/move/up` (`vertPendiente`), `VerticesLapizTest` | — | — |
| — | — | Nada: sin predicción de trazo (la tinta de Viwoods ya va a ~12 ms y la predicción falla en los quiebres). | — | — | — |

Además: cada trazo en el registro trae `lápiz→panel X ms`, el tiempo desde el punto del digitalizador hasta que su
rectángulo sale por `renderWriting`.

## Notas para quien siga
- Los interruptores viven en `SharedPreferences("lapiz")` del lado de la app (`AjustesLapiz`), no en `Prefs` del núcleo:
  no tocan el formato guardado.
- La regla de 1.6 sigue: nada de `onHoverEvent` ni HOVER_ENTER/EXIT para cortar trazos. El hover de Android solo se usa
  para el clic del botón (M5) y para saber que el lápiz está cerca (M4).
- Para probar con Rafael: instalar 2.1 encima, usar normal; si algo se siente peor, apagar una por una en este orden
  2 → 7 → 6 → 4 → 3 → 8 → 10 → 5 y mandar el registro. En 2.3, si el refresco se siente raro, apagar primero 12 y luego 11. En 2.4, si algo se ve mal al soltar: 13, luego 15, luego 14.

## Cuartos y muros partidos en cada unión (2.3, núcleo)
Rafael (2026-12-09) dibujó un rectángulo cerrado, luego una línea horizontal y una vertical que lo dividen: las líneas no
quedaban soldadas al rectángulo y no salían las áreas de los cuartos. Eligió «Partir los muros en cada unión»:
- `Plano.partirEnUniones` (al soltar cada trazo, fuera de `compat`): cada muro se parte en cada unión en T y en cada
  cruce; cada pedazo tiene su vértice y su cota. Un extremo libre que se pasa de un muro hasta 15 cm se recorta.
- `Cuartos.calcular`: red plana de todos los trazos → caras → cada cuarto con su área libre (descontando la banda de los
  muros). Si un trazo cerrado da un solo cuarto, su nombre y altura siguen en el trazo; si da varios, cada cuarto guarda
  nombre y altura en un elemento `"local"` puesto adentro (se elige con un toque dentro del cuarto).
- `Plano.locales()` alimenta la pantalla, el DXF/DWG (capa LOCALES y cuadro de áreas) y el PDF.
- Pruebas: `CuartosTest` (el dibujo de Rafael da 4 cuartos de 3 m², vértices en uniones y cruce, nombrar y altura de un
  cuarto, y el DXF los lleva) y `UnionesRafaelTest`.

## Barra de abajo agrupada (2.4)
Rafael: la barra de la selección se encimaba con los demás menús. Ahora muestra solo lo principal (texto de la
selección recortado con «…», puerta/ventana, local, medidas del vano, editar) más «Más» (⋯), que abre una lista con
nombre escrito: grosor y referencia a todo el trazo o solo a este muro, cambiar cara, amueblar, abrir hacia el otro
lado, bisagra, ver foto, girar 90°, poner otro igual. La barra nunca se encima con el zoom: se corre a la izquierda y,
si no cabe, sube encima de él.
