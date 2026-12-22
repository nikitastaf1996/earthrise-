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


def adb(*args, binary=False, check=True, stdin=None):
    r = subprocess.run(["adb", *args], capture_output=True, timeout=120, input=stdin)
    if check and r.returncode:
        raise SystemExit(f"adb {' '.join(args)}\n{r.stdout.decode()}{r.stderr.decode()}")
    return r.stdout if binary else r.stdout.decode(errors="replace")


def shell(command, **kw):
    return adb("shell", command, **kw)


def screen():
    """The current UI tree. Emulators without a GPU often report a slow launcher; wave that away first."""
    for _ in range(3):
        shell("uiautomator dump /sdcard/ui.xml", check=False)
        tree = shell("cat /sdcard/ui.xml", check=False)
        wait = re.search(r'text="Wait"[^>]*bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', tree)
        if "responding" not in tree or not wait or PACKAGE in tree:
            break
        x0, y0, x1, y1 = map(int, wait.groups())
        shell(f"input tap {(x0 + x1) // 2} {(y0 + y1) // 2}")
        time.sleep(2)
    return tree


def shot(name):
    screen()
    (OUT / f"{name}.png").write_bytes(adb("exec-out", "screencap", "-p", binary=True))


def find(*labels, timeout=60):
    """Waits for a control with one of these texts (first match wins) and returns its centre."""
    end = time.time() + timeout
    seen = ""
    while time.time() < end:
        seen = screen()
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


def settle(timeout=120):
    """Waits until the scene reports that it has drawn its last frame."""
    end = time.time() + timeout
    while time.time() < end:
        if "Settled" in adb("logcat", "-d", "-s", "Earthrise:D"):
            time.sleep(2)
            return
        time.sleep(1)
    shot("stuck")
    raise SystemExit("the scene never settled")


def frame(name, angle, colour):
    """Opens the app on a given view. `angle` is in radians; 0 is the photograph."""
    shell(f"am force-stop {PACKAGE}")
    prefs = (f'<map><string name="motion">STILL</string><boolean name="colour" value="{str(colour).lower()}"/>'
             f'<float name="angle" value="{angle}"/></map>')
    shell(f"run-as {PACKAGE} mkdir -p shared_prefs")
    shell(f"run-as {PACKAGE} tee shared_prefs/earthrise.xml", stdin=prefs.encode())
    adb("logcat", "-c")
    shell(f"am start -W -n {PACKAGE}/.MainActivity")
    settle()
    shot(name)


def main():
    # There is no GPU here. A small screen keeps the software renderer quick.
    shell("wm size 412x915")
    shell("wm density 160")
    shell("settings put global hide_error_dialogs 1")  # a cold emulator's launcher likes to time out
    time.sleep(30)
    adb("install", "-r", APK)

    frame("view-moon-colour", 0, True)
    frame("view-highlands", -.698, False)
    frame("view-cliff", 1.571, False)
    frame("view-far-side", 3.1416, False)
    frame("view-moon", 0, False)

    tap("Colour")
    tap("Drift")
    shell("input swipe 330 350 100 350 400")
    time.sleep(5)
    shot("app-dragged")
    tap("Reset view")
    tap("Black &amp; white")
    tap("Still")
    time.sleep(5)

    tap("Set as wallpaper")
    time.sleep(10)
    shot("picker")
    adb("logcat", "-c")
    tap("Set wallpaper", "Apply")
    for _ in range(20):
        time.sleep(1)
        if is_live():
            break
        if re.search("home screen and lock screen|home and lock screens?", screen(), re.I):
            tap("home screen and lock screen", "home and lock screens?")
    shell("input keyevent HOME")
    settle()
    shot("home")
    if not is_live():
        raise SystemExit("the wallpaper was not set:\n" + shell("dumpsys wallpaper"))
    adb("logcat", "-c")
    shell("input swipe 330 300 80 300 300")
    time.sleep(1)
    shot("home-swiped")
    settle()
    shot("home-settled")

    log = adb("logcat", "-d")
    (OUT / "logcat.txt").write_text(log)
    trouble = [l for l in log.splitlines() if re.search(rf"Cannot draw the scene|ANR in {PACKAGE}|Process: {PACKAGE}", l)]
    if trouble:
        raise SystemExit("\n".join(trouble))
    print("wallpaper is live")


main()
