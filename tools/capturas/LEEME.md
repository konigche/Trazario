# Capturas de la interfaz (Paparazzi)

Pinta `PantallaPlano` en celular y tableta sin dispositivo, para revisar que nada se encime antes de entregar.
No vive dentro de `android/` porque Paparazzi pide `android.useAndroidX=true` y la app no usa AndroidX.

```bash
rm -rf /tmp/shots && mkdir -p /tmp/shots && cp -r android /tmp/shots/
cd /tmp/shots/android
echo "android.useAndroidX=true" >> gradle.properties
# en app/build.gradle.kts: plugins { id("app.cash.paparazzi") version "1.3.5" }
#                          dependencies { testImplementation("junit:junit:4.13.2") }
mkdir -p app/src/test/java/trazario/app && cp <repo>/tools/capturas/CapturasTest.kt app/src/test/java/trazario/app/
./gradlew -Ptrazario.espejo=true :app:recordPaparazziGeneralDebug
ls app/src/test/snapshots/images/
```
