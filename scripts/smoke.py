#!/usr/bin/env python3
"""Installs the APK on the connected emulator, sets the wallpaper the way a person would, and checks it draws.

usage: smoke.py earthrise.apk output-folder
"""
import pathlib
import re
import subprocess
import sys
import time

APK, OUT = sys.argv[1], pathlib.Path(sys.argv[2])
PACKAGE = "io.github.nikitastaf1996.earthrise"
OUT.mkdir(parents=True, exist_ok=True)


def adb(*args, binary=False, check=True):
    r = subprocess.run(["adb", *args], capture_output=True, timeout=120)
    if check and r.returncode:
        raise SystemExit(f"adb {' '.join(args)}\n{r.stdout.decode()}{r.stderr.decode()}")
    return r.stdout if binary else r.stdout.decode(errors="replace")


def shell(command, **kw):
    return adb("shell", command, **kw)


def shot(name):
    (OUT / f"{name}.png").write_bytes(adb("exec-out", "screencap", "-p", binary=True))


def find(*labels, timeout=60):
    """Waits for a control with one of these texts (first match wins) and returns its centre."""
    end = time.time() + timeout
    seen = ""
    while time.time() < end:
        shell("uiautomator dump /sdcard/ui.xml", check=False)
        seen = shell("cat /sdcard/ui.xml", check=False)
        for label in labels:
            for node in re.findall(r"<node [^>]*>", seen):
                if re.search(rf'(text|content-desc)="{label}"', node, re.I):
                    x0, y0, x1, y1 = map(int, re.search(r'bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', node).groups())
                    return (x0 + x1) // 2, (y0 + y1) // 2
        time.sleep(1)
    (OUT / "ui.xml").write_text(seen)
    shot("stuck")
    raise SystemExit(f"none of {labels} on screen")


def tap(*labels, **kw):
    x, y = find(*labels, **kw)
    shell(f"input tap {x} {y}")


def is_live():
    return f"{PACKAGE}/.EarthriseWallpaper" in shell("dumpsys wallpaper").replace(f"{PACKAGE}/{PACKAGE}.", f"{PACKAGE}/.")


def main():
    adb("install", "-r", APK)
    adb("logcat", "-c")
    shell(f"am start -W -n {PACKAGE}/.MainActivity")
    find("Set as wallpaper")
    time.sleep(12)  # bake, load, fade in
    shot("1-app")
    tap("Colour")
    time.sleep(4)
    shot("2-app-colour")
    shell("input swipe 800 900 250 900 400")
    time.sleep(6)
    shot("3-app-dragged")
    tap("Reset view")
    tap("Black &amp; white")
    tap("Still")
    time.sleep(6)

    tap("Set as wallpaper")
    time.sleep(12)
    shot("4-picker")
    tap("Set wallpaper", "Apply")
    for _ in range(20):
        time.sleep(1)
        if is_live():
            break
        shell("uiautomator dump /sdcard/ui.xml", check=False)
        if re.search("home screen and lock screen|home and lock screens?", shell("cat /sdcard/ui.xml", check=False), re.I):
            tap("home screen and lock screen", "home and lock screens?")
    shell("input keyevent HOME")
    time.sleep(12)
    shot("5-home")
    if not is_live():
        raise SystemExit("the wallpaper was not set:\n" + shell("dumpsys wallpaper"))

    log = adb("logcat", "-d")
    (OUT / "logcat.txt").write_text(log)
    trouble = [l for l in log.splitlines() if re.search(rf"Cannot draw the scene|ANR in {PACKAGE}|Process: {PACKAGE}", l)]
    if trouble:
        raise SystemExit("\n".join(trouble))
    print("wallpaper is live")


main()
