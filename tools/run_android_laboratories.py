"""Run only the explicitly selected Precision Cam test emulator; retain sanitized text evidence."""
import argparse
import hashlib
import json
import os
from pathlib import Path
import re
import subprocess
import sys
import struct
import math
import threading
import time
from apk_bundle import BUILD_TOOLS, manifest_policy, payload_policy, run, source_context

VIDEO_STEPS={'ENTRY','PHOTO_BASELINE','VIDEO_BIND','START','ZOOM','FOCUS','TURN','PAUSE','RESUME','STOP','INSPECT','COMPOSITION','FRAME_DECODE','PENDING_QUERY','SWITCH','REOPEN','PHOTO_RETURN','SECOND_VIDEO','CLEANUP'}
PROBE_CASES={'immediateStopAndRepeatedTapsNeverStartAfterCancellation','silentVideoPauseResumeFinalizeAndPhotoReturnUseSeparateSessions','lifecycleInterruptsRecordingAndPreservesRecoverableOutputWithoutFalseSuccess','deniedMicrophoneDoesNotActivateAudioOrStartRecording','zzExplicitAudioOptInRecordsAnActualAudioTrack','carouselCapsuleRecordingAndSheetsStayTruthfulInBothOrientations','doubleFontScaleKeepsShutterAndSheetDismissAccessible'}

# Fixed vocabulary: test progress only, never screen text.
UI_STEP = re.compile(r'(portrait|landscape):(layout|photo|settings|video_bind|recording|pause|resume|finalize|photo_return|catalog|every_mode'
                     r'|lab_open|lab_enable|lab_telemetry|lab_blocked|lab_switched|lab_kept|lab_overlay(?:_(?:closed|awaiting_permission|discovering|binding|active|suspended|error))?'
                     r'|lab_missing_(?:closed|awaiting_permission|discovering|binding|active|suspended|error|negotiating))|gallery:[0-9]{1,3}')


def controlled_thread_probe(raw):
    if not isinstance(raw,str) or len(raw)>12000:return None
    try:value=json.loads(raw)
    except ValueError:return None
    if not isinstance(value,dict) or set(value)!={'case','phase','threads'} or type(value['phase']) is not str or value['phase'] not in VIDEO_STEPS:return None
    if type(value['case']) is not str or value['case'] not in PROBE_CASES:return None
    threads=value['threads']
    if not isinstance(threads,list) or not 1<=len(threads)<=3:return None
    roles=set()
    for t in threads:
        if not isinstance(t,dict) or set(t)!={'role','state','frames'}:return None
        if type(t['role']) is not str or t['role'] not in {'MAIN','TEST','THUMBNAIL'} or t['role'] in roles:return None
        roles.add(t['role'])
        if type(t['state']) is not str or t['state'] not in {'NEW','RUNNABLE','BLOCKED','WAITING','TIMED_WAITING','TERMINATED'}:return None
        if not isinstance(t['frames'],list) or len(t['frames'])>12:return None
        if any(type(f) is not str or len(f)>240 or (f!='OTHER' and not re.fullmatch(r'(?:android|androidx|com\.precisioncam|kotlin|kotlinx|java|dalvik)\.[A-Za-z0-9_.$]+#[A-Za-z0-9_$<>-]+',f)) for f in t['frames']):return None
    return value


def summarize(output):
    cases, current, expected, failure_site, step, runtime = [], {}, 0, None, None, None
    binding_trace = None
    zoom = None
    video_step, thread_probes, active_name = None, [], None
    for line in output.splitlines():
        if line.startswith('INSTRUMENTATION_STATUS: '):
            key, _, value = line.removeprefix('INSTRUMENTATION_STATUS: ').partition('=')
            current[key] = value
            if key == 'numtests': expected = int(value)
            if key == 'p24_step' and UI_STEP.fullmatch(value): step = value
            if key == 'p24_runtime': runtime = controlled_runtime(value)
            if key == 'p25_binding_trace': binding_trace = controlled_binding_trace(value)
            if key == 'p25_zoom': zoom = controlled_zoom(value)
            if key == 'p25_video_step' and value in VIDEO_STEPS: video_step = value
            if key == 'p25_thread_probe':
                probe=controlled_thread_probe(value)
                if probe is not None and probe['case']==active_name: thread_probes=(thread_probes+[probe])[-4:]
        elif line.startswith('INSTRUMENTATION_STATUS_CODE: '):
            code = int(line.split(': ', 1)[1])
            if code not in {1, 2} and 'test' in current:
                case = {'class': current.get('class'), 'test': current['test'],
                        'status': 'PASS' if code == 0 else ('NOT RUN' if code in {-3, -4} else 'FAIL')}
                if case['status'] == 'FAIL' and failure_site is not None:
                    case['failure_site'] = failure_site
                if case['status'] == 'FAIL' and step is not None: case['last_test_step'] = step
                if case['status'] == 'FAIL' and runtime is not None: case['runtime_at_failure'] = runtime
                if runtime is not None and runtime['binding_issues']: case['binding_issues_observed'] = runtime['binding_issues']
                if binding_trace is not None: case['binding_trace'] = binding_trace
                if zoom is not None: case['zoom_diagnostics'] = zoom
                if video_step is not None: case['last_video_step'] = video_step
                if thread_probes: case['thread_probes'] = thread_probes
                cases.append(case)
                binding_trace = None; zoom = None
                step = None; runtime = None
            if code == 1: step = None; runtime = None; binding_trace = None; zoom = None; video_step = None; thread_probes = []; active_name = current.get('test')
            current = {}; failure_site = None
        elif failure_site is None and 'stack' in current:
            # Keep only an allowlisted project source frame. Never export assertion
            # messages, raw stacks, paths, UI labels, device identifiers or URIs.
            match = re.fullmatch(r'\s*at (com\.precisioncam\.(?:app|neurallab|denoiselab)\.[A-Za-z0-9_$]+)\.([A-Za-z0-9_$]+)\(([A-Za-z0-9_$]+\.kt):([0-9]{1,6})\)\s*', line)
            if match:
                failure_site = dict(zip(('class', 'method', 'source_file', 'line'), match.groups()))
                failure_site['line'] = int(failure_site['line'])
    crash = re.search(r'^INSTRUMENTATION_RESULT: shortMsg=((?:java|kotlin|android|androidx)\.[A-Za-z0-9_.$]{1,120}|Process crashed\.?)\s*$', output, re.M)
    complete = bool(expected) and len(cases) == expected and bool(re.search(r'OK \(\d+ tests?\)', output))
    failed = sum(c['status'] == 'FAIL' for c in cases)
    return {'tests': cases, 'total': len(cases), 'declared': expected, 'complete': complete,
            **({'process_crash': crash.group(1)} if crash else {}),
            'passed': sum(c['status'] == 'PASS' for c in cases), 'failed': failed,
            'not_run': sum(c['status'] == 'NOT RUN' for c in cases), 'status': 'PASS' if complete and not failed else 'FAIL'}


def controlled_zoom(raw):
    if not isinstance(raw,str) or len(raw)>4096:return None
    try:value=json.loads(raw)
    except ValueError:return None
    counts={'input_events','coalesced_targets','submissions','superseded_completions','expected_cancellations','failures','observations'}
    latencies={'input_to_command','command_to_zoom_state','command_to_repeating_ack'}
    cadence={'ui_callback_gaps','preview_result_gaps'}
    if not isinstance(value,dict) or set(value)!=(counts|latencies|cadence|{'schema','active'}) or type(value['schema']) is not int or value['schema']!=1 or value['active'] is not True:return None
    if any(type(value[k]) is not int or not 0<=value[k]<=1_000_000_000 for k in counts):return None
    for k in latencies|cadence:
        v=value[k]
        if k in cadence and v is None:continue
        counter='samples' if k in latencies else 'intervals'
        bound=64 if k in latencies else 240
        if not isinstance(v,dict) or set(v)!={counter,'median_ms','p95_ms','worst_ms'} or type(v[counter]) is not int or not 0<=v[counter]<=bound:return None
        for metric in ['median_ms','p95_ms','worst_ms']:
            number=v[metric]
            if number is not None and (type(number) not in {int,float} or not math.isfinite(number) or not 0<=number<=600_000):return None
    return value


def controlled_binding_trace(raw):
    try: events=json.loads(raw)
    except (ValueError,TypeError): return None
    points={'BIND_BEGIN','REQUEST_STILL','REQUEST_VIDEO','CONFIGURED','CONFIGURE_FAILED','SESSION_CLOSED','DEVICE_OPENED','DEVICE_DISCONNECTED','DEVICE_ERROR','DEVICE_CLOSED','STALE_SURFACE','SURFACE_REQUEST','SURFACE_CANCELLED','BIND_RETURN','NATIVE_STATE','STALE_BIND_EXCEPTION','RELEASE_BEGIN','UNBIND_RETURN','FAILURE','NEGOTIATED_OUTPUT','REQUEST_PREVIEW','SELECTED_PREVIEW','SELECTED_OUTPUT','UNBIND_FAILED','NATIVE_CAUSE','BIND_CAUSE'}
    keys={'sequence','attempt','generation','point','mode','code','width','height','candidate','retry','native_state','camera_ordinal'}
    if not isinstance(events,list) or len(events)>64:return None
    for e in events:
        if not isinstance(e,dict) or set(e)!=keys or type(e['point']) is not str or e['point'] not in points or type(e['mode']) is not str or e['mode'] not in {'PHOTO','VIDEO'}:return None
        if e['native_state'] is not None and (type(e['native_state']) is not str or e['native_state'] not in {'PENDING_OPEN','OPENING','OPEN','CLOSING','CLOSED'}):return None
        for k in ('sequence','attempt','generation','code','width','height','candidate','camera_ordinal'):
            if e[k] is not None and (type(e[k]) is not int or not 0<=e[k]<=2**63-1):return None
        if e['retry'] is not None and type(e['retry']) is not bool:return None
    return events


def controlled_runtime(raw):
    try: value=json.loads(raw)
    except (ValueError,TypeError): return None
    booleans={'capture_in_flight','io_busy','controls_busy','video_storage_busy','foreground','permission_granted'}
    enums={'mode':{'PHOTO','VIDEO'},'preview':{'CLOSED','AWAITING_PERMISSION','DISCOVERING','BINDING','ACTIVE','SUSPENDED','ERROR'},
        'video_phase':{'IDLE','STARTING','RECORDING','PAUSED','FINALIZING','FINALIZED','FAILED'},'video_result':{'NONE','PUBLISHED','FAILED'},
        'video_error':{'NONE','UNKNOWN','AUDIO_PERMISSION_DENIED','CAMERA_PERMISSION_REVOKED','CAMERA_UNAVAILABLE','CAMERA_DISCONNECTED','STORAGE_FULL',
            'ENCODER_FAILED','SOURCE_INACTIVE','NO_VALID_DATA','FINALIZATION_FAILED','PUBLICATION_FAILED','AUDIO_CAPTURE_FAILED',
            'LIFECYCLE_INTERRUPTED','CANCELLED','RESOURCE_LIMIT','THERMAL_THROTTLED','THERMAL_CRITICAL'}}
    if not isinstance(value,dict) or set(value) != booleans | set(enums) | {'video_elapsed_ms','binding_issues'}: return None
    if type(value['video_elapsed_ms']) is not int or not 0 <= value['video_elapsed_ms'] <= 600_000: return None
    if any(type(value[k]) is not bool for k in booleans) or any(type(value[k]) is not str or value[k] not in allowed for k,allowed in enums.items()): return None
    issues=value['binding_issues'];points={'UNSPECIFIED','PROVIDER_TIMEOUT','PROVIDER_ERROR','BIND_EXCEPTION','BIND_TIMEOUT','CONFIGURE_FAILED','SESSION_REPLACED','SURFACE_CHANGED','SURFACE_CANCELLED','PREVIEW_IDLE','NATIVE_ERROR','NATIVE_RECOVERABLE_WAIT'}
    if not isinstance(issues,list) or len(issues)>8: return None
    for issue in issues:
        if not isinstance(issue,dict) or set(issue)!={'point','mode','preview','native_error_code'}: return None
        if type(issue['point']) is not str or issue['point'] not in points: return None
        if type(issue['mode']) is not str or issue['mode'] not in enums['mode'] or type(issue['preview']) is not str or issue['preview'] not in enums['preview']: return None
        code=issue['native_error_code']
        if code is not None and (type(code) is not int or not 0<=code<=100): return None
    return value


def deadline_summary(output, seconds):
    """Keep completed JUnit results and a controlled in-flight name, never a raw stack/log."""
    if isinstance(output, bytes): output = output.decode('utf-8', errors='replace')
    output = output or ''
    result = summarize(output)
    current, active, video_step, probes, step, runtime, trace = {}, None, None, [], None, None, None
    for line in output.splitlines():
        if line.startswith('INSTRUMENTATION_STATUS: '):
            key, _, value = line.removeprefix('INSTRUMENTATION_STATUS: ').partition('=')
            if key in {'class', 'test'}: current[key] = value
            if key=='p25_video_step' and active and value in VIDEO_STEPS:video_step=value
            if key=='p25_thread_probe':
                probe=controlled_thread_probe(value)
                if probe is not None and active and probe['case']==active['test']:probes=(probes+[probe])[-4:]
            if active and key=='p24_step' and UI_STEP.fullmatch(value):step=value
            if active and key=='p24_runtime':runtime=controlled_runtime(value)
            if active and key=='p25_binding_trace':trace=controlled_binding_trace(value)
        elif line.startswith('INSTRUMENTATION_STATUS_CODE: '):
            code = line.removeprefix('INSTRUMENTATION_STATUS_CODE: ')
            allowed = re.fullmatch(r'com\.precisioncam\.(?:app|neurallab)\.[A-Za-z0-9_$]+Test', current.get('class', '')) and re.fullmatch(r'[A-Za-z][A-Za-z0-9_]{0,159}', current.get('test', ''))
            if code=='1':
                active=dict(current) if allowed else None
                video_step,probes,step,runtime,trace=None,[],None,None,None
            elif code in {'0','-1','-2','-3','-4'} and allowed:active=None;video_step,probes,step,runtime,trace=None,[],None,None,None
            current = {}
    # Even an OK trailer cannot turn a timed-out ADB/instrumentation invocation into PASS.
    result.update(status='BLOCKED', complete=False, reason='instrumentation deadline',
                  deadline_seconds=seconds, last_inflight=active)
    if video_step is not None:result['last_video_step']=video_step
    if probes:result['thread_probes']=probes
    if step is not None:result['last_test_step']=step
    if runtime is not None:result['runtime_at_deadline']=runtime
    if trace is not None:result['binding_trace_at_deadline']=trace
    return result


CPU_KEYS = {'schema','app_version','android_api','control','model_sha256','backend','photographic_enhancement','physical_qualification',
    'managed_before_bytes','native_before_bytes','initialization_ms','iterations','max_reference_error','max_input_change','tensor_io_bytes',
    'declared_policy_bytes','native_reserve_is_measurement','fixture','texture_qualification','cleanup_ms','total_ms',
    'managed_after_bytes','native_after_bytes','memory_scope','status'}
VIDEO_KEYS = {'test','duration_ms','width','height','rotation','bytes','has_audio','max_heap_bytes','used_heap_bytes','start_callback_ms','stop_finalize_ms','finalize_storage_ms','publication_profile','probe_stage','copied_bytes_equal','metadata_equal'}
CAPABILITY_KEYS = {'oem', 'manual_exposure_advertised', 'raw_size_count'}
FILE_KEYS = {'fixture','source_bytes','maximum_read_bytes','elapsed_ms','coded_jpeg_preserved','restart_and_publication'}
CADENCE_KEYS = {'intervals','rejected_timestamps','median_gap_ms','p95_gap_ms','max_gap_ms'}
SCREENSHOTS = ('photo-portrait','photo-landscape','video-recording-portrait','video-recording-landscape',
    'video-paused-portrait','video-paused-landscape','video-finalized-portrait','video-finalized-landscape',
    'mode-library-portrait','mode-library-landscape','settings-landscape-scrolled','mode-library-landscape-scrolled','video-lifecycle-recovery')

def checkpoint_report(report, output, final=False):
    report['complete']=final
    if not final:report['status']='INCOMPLETE'
    output.parent.mkdir(parents=True,exist_ok=True)
    partial=output.with_name(output.name+'.partial')
    partial.write_text(json.dumps(report,indent=2)+'\n',encoding='utf-8')
    partial.replace(output)

def collect_ui_images(command, package, folder, strict):
    folder.mkdir(parents=True,exist_ok=True);images=[];missing=[]
    for name in SCREENSHOTS:
        path=folder/(name+'.png')
        try:
            command('pull',f'/sdcard/Android/data/{package}/files/p23-screenshots/{name}.png',path)
            if not 24<=path.stat().st_size<=16*1024*1024:raise ValueError('Unexpected screenshot size')
            data=path.read_bytes()
            if data[:8]!=b'\x89PNG\r\n\x1a\n':raise ValueError('Expected unedited PNG evidence')
            width,height=struct.unpack('>II',data[16:24])
            if not (1<=width<=8192 and 1<=height<=8192):raise ValueError('Unexpected screenshot dimensions')
            images.append({'filename':path.name,'sha256':hashlib.sha256(data).hexdigest(),'width':width,'height':height})
        except (RuntimeError,ValueError,OSError):
            if strict:raise
            missing.append(name)
    return images,missing


def ui_capture_allowed(ci, avd, source, phase, storage_only):
    return ci and avd == 'precision_p112' and source == 'emulated' and phase == 'p2' and not storage_only


STABILITY_CASE = 'carouselCapsuleRecordingAndSheetsStayTruthfulInBothOrientations'


NATIVE_FAULTS = {
    # The emulator's own fake camera stalled; its HAL then rejects the request and
    # Camera3 marks the device as failed before the app is told anything.
    'emulator_sensor_sync_timeouts': re.compile(r'EmulatedCamera_FakeCamera3.*Sensor sync timed out'),
    'hal_request_rejections': re.compile(r'Camera3-Device.*Unable to submit capture request'),
}


def native_faults(log):
    """Counts only. They explain a failure and never turn it into a pass or a skip."""
    return {name: sum(bool(pattern.search(line)) for line in log.splitlines()) for name, pattern in NATIVE_FAULTS.items()}


def replacement_allowed(observation):
    """Owner decision, 24 December 2026: one replacement, only for a failed repetition in which the
    emulator's own camera stall was recorded. The failure stays in the report; a replacement is final."""
    return (observation['result']['status'] != 'PASS' and 'replaces_iteration' not in observation
            and observation['native_faults']['emulator_sensor_sync_timeouts'] > 0)


def repetitions_passed(repeats, requested):
    """Every requested repetition must end in a pass: its own, or that of its single allowed replacement."""
    replaced = {o['replaces_iteration']: o for o in repeats if 'replaces_iteration' in o}
    originals = [o for o in repeats if 'replaces_iteration' not in o]
    return len(originals) == requested and all(
        (replaced.get(o['iteration'], o) if replacement_allowed(o) else o)['result']['status'] == 'PASS' for o in originals)


def failure_digest(result):
    """Already-controlled fields for the job log, so a failure is readable without the artifact."""
    cases = [c for c in result.get('tests', []) if c.get('status') == 'FAIL']
    case = cases[0] if cases else {}
    runtime = case.get('runtime_at_failure') or result.get('runtime_at_deadline') or {}
    return {'reason': result.get('reason', 'test failure'), 'case': case.get('test'), 'process_crash': result.get('process_crash'),
            'inflight': (result.get('last_inflight') or {}).get('test'), 'last_test_step': case.get('last_test_step') or result.get('last_test_step'),
            'failure_site': case.get('failure_site'), 'preview': runtime.get('preview'), 'video_error': runtime.get('video_error'),
            'binding_issues': runtime.get('binding_issues'),
            'last_video_step': case.get('last_video_step') or result.get('last_video_step'),
            'thread_probes': case.get('thread_probes') or result.get('thread_probes'),
            'zoom_diagnostics': case.get('zoom_diagnostics'),
            'also_failed': [{key: c.get(key) for key in ('test', 'last_test_step', 'last_video_step', 'failure_site')}
                            | {'preview': (c.get('runtime_at_failure') or {}).get('preview')} for c in cases[1:]]}


def stability_result(output):
    """A bounded repeat must execute exactly the requested case, never a skip."""
    result = summarize(output)
    if result['total'] != 1 or not any(c['test'] == STABILITY_CASE and c['status'] == 'PASS' for c in result['tests']):
        result['status'] = 'FAIL'
    return result


# The names of PaceRelief in the core.
PACE_RELIEFS = {'QUICK_LIGHT','PLAIN_SCREEN','LIGHT_SESSION','SMALL_SESSION'}


def cadence_observation(item):
    if not {'phase','ui_callback_cadence','preview_result_cadence'} <= set(item) <= {'phase','ui_callback_cadence','preview_result_cadence','callback_delivery','given_up_for_flow'} or item['phase'] != 'preview-without-shutter':
        raise ValueError('Unexpected preview observer fields')
    for key in ('ui_callback_cadence','preview_result_cadence'):
        values = item[key]
        if not isinstance(values, dict) or set(values) != CADENCE_KEYS: raise ValueError('Unexpected cadence fields')
        if any(type(values[k]) is not int or values[k] < 0 for k in ('intervals','rejected_timestamps')): raise ValueError('Invalid cadence counts')
        if any(v is not None and (type(v) not in (int,float) or not math.isfinite(v) or v < 0) for k,v in values.items() if k not in {'intervals','rejected_timestamps'}): raise ValueError('Invalid cadence measurements')
    if 'given_up_for_flow' in item:
        given=item['given_up_for_flow']
        if not isinstance(given,list) or any(type(g) is not str for g in given) or len(set(given)) != len(given) or not set(given) <= PACE_RELIEFS: raise ValueError('Unexpected viewfinder reliefs')
    if 'callback_delivery' in item:
        d=item['callback_delivery']; numeric={'p95_dispatch_lag_ms','max_callback_gap_ms','cpu_during_max_gap_ms','dispatch_lag_at_max_gap_ms'}
        if not isinstance(d,dict) or set(d) != numeric | {'samples','rejected','max_gap_scope'}: raise ValueError('Unexpected callback delivery fields')
        if d['max_gap_scope'] != 'since_session_monitor_reset' or any(type(d[k]) is not int or d[k] < 0 for k in ('samples','rejected')): raise ValueError('Invalid callback delivery scope/counts')
        nonnegative_measurements({k:d[k] for k in numeric})
    return item


def nonnegative_measurements(values):
    if any(v is not None and (type(v) not in (int,float) or not math.isfinite(v) or v < 0) for v in values.values()):
        raise ValueError('Invalid numeric diagnostic measurement')


def publication_profile(value):
    fields={'storage_queue_ms','repository_ms','retained_inventory_ms','main_delivery_ms','ack_to_composition_ms','repository_total_ms','durable_acknowledged','stages'}
    stages={'PRIVATE_SYNC','PRIVATE_INSPECTION','SOURCE_HASH','COPY_AND_SYNC','READBACK_HASH','DESTINATION_INSPECTION','PROVIDER_COMMIT','JOURNAL_ACK','ORIGINAL_CLEANUP'}
    if not isinstance(value,dict) or set(value) != fields: raise ValueError('Unexpected publication fields')
    nonnegative_measurements({k:v for k,v in value.items() if k.endswith('_ms')})
    if type(value['durable_acknowledged']) is not bool or not isinstance(value['stages'],dict) or not set(value['stages']) <= stages: raise ValueError('Invalid publication stage schema')
    for stage in value['stages'].values():
        if not isinstance(stage,dict) or set(stage) != {'calls','elapsed_ms'} or type(stage['calls']) is not int or not 1 <= stage['calls'] <= 8: raise ValueError('Invalid publication stage')
        nonnegative_measurements({'elapsed_ms':stage['elapsed_ms']})
    return value


def observations(raw):
    result = []
    for line in raw.splitlines():
        if not line.startswith('{'): continue
        item = json.loads(line)
        if 'phase' in item:
            result.append(cadence_observation(item)); continue
        allowed = CPU_KEYS if 'control' in item else VIDEO_KEYS if 'test' in item else CAPABILITY_KEYS if 'oem' in item else FILE_KEYS
        if not set(item) <= allowed: raise ValueError('Unexpected diagnostic fields; refuse raw-log retention')
        if 'control' in item and item['control'] not in {'identity', 'blur_control'}: raise ValueError('Unexpected control')
        if 'publication_profile' in item: publication_profile(item['publication_profile'])
        if 'probe_stage' in item:
            if set(item) != {'test','probe_stage','copied_bytes_equal','metadata_equal'} or item['test'] != 'legacy_file_uri_probe' or item['probe_stage'] not in {'COPY','READBACK','INSPECTION','COMPLETE'}:
                raise ValueError('Unexpected legacy fixture diagnostic')
            if type(item['copied_bytes_equal']) is not bool or (item['metadata_equal'] is not None and type(item['metadata_equal']) is not bool): raise ValueError('Invalid legacy probe observations')
        if 'oem' in item:
            if set(item['oem']) != {'BOKEH', 'NIGHT', 'HDR'} or not set(item['oem'].values()) <= {'UNQUERIED','RUNTIME_UNAVAILABLE','UNSUPPORTED','ADVERTISED_BIND_REQUIRED','QUERY_FAILED'}: raise ValueError('Unexpected OEM diagnostic fields')
            if type(item['manual_exposure_advertised']) is not bool or type(item['raw_size_count']) is not int or not 0 <= item['raw_size_count'] <= 4096: raise ValueError('Unexpected capability counters')
        result.append(item)
    return result


def fixture_memory(props, meminfo):
    """Sizes of the emulator itself, as numbers only: a fixture that booted too small fails unrelated tests."""
    found = {}
    for key in ('heapgrowthlimit', 'heapsize'):
        match = re.search(r'\[dalvik\.vm\.' + key + r'\]: \[(\d{1,5})m\]', props)
        found[key + '_mb'] = int(match.group(1)) if match else None
    for key in ('MemTotal', 'MemAvailable'):
        match = re.search(r'^' + key + r':\s+(\d{1,10}) kB', meminfo, re.M)
        found[key + '_mb'] = int(match.group(1)) // 1024 if match else None
    return found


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
    parser.add_argument('--capture-ui', action='store_true', help='Private CI virtual-scene screenshots only; refuses other environments')
    parser.add_argument('--ui-stability-repetitions', type=int, choices=range(4), default=0,
                        help='0-3 additional executions of the unchanged Obsidian scenario on the pinned API29 fixture')
    args = parser.parse_args()
    if not re.fullmatch(r'emulator-\d+', args.serial): raise ValueError('Physical devices are never installed by this test harness')
    if args.sdk is None: raise ValueError('Set ANDROID_HOME or --sdk')
    if args.capture_ui and not ui_capture_allowed(os.environ.get('GITHUB_ACTIONS') == 'true', args.expected_avd, args.camera_source, args.phase, args.storage_only):
        raise ValueError('UI evidence requires the fixed private CI virtual-camera fixture')
    commit, _ = run(['git','rev-parse','HEAD']); provenance = source_context(commit.strip(), args.allow_dirty)
    adb = args.sdk / 'platform-tools' / ('adb.exe' if os.name == 'nt' else 'adb')
    def command(*parts, timeout=60):
        process = subprocess.run([str(adb),'-s',args.serial,*map(str,parts)], capture_output=True, text=True, timeout=timeout)
        if process.returncode: raise RuntimeError('Selected-emulator command failed; raw diagnostics are not exported')
        return process.stdout
    if command('shell','getprop','ro.kernel.qemu').strip() != '1': raise ValueError('Not an emulator')
    if command('emu','avd','name').splitlines()[0].strip() != args.expected_avd: raise ValueError('Unexpected AVD; no installation performed')
    if args.ui_stability_repetitions and (args.expected_avd != 'precision_p112' or args.phase != 'p2' or args.storage_only or args.camera_source != 'emulated'):
        raise ValueError('UI repetitions require the pinned P2 API29 virtual-camera fixture')
    report = {'schema':1, **provenance, 'environment':'isolated Android emulator; NOT physical camera/thermal qualification',
              'android_api':int(command('shell','getprop','ro.build.version.sdk').strip()), 'requested_camera_source':args.camera_source,
              'storage_only':args.storage_only,'public_publication':False,'runs':[]}
    if report['android_api'] < 24: raise ValueError('CPU laboratory requires API24; camera baseline minSdk remains 23')
    aapt = args.sdk / 'build-tools' / BUILD_TOOLS / ('aapt2.exe' if os.name == 'nt' else 'aapt2')
    report['fixture_memory'] = fixture_memory(command('shell','getprop'), command('shell','cat','/proc/meminfo'))
    print(json.dumps({'fixture_memory': report['fixture_memory']}), flush=True)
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
        if kind == 'lab': runner += ['-e','notClass','com.precisioncam.app.ManualCameraLabTest,com.precisioncam.app.RawCameraLabTest,com.precisioncam.app.BurstCameraLabTest,com.precisioncam.app.VideoFinishLabTest']
        if kind == 'lab' and args.capture_ui: runner += ['-e','captureEmulatorUi','true']
        if kind == 'lab' and args.storage_only:
            runner += ['-e','class','com.precisioncam.app.LabFileFirstTest,com.precisioncam.app.PhotoRepositoryTest,com.precisioncam.app.FeedbackReportTest,com.precisioncam.app.VideoRepositoryTest']
        # P2 now runs 28 cases, including both orientations, 200% text and real
        # Recorder round trips. Bound the whole suite separately from unchanged
        # per-case readiness deadlines and camera/processing safety policies.
        deadline = 600 if kind == 'lab' and args.phase == 'p2' and not args.storage_only else 300
        # Stream only fixed app diagnostic tags. A busy camera/HAL can evict the
        # pre-shutter cadence from Android's shared ring before the suite ends.
        diagnostic = subprocess.Popen([str(adb),'-s',args.serial,'logcat','-v','raw','-s','P112Cpu:I','P112File:I','P21Video:I','P24Video:I','P23Capabilities:I','P110Preview:I','*:S'],
            stdout=subprocess.PIPE, stderr=subprocess.DEVNULL, text=True, encoding='utf-8', errors='replace')
        lines = []
        def collect():
            for line in diagnostic.stdout:
                if line.startswith('{') and len(line) <= 32768 and len(lines) < 128: lines.append(line.strip())
        collector = threading.Thread(target=collect, daemon=True); collector.start()
        started = time.monotonic()
        try:
            output=command(*runner,package+'.test/androidx.test.runner.AndroidJUnitRunner',timeout=deadline)
            summary=summarize(output)
        except subprocess.TimeoutExpired as failure:
            command('shell','am','force-stop',package)
            command('shell','am','force-stop',package+'.test')
            summary=deadline_summary(failure.stdout, deadline)
        finally:
            diagnostic.terminate(); diagnostic.wait(timeout=10); collector.join(timeout=10)
        elapsed = (time.monotonic() - started) * 1000
        samples=observations('\n'.join(lines))
        required = {'identityExecutesOnAndroidAndPreservesRegisteredPixels','gaussianExecutesAndMatchesReferenceButFailsTextureQualification','launchDoesNotInferUntilExplicitSessionOptInAndRun'} if kind == 'neuralLab' else (
            {'packageProviderAndExperimentalGateAreVariantSpecific','partialCancelledOriginalCanNeverBecomeCompleteOrPublished'} if args.storage_only else
            {'packageProviderAndExperimentalGateAreVariantSpecific','largeOriginalIsStreamedDurablyAndPublishedAfterRestartWithoutRecompression',
             'sessionOptInTelemetryAndBlockedCaptureRemainTruthfulInBothOrientations','liveBindingJpegPublicationSwitchAndLifecycleUseFreshEvidence',
             'compactControlsAndSettingsRemainAccessibleInPortraitAndLandscape'})
        if kind == 'lab' and args.phase == 'p2' and not args.storage_only:
            required |= {'immediateStopAndRepeatedTapsNeverStartAfterCancellation', 'silentVideoPauseResumeFinalizeAndPhotoReturnUseSeparateSessions', 'lifecycleInterruptsRecordingAndPreservesRecoverableOutputWithoutFalseSuccess', 'deniedMicrophoneDoesNotActivateAudioOrStartRecording', 'failedVideoBindsNeverLeaveVideoPermanentlyUnavailable', 'zzExplicitAudioOptInRecordsAnActualAudioTrack', 'interruptedUnfinalizedBytesRemainPrivateAndNeverBecomePublished'}
            required |= {'carouselCapsuleRecordingAndSheetsStayTruthfulInBothOrientations', 'doubleFontScaleKeepsShutterAndSheetDismissAccessible', 'actualPerCameraQueriesStayDistinctFromSessionAndControlVerification'}
            required |= {'aPlayableHeaderCannotAuthorizeLiveWriterReviewPublishOrExport','validInterruptedOriginalCanRecoverWithExactBytesAfterRepositoryRestart','lostCommitResponseIsReacknowledgedWithoutDuplicateOrPrematureDeletion'}
            required |= {'largeAuthoredContainerKeepsBothHashesAndOnePrivateInspection','changedPublishedRowCannotConsumeTheExactPrivateOriginal','ownPublishedAuthoredClipDecodesBoundedlyWithoutPublicationWorkerOrMain','arbitraryGalleryAndFileLocatorsAreNeverThumbnailSources','publishedAndPrivateRecoveryAreSeparateAccessibleActions'}
            required |= {'unsupportedExportCannotAcknowledgeOrConsumeAnyRetainedOriginal'}
            required |= {'deletedOwnedPublicationFailsClosedWithoutNativeUriFallback'}
        passed={c['test'] for c in summary['tests'] if c['status']=='PASS'}
        missing=sorted(required-passed)
        if missing:
            if summary['status'] != 'BLOCKED': summary['status']='FAIL'
            summary['required_cases_not_passed']=missing
        report['runs'].append({'kind':kind,'package':package,'result':summary,'observations':samples,
                              'instrumentation_deadline_seconds':deadline, 'instrumentation_elapsed_ms':elapsed})
        checkpoint_report(report,args.output)
        success &= summary['status']=='PASS'
        print(json.dumps({'suite_time':kind,'seconds':round(elapsed/1000),'deadline':deadline}),flush=True)
        # A skipped test must not look like a passed one.
        skipped=sorted(c['test'] for c in summary['tests'] if c['status']=='NOT RUN')
        print(json.dumps({'suite':kind,'passed':len(passed),'not_run':skipped}),flush=True)
        if summary['status']!='PASS': print(json.dumps({'suite':kind,'status':summary['status'],'failed_or_missing':sorted({c['test'] for c in summary['tests'] if c['status']=='FAIL'}|set(missing)),'failure':failure_digest(summary)}),flush=True)
        if kind == 'lab' and args.ui_stability_repetitions:
            repeats = []
            pending = [(index, False) for index in range(args.ui_stability_repetitions)]
            while pending:
                index, replacement = pending.pop(0)
                if args.capture_ui:
                    # Remove only the prior generated fixture on the already verified disposable emulator.
                    command('shell','rm','-f',f'/sdcard/Android/data/{package}/files/p23-screenshots/stability-failure.png')
                command('logcat','-G','8M'); command('logcat','-c')
                started = time.monotonic()
                try:
                    repeat_runner=['shell','am','instrument','-w','-r','-e','class','com.precisioncam.app.ObsidianUiTest#'+STABILITY_CASE]
                    if args.capture_ui: repeat_runner += ['-e','captureStabilityFailure','true']
                    raw = command(*repeat_runner,package+'.test/androidx.test.runner.AndroidJUnitRunner',timeout=240)
                    result = stability_result(raw)
                except subprocess.TimeoutExpired as failure:
                    command('shell','am','force-stop',package)
                    command('shell','am','force-stop',package+'.test')
                    result = deadline_summary(failure.stdout, 240)
                observation={'iteration':index+1,'result':result,'elapsed_ms':(time.monotonic()-started)*1000}
                observation['native_faults']=native_faults(command('logcat','-d','-s','EmulatedCamera_FakeCamera3:E','Camera3-Device:E'))
                if replacement: observation['replaces_iteration']=index+1
                if args.capture_ui and result['status'] != 'PASS':
                    folder=args.output.parent/'screenshots';folder.mkdir(parents=True,exist_ok=True)
                    path=folder/f'stability-failure-{index+1}{"-replacement" if replacement else ""}.png'
                    try:
                        command('pull',f'/sdcard/Android/data/{package}/files/p23-screenshots/stability-failure.png',path)
                        data=path.read_bytes()
                        if not 24 <= len(data) <= 16*1024*1024 or data[:8] != b'\x89PNG\r\n\x1a\n': raise ValueError('Invalid private test image')
                        width,height=struct.unpack('>II',data[16:24])
                        if not 1 <= width <= 8192 or not 1 <= height <= 8192: raise ValueError('Invalid private test image bounds')
                        observation['private_virtual_scene_image']={'filename':path.name,'sha256':hashlib.sha256(data).hexdigest(),'width':width,'height':height}
                    except (RuntimeError,ValueError,OSError): observation['private_virtual_scene_image']='NOT AVAILABLE'
                repeats.append(observation)
                if replacement_allowed(observation): pending.insert(0, (index, True))
                report['ui_stability'] = {'requested_repetitions':args.ui_stability_repetitions,'executed_repetitions':len(repeats),'replacements':sum('replaces_iteration' in o for o in repeats),
                    'fixture':'precision_p112 API29 virtual camera','repetitions':repeats,'root_cause_resolved':False}
                checkpoint_report(report,args.output)
                line={'ui_stability_iteration':index+1,'status':result['status'],'seconds':round(observation['elapsed_ms']/1000),'native_faults':observation['native_faults']}
                if replacement: line['replaces_iteration']=index+1
                if result['status']!='PASS': line['failure']=failure_digest(result)
                print(json.dumps(line),flush=True)
            report['ui_stability'] = {'requested_repetitions':args.ui_stability_repetitions,
                'executed_repetitions':len(repeats),'replacements':sum('replaces_iteration' in o for o in repeats),'fixture':'precision_p112 API29 virtual camera',
                'repetitions':repeats,'root_cause_resolved':False}
            report['ui_stability']['passed']=repetitions_passed(repeats,args.ui_stability_repetitions)
            success &= report['ui_stability']['passed']
            print(json.dumps({'ui_stability_passed':report['ui_stability']['passed'],'replacements':report['ui_stability']['replacements']}),flush=True)
        if kind == 'lab' and args.capture_ui:
            folder = args.output.parent / 'screenshots'; folder.mkdir(parents=True, exist_ok=True)
            images,missing=collect_ui_images(command,package,folder,summary['status']=='PASS')
            report['ui_evidence'] = {'scope':'fixed private CI virtual-scene emulator only; no physical/private photographs', 'commit_sha':provenance['commit_sha'],
                'app_apk_sha256':hashlib.sha256(apk.read_bytes()).hexdigest(), 'test_apk_sha256':hashlib.sha256(test_apk.read_bytes()).hexdigest(), 'images':images,
                'missing_images':missing,'full_suite_passed':summary['status']=='PASS'}
            checkpoint_report(report,args.output)
    report['status']='PASS' if success else 'FAIL'
    checkpoint_report(report,args.output,final=True)
    print(json.dumps({'status':report['status'],'source_commit':provenance['commit_sha'],
        'source_dirty':provenance['source_dirty'],'results':[{r['kind']:r['result']['status']} for r in report['runs']]},indent=2))
    return 0 if success else 1


if __name__ == '__main__':
    try: sys.exit(main())
    except (ValueError,RuntimeError) as error: print('BLOCKED: '+str(error),file=sys.stderr);sys.exit(1)
