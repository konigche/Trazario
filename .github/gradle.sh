#!/usr/bin/env bash
# Corre Gradle y, si falla, deja el error como aviso del check (se lee sin abrir el registro completo).
set -o pipefail
log="$RUNNER_TEMP/gradle-$$.log"
./gradlew --no-daemon -Dorg.gradle.jvmargs="-Xmx4g -XX:MaxMetaspaceSize=1g" -Pkotlin.daemon.jvmargs=-Xmx3g -Pkotlin.compiler.execution.strategy=in-process "$@" 2>&1 | tee "$log"
s=${PIPESTATUS[0]}
if [ "$s" -ne 0 ]; then
  msg=$(grep -E '^e: |error:|FAILED|What went wrong|> ' "$log" | grep -v '^> Task .* UP-TO-DATE' | head -40 | cut -c1-300)
  msg=${msg//'%'/'%25'}; msg=${msg//$'\r'/'%0D'}; msg=${msg//$'\n'/'%0A'}
  echo "::error title=Gradle $*::${msg:0:3800}"
fi
exit $s
