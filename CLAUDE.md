# CLAUDE.md · Trazario

App Android (Kotlin) de levantamientos arquitectónicos: se dibuja a mano alzada con el lápiz, el trazo se corrige a muros con grosor, cotas editables con teclado flotante, cuartos con área, puertas, ventanas, muebles, alzados y cortes, y exporta DXF, DWG R2000 propio y PDF a escala. Dispositivo principal: tableta de tinta electrónica **Viwoods AiPaper** (Android 13); también tabletas y celulares Android normales. Dueño: Rafael (arquitecto, México).

---

## ⚠️ REGLA OBLIGATORIA: documenta todo al terminar

Este proyecto pasa de una cuenta a otra (personas y distintas cuentas de Claude). **Nadie debe tener que preguntarle a Rafael algo que ya se sabía.** Por eso, **toda cuenta que trabaje en Trazario, antes de dar por terminado su trabajo o de entregar una APK**, hace esto sin que se lo pidan:

1. **`docs/BITACORA.md`**: agrega una entrada arriba con la plantilla (qué cambió, dónde, decisiones de Rafael con sus palabras, lo que interpretaste sin confirmar, lecciones, pruebas, APK, pendientes). Actualiza la línea «Estado en una línea» y la tabla de ramas.
2. **`docs/SIGUIENTES_PASOS.md`**: si cambió el estado, la forma de compilar, una regla, la interfaz o la hoja de ruta, corrige la sección que corresponda (no dejes datos viejos).
3. **Guía específica** si tocaste un área delicada: tinta y lápiz → `docs/MEJORAS_TINTA_2.1.md` (interruptor, marca en el registro, cómo se nota si falla); interfaz → §3 de `SIGUIENTES_PASOS.md`.
4. **Memoria del proyecto** (si trabajas dentro del proyecto de Claude): actualiza el archivo del tema (`trazario-app.md`, `trazario-compilar.md`, `trazario-tinta-eink.md`, `trazario-interfaz-2.5.md` o uno nuevo) y deja el puntero en `MEMORY.md`.
5. **Copia los docs** cambiados a `/mnt/project-files/docs/` si tienes esa carpeta.
6. **Commit** de la documentación en la misma rama que el código. Un cambio sin su entrada en la bitácora **no está terminado**.

Documenta también lo que no es código: una decisión de Rafael, una investigación, una prueba que él hizo en la Viwoods y lo que dijo. Si interpretaste algo que Rafael no confirmó, escríbelo como «sin confirmar».

Y transmite esta regla: si delegas trabajo a otra sesión o dejas instrucciones a otra cuenta, recuérdale que también tiene que documentar.

---

## Antes de cambiar nada, lee (en este orden)

1. `docs/BITACORA.md`: versión actual, ramas, qué probó Rafael, decisiones y lecciones, lo más nuevo arriba.
2. `docs/SIGUIENTES_PASOS.md`: estado, cómo compilar y firmar, calidad gráfica, cómo tratar la Viwoods, arquitectura y hoja de ruta.
3. `docs/MEJORAS_TINTA_2.1.md` si vas a tocar el lápiz, la tinta o el refresco (M2–M15).
4. `HANDOFF.md` (modelo de datos y decisiones del prototipo web) y `docs/MIGRACION_KOTLIN.md` (plan del port) solo como fondo.

**Trabaja desde `main`**: tiene todo hasta 2.21 (PR #3 y #4 juntados el 2026-12-12). Si la tabla de ramas de la bitácora marca una rama más nueva sin juntar, parte de esa.

## Reglas que no se negocian
- **Regla maestra de Rafael (2026-12-10):** «TODO absolutamente todo lo que te propongo debe estar super optimizado para Viwoods, eso es lo primero… igual la interfaz de primer nivel y no andes repitiendo menús o poniendo menús feos y sobrepuestos, cero funcional. El estándar de app debe ser SUPERIOR.» Antes de proponer o hacer algo: ¿cuánto cuesta en la Viwoods (al trazar, al soltar, al refrescar)? ¿Cabe sin encimarse sobre el dibujo? ¿Ya existe ese botón o menú en otro lado? Si sí, no se repite.
- Interfaz, comentarios, commits y documentación en **español** (México), sin jerga de programación hacia Rafael.
- **No rompas lo que sirve.** Si cambias la entrada del lápiz o la tinta rápida, entrega una APK **solo con ese cambio**, con interruptor en Ajustes → «Lápiz y pantalla» y marca en el registro, y que Rafael la pruebe antes de juntarla con otras cosas. Al optimizar el pintado, nunca rompas la tinta rápida (ver lecciones en la bitácora y en `SIGUIENTES_PASOS.md` §4).
- En la Viwoods nunca uses eventos de Android (`onHoverEvent`, HOVER_ENTER/EXIT, `ACTION_DOWN`) para decidir si el lápiz toca: solo la presión del digitalizador.
- Unidades internas en **metros**, eje **Y hacia abajo**, arcos como **bulge** por lado (tan(θ/4), convención DXF).
- Formato guardado: todo campo nuevo se lee con valor por defecto en `Formato.kt`; los archivos viejos siempre abren.
- Tinta electrónica: sin animaciones, alto contraste, objetivos táctiles ≥ 44 dp, nada que dependa solo del color o la sombra.
- Durante el trazo nunca se redibuja el plano completo; nunca `renderWriting` de pantalla completa.
- Nunca se abre el teclado del sistema para medidas: solo el teclado flotante.
- Lo que no se ve es exacto; lo que se ve parece hecho a mano.
- Sube `versionCode` y `versionName` en cada APK (`android/app/build.gradle.kts`).
- **Nunca regeneres la firma** (`/mnt/project-files/firma/`): Rafael perdería sus libretas.
- **GitHub Actions sí, solo `.github/workflows/apk.yml`** (desde 2026-12-12, Rafael: «entonces hazlo desde GitHub»; la repo es pública y sale gratis): en cada push a `main` que toque `android/` corre `:core:test` y, con los secretos de la firma cargados por Rafael, deja las APK firmadas en la pestaña Actions. Nunca pidas la llave por chat ni agregues otros workflows sin que Rafael lo pida.

## Estructura
- `android/core/`: núcleo JVM puro (geometría, reconocimiento, solver, uniones, cuartos, render a `Lienzo`, DXF, DWG, PDF, libretas). Pruebas JUnit en `android/core/src/test/`.
- `android/app/`: app con Views propias (sin AndroidX ni Compose). `PlanoView.kt` (lienzo y tinta, lo más delicado), `PantallaPlano.kt`, `Biblioteca.kt`, `Ajustes.kt`, `Tinta.kt`, `Lapiz.kt`, `Tramado.kt`.
- `web/`: prototipo web original, oráculo de paridad del núcleo.
- `testdata/`: vectores JSON de la web. `tools/`: validadores DXF/DWG, oráculo, capturas Paparazzi (`tools/capturas/LEEME.md`).
- `docs/`: bitácora, guía, mejoras de tinta, plan de migración. `diseno/icono/`: icono fuente.

## Comandos
```bash
cd android && ./gradlew :core:test                                              # pruebas del núcleo
cd android && ./gradlew -Ptrazario.espejo=true :app:assembleViwoodsRelease :app:assembleGeneralRelease   # APK (~1.5 min, necesita dl.google.com)
python3 tools/check_dxf.py salida.dxf
python3 tools/leer_dwg.py android/core/build/salidas/dwg/*.dwg
python3 tools/comparar_dwg_dxf.py android/core/build/salidas/dwg
python3 tools/smoke_test.py                                                     # solo si tocas la web
```
APK entregadas: `/mnt/project-files/apk/Trazario-{viwoods,general}-X.Y.apk` (se instalan por sideload). Detalle de SDK, firma y entorno en `docs/SIGUIENTES_PASOS.md` §2; para armar todo desde otra cuenta, `docs/PROMPT_OTRA_CUENTA.md`.
