from pathlib import Path

root = Path(__file__).resolve().parents[1]
activity_source = root / "android_host" / "MainActivity.kt"
activity_target = root / "android" / "app" / "src" / "main" / "kotlin" / "com" / "ybmir2" / "MainActivity.kt"
manifest = root / "android" / "app" / "src" / "main" / "AndroidManifest.xml"

if not activity_source.is_file() or not manifest.is_file():
    raise SystemExit("Generated Android host files were not found")

activity_target.parent.mkdir(parents=True, exist_ok=True)
activity_target.write_text(activity_source.read_text(encoding="utf-8"), encoding="utf-8")

xml = manifest.read_text(encoding="utf-8")
permission = '    <uses-permission android:name="android.permission.MANAGE_EXTERNAL_STORAGE" />'
if "android.permission.MANAGE_EXTERNAL_STORAGE" not in xml:
    marker = "<application"
    if marker not in xml:
        raise SystemExit("AndroidManifest.xml has no application element")
    xml = xml.replace(marker, permission + "\\n    " + marker, 1)
    manifest.write_text(xml, encoding="utf-8")

print("Patched Kotlin MainActivity and MANAGE_EXTERNAL_STORAGE permission.")
