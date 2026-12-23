#!/usr/bin/env bash
set -euo pipefail

# Resolve the Flutter project root from this script's location.
PROJ_ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
cd "$PROJ_ROOT"

command -v flutter >/dev/null 2>&1 || {
  echo "错误：未找到 flutter，请先安装并配置 Flutter SDK。" >&2
  exit 1
}
command -v python3 >/dev/null 2>&1 || {
  echo "错误：未找到 python3，无法安全修补 AndroidManifest.xml。" >&2
  exit 1
}

# 1. Remove the previous temporary Android platform project.
rm -rf "$PROJ_ROOT/android"

# 2. Generate Android platform files temporarily; do not commit android/.
flutter create --platforms=android --org com.ybmir2 --project-name ybmir2 "$PROJ_ROOT"

# 3. Patch the generated manifest using XML, avoiding fragile text substitutions.
MANIFEST="$PROJ_ROOT/android/app/src/main/AndroidManifest.xml"
test -f "$MANIFEST" || {
  echo "错误：未找到生成的 AndroidManifest.xml：$MANIFEST" >&2
  exit 1
}

python3 - "$MANIFEST" <<'PY'
from pathlib import Path
import sys
import xml.etree.ElementTree as ET

manifest = Path(sys.argv[1])
android_ns = "http://schemas.android.com/apk/res/android"
ET.register_namespace("android", android_ns)
android = f"{{{android_ns}}}"

tree = ET.parse(manifest)
root = tree.getroot()

# Bootstrap.initialize() requests MANAGE_EXTERNAL_STORAGE through
# permission_handler. The permission must also be declared in the manifest.
permissions = {
    "android.permission.MANAGE_EXTERNAL_STORAGE": {},
    "android.permission.READ_EXTERNAL_STORAGE": {},
    "android.permission.WRITE_EXTERNAL_STORAGE": {},
}
existing = {
    node.get(android + "name"): node
    for node in root.findall("uses-permission")
}
for permission, attributes in permissions.items():
    node = existing.get(permission)
    if node is None:
        node = ET.Element("uses-permission")
        node.set(android + "name", permission)
        root.insert(0, node)
    for name, value in attributes.items():
        node.set(android + name, value)

application = root.find("application")
if application is None:
    raise SystemExit("错误：AndroidManifest.xml 缺少 application 节点")

activities = [
    node for node in application.findall("activity")
    if node.get(android + "name", "").endswith("MainActivity")
]
if len(activities) != 1:
    raise SystemExit(
        f"错误：预期恰好一个 MainActivity，实际找到 {len(activities)} 个"
    )
activities[0].set(android + "screenOrientation", "landscape")

tree.write(manifest, encoding="utf-8", xml_declaration=True)

# Re-read the generated file to verify the permission and orientation patch.
verified = ET.parse(manifest).getroot()
verified_permissions = {
    node.get(android + "name")
    for node in verified.findall("uses-permission")
}
assert set(permissions) <= verified_permissions, "存储权限注入校验失败"
verified_activities = [
    node for node in verified.find("application").findall("activity")
    if node.get(android + "name", "").endswith("MainActivity")
]
assert len(verified_activities) == 1
assert verified_activities[0].get(android + "screenOrientation") == "landscape"
print("AndroidManifest.xml 校验通过：MANAGE_EXTERNAL_STORAGE、传统读写权限 + 横屏")
PY

# 4. Resolve Flutter dependencies and build the release APK.
flutter pub get
flutter build apk --release

APK="$PROJ_ROOT/build/app/outputs/flutter-apk/app-release.apk"
test -s "$APK" || {
  echo "错误：APK 未生成或文件为空：$APK" >&2
  exit 1
}
echo "APK 输出位置：$APK"
echo "注意：android/ 是临时构建产物，不要提交到仓库。"
