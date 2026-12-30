#!/usr/bin/env python3
"""Starts the minified app on a booted emulator, without a network, and shares a link into it (TC-REL-1).

Usage: smoke.py <apk> <package> <folder for pictures>
Minifying can break code that the debug app runs happily. No live site is asked: flight mode is on, and before
it ends the app is fenced in, so that no packet of it leaves the phone but its questions for names.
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


def scroll_to(what: str, seconds: int = 90) -> re.Match:
    """Scrolls down until `what` is on the screen: uiautomator sees nothing below the fold."""
    end = time.monotonic() + seconds
    while time.monotonic() < end:
        try:
            return wait_for(what, seconds=1)
        except SystemExit:
            adb("shell", "input", "swipe", "540", "1500", "540", "700", "400")
    raise SystemExit(f"FAIL: never saw {what!r}, also after scrolling")


def root(*command: str, check: bool = True) -> str:
    adb("root", check=False)
    adb("wait-for-device")
    return adb("shell", *command, check=check)


def rules_of(uid: str) -> list[list[str]]:
    """The two rules of the fence, in the order they are put at the top: the second ends up above the first."""
    start = ["OUTPUT", "-m", "owner", "--uid-owner", uid]
    return [start + ["!", "-o", "lo", "-j", "REJECT"], start + ["-p", "udp", "--dport", "53", "-j", "ACCEPT"]]


def fence(package: str) -> dict[str, str]:
    """From now on the app can ask for names, and reach nothing. Set before flight mode ends, so no site is ever contacted.

    Every ClipTiffin app on the phone is fenced: another one may still have work queued. Returns their uids."""
    listed = adb("shell", "pm", "list", "packages", "-U", "app.cliptiffin")
    apps = dict(re.findall(r"^package:(app\.cliptiffin[\w.]*) uid:(\d+)", listed, re.MULTILINE))
    if package not in apps:
        raise SystemExit("FAIL: the app has no uid, so it must not go online")
    for uid in apps.values():
        for tool in ("iptables", "ip6tables"):
            for rule in rules_of(uid):
                root(tool, "-w", "-I", *rule)
            if not re.search(rf"--uid-owner {uid}\b.*REJECT", root(tool, "-w", "-S", "OUTPUT")):
                raise SystemExit("FAIL: the app is not fenced in, so it must not go online")
    return apps


def close_up(apps: dict[str, str]) -> None:
    """The end of the run. Flight mode stays on. The fence goes only when nothing is left that could use a network."""
    adb("shell", "cmd", "connectivity", "airplane-mode", "enable", check=False)
    off_the_air = adb("shell", "settings", "get", "global", "airplane_mode_on", check=False).strip() == "1"
    # Clearing also throws the queued work away.
    cleared = all("Success" in adb("shell", "pm", "clear", name, check=False) for name in apps)
    if not (off_the_air and cleared):
        print("The fence stays")
        return
    for uid in apps.values():
        for tool in ("iptables", "ip6tables"):
            for rule in rules_of(uid):
                root(tool, "-w", "-D", *rule, check=False)


def go_online(seconds: int = 90) -> None:
    adb("shell", "cmd", "connectivity", "airplane-mode", "disable")
    end = time.monotonic() + seconds
    while "VALIDATED" not in adb("shell", "dumpsys", "connectivity", check=False):
        if time.monotonic() > end:
            raise SystemExit("FAIL: the phone never got online")
        time.sleep(2)


def running(package: str) -> bool:
    return bool(adb("shell", "pidof", package, check=False).strip())


def check_alive(package: str) -> None:
    crash = adb("logcat", "-d", "-b", "crash", check=False)
    if package in crash or not running(package):
        raise SystemExit("FAIL: the minified app crashed\n" + crash[-4000:])


def download_without_internet(package: str, folder: pathlib.Path) -> None:
    """B1: online but fenced in, a download really starts the engine, which can only answer that it can't connect."""
    tap(wait_for(r'Library"'))
    tap(wait_for("YouTube video"))
    # Audio, because the first video asks for a quality.
    tap(scroll_to("Audio, not on this phone"))
    wait_for(r"Audio, \d+ percent", seconds=150)
    end = time.monotonic() + 30
    while not re.search(rf"NotificationRecord.*pkg={re.escape(package)}(?![\w.])", adb("shell", "dumpsys", "notification", check=False)):
        if time.monotonic() > end:
            raise SystemExit("FAIL: a download runs without a notification")
        time.sleep(1)
    picture(folder, "minified-5-running")
    # "Waiting" says that Python and yt-dlp ran and were refused. A broken engine ends in "failed".
    found = wait_for(r'Audio(?:, waiting"| failed)', seconds=150)
    if "Audio failed" in found[0]:
        raise SystemExit("FAIL: the download failed where it should wait for the internet")
    check_alive(package)


def delete_everything(package: str, folder: pathlib.Path) -> None:
    """TC-SET-4 as the owner does it. No test inside the app can see its end: Android ends the app and its tests with it."""
    scroll_to(r"Delete everything")
    # It can still lie behind the navigation bar. It is the last row, so one more swipe brings it to rest above the bar.
    adb("shell", "input", "swipe", "540", "1500", "540", "700", "400")
    time.sleep(2)
    tap(wait_for(r"Delete everything"))
    field = re.compile(r'<node[^>]*class="android.widget.EditText"[^>]*bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"')
    end = time.monotonic() + 30
    while not (found := field.search(on_screen())):
        if time.monotonic() > end:
            raise SystemExit("FAIL: the question before deleting everything has no field")
        time.sleep(1)
    tap(found)
    adb("shell", "input", "text", "DELETE")
    time.sleep(1)
    picture(folder, "minified-4-delete-everything")
    # The button stands above the keyboard. The row behind the sheet has the same words; the button is the lowest.
    wait_for(r"Delete everything")
    words = re.compile(r'<node[^>]*(?:text|content-desc)="Delete everything"[^>]*bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"')
    tap(max(words.finditer(on_screen()), key=lambda node: int(node[4])))
    end = time.monotonic() + 30
    while adb("shell", "pidof", package, check=False).strip():
        if time.monotonic() > end:
            raise SystemExit("FAIL: the app still runs after deleting everything")
        time.sleep(1)
    # The app is gone a moment before Android has cleared its data, and until then Android refuses to start it.
    time.sleep(5)
    adb("shell", "am", "start", "-W", "-n", f"{package}/app.cliptiffin.MainActivity")
    wait_for(r"(?:Start|Paste a link instead)\"")
    picture(folder, "minified-5-empty-again")


def tap(found: re.Match) -> None:
    left, top, right, bottom = map(int, found.groups())
    adb("shell", "input", "tap", str((left + right) // 2), str((top + bottom) // 2))


def why_it_ended(package: str) -> str:
    """What Android itself wrote about starting, killing and removing the app. No line of the app's own."""
    log = adb("logcat", "-d", "-v", "time", "ActivityManager:I", "ActivityTaskManager:I", "lowmemorykiller:I", "*:S", check=False)
    return "\n".join([line[:300] for line in log.splitlines() if package in line][-30:])


def picture(folder: pathlib.Path, name: str) -> None:
    done = subprocess.run(["adb", "exec-out", "screencap", "-p"], capture_output=True, timeout=60)
    (folder / f"{name}.png").write_bytes(done.stdout)


def main() -> None:
    apk, package, folder = sys.argv[1], sys.argv[2], pathlib.Path(sys.argv[3])
    folder.mkdir(parents=True, exist_ok=True)
    adb("shell", "cmd", "connectivity", "airplane-mode", "enable")
    fenced: dict[str, str] = {}
    try:
        adb("install", "-r", apk)
        adb("shell", "pm", "clear", package)
        adb("logcat", "-c")
        # The save sheet closes itself after a few seconds, and a slow emulator needs longer than that to be read once.
        # This is Android's own "time to take action", which the sheet respects.
        for kind in ("interactive", "non_interactive"):
            adb("shell", "settings", "put", "secure", f"accessibility_{kind}_ui_timeout_ms", "120000")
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
        wait_for("Storage and library")
        picture(folder, "minified-2-settings")
        # The engine's own version: Python and yt-dlp are unpacked and run, without a network.
        scroll_to(r"Version 20\d\d", seconds=150)
        picture(folder, "minified-3-engine")
        # Android 10 has no such permission.
        adb("shell", "pm", "grant", package, "android.permission.POST_NOTIFICATIONS", check=False)
        # The order matters: the fence, and only then the network.
        fenced = fence(package)
        go_online()
        download_without_internet(package, folder)
        tap(wait_for(r'Settings"'))
        delete_everything(package, folder)
        check_alive(package)
        print("Smoke test passed")
    except BaseException:
        # What the phone shows and why the app stopped, if it did. The link above is the only one in it.
        picture(folder, "minified-failed")
        crash = adb("logcat", "-d", "-b", "crash", check=False)
        print("The app runs:", bool(adb("shell", "pidof", package, check=False).strip()))
        print("Crash log:", crash[-3000:].strip() or "empty")
        print(why_it_ended(package))
        raise
    finally:
        for kind in ("interactive", "non_interactive"):
            adb("shell", "settings", "delete", "secure", f"accessibility_{kind}_ui_timeout_ms", check=False)
        # Also when the fence was not finished: the apps are cleared and flight mode is never ended here.
        close_up(fenced)


if __name__ == "__main__":
    main()
