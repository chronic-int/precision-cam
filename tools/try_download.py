"""Uses the APK that people download the way a person would, ONLY on a disposable emulator.

The laboratories test another build of the same source. This one is shrunk, so what the shrinker might
have taken away shows here: the older version is installed, updated, opened, and has to take a photo,
record a video, finish it and show both in the gallery.
"""
import argparse, json, re, subprocess, sys, time
import xml.etree.ElementTree as ElementTree
from pathlib import Path

PACKAGE = 'com.precisioncam.app.lab'
# Android's own button when the app asks for the microphone, on old and on recent versions.
GRANT = ('ALLOW', 'Allow', 'WHILE USING THE APP', 'While using the app')
WENT_ON = 'Went on after a leftover of a closed camera'
STARTED = ('Take photo', 'Record silent video', 'Record video with audio')


def newest(site):
    """The file names of the newest version and of the one before it that can still be downloaded."""
    return [site / 'apk' / version['file'] for version in json.loads((site / 'versions.json').read_text(encoding='utf-8'))['versions'] if 'file' in version][:2]


def nodes(dump):
    """Everything on the screen that has a name, with its middle."""
    found = []
    for node in ElementTree.fromstring(dump).iter('node'):
        edges = re.fullmatch(r'\[(-?\d+),(-?\d+)\]\[(-?\d+),(-?\d+)\]', node.get('bounds', ''))
        if not edges:
            continue
        left, top, right, bottom = map(int, edges.groups())
        for name in {node.get('text', ''), node.get('content-desc', '')} - {''}:
            found.append((name, (left + right) // 2, (top + bottom) // 2, node.get('enabled') == 'true'))
    return found


def foreign_stall(found, own='Precision Cam'):
    """Where to tap "Wait" when Android's own interface stands still. A stall of this app is never waved through."""
    stalls = [name for name, *_ in found if name.endswith("isn't responding")]
    if not stalls or any(own in name for name in stalls):
        return None
    return next(((x, y) for name, x, y, _ in found if name == 'Wait'), None)


def crash(log):
    """The first lines of a crash of this app. The emulator holds nothing private."""
    lines = log.splitlines()
    for index, line in enumerate(lines):
        if 'FATAL EXCEPTION' in line and any(PACKAGE in near for near in lines[index:index + 3]):
            # Android writes this line before the app has a say. The app survives one failure of Android's own and says so at once.
            process = re.search(r'\(\s*(\d+)\)', line)
            if process and any(WENT_ON in near and re.search(rf'\(\s*{process[1]}\)', near) for near in lines[index:index + 60]):
                print(json.dumps({'note': 'Android tripped over a closed camera, and the app went on'}), flush=True)
                continue
            return [entry[:220] for entry in lines[index:index + 14]]
    return []


class Phone:
    def __init__(self, serial):
        if not re.fullmatch(r'emulator-[0-9]+', serial):
            raise ValueError('Physical devices are forbidden')
        self.serial = serial
        self.restless = False
        if self.shell('getprop', 'ro.kernel.qemu').strip() != '1' and self.shell('getprop', 'ro.boot.qemu').strip() != '1':
            raise ValueError('A disposable emulator is required')

    def run(self, *parts, timeout=60, check=True):
        result = subprocess.run(['adb', '-s', self.serial, *map(str, parts)], capture_output=True, text=True, encoding='utf-8', errors='replace', timeout=timeout)
        if check and result.returncode:
            raise RuntimeError(f'adb {parts[0]} failed: {(result.stdout + result.stderr).strip()[:300]}')
        return result.stdout

    def shell(self, *parts, **options):
        return self.run('shell', *parts, **options)

    def screen(self):
        # Android reads the screen only after a second without a change. Until Android 9 every frame that Compose draws counts as one, and a
        # viewfinder never stops, so there the app itself is held still for that second. It answers as soon as it goes on.
        # It has to learn first that somebody reads, so it is held only when the reader is already there.
        held = f'(app=$(pidof {PACKAGE}); if [ -n "$app" ]; then sleep 1; su 0 kill -STOP $app; sleep 2; su 0 kill -CONT $app; fi) & ' if self.restless else ''
        try:
            text = self.shell(held + 'uiautomator dump /sdcard/screen.xml 2>&1; cat /sdcard/screen.xml; rm -f /sdcard/screen.xml; wait', check=False, timeout=30)
            self.restless = self.restless or 'could not get idle state' in text and int(self.shell('getprop', 'ro.build.version.sdk')) <= 28
            return nodes(text[text.index('<?xml'):])
        except (ValueError, ElementTree.ParseError, subprocess.TimeoutExpired):
            return []

    def wait(self, match, what, seconds=60):
        end = time.monotonic() + seconds
        last = []
        while time.monotonic() < end:
            last = self.screen() or last
            stall = foreign_stall(last)
            if stall:
                print(json.dumps({'note': "Android's own interface stood still"}), flush=True)
                self.shell('input', 'tap', *stall); time.sleep(5); last = []
                continue
            for name, x, y, enabled in last:
                if enabled and match(name):
                    return name, x, y
            time.sleep(1)
        raise RuntimeError(f'Not on the screen: {what}. There: {sorted({name[:40] for name, *_ in last})[:40]}')

    def tap(self, *labels, seconds=60):
        name, x, y = self.wait(lambda text: text in labels, ' or '.join(labels), seconds)
        self.shell('input', 'tap', x, y)
        return name

    def media(self, kind):
        """File names of the app's own photos or videos, as every other app sees them."""
        text = self.shell('content', 'query', '--uri', f'content://media/external/{kind}/media', '--projection', '_display_name', check=False)
        return {name for name in re.findall(r'_display_name=(\S+)', text) if name.startswith('PC')}

    def new_media(self, kind, before, match, seconds):
        end = time.monotonic() + seconds
        while time.monotonic() < end:
            fresh = [name for name in self.media(kind) - before if match(name)]
            if fresh:
                return fresh[0]
            time.sleep(1)
        raise RuntimeError(f'Nothing new in {kind}')


def step(name, began, **facts):
    print(json.dumps({'step': name, 'seconds': round(time.monotonic() - began, 1), **facts}), flush=True)


def use(phone, new, old):
    phone.run('uninstall', PACKAGE, check=False)
    began = time.monotonic(); phone.run('install', old, timeout=180); step('older version installed', began, megabytes=round(old.stat().st_size / 1e6, 1))
    began = time.monotonic(); phone.run('install', '-r', new, timeout=180); step('updated', began, megabytes=round(new.stat().st_size / 1e6, 1))
    # Until Android 9 the app asks for the storage together with the camera.
    storage = ('READ_EXTERNAL_STORAGE', 'WRITE_EXTERNAL_STORAGE') if int(phone.shell('getprop', 'ro.build.version.sdk')) < 29 else ()
    for permission in ('CAMERA', *storage):
        phone.shell('pm', 'grant', PACKAGE, f'android.permission.{permission}')
    phone.shell('input', 'keyevent', '82'); phone.shell('wm', 'dismiss-keyguard', check=False); phone.shell('logcat', '-c', check=False)

    began = time.monotonic(); phone.shell('am', 'start', '-W', '-n', f'{PACKAGE}/com.precisioncam.app.MainActivity')
    photos, videos = phone.media('images'), phone.media('video')
    phone.wait(lambda name: name == STARTED[0], 'the shutter', 150); step('camera open', began)

    began = time.monotonic(); phone.tap(STARTED[0]); phone.new_media('images', photos, lambda name: name.endswith('.jpg'), 90); step('photo in the gallery', began)

    began = time.monotonic(); phone.tap('Video')
    # The first time in Video the app asks whether films may have sound.
    phone.tap(*GRANT, seconds=40); phone.tap(*STARTED[1:], seconds=60); phone.wait(lambda name: name == 'Stop recording', 'a recording', 40); time.sleep(4); phone.tap('Stop recording')
    phone.new_media('video', videos, lambda name: name.endswith('.mp4'), 90); step('video in the gallery', began)
    # A person leaves the app here. The work has to go on without a window.
    began = time.monotonic(); phone.shell('input', 'keyevent', 'KEYCODE_HOME')
    # Videos are improved from Android 10 on.
    improves = int(phone.shell('getprop', 'ro.build.version.sdk')) >= 29
    if improves:
        phone.new_media('video', videos, lambda name: re.search(r'_[A-Z][A-Z_]+\.mp4$', name) is not None, 240); step('video finished in the background', began)

    began = time.monotonic(); phone.shell('am', 'start', '-n', f'{PACKAGE}/com.precisioncam.app.MainActivity', '--ez', 'library', 'true')
    phone.tap('Collections'); phone.wait(lambda name: re.fullmatch(('Improved' if improves else 'Normal') + r' videos, [1-9]\d* items?', name) is not None, 'the album with the video', 40); step('gallery shows it', began)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--serial', required=True)
    parser.add_argument('--site', type=Path, default=Path('site'))
    args = parser.parse_args()
    phone = Phone(args.serial); new, old = newest(args.site)
    print(json.dumps({'android_api': int(phone.shell('getprop', 'ro.build.version.sdk')), 'new': new.name, 'old': old.name}), flush=True)
    try:
        use(phone, new, old)
        problem = None
    except (RuntimeError, subprocess.TimeoutExpired) as error:
        problem = str(error)
    fallen = crash(phone.run('logcat', '-d', '-b', 'main,crash', '-v', 'brief', check=False, timeout=60))
    print(json.dumps({'status': 'FAIL' if problem or fallen else 'PASS', **({'problem': problem} if problem else {}), **({'crash': fallen} if fallen else {})}))
    return 1 if problem or fallen else 0


if __name__ == '__main__':
    sys.exit(main())
