#!/usr/bin/env python3
"""Installs downloaded APKs the way a person does: find the file in the phone's Files app, open it, press Install.

    python3 .github/scripts/install_by_hand.py --serial emulator-5554 --out shots 0.12.2=a.apk 0.5.0=b.apk

`adb install` never passes through Android's own screens, so a file that only they refuse would go unnoticed.
At the end it shows what this Android says about a file that is cut short, because people report many causes with the same words.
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

GO = {'install', 'update', 'install anyway', 'continue'}
REFUSED = re.compile(r'problem parsing|not installed|isn.t compatible|can.t be installed|invalid|harmful|blocked', re.I)
FILES = ('com.google.android.documentsui', 'com.android.documentsui')
INSTALLERS = ('com.google.android.packageinstaller', 'com.android.packageinstaller')
FOLDER = '/sdcard/Download'


class Hand:
    def __init__(self, phone, out):
        self.phone, self.out, self.file, self.allowed = phone, out, None, False
        self.api = int(phone.shell('getprop', 'ro.build.version.sdk'))
        # Android keeps who brought a file, and asks whether that app may install. Here it is the browser, as for everybody.
        self.source = next((app for app in ('com.android.chrome', *FILES) if phone.shell('pm', 'path', app, check=False).strip()), None)
        # From Android 14 on the phone's list of downloads hands the file over, and Android asks about that one instead. Its companions share its identity.
        number = re.search(r'uid:(\d+)', phone.shell('pm', 'list', 'packages', '-U', 'com.android.providers.downloads', check=False))
        self.lenders = re.findall(r'package:(\S+)', phone.shell('pm', 'list', 'packages', '--uid', number[1], check=False)) if number else []
        print(f'Android {self.api}, files come from {self.source}', flush=True)

    def picture(self, name):
        (self.out / f'{name}.png').write_bytes(subprocess.run(['adb', '-s', self.phone.serial, 'exec-out', 'screencap', '-p'], capture_output=True, timeout=30).stdout)

    def touch(self, x, y):
        """As long as a finger stays. Android 11's Files app overlooks a touch without any length."""
        self.phone.shell('input', 'swipe', x, y, x, y, '90')

    def open(self, label, apk):
        """Puts the file where a browser puts it and touches it in the list."""
        phone = self.phone
        # The installer may still say that the last version was installed, over the list.
        for app in INSTALLERS:
            phone.shell('am', 'force-stop', app, check=False)
        for app in {*FILES, self.source}:
            phone.shell('am', 'force-stop', app, check=False)
        for app in {*FILES, self.source, *self.lenders}:
            # The owner has allowed this source, as Android asks the first time.
            phone.shell('appops', 'set', app, 'REQUEST_INSTALL_PACKAGES', 'allow', check=False)
        phone.shell(f'rm -f {FOLDER}/cam*.apk', check=False)
        file = f'cam{time.time_ns() % 1_000_000}.apk'
        if self.api >= 30:
            downloads = 'content://media/external/downloads'
            row = ''
            # A phone that has just started is not ready to keep files yet.
            for _ in range(20):
                phone.shell('content', 'insert', '--uri', downloads, '--bind', f'_display_name:s:{file}', '--bind', 'mime_type:s:application/vnd.android.package-archive', '--bind', f'owner_package_name:s:{self.source}', check=False)
                rows = phone.shell('content', 'query', '--uri', downloads, '--projection', '_id:_display_name:owner_package_name', check=False)
                row = next((line for line in rows.splitlines() if file in line), '')
                if row:
                    break
                time.sleep(3)
            else:
                raise RuntimeError('The phone keeps no files')
            print('   ', row.strip()[:200], flush=True)
            if self.api == 30:
                # Android 11 makes the entry but loses what is written through it, so the file itself is put in its place.
                phone.run('push', apk, f'{FOLDER}/{file}', timeout=120)
            else:
                with apk.open('rb') as content:
                    subprocess.run(['adb', '-s', phone.serial, 'exec-in', 'content', 'write', '--uri', f"{downloads}/{re.search(r'_id=([0-9]+)', row)[1]}"], stdin=content, check=True, timeout=120)
        else:
            phone.run('push', apk, f'{FOLDER}/{file}', timeout=120)
            if self.api == 29:
                phone.shell('content', 'call', '--uri', 'content://media', '--method', 'scan_file', '--arg', f'/storage/emulated/0/Download/{file}', check=False)
            phone.shell('am', 'broadcast', '-a', 'android.intent.action.MEDIA_SCANNER_SCAN_FILE', '-d', f'file:///storage/emulated/0/Download/{file}', check=False)
        phone.shell('logcat', '-c', check=False)
        # A list that was opened before Android had noticed the new file stays empty. Everybody opens it again then.
        for again in (True, True, False):
            phone.shell('am', 'start', '-a', 'android.intent.action.VIEW_DOWNLOADS')
            try:
                _, x, y = phone.wait(lambda name: name.split(',')[0].strip() in (file, file[:-4]), f'{file} in the list', 25)
                break
            except RuntimeError:
                self.picture(f'{label}-list')
                if not again:
                    raise
                phone.shell('input', 'keyevent', 'KEYCODE_HOME')
                for app in FILES:
                    phone.shell('am', 'force-stop', app, check=False)
        self.file = file
        self.touch(x, y)

    def follow(self, label, seconds, installs):
        """Reads each screen that comes and presses Install. Returns the screens and what went wrong."""
        phone, screens, pressed, touches = self.phone, [], time.monotonic(), 0
        end = time.monotonic() + seconds
        while time.monotonic() < end:
            found = phone.screen()
            words = sorted({word[:90] for word, *_ in found if not re.match(r'cam\d+|\d', word)})[:14]
            if words and words not in screens:
                screens.append(words)
                self.picture(f'{label}-{len(screens)}')
            refused = next((word for word in words if REFUSED.search(word)), None)
            if refused:
                return screens, refused
            if installs and PACKAGE in phone.shell('pm', 'list', 'packages', PACKAGE, check=False):
                return screens, None
            go = next(((x, y) for word, x, y, enabled in found if enabled and word.lower() in GO), None)
            asked = any('allowed to install unknown apps' in word for word in words)
            allow = None if self.allowed else next(((x, y) for word, x, y, _ in found if word == 'Allow from this source'), None)
            again = next(((x, y) for word, x, y, _ in found if self.file and word.split(',')[0].strip() in (self.file, self.file[:-4])), None)
            go = next(((x, y) for word, x, y, _ in found if word == 'Settings'), None) if asked else allow or go or again
            # The list may still have been moving when it was touched first. Android asks once whether this source may install.
            if go and (installs or go == again or asked or allow) and time.monotonic() > pressed + 6:
                touches += go == again
                # Some versions of the Files app react only in their other view.
                other = next(((x, y) for word, x, y, _ in found if word == 'List view'), None) if touches == 2 else None
                if go == again and touches > 2:
                    # Android 11's Files app does not open what is touched here. A keyboard opens it: into the list, and Enter.
                    phone.shell('input', 'keyevent', *(['KEYCODE_TAB'] if touches % 2 else []), 'KEYCODE_DPAD_DOWN', 'KEYCODE_ENTER')
                else:
                    self.touch(*(other or go))
                pressed = time.monotonic()
                if go == allow:
                    self.allowed = True
                    time.sleep(2)
                    phone.shell('input', 'keyevent', 'KEYCODE_BACK')
            time.sleep(0.5)
        return screens, 'Android never finished'

    def install(self, version, apk):
        self.phone.run('uninstall', PACKAGE, check=False)
        try:
            self.open(version, apk)
            screens, problem = self.follow(version, 75, True)
        except RuntimeError as error:
            screens, problem = [], str(error)
        print(json.dumps({'android_api': self.api, 'version': version, 'status': 'FAIL' if problem else 'PASS', **({'problem': problem} if problem else {}), 'screens': screens[-4:]}), flush=True)
        if problem:
            print(self.phone.shell("logcat -d | grep -iE 'packageinstaller|InstallStaging|InstallStart|PackageParser|ParsingPackage|START u0|documentsui|mCurrentFocus' | grep -v INSTANT_APP | tail -30", check=False)[-4000:], flush=True)
            print(self.phone.shell("dumpsys window | grep mCurrentFocus; uiautomator dump /sdcard/x.xml >/dev/null; grep -oE '<node [^>]*cam[0-9]+[^>]*>' /sdcard/x.xml", check=False)[:2500], flush=True)
        self.phone.shell('input', 'keyevent', 'KEYCODE_HOME')
        return problem is None

    def cut_short(self, apk):
        half = self.out / 'half.apk'
        half.write_bytes(apk.read_bytes()[:apk.stat().st_size // 2])
        try:
            self.open('half', half)
            screens, problem = self.follow('half', 25, False)
        except RuntimeError as error:
            screens, problem = [], str(error)
        half.unlink()
        print(json.dumps({'half_a_file': problem, 'screens': screens[-3:]}), flush=True)


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument('--serial', required=True)
    parser.add_argument('--out', type=Path, default=Path('by-hand'))
    parser.add_argument('apks', nargs='+', metavar='name=file')
    options = parser.parse_args()
    phone = Phone(options.serial)
    options.out.mkdir(exist_ok=True)
    phone.shell('input', 'keyevent', '82')
    phone.shell('wm', 'dismiss-keyguard', check=False)
    hand = Hand(phone, options.out)
    apks = [(name, Path(file)) for name, file in (entry.split('=', 1) for entry in options.apks)]
    good = [hand.install(name, file) for name, file in apks]
    hand.cut_short(apks[0][1])
    hand.file = None
    if hand.api >= 35:
        # Only here does Android open a file for the cable. A file that is gone cannot even be copied.
        phone.shell('am', 'start', '-a', 'android.intent.action.VIEW', '-d', 'content://media/external/downloads/99999999', '-t', 'application/vnd.android.package-archive', '--grant-read-uri-permission', '-f', '0x10000001', check=False)
        screens, problem = hand.follow('gone', 12, False)
        print(json.dumps({'a_file_that_is_gone': problem, 'screens': screens[-3:]}), flush=True)
    sys.exit(0 if all(good) else 1)


if __name__ == '__main__':
    main()
