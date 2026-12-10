# Análisis de lag en la Viwoods · 2026-12-10 (sobre 2.12.2)

Pedido de Rafael: «antes de que yo lo pruebe, da un análisis completo y ve si hay campo de optimización en Viwoods,
en dibujos, la forma de insertar las cosas, etc.… no inventes, investiga, y si tienes alguna teoría respáldala».

**Fuentes:** el código actual; el registro que Rafael mandó el 2026-12-09, con sesiones de 1.5 a 2.8 y 214 trazos con
tiempos; y lo publicado por otros que hacen tinta electrónica: la documentación no oficial del SDK de Onyx, el
proceso de tinta de una app para la Sony DPT y la línea recta de Supernote.
Cada hallazgo dice si está **medido** (sale del registro), **visto en el código** o es una **teoría** (falta medirla).

---

## Resumen

1. **La tinta en sí ya es rápida.** Del lápiz al panel van 2 a 5 ms por punto (mediana en 2.1–2.8). El trazo no es lo
   que se siente lento.
2. **Lo lento es todo lo que pasa al soltar y al tocar**, y desde 2.3 tarda casi 4 veces más (medido):

   | Al soltar (mediana) | 2.1 | 2.2 | 2.3 | 2.4 | 2.5 | 2.8 |
   |---|---|---|---|---|---|---|
   | Un toque (elegir, cota, menú) | 36 ms | 26 ms | 120 ms | 130 ms | 120 ms | 128 ms |
   | Un trazo, pintando todo | 45 ms | 48 ms | 145 ms | 150 ms | 169 ms | 128 ms |
   | Un trazo, pintando solo lo que cambió (M13) | — | — | — | 60 ms | 160 ms | 50 ms |

   El salto es de 2.3: ahí entró **M11 «Plano en blanco y negro»**, que convierte los grises en puntitos negros
   (tramado). El registro dice que tramar la pantalla completa tarda **79 a 240 ms** cada vez.
3. **Cuando trazas rápido, el trazo siguiente arranca tarde** (medido). Si empiezas otro trazo menos de 0.9 s después
   de soltar el anterior, la app tarda en atenderlo una mediana de **54 ms**, y hasta **146 ms** en 1 de cada 10
   trazos (máximo 351). Si esperas más de 1.7 s, son **10 ms**. La razón: después de cada trazo la app hace tres
   trabajos pesados en el mismo hilo que recibe el lápiz:
   - al soltar, pinta y trama;
   - a los 0.9 s, refresca toda la vista;
   - a los 1.5 s, repinta el plano completo y vuelve a tramarlo.
4. **Mover un vértice o un mueble va a tirones** (visto en el código). En cada cuadro del arrastre se repinta el plano
   completo y **se trama la pantalla entera** (80–240 ms). Eso da de 4 a 8 cuadros por segundo, y además cada cuadro
   pide a Android refrescar la pantalla completa. Esto es lo que se siente al insertar y acomodar cosas.
5. **El eje guía de 2.9** mandaba franjas de toda la pantalla mientras trazabas. Ya se corrigió en 2.12.1 y 2.12.2.

---

## Hallazgos y recomendaciones

Cada recomendación va en su propia APK, con interruptor y marca en el registro, como siempre.

### R1 · Tramar más rápido (lo que más se nota)
- **Medido:** el tramado de pantalla completa tarda 79–240 ms. Pasa al tocar, al soltar sin M13, al terminar de
  mover el plano, en el repaso de los 1.5 s y en cada cuadro de un arrastre.
- **R1a, sin cambiar ni un píxel:** repartir el tramado entre los 8 núcleos de la AiPaper (procesador de ocho núcleos y
  4 GB, según [Notebookcheck](https://www.notebookcheck.net/Viwood-s-AiPaper-packs-a-10-65-inch-E-Ink-touchscreen-into-a-4-5-mm-thin-tablet-with-a-week-of-battery-life.874803.0.html)).
  Hoy se trama renglón por renglón en un solo núcleo, y cada renglón es independiente. Estimado: de 80–140 ms a 20–40
  ms. Una prueba puede comparar el resultado píxel por píxel con el de ahora.
- **R1b, sin tramar nada:** dibujar el plano ya en blanco y negro desde el principio. Las líneas irían sin suavizado
  (a 300 ppi casi no se nota) y los grises con una textura de puntos ya hecha, en vez de calcular cada píxel después.
  El costo del tramado sería cero. **Cambia cómo se ve**, así que necesita tu ojo antes de quedarse.

### R2 · Arrastrar y colocar por zonas (insertar y acomodar)
- **Visto en el código:** el arrastre de vértices, vanos y muebles repinta todo en cada cuadro (`pintarPedido`) y
  luego trama todo.
- **Propuesta:** repintar solo la caja del objeto, donde estaba y donde está ahora, como ya hace M13 al soltar. Esa caja
  se manda por la capa rápida, en lugar de pedirle a Android la pantalla entera.
- **Estimado:** cada cuadro de 150 ms o más pasa a 10–20 ms, así que el mueble sigue al dedo.
- **Respaldo:** la app de Sony DPT repinta solo el rectángulo que cambia mientras hay movimiento: «mantiene la vuelta
  corta y limita el área que se lava» ([proceso de tinta de Sony DPT](https://plateaukao.github.io/sony_draw/eink-pipeline.html)).

### R3 · Tocar por zonas (elegir, abrir cota, pegar)
- **Medido:** un toque tarda 120–130 ms desde 2.3 (eran 26–36 ms). Elegir algo repinta el plano completo y lo trama.
- **Propuesta:** al elegir o soltar una selección, repintar solo la caja del objeto que se elige y la del que se suelta.

### R4 · No trabajar cuando el lápiz está cerca
- **Medido:** el arranque tardío del trazo siguiente (punto 3 del resumen).
- **Lo que hace posible esto:** el digitalizador de la Viwoods avisa cuando el lápiz se acerca, antes de tocar. La app
  ya lo registra.
- **Propuesta:** con el lápiz cerca, la app espera para hacer el repaso de los 1.5 s, el refresco de los 0.9 s y el
  repintado al terminar de mover el plano. Los hace cuando el lápiz se aleja o lleva 3 s quieto.
- **Respaldo:** la documentación de Onyx dice que no hay que refrescar mientras se dibuja y que todo se deja para el
  final del trazo ([SDK de Onyx, pintado en tinta](https://progressive-kiwi.github.io/onyx-inking-unofficial-docs/epd-rendering.html)).
- **Riesgo:** bajo, porque no toca la entrada del lápiz, solo cuándo se hacen los trabajos de fondo.

### R5 · La tinta arranca sin esperar a la app (cambio de lápiz, aparte)
- **Visto en el código:** el primer punto de tinta de cada trazo espera dos cosas: la presión firme (30 ms, M10) y que
  el hilo principal de la app confirme (`confirmar`). Por eso, cuando ese hilo está ocupado (punto 3), el arranque del
  trazo se ve tarde. Después del arranque, la tinta ya sale directo del digitalizador.
- **Propuesta:** con la presión firme, la tinta empieza a salir de inmediato desde el hilo del digitalizador, si
  la herramienta es el lápiz, no hay nada elegido y el punto no está sobre un menú. Si la app luego decide que no
  era un trazo (por ejemplo, agarró un vértice), borra esa tinta.
- **Riesgo:** medio. Toca la entrada del lápiz, así que va sola, con interruptor, y la pruebas tú.

### R6 · Avisarle a Android solo de lo que cambió (teoría)
- **Visto en el código:** al soltar, a los 0.9 s y en el repaso, la app le dice a Android «cambió toda la vista»
  (`invalidate()` sin rectángulo), aunque solo haya cambiado un muro.
- **Teoría:** si Android recibe solo los rectángulos que cambiaron, el panel actualiza menos área y termina antes.
- **Por qué es solo teoría:** que Android 13 en la Viwoods respete esos rectángulos depende de su sistema de pantalla,
  y no lo he podido comprobar. Se mide con el registro: marca y tiempos antes y después.

### R7 · Biblioteca y menús en tinta
- **Visto en el código:**
  - La biblioteca se recorre arrastrando la lista. En tinta, cada movimiento de la lista es un refresco de pantalla.
  - Cada miniatura se vuelve a calcular cada vez que se dibuja.
  - Al apoyar el dedo, la celda se rellena de gris (otro refresco).
- **Propuesta (solo en la Viwoods):**
  - Páginas con «Anterior / Siguiente» en lugar de arrastrar, como los lectores de libros.
  - Miniaturas guardadas como imagen la primera vez.
  - Al apoyar, solo el borde negro, sin relleno.

### Lo que ya está bien (no tocar)
- Tinta del lápiz al panel: 2–5 ms por punto.
- Presión firme M10: 30–33 ms en casi todos los trazos, sin fantasmas.
- M13 por zonas al soltar: cuando aplica, baja a 50–60 ms.
- M17: el panel no cambia de modo con el lápiz, así que no hay parpadeo.
- Las islas, la biblioteca, Buscar y el Imán no corren durante el trazo. Las animaciones están apagadas siempre en tinta.

---

## Orden que recomiendo

| APK | Qué lleva | Toca el lápiz | Qué se espera |
|---|---|---|---|
| 2.13 | R1a tramado en 8 núcleos + R4 esperar con el lápiz cerca | No | Toques de ~120 a ~50 ms; el trazo siguiente sin retraso aunque trace rápido |
| 2.14 | R2 arrastrar y colocar por zonas + R3 tocar por zonas | No | Muebles y vértices siguen al dedo |
| 2.15 | R1b plano ya en blanco y negro | No (cambia el aspecto) | Sin tramado; tu ojo decide |
| 2.16 | R5 la tinta arranca sin esperar a la app | **Sí** (sola) | Arranque del trazo siempre ~30 ms |
| aparte | R6 y R7 | No | Medir antes de quedarse |

Cada una queda en la bitácora, con interruptor en Ajustes → «Lápiz y pantalla» y su marca en el registro, para
comparar los tiempos contra 2.12.2.

## Cómo se midió (para repetirlo)
Script sobre el registro: agrupa por «Inicio Viwoods (viwoods X)» y lee «al soltar», «retraso medio … (máx …)» y
«panel N rect». Un trazo con 5 rectángulos o más en el panel cuenta como trazo; si no, como toque. Para el punto 3 se
mide, para cada trazo, el tiempo desde que terminó el anterior hasta que empezó (la hora del renglón menos la duración),
y se agrupa el retraso máximo de cada trazo según ese tiempo.
