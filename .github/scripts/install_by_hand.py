#!/usr/bin/env python3
"""Installs downloaded APKs the way a person does: open the file on the phone, read Android's screen, press Install.

    python3 .github/scripts/install_by_hand.py --serial emulator-5554 --out shots 0.12.2=a.apk 0.5.0=b.apk

`adb install` never passes through that screen, so a file that only the phone's own installer refuses would go unnoticed.
"""
import argparse
import json
import re
import subprocess
import sys
import time
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[2] / 'tools'))
from try_download import PACKAGE, Phone  # noqa: E402

GO = {'install', 'update', 'install anyway'}
REFUSED = re.compile(r'problem parsing|not installed|isn.t compatible|can.t be installed|invalid|harmful|blocked', re.I)
KIND = 'application/vnd.android.package-archive'


def address(phone, api, apk):
    """Where the installer finds the file: in the phone's own list of downloads, as after a browser."""
    if api < 29:
        phone.run('push', apk, '/data/local/tmp/download.apk', timeout=120)
        phone.shell('chmod', '644', '/data/local/tmp/download.apk')
        return 'file:///data/local/tmp/download.apk'
    downloads = 'content://media/external/downloads'
    phone.shell('content', 'delete', '--uri', downloads, '--where', "\"_display_name like 'by-hand%'\"", check=False)
    name = f'by-hand-{time.time_ns()}.apk'
    phone.shell('content', 'insert', '--uri', downloads, '--bind', f'_display_name:s:{name}', '--bind', f'mime_type:s:{KIND}')
    row = re.search(r'_id=(\d+)', phone.shell('content', 'query', '--uri', downloads, '--projection', '_id', '--where', f"\"_display_name='{name}'\""))
    if not row:
        raise RuntimeError('The phone did not take the file into its downloads')
    with apk.open('rb') as content:
        subprocess.run(['adb', '-s', phone.serial, 'exec-in', 'content', 'write', '--uri', f'{downloads}/{row[1]}'], stdin=content, check=True, timeout=120)
    time.sleep(1)
    return f'{downloads}/{row[1]}'


def refusal(phone, name, where):
    """What this Android shows for a file it cannot use. Tells apart what people report with the same words."""
    phone.shell('am', 'start', '-a', 'android.intent.action.VIEW', '-d', where, '-t', KIND, '--grant-read-uri-permission', '-f', '0x10000001', check=False)
    screens = []
    end = time.monotonic() + 12
    while time.monotonic() < end:
        words = [word[:90] for word, *_ in phone.screen()]
        if words and words not in screens:
            screens.append(words)
        if any(REFUSED.search(word) for word in words):
            break
    print(json.dumps({'cannot_use': name, 'screens': screens}), flush=True)
    phone.shell('input', 'keyevent', 'KEYCODE_BACK')
    phone.shell('input', 'keyevent', 'KEYCODE_HOME')


def install(phone, api, name, apk, out):
    phone.run('uninstall', PACKAGE, check=False)
    where = address(phone, api, apk)
    phone.shell('logcat', '-c', check=False)
    print(name, ' '.join(phone.shell('am', 'start', '-a', 'android.intent.action.VIEW', '-d', where, '-t', KIND, '--grant-read-uri-permission', '-f', '0x10000001').split())[:200], flush=True)
    seen, problem, pressed = [], 'Android never finished', 0
    end = time.monotonic() + 100
    while time.monotonic() < end:
        found = phone.screen()
        fresh = [word for word, *_ in found if word not in seen]
        if fresh:
            seen += fresh
            (out / f'{name}-{len(seen)}.png').write_bytes(subprocess.run(['adb', '-s', phone.serial, 'exec-out', 'screencap', '-p'], capture_output=True, timeout=30).stdout)
        refusal = next((word for word in fresh if REFUSED.search(word)), None)
        if refusal:
            problem = refusal
            break
        if PACKAGE in phone.shell('pm', 'list', 'packages', PACKAGE, check=False):
            problem = None
            break
        go = next(((x, y) for word, x, y, enabled in found if enabled and word.lower() in GO), None)
        if go and time.monotonic() > pressed + 8:
            phone.shell('input', 'tap', *go)
            pressed = time.monotonic()
        time.sleep(1)
    print(json.dumps({'android_api': api, 'version': name, 'status': 'FAIL' if problem else 'PASS', **({'problem': problem} if problem else {}), 'screens': [word[:90] for word in seen][:40]}), flush=True)
    if problem:
        print(phone.shell("logcat -d | grep -iE 'packageinstaller|InstallStaging|PackageParser|ParsingPackage|PackageManager|InstallInstalling' | tail -40", check=False)[-5000:], flush=True)
    phone.shell('input', 'keyevent', 'KEYCODE_HOME')
    return problem is None


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument('--serial', required=True)
    parser.add_argument('--out', type=Path, default=Path('by-hand'))
    parser.add_argument('apks', nargs='+', metavar='name=file')
    options = parser.parse_args()
    phone = Phone(options.serial)
    options.out.mkdir(exist_ok=True)
    api = int(phone.shell('getprop', 'ro.build.version.sdk'))
    phone.shell('input', 'keyevent', '82')
    phone.shell('wm', 'dismiss-keyguard', check=False)
    phone.shell('appops', 'set', 'com.android.shell', 'REQUEST_INSTALL_PACKAGES', 'allow', check=False)
    good = [install(phone, api, name, Path(file), options.out) for name, file in (entry.split('=', 1) for entry in options.apks)]
    if api >= 29:
        first = Path(options.apks[0].split('=', 1)[1])
        half = options.out / 'half.apk'
        half.write_bytes(first.read_bytes()[:first.stat().st_size // 2])
        refusal(phone, 'half of the file', address(phone, api, half))
        half.unlink()
        refusal(phone, 'a file that cannot be read', 'content://media/external/downloads/99999999')
    sys.exit(0 if all(good) else 1)


if __name__ == '__main__':
    main()
