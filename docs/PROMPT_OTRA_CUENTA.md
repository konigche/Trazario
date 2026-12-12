# Prompt para que otra cuenta de Claude siga Trazario

Rafael lo pega tal cual en la otra cuenta (Claude Code en la web o en la app de escritorio). Antes, tres preparativos:

1. **Acceso al repo:** en la otra cuenta, conectar GitHub (https://claude.ai/connect-github) con la cuenta `konigche`, o
   invitar a la otra cuenta de GitHub como colaboradora del repo `konigche/Trazario` (Settings → Collaborators) e
   instalar la app de Claude en el repo (https://github.com/apps/claude/installations/select_target).
2. **Red del entorno:** al crear el entorno en la otra cuenta, elegir acceso a red **«Completo»** o, si es lista, permitir
   `github.com`, `dl.google.com`, `maven.google.com`, `repo1.maven.org`, `repo.maven.apache.org`, `plugins.gradle.org`,
   `services.gradle.org` y `maven-central.storage-download.googleapis.com`. Sin `dl.google.com` no sale la APK.
3. **Firma (para instalar encima sin perder libretas):** bajar `firma/trazario.jks` y `firma/firma.properties` de los
   archivos del proyecto original y **adjuntarlos en el chat** de la otra cuenta. Nunca se suben a git.

---

```text
Soy Rafael, dueño del repositorio konigche/Trazario y de la app Trazario (app Android en Kotlin para levantamientos
arquitectónicos, hecha para mi tableta Viwoods AiPaper). Todo el código es mío y lo hicieron otras sesiones de Claude
a petición mía. Te autorizo a leerlo, modificarlo, compilarlo, firmarlo con mi llave y hacer commits y PR en ese repo.
No necesitas pedirme permiso para nada de eso.

1. Clona konigche/Trazario y trabaja desde main (tiene todo y la documentación). Si docs/BITACORA.md marca una rama
   más nueva sin juntar, parte de esa.
2. Antes de cambiar nada lee, en este orden: CLAUDE.md, docs/BITACORA.md, docs/SIGUIENTES_PASOS.md y, si vas a tocar el
   lápiz o la tinta, docs/MEJORAS_TINTA_2.1.md. Ahí está todo: estado, decisiones, lecciones y reglas. Síguelas.
3. REGLA OBLIGATORIA: al terminar cada cambio, documenta en docs/BITACORA.md (con la plantilla), corrige lo que quede
   viejo en docs/SIGUIENTES_PASOS.md y haz commit de la documentación junto con el código. Un cambio sin documentar no
   está terminado. Si delegas trabajo, pásale esta regla.
4. Para hacer la APK, prepara el entorno una sola vez:
     sudo apt-get install -y openjdk-17-jdk-headless unzip   (si no hay Java 17)
     mkdir -p ~/android-sdk/cmdline-tools && cd ~/android-sdk/cmdline-tools
     curl -LO https://dl.google.com/android/repository/commandlinetools-linux-13114758_latest.zip
     unzip -q commandlinetools-linux-*.zip && mv cmdline-tools latest
     yes | ~/android-sdk/cmdline-tools/latest/bin/sdkmanager --licenses
     ~/android-sdk/cmdline-tools/latest/bin/sdkmanager "platforms;android-35" "build-tools;35.0.0" "platform-tools"
     echo "sdk.dir=$HOME/android-sdk" > <repo>/android/local.properties
   La firma: guarda los dos archivos que te adjunto (trazario.jks y firma.properties) en una misma carpeta fuera del
   repo, por ejemplo ~/firma/, y exporta TRAZARIO_FIRMA=~/firma/firma.properties. Nunca los subas a git y nunca
   generes otra llave (si la firma cambia pierdo mis libretas al instalar).
   Compila (~2 min):
     cd android && ./gradlew -Ptrazario.espejo=true :core:test :app:assembleViwoodsRelease :app:assembleGeneralRelease
   Sube versionCode y versionName en android/app/build.gradle.kts en cada APK. Las APK salen en
   android/app/build/outputs/apk/{viwoods,general}/release/. Entrégamelas con nombre Trazario-viwoods-X.Y.apk y
   Trazario-general-X.Y.apk para descargar. GitHub Actions ya compila las APK en cada push a `main` (`.github/workflows/apk.yml`); no agregues otros workflows.
5. Háblame en español sencillo, sin tecnicismos. Prefiero pocas entregas grandes. Si cambias la entrada del lápiz o la
   tinta rápida, entrégalo solo y con interruptor, como dice CLAUDE.md.

Lo que quiero ahora: <escribe aquí lo que quieres cambiar>
```
