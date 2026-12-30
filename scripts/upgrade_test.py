#!/usr/bin/env python3
"""Installs the new minified app over the one before and looks whether everything is still there (TC-REL-2).

Usage: upgrade_test.py <old.apk> <new.apk> <package> <folder for pictures>
Flight mode stays on, so no site is asked.
"""
import pathlib
import re
import sys
import time

from smoke import add_text, adb, back_to_tabs, check_alive, is_dark, picture, reach, save_the_link, search_text, take_time, tap, wait_for


def version(package: str) -> int:
    return int(re.search(r"versionCode=(\d+)", adb("shell", "dumpsys", "package", package))[1])


def main() -> None:
    old, new, package, folder = pathlib.Path(sys.argv[1]), sys.argv[2], sys.argv[3], pathlib.Path(sys.argv[4])
    folder.mkdir(parents=True, exist_ok=True)
    main_screen = ("shell", "am", "start", "-W", "-n", f"{package}/app.cliptiffin.MainActivity")
    adb("shell", "cmd", "connectivity", "airplane-mode", "enable")
    try:
        adb("install", "-r", str(old))
        adb("shell", "pm", "clear", package)
        adb("logcat", "-c")
        save_the_link(package, folder, "upgrade-1-saved")
        tap(wait_for(r'Library"'))
        tap(wait_for("YouTube video"))
        add_text()
        back_to_tabs()
        tap(wait_for(r'Settings"'))
        tap(reach(r'Theme"'))
        tap(wait_for(r'Dark"'))
        time.sleep(3)
        if not is_dark():
            raise SystemExit("FAIL: the old app is not dark, so the test proves nothing")

        # What is open is written down by Android with names of classes. An app without kept names can't be asked for that.
        if (old.parent / "old-keeps-names").exists():
            tap(reach(r'Theme"'))
            wait_for(r'Dark"')
            print("Left with an open sheet")
        else:
            tap(wait_for(r'Library"'))
            print("Left from the library: the old app keeps no names, so an open sheet was not tried")
        picture(folder, "upgrade-2-left")
        adb("shell", "input", "keyevent", "KEYCODE_HOME")
        time.sleep(5)

        before = version(package)
        adb("install", "-r", new)
        after = version(package)
        if after <= before:
            raise SystemExit(f"FAIL: the new app has version {after}, the old one {before}")

        adb(*main_screen)
        time.sleep(5)
        check_alive(package)
        picture(folder, "upgrade-3-after")
        back_to_tabs()
        tap(wait_for(r'Settings"'))
        time.sleep(3)
        if not is_dark():
            raise SystemExit("FAIL: the theme is gone after the update")
        tap(wait_for(r'Library"'))
        wait_for("YouTube video")
        search_text()
        picture(folder, "upgrade-4-found")
        check_alive(package)
        print(f"Updated from {before} to {after}, everything is there")
    except BaseException:
        picture(folder, "upgrade-failed")
        print("Crash log:", adb("logcat", "-d", "-b", "crash", check=False)[-3000:].strip() or "empty")
        raise
    finally:
        take_time(False)


if __name__ == "__main__":
    main()
