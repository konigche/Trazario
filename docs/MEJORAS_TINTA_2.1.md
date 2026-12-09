# Mejoras de tinta electrónica · Trazario 2.1 y 2.2 (versionCode 12 y 13)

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
| — | — | Nada: sin predicción de trazo (la tinta de Viwoods ya va a ~12 ms y la predicción falla en los quiebres). | — | — | — |

Además: cada trazo en el registro trae `lápiz→panel X ms`, el tiempo desde el punto del digitalizador hasta que su
rectángulo sale por `renderWriting`.

## Notas para quien siga
- Los interruptores viven en `SharedPreferences("lapiz")` del lado de la app (`AjustesLapiz`), no en `Prefs` del núcleo:
  no tocan el formato guardado.
- La regla de 1.6 sigue: nada de `onHoverEvent` ni HOVER_ENTER/EXIT para cortar trazos. El hover de Android solo se usa
  para el clic del botón (M5) y para saber que el lápiz está cerca (M4).
- Para probar con Rafael: instalar 2.1 encima, usar normal; si algo se siente peor, apagar una por una en este orden
  2 → 7 → 6 → 4 → 3 → 8 → 10 → 5 y mandar el registro.
