#!/usr/bin/env python3
"""Measures the minified app with 1,000 clips on a booted emulator (TC-PERF-2, TC-PERF-3).

Usage: perf.py <apk> <package> <folder for pictures>
The numbers are reported and never fail the run: an emulator without a graphics card says little about a phone.
Flight mode stays on, so no site is asked.
"""
import json
import pathlib
import re
import statistics
import sys
import tempfile
import time

from smoke import adb, picture, reach, take_time, tap, wait_for

CLIPS = 1000
LINES = 40
# 200 invented words.
WORDS = [start + end for start in ("ba", "ko", "mi", "ra", "su", "te", "lo", "ni", "pa", "du")
         for end in ("lan", "mor", "tik", "sel", "vun", "dap", "rin", "gos", "bel", "nat",
                     "fem", "zor", "pil", "kaz", "lum", "der", "sot", "vig", "mab", "nur")]
NAME = "cliptiffin-library-perf.json"


def words(first: int, count: int) -> str:
    return " ".join(WORDS[(first + place * 7) % len(WORDS)] for place in range(count))


def library() -> dict:
    """In the form of docs/testing/fixtures/library-import.json."""
    clips = []
    for number in range(1, CLIPS + 1):
        link = f"https://www.youtube.com/watch?v=perf{number:07d}"
        segments = [[line * 1500, (line + 1) * 1500, words(number * LINES + line, 6)] for line in range(LINES)]
        clips.append({
            "link": link, "sharedLink": link, "title": words(number, 4), "titleEdited": False, "sharedTitle": None,
            "author": words(number + 3, 2), "durationMs": LINES * 1500, "savedAt": 1766800000000 - number * 60000,
            "watchState": "NOT_WATCHED", "watchedAt": None, "positionMs": 0,
            "transcript": {"language": "en", "source": "CAPTIONS", "segments": segments},
        })
    return {"format": "cliptiffin-library", "version": 1, "exportedAt": 1766900000000, "clips": clips}


def total_time(started: str) -> int:
    """From `am start -W`, in milliseconds."""
    found = re.search(r"^TotalTime: (\d+)", started, re.MULTILINE)
    if not found:
        raise SystemExit("FAIL: Android gave no start time")
    return int(found[1])


def janky(info: str) -> str:
    """From `dumpsys gfxinfo`: how many frames were slow."""
    found = re.search(r"Janky frames: (\d+) \((\d+(?:\.\d+)?)%\)", info)
    if not found:
        raise SystemExit("FAIL: Android gave no count of slow frames")
    # Where the time goes: the app's own thread, or the drawing, which has no graphics card here.
    more = [f"{name.lower()} {value[1]}" for name in ("50th percentile", "90th percentile", "Number Slow UI thread", "Number Slow issue draw commands")
            if (value := re.search(rf"^{name}: (\S+)", info, re.MULTILINE))]
    total = re.search(r"Total frames rendered: (\d+)", info)
    return ", ".join([f"{found[1]} of {total[1] if total else '?'} ({found[2]} %)", *more])


def scroll(package: str) -> str:
    """Twenty swipes through the list that is open, and how its frames did."""
    adb("shell", "dumpsys", "gfxinfo", package, "reset")
    for _ in range(20):
        adb("shell", "input", "swipe", "540", "1600", "540", "600", "100")
    return janky(adb("shell", "dumpsys", "gfxinfo", package))


def report(starts: list[int], frames: str, android: str) -> str:
    return (f"Minified app, {CLIPS} clips with {LINES} lines of text each, emulator\n"
            f"Cold start, {len(starts)} times: median {statistics.median(starts):.0f} ms, worst {max(starts)} ms\n"
            f"Slow frames in the library: {frames}\n"
            f"Slow frames in Android's own settings, to compare: {android}\n")


def import_library(file: str) -> None:
    """As the owner does it: Settings, `Import library`, and the file in Android's own window."""
    tap(wait_for(r'Settings"'))
    tap(reach(r'Import library"'))
    tap(wait_for("Choose a file"))
    try:
        found = wait_for(file, seconds=20)
    except SystemExit:
        # The window did not open where the file is.
        tap(wait_for(r'Show roots"'))
        tap(wait_for(r'Downloads"'))
        found = wait_for(file)
    tap(found)
    # The app writes the number without a comma today.
    wait_for("1,?000 clips added", seconds=120)


def main() -> None:
    apk, package, folder = sys.argv[1], sys.argv[2], pathlib.Path(sys.argv[3])
    folder.mkdir(parents=True, exist_ok=True)
    start = ("shell", "am", "start", "-W", "-n", f"{package}/app.cliptiffin.MainActivity")
    adb("shell", "cmd", "connectivity", "airplane-mode", "enable")
    try:
        adb("install", "-r", apk)
        adb("shell", "pm", "clear", package)
        take_time(True)
        with tempfile.TemporaryDirectory() as work:
            local = pathlib.Path(work) / NAME
            local.write_text(json.dumps(library()), encoding="utf-8")
            adb("push", str(local), f"/sdcard/Download/{NAME}")
        adb("shell", "content", "call", "--uri", "content://media", "--method", "scan_volume", "--arg", "external_primary")

        adb(*start)
        tap(wait_for(r"(?:Start|Paste a link instead)\""))
        wait_for("(?:Library|Add a link)")
        adb("shell", "input", "keyevent", "KEYCODE_BACK", check=False)
        adb(*start)
        import_library(NAME)

        starts = []
        for _ in range(10):
            adb("shell", "am", "force-stop", package)
            starts.append(total_time(adb(*start)))
        wait_for("Search titles and text")
        picture(folder, "perf-library")
        frames = scroll(package)
        adb("shell", "am", "start", "-W", "-a", "android.settings.SETTINGS")
        text = report(starts, frames, scroll("com.android.settings"))
        (folder / "perf-minified.txt").write_text(text, encoding="utf-8")
        print(text, end="")
    except BaseException:
        picture(folder, "perf-failed")
        raise
    finally:
        take_time(False)
        adb("shell", "rm", "-f", f"/sdcard/Download/{NAME}", check=False)
        # Throws queued work away, so that nothing is left for a network to start.
        adb("shell", "pm", "clear", package, check=False)


if __name__ == "__main__":
    main()
