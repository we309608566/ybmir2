#!/usr/bin/env sh
set -eu
APP_HOME=$(CDPATH= cd -- "$(dirname -- "$0")" && pwd)
GRADLE_VERSION=8.7
GRADLE_HOME="${GRADLE_USER_HOME:-$HOME/.gradle}/mir2-wrapper/gradle-$GRADLE_VERSION"
if [ ! -x "$GRADLE_HOME/bin/gradle" ]; then
  mkdir -p "$(dirname "$GRADLE_HOME")"
  TMP_ZIP="$(dirname "$GRADLE_HOME")/gradle-$GRADLE_VERSION-bin.zip"
  if command -v curl >/dev/null 2>&1; then
    curl -fL "https://services.gradle.org/distributions/gradle-$GRADLE_VERSION-bin.zip" -o "$TMP_ZIP"
  else
    wget -O "$TMP_ZIP" "https://services.gradle.org/distributions/gradle-$GRADLE_VERSION-bin.zip"
  fi
  unzip -q -o "$TMP_ZIP" -d "$(dirname "$GRADLE_HOME")"
  rm -f "$TMP_ZIP"
fi
exec "$GRADLE_HOME/bin/gradle" "$@"
