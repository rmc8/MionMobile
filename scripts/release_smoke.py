#!/usr/bin/env python3
"""Smoke test a minified release APK on a running emulator/device."""

import os
import re
import subprocess
import sys
import time
import xml.etree.ElementTree as ET
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
PACKAGE = "com.rmc8.android.mion"
ACTIVITY = f"{PACKAGE}/com.rmc8.mionmobile.MainActivity"
APK = ROOT / "androidApp/build/outputs/apk/release/androidApp-release.apk"


def adb(*args: str, check: bool = True) -> str:
    cmd = ["adb"]
    serial = os.environ.get("ANDROID_SERIAL")
    if serial:
        cmd += ["-s", serial]
    cmd += list(args)
    result = subprocess.run(cmd, capture_output=True, text=True, timeout=60)
    if check and result.returncode != 0:
        raise RuntimeError(f"adb {' '.join(args)} failed: {result.stderr.strip()}")
    return result.stdout


def build_and_install() -> None:
    subprocess.run(
        [
            str(ROOT / "gradlew"),
            ":androidApp:assembleRelease",
            "-PmionReleaseDebugSigning=true",
            "-q",
        ],
        cwd=ROOT,
        check=True,
    )
    if not APK.exists():
        raise RuntimeError(f"missing release APK: {APK}")
    adb("uninstall", PACKAGE, check=False)
    adb("install", str(APK))


def top_activity() -> str:
    output = adb("shell", "dumpsys", "activity", "activities")
    match = re.search(r"topResumedActivity=ActivityRecord\{\S+ u0 ([^ }]+)", output)
    return match.group(1) if match else ""


def wait_top_contains(needle: str, timeout: float = 15.0) -> None:
    deadline = time.time() + timeout
    while time.time() < deadline:
        top = top_activity()
        if needle in top:
            return
        time.sleep(0.3)
    raise AssertionError(f"top activity never contained {needle!r}; top={top_activity()!r}")


def dump_ui() -> ET.Element:
    for _ in range(3):
        try:
            adb("shell", "uiautomator", "dump", "/sdcard/window.xml", check=False)
            xml = adb("exec-out", "cat", "/sdcard/window.xml")
            return ET.fromstring(xml)
        except ET.ParseError:
            time.sleep(0.3)
    raise RuntimeError("unable to read uiautomator dump")


def nodes(root: ET.Element):
    for node in root.iter("node"):
        bounds = node.attrib.get("bounds", "")
        numbers = [int(value) for value in re.findall(r"\d+", bounds)]
        if len(numbers) != 4:
            continue
        yield node, (numbers[0], numbers[1], numbers[2], numbers[3])


def wait_node(text: str | None = None, desc: str | None = None, timeout: float = 30.0):
    deadline = time.time() + timeout
    while time.time() < deadline:
        root = dump_ui()
        for node, bounds in nodes(root):
            if text is not None and node.attrib.get("text") == text:
                return node, bounds
            if desc is not None and node.attrib.get("content-desc") == desc:
                return node, bounds
        time.sleep(0.3)
    target = text if text is not None else f"content-desc={desc}"
    raise AssertionError(f"node not found: {target!r}; top={top_activity()!r}")


def tap_bounds(bounds) -> None:
    x1, y1, x2, y2 = bounds
    adb("shell", "input", "tap", str((x1 + x2) // 2), str((y1 + y2) // 2))


def screen_size() -> tuple[int, int]:
    output = adb("shell", "wm", "size")
    match = re.search(r"(\d+)x(\d+)", output.splitlines()[-1] if output.splitlines() else output)
    if not match:
        return 1080, 1920
    return int(match.group(1)), int(match.group(2))


def scroll_to_node(text: str, timeout: float = 15.0):
    deadline = time.time() + timeout
    while time.time() < deadline:
        root = dump_ui()
        for node, bounds in nodes(root):
            if node.attrib.get("text") == text:
                return node, bounds
        width, height = screen_size()
        adb(
            "shell",
            "input",
            "swipe",
            str(width // 2),
            str(int(height * 0.75)),
            str(width // 2),
            str(int(height * 0.3)),
            "400",
        )
        time.sleep(0.5)
    raise AssertionError(f"node not found after scrolling: {text!r}; top={top_activity()!r}")


def back() -> None:
    adb("shell", "input", "keyevent", "4")
    time.sleep(0.5)


def assert_no_crash() -> None:
    crash = adb("logcat", "-b", "crash", "-d", check=False)
    if f"Process: {PACKAGE}" in crash or "FATAL EXCEPTION" in crash:
        raise AssertionError(f"release APK crashed:\n{crash[-4000:]}")


def smoke() -> None:
    adb("shell", "input", "keyevent", "KEYCODE_WAKEUP", check=False)
    adb("shell", "wm", "dismiss-keyguard", check=False)
    adb("shell", "am", "force-stop", PACKAGE, check=False)
    adb("logcat", "-c", check=False)
    adb("logcat", "-b", "crash", "-c", check=False)
    adb("shell", "monkey", "-p", PACKAGE, "-c", "android.intent.category.LAUNCHER", "1")
    wait_top_contains("MainActivity")

    # Drawer -> Settings -> Sync -> QR scanner
    _, bounds = wait_node(desc="Profile / Menu", timeout=60.0)
    tap_bounds(bounds)
    _, bounds = wait_node(text="Settings")
    tap_bounds(bounds)
    wait_node(text="Sync")
    _, bounds = wait_node(text="Sync")
    tap_bounds(bounds)
    _, bounds = wait_node(text="Scan QR code")
    tap_bounds(bounds)
    try:
        wait_top_contains("com.google.android.gms", timeout=10.0)
    except AssertionError:
        # A device without Google Play services may show the graceful error; still must not crash.
        wait_node(text="QR scanner is unavailable", timeout=3.0)
    else:
        back()
    wait_top_contains("MainActivity")

    # Settings -> Data -> Restore backup -> DocumentsUI picker
    _, bounds = wait_node(text="Data")
    tap_bounds(bounds)
    _, restore_bounds = scroll_to_node(text="Restore backup")
    restore_y = (restore_bounds[1] + restore_bounds[3]) // 2
    root = dump_ui()
    candidates = [
        bounds
        for node, bounds in nodes(root)
        if node.attrib.get("text") == "Import"
        and abs((bounds[1] + bounds[3]) // 2 - restore_y) < 160
    ]
    if not candidates:
        raise AssertionError("Import button for Restore backup not found")
    tap_bounds(min(candidates, key=lambda b: abs((b[1] + b[3]) // 2 - restore_y)))
    wait_top_contains("documentsui", timeout=10.0)
    back()
    wait_top_contains("MainActivity")

    assert_no_crash()


def main() -> int:
    try:
        build_and_install()
        smoke()
        print("release smoke test passed")
        return 0
    finally:
        adb("shell", "rm", "-f", "/sdcard/window.xml", check=False)
        adb("uninstall", PACKAGE, check=False)


if __name__ == "__main__":
    sys.exit(main())
