from pathlib import Path
import re

root = Path(__file__).resolve().parents[1]
activity_source = root / "android_host" / "MainActivity.kt"
app_dir = root / "android" / "app"
manifest = app_dir / "src" / "main" / "AndroidManifest.xml"

if not activity_source.is_file() or not manifest.is_file():
    raise SystemExit("Generated Android host files were not found")

gradle_files = [app_dir / "build.gradle.kts", app_dir / "build.gradle"]
namespace = None
for gradle_file in gradle_files:
    if gradle_file.is_file():
        gradle_text = gradle_file.read_text(encoding="utf-8")
        match = re.search(r'namespace\\s*=\\s*["\\']([^"\\']+)["\\']', gradle_text)
        if match:
            namespace = match.group(1)
            break
if not namespace:
    raise SystemExit("Could not determine generated Android namespace")

activity_target = app_dir / "src" / "main" / "kotlin" / Path(*namespace.split(".")) / "MainActivity.kt"
activity_target.parent.mkdir(parents=True, exist_ok=True)
source = activity_source.read_text(encoding="utf-8")
source = re.sub(r"^package [^\\n]+", f"package {namespace}", source, count=1)
activity_target.write_text(source, encoding="utf-8")

xml = manifest.read_text(encoding="utf-8")
permission = '    <uses-permission android:name="android.permission.MANAGE_EXTERNAL_STORAGE" />'
if "android.permission.MANAGE_EXTERNAL_STORAGE" not in xml:
    marker = "<application"
    if marker not in xml:
        raise SystemExit("AndroidManifest.xml has no application element")
    xml = xml.replace(marker, permission + "\\n    " + marker, 1)
    manifest.write_text(xml, encoding="utf-8")

print(f"Patched {activity_target.relative_to(root)} and MANAGE_EXTERNAL_STORAGE permission.")
