"""Native trained-model gate on an explicitly selected disposable emulator only."""
import argparse
import hashlib
import json
import os
from pathlib import Path
import subprocess
import sys
from run_android_laboratories import summarize

def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--serial', required=True)
    parser.add_argument('--expected-avd', choices=['PrecisionCam_P2_API29', 'precision_p23', 'precision_p112'], required=True)
    parser.add_argument('--output', type=Path, required=True)
    args = parser.parse_args()
    sdk = Path(os.environ['ANDROID_HOME'])
    adb = [str(sdk / 'platform-tools' / ('adb.exe' if os.name == 'nt' else 'adb')), '-s', args.serial]
    def call(*command, timeout=60):
        result = subprocess.run(adb + list(command), capture_output=True, text=True, timeout=timeout)
        if result.returncode: raise ValueError('Disposable emulator command failed')
        return result.stdout
    if not args.serial.startswith('emulator-') or call('shell', 'getprop', 'ro.kernel.qemu').strip() != '1': raise ValueError('Physical targets refused')
    if call('emu', 'avd', 'name').splitlines()[0] != args.expected_avd: raise ValueError('Unexpected AVD')
    if int(call('shell', 'getprop', 'ro.build.version.sdk').strip()) < 24: raise ValueError('Denoiser lab requires API24+')
    package = 'com.precisioncam.denoiselab'
    apk = Path('lab/denoise/build/outputs/apk/debug/denoise-debug.apk')
    test = Path('lab/denoise/build/outputs/apk/androidTest/debug/denoise-debug-androidTest.apk')
    source = subprocess.check_output(['git', 'rev-parse', 'HEAD'], text=True).strip()
    dirty = bool(subprocess.check_output(['git', 'status', '--porcelain'], text=True).strip())
    for path in (apk, test): call('install', '-r', str(path), timeout=120)
    call('shell', 'input', 'keyevent', 'KEYCODE_WAKEUP'); call('shell', 'wm', 'dismiss-keyguard'); call('logcat', '-c')
    try:
        raw = call('shell', 'am', 'instrument', '-w', '-r', package + '.test/androidx.test.runner.AndroidJUnitRunner', timeout=240)
        result = summarize(raw)
    except subprocess.TimeoutExpired:
        call('shell', 'am', 'force-stop', package)
        result = {'status': 'BLOCKED', 'tests': [], 'reason': 'native deadline'}
    required = {'trainedCpuMatchesIndependentReferenceAndRegisteredChartGates', 'integrityCancellationDeadlineAndMemoryRejectBeforeInference', 'sessionOptInAndCancelStayOutsideLongDiagnosticScroll'}
    passed = {t['test'] for t in result['tests'] if t['status'] == 'PASS'}
    if required - passed: result.update(status='FAIL', required_cases_not_passed=sorted(required - passed))
    allowed = {'schema', 'app_version', 'android_api', 'model', 'model_sha256', 'reference_sha256', 'backend', 'fixture',
               'photographic_qualification', 'camera_pipeline_enabled', 'managed_before_bytes', 'native_before_bytes',
               'initialization_ms', 'native_after_initialization_bytes', 'inference_ms', 'max_reference_error',
               'input_psnr_db', 'output_psnr_db', 'texture_contrast_ratio', 'flat_patch_mean_shift', 'chart_gates_passed',
               'quality_scope', 'tensor_io_bytes', 'declared_reserve_bytes', 'native_after_inference_bytes', 'total_ms',
               'managed_after_bytes', 'native_after_cleanup_bytes', 'memory_scope', 'status'}
    observations = []
    for line in call('logcat', '-d', '-v', 'raw', '-s', 'P23Denoise:I', '*:S').splitlines():
        try: value = json.loads(line)
        except json.JSONDecodeError: continue
        observations.append({key: value[key] for key in allowed if key in value})
    evidence = {'schema': 1, 'commit_sha': source, 'source_dirty': dirty, 'environment': 'isolated API29 emulator; not physical photographic qualification',
                'app_package': package, 'apk_sha256': hashlib.sha256(apk.read_bytes()).hexdigest(),
                'test_apk_sha256': hashlib.sha256(test.read_bytes()).hexdigest(), 'result': result, 'observations': observations,
                'public_publication': False}
    args.output.parent.mkdir(parents=True, exist_ok=True)
    args.output.write_text(json.dumps(evidence, indent=2)+'\n', encoding='utf-8')
    print(json.dumps(evidence, indent=2))
    return 0 if result['status'] == 'PASS' else 1

if __name__ == '__main__':
    try: sys.exit(main())
    except (ValueError, OSError, KeyError, subprocess.TimeoutExpired) as error: sys.exit('Denoiser gate BLOCKED: ' + str(error))
