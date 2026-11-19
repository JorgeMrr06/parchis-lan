#!/usr/bin/env sh
set -eu
cd "$(dirname "$0")"
mkdir -p target/classes
find src/main/java -name '*.java' -print0 | xargs -0 javac -encoding UTF-8 --release 17 -d target/classes
if [ -d src/main/resources ]; then
  cp -R src/main/resources/. target/classes/
fi
JAVA_SPEC=$(java -XshowSettings:properties -version 2>&1 | sed -n 's/^[[:space:]]*java.specification.version = //p' | head -n 1)
case "$JAVA_SPEC" in ''|*[!0-9]*) JAVA_SPEC=0 ;; esac
if [ "$JAVA_SPEC" -ge 24 ]; then
  exec java --enable-native-access=ALL-UNNAMED -cp 'target/classes:lib/sqlite-jdbc-3.54.1.0.jar' mx.parchis.Main
else
  exec java -cp 'target/classes:lib/sqlite-jdbc-3.54.1.0.jar' mx.parchis.Main
fi
