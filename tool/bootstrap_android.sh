#!/usr/bin/env bash
set -euo pipefail
if ! command -v flutter >/dev/null 2>&1; then
  echo "Flutter SDK not found. Install Flutter and add flutter to PATH." >&2
  exit 1
fi
tmp_dir="$(mktemp -d)"
trap 'rm -rf "$tmp_dir"' EXIT
flutter create --platforms=android --org com.ybmir2 --project-name ybmir2 "$tmp_dir/seed"
rm -rf android
cp -R "$tmp_dir/seed/android" ./android
cp tool/AndroidManifest.xml android/app/src/main/AndroidManifest.xml
echo "Android platform scaffold generated and MANAGE_EXTERNAL_STORAGE declared."
