"""Extract the pinned LibreOffice Viewer runtime, never install the donor APK."""
import hashlib
from pathlib import Path
import shutil
import sys
import urllib.request
import zipfile

ROOT = Path(__file__).resolve().parent
URL = "https://f-droid.org/repo/org.documentfoundation.libreoffice_135.apk"
SHA256 = "e921bfb14170824572eb1e33643538803681226427948c245084f5e6356c3775"
apk = Path(sys.argv[1]) if len(sys.argv) > 1 else ROOT / "build/LibreOffice-135.apk"
if not apk.exists() and len(sys.argv) == 1:
    apk.parent.mkdir(exist_ok=True)
    urllib.request.urlretrieve(URL, apk)
if hashlib.sha256(apk.read_bytes()).hexdigest() != SHA256:
    sys.exit("Unexpected LibreOffice archive checksum")
dest = ROOT / "engine"
with zipfile.ZipFile(apk) as archive:
    for entry in archive.infolist():
        if not entry.filename.startswith(("lib/arm64-v8a/", "assets/unpack/", "assets/share/", "assets/program/")):
            continue
        if entry.is_dir():
            continue
        out = dest / entry.filename
        out.parent.mkdir(parents=True, exist_ok=True)
        with archive.open(entry) as source, out.open("wb") as target:
            shutil.copyfileobj(source, target)
config = dest / "assets/unpack/etc/fonts/fonts.conf"
config.write_bytes(config.read_bytes().replace(b"org.documentfoundation.libreoffice", b"kr.munseoon"))
print("LibreOffice 26.2.7.3 ready (arm64-v8a)")
