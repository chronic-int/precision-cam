"""Read-only Lab installation preflight. Never installs, uninstalls or clears data.

Device access requires an explicitly authorized session and serial. Alternatively
inspect two already obtained APKs offline, with an operator-attested media status.
Reports contain counts and certificates, never serials, private paths or photos.
"""
import argparse
import hashlib
import json
import os
from pathlib import Path
import re
import subprocess
import tempfile
from apk_bundle import signature_policy

PACKAGE = 'com.precisioncam.app.lab'
ALLOWED_PACKAGES = (PACKAGE, 'com.precisioncam.app.lab.p23')
MEDIA_DIRS = ('captures', 'capture-originals', 'photo-journal', 'videos', 'video-journal', 'lab-originals')

def evaluate(candidate, installed, retention, device_api=None, expected_package=PACKAGE):
    reasons = []
    if expected_package not in ALLOWED_PACKAGES or candidate['application_id'] != expected_package: reasons.append('WRONG_CANDIDATE_PACKAGE')
    if device_api is not None and candidate['min_sdk'] > device_api: reasons.append('UNSUPPORTED_ANDROID_API')
    if installed is not None:
        if installed['application_id'] != candidate['application_id']: reasons.append('PACKAGE_MISMATCH')
        if installed['certificate_sha256'] != candidate['certificate_sha256']: reasons.append('SIGNING_MISMATCH_OWNER_DECISION_REQUIRED')
        if candidate['version_code'] < installed['version_code']: reasons.append('VERSION_DOWNGRADE')
        if retention == 'UNKNOWN': reasons.append('RETAINED_MEDIA_STATUS_UNKNOWN')
    return {'status': 'BLOCKED' if reasons else 'READY_FOR_OWNER_INSTALL', 'blockers': reasons,
            'retained_media_status': retention, 'installation_performed': False,
            'data_modified': False, 'normal_app_targeted': False,
            'scope': 'Read-only preflight; compatible signing does not qualify camera behavior'}

def call(args):
    result = subprocess.run([str(x) for x in args], capture_output=True, timeout=60)
    if result.returncode: raise ValueError('Read-only tool command failed; no installation performed')
    return result.stdout.decode('utf-8', errors='replace').replace('\r\n', '\n')

def inspect(apk, sdk, java):
    tools = sdk / 'build-tools' / '36.0.0'
    badging = call([tools / ('aapt2.exe' if os.name == 'nt' else 'aapt2'), 'dump', 'badging', apk])
    identity = re.search(r"^package: name='([^']+)' versionCode='([0-9]+)' versionName='([^']+)'", badging, re.M)
    minimum = re.search(r"^minSdkVersion:'([0-9]+)'", badging, re.M)
    if not identity or not minimum: raise ValueError('Missing APK identity')
    signing = signature_policy(call([java, '--enable-native-access=ALL-UNNAMED', '-jar', tools / 'lib/apksigner.jar',
                                     'verify', '--verbose', '--print-certs', '--min-sdk-version', '23', apk]))
    return {'application_id': identity[1], 'version_code': int(identity[2]), 'version_name': identity[3],
            'min_sdk': int(minimum[1]), 'certificate_sha256': signing['certificate_sha256'],
            'apk_sha256': hashlib.sha256(apk.read_bytes()).hexdigest()}

def main():
    p = argparse.ArgumentParser(description=__doc__)
    p.add_argument('--candidate', type=Path, required=True)
    p.add_argument('--expected-package', choices=ALLOWED_PACKAGES, default=PACKAGE,
                   help='Explicit owner-approved Lab identity; never the normal app')
    mode = p.add_mutually_exclusive_group(required=True)
    mode.add_argument('--installed-apk', type=Path)
    mode.add_argument('--package-absent', action='store_true')
    mode.add_argument('--serial')
    p.add_argument('--authorized-device-read', action='store_true')
    p.add_argument('--retained-media-status', choices=['PRESENT', 'NONE', 'UNKNOWN'], default='UNKNOWN')
    p.add_argument('--sdk', type=Path, default=Path(os.environ.get('ANDROID_HOME', '.')))
    p.add_argument('--output', type=Path, required=True)
    args = p.parse_args()
    java = Path(os.environ['JAVA_HOME']) / 'bin' / ('java.exe' if os.name == 'nt' else 'java')
    candidate = inspect(args.candidate, args.sdk, java)
    package = args.expected_package
    if candidate['application_id'] != package: raise ValueError('Candidate must match the explicitly selected separate Lab package')
    installed = None; counts = None; api = None; retention = args.retained_media_status
    if args.installed_apk: installed = inspect(args.installed_apk, args.sdk, java)
    if args.serial:
        if not args.authorized_device_read: raise ValueError('An owner-authorized device session is required; no device read performed')
        adb = [args.sdk / 'platform-tools' / ('adb.exe' if os.name == 'nt' else 'adb'), '-s', args.serial]
        api = int(call(adb + ['shell', 'getprop', 'ro.build.version.sdk']).strip())
        packages = call(adb + ['shell', 'pm', 'list', 'packages', package]).splitlines()
        if 'package:' + package in [x.strip() for x in packages]:
            paths = [x.removeprefix('package:').strip() for x in call(adb + ['shell', 'pm', 'path', package]).splitlines() if x.startswith('package:')]
            base = next((x for x in paths if x.startswith('/data/app/') and x.endswith('/base.apk')), None)
            if base is None: raise ValueError('Cannot safely locate installed base APK')
            with tempfile.TemporaryDirectory(prefix='precision-preflight-') as temp:
                apk = Path(temp) / 'installed.apk'
                call(adb + ['pull', base, apk]); installed = inspect(apk, args.sdk, java)
            try:
                counts = {}
                for directory in MEDIA_DIRS:
                    # Fixed app-owned directories only. Output is counts, not file names or content.
                    command = f'if [ -d files/{directory} ]; then find files/{directory} -type f | wc -l; else echo 0; fi'
                    counts[directory] = int(call(adb + ['shell', 'run-as', package, 'sh', '-c', "'" + command + "'"]).strip())
                retention = 'PRESENT' if any(counts.values()) else 'NONE'
            except (ValueError, subprocess.TimeoutExpired): retention = 'UNKNOWN'
        else: retention = 'NONE'
    result = evaluate(candidate, installed, retention, api, expected_package=package)
    result.update({'schema': 1, 'candidate': candidate, 'installed': installed, 'retained_file_counts': counts,
                   'retention_evidence': 'read-only private-directory counts' if counts is not None else 'operator attestation; UNKNOWN unless explicitly supplied',
                   'device_api': api})
    args.output.parent.mkdir(parents=True, exist_ok=True)
    args.output.write_text(json.dumps(result, indent=2) + '\n', encoding='utf-8')
    print(json.dumps({'status': result['status'], 'blockers': result['blockers'], 'installation_performed': False}))
    return 2 if result['status'] == 'BLOCKED' else 0

if __name__ == '__main__':
    try: raise SystemExit(main())
    except (ValueError, OSError, KeyError, subprocess.TimeoutExpired) as error:
        raise SystemExit('Preflight BLOCKED: ' + str(error))
