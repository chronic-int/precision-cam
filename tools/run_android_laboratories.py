"""Run only the explicitly selected Precision Cam test emulator; retain sanitized text evidence."""
import argparse
import json
import os
from pathlib import Path
import re
import subprocess
import sys
import time
from apk_bundle import BUILD_TOOLS, manifest_policy, payload_policy, run, source_context


def summarize(output):
    cases, current, expected = [], {}, 0
    for line in output.splitlines():
        if line.startswith('INSTRUMENTATION_STATUS: '):
            key, _, value = line.removeprefix('INSTRUMENTATION_STATUS: ').partition('=')
            current[key] = value
            if key == 'numtests': expected = int(value)
        elif line.startswith('INSTRUMENTATION_STATUS_CODE: '):
            code = int(line.split(': ', 1)[1])
            if code != 1 and 'test' in current:
                cases.append({'class': current.get('class'), 'test': current['test'],
                              'status': 'PASS' if code == 0 else ('NOT RUN' if code in {-3, -4} else 'FAIL')})
            current = {}
    complete = bool(expected) and len(cases) == expected and bool(re.search(r'OK \(\d+ tests?\)', output))
    failed = sum(c['status'] == 'FAIL' for c in cases)
    return {'tests': cases, 'total': len(cases), 'declared': expected, 'complete': complete,
            'passed': sum(c['status'] == 'PASS' for c in cases), 'failed': failed,
            'not_run': sum(c['status'] == 'NOT RUN' for c in cases), 'status': 'PASS' if complete and not failed else 'FAIL'}


def deadline_summary(output, seconds):
    """Keep completed JUnit results and a controlled in-flight name, never a raw stack/log."""
    if isinstance(output, bytes): output = output.decode('utf-8', errors='replace')
    output = output or ''
    result = summarize(output)
    current, active = {}, None
    for line in output.splitlines():
        if line.startswith('INSTRUMENTATION_STATUS: '):
            key, _, value = line.removeprefix('INSTRUMENTATION_STATUS: ').partition('=')
            if key in {'class', 'test'}: current[key] = value
        elif line.startswith('INSTRUMENTATION_STATUS_CODE: '):
            code = line.removeprefix('INSTRUMENTATION_STATUS_CODE: ')
            allowed = re.fullmatch(r'com\.precisioncam\.(?:app|neurallab)\.[A-Za-z0-9_$]+Test', current.get('class', '')) and re.fullmatch(r'[A-Za-z][A-Za-z0-9_]{0,159}', current.get('test', ''))
            active = dict(current) if code == '1' and allowed else None
            current = {}
    # Even an OK trailer cannot turn a timed-out ADB/instrumentation invocation into PASS.
    result.update(status='BLOCKED', complete=False, reason='instrumentation deadline',
                  deadline_seconds=seconds, last_inflight=active)
    return result


CPU_KEYS = {'schema','app_version','android_api','control','model_sha256','backend','photographic_enhancement','physical_qualification',
    'managed_before_bytes','native_before_bytes','initialization_ms','iterations','max_reference_error','max_input_change','tensor_io_bytes',
    'declared_policy_bytes','native_reserve_is_measurement','fixture','texture_qualification','cleanup_ms','total_ms',
    'managed_after_bytes','native_after_bytes','memory_scope','status'}
VIDEO_KEYS = {'test','duration_ms','width','height','rotation','bytes','has_audio','max_heap_bytes','used_heap_bytes','start_callback_ms','stop_finalize_ms','finalize_storage_ms'}
CAPABILITY_KEYS = {'oem', 'manual_exposure_advertised', 'raw_size_count'}
FILE_KEYS = {'fixture','source_bytes','maximum_read_bytes','elapsed_ms','coded_jpeg_preserved','restart_and_publication'}


def observations(raw):
    result = []
    for line in raw.splitlines():
        if not line.startswith('{'): continue
        item = json.loads(line)
        allowed = CPU_KEYS if 'control' in item else VIDEO_KEYS if 'test' in item else CAPABILITY_KEYS if 'oem' in item else FILE_KEYS
        if not set(item) <= allowed: raise ValueError('Unexpected diagnostic fields; refuse raw-log retention')
        if 'control' in item and item['control'] not in {'identity', 'blur_control'}: raise ValueError('Unexpected control')
        if 'oem' in item:
            if set(item['oem']) != {'BOKEH', 'NIGHT', 'HDR'} or not set(item['oem'].values()) <= {'UNQUERIED','RUNTIME_UNAVAILABLE','UNSUPPORTED','ADVERTISED_BIND_REQUIRED','QUERY_FAILED'}: raise ValueError('Unexpected OEM diagnostic fields')
            if type(item['manual_exposure_advertised']) is not bool or type(item['raw_size_count']) is not int or not 0 <= item['raw_size_count'] <= 4096: raise ValueError('Unexpected capability counters')
        result.append(item)
    return result


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--serial', required=True)
    parser.add_argument('--phase', choices=['p1', 'p2'], default='p1')
    parser.add_argument('--expected-avd', required=True, choices=['PrecisionCam_P1_API29','PrecisionCam_P1_API28','PrecisionCam_P2_API29','precision_p112'])
    parser.add_argument('--sdk', type=Path, default=os.environ.get('ANDROID_HOME'))
    parser.add_argument('--output', type=Path, required=True)
    parser.add_argument('--allow-dirty', action='store_true', help='Development evidence only; source_dirty remains explicit')
    parser.add_argument('--storage-only', action='store_true', help='Do not open the legacy emulator camera; file/feedback and CPU controls only')
    parser.add_argument('--camera-source', choices=['emulated','environment','unknown'], default='unknown', help='Requested launch setting, not verified sensor evidence')
    args = parser.parse_args()
    if not re.fullmatch(r'emulator-\d+', args.serial): raise ValueError('Physical devices are never installed by this test harness')
    if args.sdk is None: raise ValueError('Set ANDROID_HOME or --sdk')
    commit, _ = run(['git','rev-parse','HEAD']); provenance = source_context(commit.strip(), args.allow_dirty)
    adb = args.sdk / 'platform-tools' / ('adb.exe' if os.name == 'nt' else 'adb')
    def command(*parts, timeout=60):
        process = subprocess.run([str(adb),'-s',args.serial,*map(str,parts)], capture_output=True, text=True, timeout=timeout)
        if process.returncode: raise RuntimeError('Selected-emulator command failed; raw diagnostics are not exported')
        return process.stdout
    if command('shell','getprop','ro.kernel.qemu').strip() != '1': raise ValueError('Not an emulator')
    if command('emu','avd','name').splitlines()[0].strip() != args.expected_avd: raise ValueError('Unexpected AVD; no installation performed')
    report = {'schema':1, **provenance, 'environment':'isolated Android emulator; NOT physical camera/thermal qualification',
              'android_api':int(command('shell','getprop','ro.build.version.sdk').strip()), 'requested_camera_source':args.camera_source,
              'storage_only':args.storage_only,'public_publication':False,'runs':[]}
    if report['android_api'] < 24: raise ValueError('CPU laboratory requires API24; camera baseline minSdk remains 23')
    aapt = args.sdk / 'build-tools' / BUILD_TOOLS / ('aapt2.exe' if os.name == 'nt' else 'aapt2')
    success = True
    for kind, apk, test_apk, package in [
        ('lab',Path('app/build/outputs/apk/lab/app-lab.apk'),Path('app/build/outputs/apk/androidTest/lab/app-lab-androidTest.apk'),'com.precisioncam.app.lab'),
        ('neuralLab',Path('lab/neural/build/outputs/apk/debug/neural-debug.apk'),Path('lab/neural/build/outputs/apk/androidTest/debug/neural-debug-androidTest.apk'),'com.precisioncam.neurallab')]:
        print('Testing '+kind, flush=True)
        badging,_=run([aapt,'dump','badging',apk]);xml,_=run([aapt,'dump','xmltree',apk,'--file','AndroidManifest.xml'])
        manifest_policy(badging,xml,kind,args.phase);payload_policy(apk,kind)
        for path in [apk,test_apk]:
            if 'Success' not in command('install','-r',path,timeout=120): raise RuntimeError('Lab installation was not acknowledged')
        command('logcat','-c')
        if kind == 'lab' and args.phase == 'p2':
            # Revocation can kill the target UID: reset this disposable emulator fixture
            # before starting instrumentation, never from its running test process.
            command('shell','pm','revoke',package,'android.permission.RECORD_AUDIO')
        runner=['shell','am','instrument','-w','-r']
        if kind == 'lab' and args.storage_only:
            runner += ['-e','class','com.precisioncam.app.LabFileFirstTest,com.precisioncam.app.PhotoRepositoryTest,com.precisioncam.app.FeedbackReportTest']
        # P2 now runs 28 cases, including both orientations, 200% text and real
        # Recorder round trips. Bound the whole suite separately from unchanged
        # per-case readiness deadlines and camera/processing safety policies.
        deadline = 600 if kind == 'lab' and args.phase == 'p2' and not args.storage_only else 300
        started = time.monotonic()
        try:
            output=command(*runner,package+'.test/androidx.test.runner.AndroidJUnitRunner',timeout=deadline)
            summary=summarize(output)
        except subprocess.TimeoutExpired as failure:
            command('shell','am','force-stop',package)
            summary=deadline_summary(failure.stdout, deadline)
        elapsed = (time.monotonic() - started) * 1000
        raw=command('logcat','-d','-v','raw','-s','P112Cpu:I','P112File:I','P21Video:I','P23Capabilities:I','*:S')
        samples=observations(raw)
        required = {'identityExecutesOnAndroidAndPreservesRegisteredPixels','gaussianExecutesAndMatchesReferenceButFailsTextureQualification','launchDoesNotInferUntilExplicitSessionOptInAndRun'} if kind == 'neuralLab' else (
            {'packageProviderAndExperimentalGateAreVariantSpecific','partialCancelledOriginalCanNeverBecomeCompleteOrPublished'} if args.storage_only else
            {'packageProviderAndExperimentalGateAreVariantSpecific','largeOriginalIsStreamedDurablyAndPublishedAfterRestartWithoutRecompression',
             'sessionOptInTelemetryAndBlockedCaptureRemainTruthfulInBothOrientations','liveBindingJpegPublicationSwitchAndLifecycleUseFreshEvidence',
             'compactControlsAndSettingsRemainAccessibleInPortraitAndLandscape'})
        if kind == 'lab' and args.phase == 'p2' and not args.storage_only:
            required |= {'immediateStopAndRepeatedTapsNeverStartAfterCancellation', 'silentVideoPauseResumeFinalizeAndPhotoReturnUseSeparateSessions', 'lifecycleInterruptsRecordingAndPreservesRecoverableOutputWithoutFalseSuccess', 'deniedMicrophoneDoesNotActivateAudioOrStartRecording', 'zzExplicitAudioOptInRecordsAnActualAudioTrack', 'interruptedUnfinalizedBytesRemainPrivateAndNeverBecomePublished'}
            required |= {'carouselCapsuleRecordingAndSheetsStayTruthfulInBothOrientations', 'doubleFontScaleKeepsShutterAndSheetDismissAccessible', 'actualPerCameraQueriesStayDistinctFromSessionAndControlVerification'}
        passed={c['test'] for c in summary['tests'] if c['status']=='PASS'}
        missing=sorted(required-passed)
        if missing:
            if summary['status'] != 'BLOCKED': summary['status']='FAIL'
            summary['required_cases_not_passed']=missing
        report['runs'].append({'kind':kind,'package':package,'result':summary,'observations':samples,
                              'instrumentation_deadline_seconds':deadline, 'instrumentation_elapsed_ms':elapsed})
        success &= summary['status']=='PASS'
    report['status']='PASS' if success else 'FAIL'
    args.output.parent.mkdir(parents=True,exist_ok=True)
    args.output.write_text(json.dumps(report,indent=2)+'\n',encoding='utf-8')
    print(json.dumps({'status':report['status'],'source_commit':provenance['commit_sha'],
        'source_dirty':provenance['source_dirty'],'results':[{r['kind']:r['result']['status']} for r in report['runs']]},indent=2))
    return 0 if success else 1


if __name__ == '__main__':
    try: sys.exit(main())
    except (ValueError,RuntimeError) as error: print('BLOCKED: '+str(error),file=sys.stderr);sys.exit(1)
