"""TEMPORARY: repeat the S-04 scenario on a disposable emulator and print sanitized timings."""
import argparse, json, re, subprocess, time
import run_android_laboratories as lab
P='com.precisioncam.app.lab'
p=argparse.ArgumentParser(); p.add_argument('--adb',required=True); p.add_argument('--repeat',type=int,default=4); a=p.parse_args()
def adb(*c,timeout=60): return subprocess.run([a.adb,'-s','emulator-5554',*c],capture_output=True,text=True,errors='replace',timeout=timeout).stdout
assert adb('shell','getprop','ro.kernel.qemu').strip()=='1'
adb('logcat','-G','16M')
for i in range(a.repeat):
    adb('logcat','-c'); start=time.monotonic()
    cmd=[a.adb,'-s','emulator-5554','shell','am','instrument','-w','-r','-e','class','com.precisioncam.app.ObsidianUiTest#'+lab.STABILITY_CASE,P+'.test/androidx.test.runner.AndroidJUnitRunner']
    try: out=subprocess.run(cmd,capture_output=True,text=True,errors='replace',timeout=240).stdout; result=lab.summarize(out)
    except subprocess.TimeoutExpired as e:
        out=(e.stdout or b'').decode(errors='replace') if isinstance(e.stdout,bytes) else (e.stdout or '')
        adb('shell','am','force-stop',P); adb('shell','am','force-stop',P+'.test'); result=lab.deadline_summary(e.stdout,240)
    print('S04',json.dumps({'iteration':i+1,'status':result['status'],'seconds':round(time.monotonic()-start)}),flush=True)
    log=adb('logcat','-d','-v','time','-b','main,system,crash')
    print('S04N',i+1,json.dumps(lab.native_faults(log)),flush=True)
    if result['status']!='PASS':
        print('S04F',json.dumps(lab.failure_digest(result)),flush=True)
        first=[l for l in log.splitlines() if re.search(r'EmulatedCamera|Camera3-Device|CameraService|CXCP.*(state updated|onError|Opening|Closing|Configuration|createCaptureSession)|lowmemory|lmkd|ANR|AndroidRuntime|MediaCodec.*error',l) and 'flush: Not implemented' not in l]
        for l in first[:220]: print('S04L',l[:230],flush=True)
