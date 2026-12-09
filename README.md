# Trazario

Croquis de levantamiento arquitectónico que se ve dibujado a mano y funciona como CAD. App Android nativa (Kotlin),
pensada para la tableta de tinta electrónica Viwoods AiPaper y también para tabletas y celulares normales.

- Dibujas con el lápiz; al soltar, el trazo se vuelve muros con grosor, rectas y curvas exactas.
- Tocas una cota y escribes la medida real en un teclado flotante; solo se mueve lo afectado.
- Uniones en L, T y cruz; cada cuarto con su nombre, área y altura.
- Puertas, ventanas, muebles, vegetación, símbolos, notas con foto, ejes, niveles; hojas de planta, alzado y corte.
- Exporta DXF, DWG R2000 propio y PDF a escala; respaldo en una carpeta de Drive/OneDrive/Dropbox.

**Versión actual: 2.5.** Para continuar el proyecto, empieza por [CLAUDE.md](CLAUDE.md) (incluye la regla obligatoria
de documentar), luego [docs/BITACORA.md](docs/BITACORA.md) y [docs/SIGUIENTES_PASOS.md](docs/SIGUIENTES_PASOS.md).

```bash
cd android && ./gradlew :core:test
cd android && ./gradlew -Ptrazario.espejo=true :app:assembleViwoodsRelease :app:assembleGeneralRelease
```

El prototipo web original («Trazo») sigue en `web/` como oráculo de paridad; su documentación es [HANDOFF.md](HANDOFF.md).
