"""Execute isolated Camera2 experiments ONLY on an explicitly selected disposable emulator."""
import argparse, hashlib, json, os, re, secrets, subprocess, sys, threading
from pathlib import Path
from run_android_laboratories import summarize, deadline_summary
from apk_bundle import source_context, BUILD_TOOLS, signature_policy
from apk_install_preflight import inspect


def controlled_observation(value):
    keys={'kind','camera_ordinal','status','requested_iso','observed_iso','requested_exposure_ns','observed_exposure_ns','requested_frame_duration_ns','observed_frame_duration_ns','focus_calibration','auto_restored','raw_size_count','raw_bytes','dng_bytes','width','height','header_matches','sensor_copy_sha_verified','frames','effective_hundredths','noise_hundredths','processing_ms','threads','shaking_before_millionths','shaking_after_millionths','light_least_millionths','light_most_millionths','failed_line','mode_ordinal','notice_ordinal','preview_ordinal','finish_ordinal','finish_percent','held_frames','service_seen','jobs_left'}
    if not isinstance(value,dict) or not set(value)<=keys or type(value.get('kind')) is not str or value.get('kind') not in {'MANUAL','RAW','BURST','VIDEO'}:raise ValueError('Unknown diagnostic schema')
    if type(value.get('status')) is not str or value.get('status') not in {'UNSUPPORTED','MATCHED','ADJUSTED','NO_SAFE_SIZE','PRIVATE_DNG_WRITTEN','FUSED','ORIGINAL_KEPT','FINISHED','FAILED'}:raise ValueError('Unknown laboratory status')
    if type(value.get('camera_ordinal')) is not int or not 0<=value['camera_ordinal']<32:raise ValueError('Invalid ephemeral camera ordinal')
    for key,item in value.items():
        if key in {'kind','status','camera_ordinal'}:continue
        if key=='focus_calibration':
            if type(item) is not str or item not in {'UNKNOWN','APPROXIMATE','CALIBRATED'}:raise ValueError('Unknown focus calibration')
        elif key in {'auto_restored','header_matches','sensor_copy_sha_verified'}:
            if type(item) is not bool:raise ValueError('Expected boolean')
        elif item is not None and (type(item) is not int or not 0<=item<=2**63-1):raise ValueError('Invalid measurement')
    return value


def main():
    parser=argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--serial',required=True);parser.add_argument('--expected-avd',required=True)
    parser.add_argument('--include-raw',action='store_true')
    parser.add_argument('--output',type=Path,required=True);parser.add_argument('--allow-dirty',action='store_true')
    args=parser.parse_args()
    if not re.fullmatch(r'emulator-[0-9]+',args.serial):raise ValueError('Physical devices are forbidden')
    sdk=Path(os.environ['ANDROID_HOME']);adb=sdk/'platform-tools'/('adb.exe' if os.name=='nt' else 'adb')
    def command(*parts,timeout=60):
        result=subprocess.run([str(adb),'-s',args.serial,*map(str,parts)],capture_output=True,text=True,encoding='utf-8',errors='replace',timeout=timeout)
        if result.returncode:raise ValueError('Selected emulator operation failed')
        return result.stdout
    if command('shell','getprop','ro.kernel.qemu').strip()!='1' or command('emu','avd','name').splitlines()[0].strip()!=args.expected_avd:raise ValueError('Unexpected disposable fixture')
    sha=subprocess.check_output(['git','rev-parse','HEAD'],text=True).strip();source=source_context(sha,args.allow_dirty)
    java=Path(os.environ['JAVA_HOME'])/'bin'/('java.exe' if os.name=='nt' else 'java')
    app=Path('app/build/outputs/apk/lab/app-lab.apk');tests=Path('app/build/outputs/apk/androidTest/lab/app-lab-androidTest.apk')
    metadata=inspect(app,sdk,java)
    if metadata['application_id']!='com.precisioncam.app.lab':raise ValueError('Unexpected laboratory identity')
    aapt=sdk/'build-tools'/BUILD_TOOLS/('aapt2.exe' if os.name=='nt' else 'aapt2')
    badging=subprocess.check_output([str(aapt),'dump','badging',str(tests)],text=True)
    if not re.search(r"^package: name='com.precisioncam.app.lab.test' ",badging,re.M):raise ValueError('Unexpected test identity')
    signing=subprocess.check_output([str(java),'--enable-native-access=ALL-UNNAMED','-jar',str(sdk/'build-tools'/BUILD_TOOLS/'lib/apksigner.jar'),'verify','--verbose','--print-certs','--min-sdk-version','23',str(tests)],text=True,stderr=subprocess.DEVNULL)
    if signature_policy(signing)['certificate_sha256']!=metadata['certificate_sha256']:raise ValueError('Test signing mismatch')
    for apk in (app,tests):
        if 'Success' not in command('install','-r',apk.resolve(),timeout=120):raise ValueError('Disposable install failed')
    token=secrets.token_hex(8);lines=[];invalid=[]
    collector=subprocess.Popen([str(adb),'-s',args.serial,'logcat','-v','raw','-s','P25Advanced:I','*:S'],stdout=subprocess.PIPE,stderr=subprocess.DEVNULL,text=True,encoding='utf-8',errors='replace')
    def collect():
        for line in collector.stdout:
            try:
                value=json.loads(line)
                if value.pop('run_token',None)==token:
                    try: lines.append(controlled_observation(value)) if len(lines)<128 else invalid.append(True)
                    except ValueError: invalid.append(True)
            except (ValueError,TypeError):continue
    reader=threading.Thread(target=collect,daemon=True);reader.start()
    try:
        try:
            classes='com.precisioncam.app.ManualCameraLabTest,com.precisioncam.app.BurstCameraLabTest,com.precisioncam.app.VideoFinishLabTest'+(',com.precisioncam.app.RawCameraLabTest' if args.include_raw else '')
            raw=command('shell','am','instrument','-w','-r','-e','labRunToken',token,'-e','class',classes,'com.precisioncam.app.lab.test/androidx.test.runner.AndroidJUnitRunner',timeout=600)
            result=summarize(raw)
        except subprocess.TimeoutExpired as error:result=deadline_summary(error.stdout,600)
    finally:collector.terminate();reader.join(timeout=3)
    required={'photosBecomeAFilmThatCanBeInterrupted','aShakingFilmBecomesCalmAndKeepsItsLength','timeLapseAndSlowMotionChangeTheLengthOnly','aSweepBecomesOneWidePicture','everyPhotoModeOfTheLibraryTakesAPhoto','recordingsAreFinishedInTheBackgroundAndStored','burstIsCapturedProcessedAndBothPhotosArePublished','adaptivePhotoIsImprovedAtFullSizeAndKeepsItsOriginal','sensorRouteStoresThePhonesJpegWithoutTheHeap','camera2ManualRequestsAreComparedWithRealResultsAndReturnToAuto'}
    if args.include_raw: required |= {'rawDngUsesMatchedSensorDataOrReportsUnsupported','authoredByteFixtureSurvivesDngWriterFailureWithoutPublication'}
    present={test['test'] for test in result['tests']}
    manual_pass=any(case['test']=='camera2ManualRequestsAreComparedWithRealResultsAndReturnToAuto' and case['status']=='PASS' for case in result['tests'])
    manual_observed=any(item['kind']=='MANUAL' and item['status'] in {'MATCHED','ADJUSTED'} and item.get('auto_restored') is True for item in lines)
    success=result['status']=='PASS' and required<=present and not invalid and (not manual_pass or manual_observed)
    report={'schema':1,**source,'environment':'isolated Camera2 disposable emulator; NOT physical qualification','result':result,'observations':lines,'status':'PASS' if success else 'FAIL','apk_sha256':metadata['apk_sha256'],'test_apk_sha256':hashlib.sha256(tests.read_bytes()).hexdigest(),'certificate_sha256':metadata['certificate_sha256'],'diagnostic_schema_valid':not invalid,'public_mode_enabled':False,'physical_device_accessed':False}
    args.output.parent.mkdir(parents=True,exist_ok=True);args.output.write_text(json.dumps(report,indent=2)+'\n',encoding='utf-8')
    for item in lines:
        if item['kind'] in {'BURST','VIDEO'}:print(json.dumps(item))
    for case in result['tests']:
        if case['status']=='FAIL':print(json.dumps({key:case[key] for key in ('test','failure_site') if key in case}))
    if result.get('reason'):print(json.dumps({'reason':result['reason'],'last_inflight':(result.get('last_inflight') or {}).get('test'),'deadline_seconds':result.get('deadline_seconds')}))
    print(json.dumps({'status':report['status'],'passed':result['passed'],'not_run':result['not_run'],'failed':result['failed']}))
    return 0 if success else 1

if __name__=='__main__':
    try:sys.exit(main())
    except (ValueError,OSError) as error:raise SystemExit('Advanced laboratory blocked: '+str(error))
