#!/usr/bin/env python3
"""Build the tiny placeholder APKs used as per-clone icon proxies.

Each clone app that has its own custom icon gets one proxy package
(com.miro.iconname.cloneiconN). The launcher item keeps its real launch
intent but its icon_package is switched to that proxy; ThemeIcons writes
res/drawable-xxhdpi/<proxy>.png into the theme icon pack, so the desktop
shows the clone's own icon. The proxies have no launcher activity, so they
never show up in the app drawer.
"""
import os
import shutil
import subprocess
import tempfile
import zipfile

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
BT = os.path.join(ROOT, "tools", "android-sdk", "build-tools", "37.0.0")
ANDROID_JAR = os.path.join(ROOT, "tools", "android-sdk", "platforms", "android-37.2", "android.jar")
KEYSTORE = os.path.join(ROOT, "keys", "iconname.keystore")
PASSFILE = os.path.join(ROOT, "keys", "keystore.pass")
OUT = os.path.join(ROOT, "app", "src", "main", "assets", "cloneicon")
COUNT = 16

AAPT2 = os.path.join(BT, "aapt2.exe")
ZIPALIGN = os.path.join(BT, "zipalign.exe")
APKSIGNER = os.path.join(BT, "apksigner.bat")

def run(args, **kw):
    p = subprocess.run(args, stdout=subprocess.PIPE, stderr=subprocess.STDOUT, text=True,
                       encoding="utf-8", errors="replace", **kw)
    if p.returncode != 0:
        raise SystemExit("command failed: %s\n%s" % (" ".join(args), p.stdout))
    return p.stdout

def main():
    from PIL import Image, ImageDraw
    os.makedirs(OUT, exist_ok=True)
    passwd = open(PASSFILE, "r", encoding="utf-8").read().strip() or "iconname"
    tmp_root = os.path.join(ROOT, "tools", "tmp")
    os.makedirs(tmp_root, exist_ok=True)
    with tempfile.TemporaryDirectory(prefix="cloneicon-", dir=tmp_root) as tmp:
        res = os.path.join(tmp, "res")
        os.makedirs(os.path.join(res, "mipmap-xxxhdpi"))
        # Simple placeholder icon; the real clone icon is supplied by ThemeIcons.
        img = Image.new("RGBA", (128, 128), (0, 0, 0, 0))
        d = ImageDraw.Draw(img)
        d.rounded_rectangle((4, 4, 124, 124), radius=28, fill=(38, 40, 48, 255))
        d.ellipse((32, 32, 96, 96), fill=(255, 196, 84, 255))
        d.ellipse((52, 52, 76, 76), fill=(38, 40, 48, 255))
        img.save(os.path.join(res, "mipmap-xxxhdpi", "ic_launcher.png"))
        compiled = os.path.join(tmp, "res.zip")
        run([AAPT2, "compile", "--dir", res, "-o", compiled])

        for i in range(1, COUNT + 1):
            pkg = "com.miro.iconname.cloneicon%d" % i
            manifest = os.path.join(tmp, "AndroidManifest.xml")
            with open(manifest, "w", encoding="utf-8") as f:
                f.write(
                    '<?xml version="1.0" encoding="utf-8"?>\n'
                    '<manifest xmlns:android="http://schemas.android.com/apk/res/android" '
                    'package="%s">\n'
                    '  <application android:label="HyperIconName clone icon %d" '
                    'android:icon="@mipmap/ic_launcher" android:allowBackup="false" '
                    'android:hasCode="false" />\n'
                    '</manifest>\n' % (pkg, i)
                )
            unsigned = os.path.join(tmp, "unsigned.apk")
            aligned = os.path.join(tmp, "aligned.apk")
            out = os.path.join(OUT, "proxy%d.apk" % i)
            run([AAPT2, "link", "-o", unsigned, "-I", ANDROID_JAR, "--manifest", manifest,
                 "--min-sdk-version", "31", "--target-sdk-version", "37",
                 "--version-code", "1", "--version-name", "1.0", compiled])
            run([ZIPALIGN, "-f", "-p", "4", unsigned, aligned])
            run([APKSIGNER, "sign", "--ks", KEYSTORE, "--ks-key-alias", "iconname",
                 "--ks-pass", "pass:" + passwd, "--key-pass", "pass:" + passwd,
                 "--v4-signing-enabled", "false",
                 "--out", out, aligned])
            print("built", os.path.basename(out), os.path.getsize(out), "bytes", pkg)

if __name__ == "__main__":
    main()
