# Trazario · Auditoría a fondo (después de la 2.21, con la 2.22)

12 de diciembre de 2026 · se revisaron el código de `main`, la bitácora, `SIGUIENTES_PASOS.md` y `ANALISIS_VIWOODS_2026-12-10.md`.

## Veredicto

El núcleo es sólido: 169 pruebas pasan, exporta DXF, DWG y PDF a escala, y los cortes y fachadas ya se rehacen solos desde la planta. Lo que hoy frena a Trazario no es que le falten funciones. Son tres cosas:

1. La Viwoods todavía no usa dos mejoras de velocidad que ya están hechas y medidas (M24 y M25 siguen apagadas).
2. Hay una traba conocida (al cruzar un mueble con una línea, 2.17) cuya causa no se ha encontrado.
3. La barra de lo elegido creció a 29 acciones en 11 versiones y ya no tiene un orden fijo, así que la mano no aprende dónde está cada cosa.

Te sugiero dos o tres versiones de pulido antes de agregar otra función grande.

## 1. Lo que ya está hecho (para no repetirlo)

- **M22** (tramado en 8 núcleos) y **M23** (esperar mientras el lápiz está cerca): 2.13, encendidos.
- **M24** (copia rápida de la imagen, de 65 a 8.6 ms) y **M25** (arrastrar y elegir por zonas, de 104 a 38 ms): hechos y medidos, pero apagados.
- **R6** se descartó: se probó que no era la causa del lag.
- Islas (2.11), Buscar comandos, menú al mantener el dedo (2.16), Vigía de trabas (2.17.1).
- Las animaciones ya se apagan solas en tinta electrónica, y su interruptor no aparece en la Viwoods.
- Medir lado tras lado con el láser ya existe («Listo · N lados medidos»).
- **Nuevo en la 2.22:** «Distancia» entre dos muros o líneas paralelas.

## 2. Velocidad en la Viwoods (lo primero)

| # | Qué | Por qué | Riesgo | Cómo sale |
|---|---|---|---|---|
| 1 | Encender M24 y M25 por defecto | Ya están medidos; solo falta que corran en tu tablet | Bajo: su interruptor se queda para apagarlos | Un APK solo con eso |
| 2 | Encontrar la traba al cruzar un mueble | Es lo único que hoy se siente roto | Necesito tu registro justo después de una traba (Ajustes → Diagnóstico → Compartir el registro) | Arreglo según el registro |
| 3 | R5: la tinta empieza sin esperar al hilo principal | Quita la espera del primer trazo después de tocar un menú | Toca el lápiz | APK solo, con interruptor y su propia marca M |
| 4 | R1b: dibujar en 1 bit, sin tramado, mientras trazas | Menos trabajo por cuadro y línea más nítida | Medio | Con interruptor |
| 5 | R7: biblioteca por páginas, miniaturas guardadas y solo el borde al tocar | Abrir libretas con muchas hojas sin esperar | Bajo, no toca el lápiz | Versión normal |
| 6 | Presupuesto fijo: toda acción por debajo de 100 ms en la Viwoods | Evita que la velocidad se pierda poco a poco | Ninguno | «Medir rendimiento» en cada APK y una prueba en `:core` que falle si algo se pasa |

## 3. Menús y orden

### Lo que encontré

1. **Demasiados botones en la barra de lo elegido.** Hay 29 acciones posibles. Con un muro recto elegido en planta pueden salir hasta 15 (Vanos, Cara, Alargar, Redondear, Esquina, Diagonal, Grosor, Convertir, Columna, Mover, Distancia, Dividir, Altura, Forma, Borrar). Las que no caben se van a «Más», y cuáles caben depende del ancho, así que un botón cambia de lugar de un muro a otro.
2. **Acciones parecidas con nombres distintos.** Mover, Distancia, Alargar y Diagonal cambian medidas. Corregir, Forma, Redondear y Esquina cambian la forma. Convertir, Columna, Cara y Grosor cambian qué es el muro. «Medidas y alturas» es para puertas y ventanas, y «Altura» para muros. «Editar» se llama Nombre, Letra, Valor o Medidas según lo elegido.
3. **El selector «Todo el trazo / Solo este muro» obliga a decidir antes de actuar.** Desde la 2.18, Mover y Dividir ya toman el lado tocado sin cambiarlo, así que el selector se necesita cada vez menos.
4. **Tres listas para lo mismo.** Cada función nueva se agrega a mano en la barra, en el menú al mantener y en Buscar. Es fácil que una se quede fuera.

### Lo que propongo (una sola versión, sin tocar el lápiz)

- **Barra con 5 lugares fijos, siempre en el mismo orden:** Medir · Forma · Es un… · Vanos · Borrar. Cada uno abre su panel con lo que aplica (por ejemplo, Medir: Mover, Distancia, Alargar, Diagonal, Altura). Lo que no aplica no aparece. Cinco botones caben siempre, así que «Más» desaparece.
- **Atajos:** las 2 o 3 acciones que más uses suben al inicio de la barra (las fijas tú en Ajustes).
- **Sin selector Todo/Este muro:** tocar un lado elige ese lado; tocarlo otra vez elige todo el trazo. Como cambia un hábito, sale la primera vez con interruptor.
- **Un verbo por botón**, igual en la barra, el menú y Buscar. La lista de Buscar se arma sola desde las mismas acciones.

## 4. Interfaz

- Capturas de cada isla y panel con la herramienta que ya existe (`tools/capturas`) para revisar contraste, tamaños de toque (44 dp o más) y que los íconos tengan el mismo grosor.
- Revisar en la Viwoods, con esas capturas, que ningún texto ni ícono quede en gris claro: en tinta se pierde.

## 5. Qué agregar (sin repetir)

**Ya estaban en la lista y valen la pena:**
- Diagonal en cuartos de más de 4 lados, y la diagonal como cota visible.
- Restaurar una libreta desde el respaldo.
- Muebles como bloques en el DWG (INSERT), para moverlos en AutoCAD.
- Prueba real del distanciómetro.

**Nuevas, a partir de «Distancia»:**
- **Alinear:** dejar dos muros sobre la misma línea (el caso que hoy «Distancia» rechaza).
- **Repetir:** aplicar la última distancia a otro par de muros con un toque (pasillos, crujías).
- **Distancia a un eje o a un punto:** por ejemplo, a una columna o al eje del proyecto.
- **Lados sin medir:** marcar qué lados ya tienen medida escrita o del láser y cuáles siguen a ojo, con el conteo por cuarto. Hoy el modelo no guarda esa diferencia.

## 6. Riesgos y deudas

- `soltarVertice` podría duplicar un vértice al soltarlo (sin confirmar).
- La app solo se compila donde está el SDK de Android y tu llave de firma; el núcleo se prueba en cualquier lado.
- `UnionesTest` fallaba en un entorno limpio porque no creaba su carpeta de imágenes. Ya quedó corregido.
- Varias interpretaciones de la bitácora siguen marcadas «sin confirmar».

## 7. Orden que te propongo

1. 2.22 · Distancia (hecho, falta el APK).
2. 2.23 · M24 y M25 encendidos por defecto.
3. 2.24 · La traba con muebles, con tu registro.
4. 2.25 · Barra de 5 lugares fijos.
5. 2.26 · R5 sola.
6. 2.27 · R7, biblioteca por páginas.
7. Después, funciones nuevas.
