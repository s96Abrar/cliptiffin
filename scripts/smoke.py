#!/usr/bin/env python3
"""Starts the minified app on a booted emulator, without a network, and shares a link into it (TC-REL-1).

Usage: smoke.py <apk> <package> <folder for pictures>
Minifying can break code that the debug app runs happily. No live site is asked: flight mode is on.
"""
import pathlib
import re
import subprocess
import sys
import time

LINK = "https://youtu.be/dQw4w9WgXcQ"


def adb(*command: str, check: bool = True) -> str:
    done = subprocess.run(["adb", *command], capture_output=True, text=True, timeout=120)
    if check and done.returncode != 0:
        raise SystemExit(f"FAIL: adb {command[0]}: {done.stderr.strip()[:500]}")
    return done.stdout


def on_screen() -> str:
    """Everything the phone shows, as uiautomator writes it."""
    adb("shell", "uiautomator", "dump", "/sdcard/smoke.xml", check=False)
    return adb("shell", "cat", "/sdcard/smoke.xml", check=False)


def wait_for(what: str, seconds: int = 90) -> re.Match:
    """Waits long: the 16 KB emulator can need over half a minute for the app's first start.

    `what` has to begin a text or a description: the headline of the save sheet is only a description."""
    pattern = re.compile(r'<node[^>]*(?:text|content-desc)="' + what + r'[^>]*bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"')
    end = time.monotonic() + seconds
    while time.monotonic() < end:
        found = pattern.search(on_screen())
        if found:
            return found
        time.sleep(1)
    raise SystemExit(f"FAIL: never saw {what!r}")


def tap(found: re.Match) -> None:
    left, top, right, bottom = map(int, found.groups())
    adb("shell", "input", "tap", str((left + right) // 2), str((top + bottom) // 2))


def picture(folder: pathlib.Path, name: str) -> None:
    done = subprocess.run(["adb", "exec-out", "screencap", "-p"], capture_output=True, timeout=60)
    (folder / f"{name}.png").write_bytes(done.stdout)


def main() -> None:
    apk, package, folder = sys.argv[1], sys.argv[2], pathlib.Path(sys.argv[3])
    folder.mkdir(parents=True, exist_ok=True)
    adb("shell", "cmd", "connectivity", "airplane-mode", "enable")
    try:
        adb("install", "-r", apk)
        adb("shell", "pm", "clear", package)
        adb("logcat", "-c")
        adb(
            "shell", "am", "start", "-W", "-a", "android.intent.action.SEND", "-t", "text/plain",
            "--es", "android.intent.extra.TEXT", LINK, "-n", f"{package}/app.cliptiffin.share.ShareReceiverActivity",
        )
        wait_for("Saved")
        picture(folder, "minified-1-saved")
        adb("shell", "input", "keyevent", "KEYCODE_BACK")
        adb("shell", "am", "start", "-W", "-n", f"{package}/app.cliptiffin.MainActivity")
        # Either button ends the first run; "Start" is there when neither app is installed.
        tap(wait_for(r"(?:Start|Paste a link instead)\""))
        wait_for("(?:Library|Add a link)")
        adb("shell", "input", "keyevent", "KEYCODE_BACK", check=False)
        adb("shell", "am", "start", "-W", "-n", f"{package}/app.cliptiffin.MainActivity")
        tap(wait_for(r"Settings\""))
        wait_for("Version ")                       # phase 5 also looks for the engine's version here
        picture(folder, "minified-2-settings")
        crash = adb("logcat", "-d", "-b", "crash", check=False)
        if package in crash or not adb("shell", "pidof", package, check=False).strip():
            raise SystemExit("FAIL: the minified app crashed\n" + crash[-4000:])
        print("Smoke test passed")
    except BaseException:
        # What the phone shows and why the app stopped, if it did. The link above is the only one in it.
        picture(folder, "minified-failed")
        crash = adb("logcat", "-d", "-b", "crash", check=False)
        print("The app runs:", bool(adb("shell", "pidof", package, check=False).strip()))
        print("Crash log:", crash[-3000:].strip() or "empty")
        raise
    finally:
        adb("shell", "cmd", "connectivity", "airplane-mode", "disable", check=False)


if __name__ == "__main__":
    main()
