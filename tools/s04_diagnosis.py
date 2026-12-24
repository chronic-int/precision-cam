"""TEMPORARY: repeat the S-04 scenario on a disposable emulator and print sanitized timings."""
import argparse, json, re, subprocess, threading, time
import run_android_laboratories as lab
P='com.precisioncam.app.lab'
p=argparse.ArgumentParser(); p.add_argument('--adb',required=True); p.add_argument('--repeat',type=int,default=4); a=p.parse_args()
def adb(*c,timeout=60): return subprocess.run([a.adb,'-s','emulator-5554',*c],capture_output=True,text=True,errors='replace',timeout=timeout).stdout
assert adb('shell','getprop','ro.kernel.qemu').strip()=='1'
adb('logcat','-G','16M')
for i in range(a.repeat):
    adb('logcat','-c'); start=time.monotonic()
    cmd=[a.adb,'-s','emulator-5554','shell','am','instrument','-w','-r','-e','class','com.precisioncam.app.ObsidianUiTest#'+lab.STABILITY_CASE,P+'.test/androidx.test.runner.AndroidJUnitRunner']
    # Host-side arrival times give each phase a duration without changing the test.
    child=subprocess.Popen(cmd,stdout=subprocess.PIPE,text=True,errors='replace'); lines=[]; marks=[('launch',start)]
    timer=threading.Timer(240,child.kill); timer.start()
    for line in child.stdout:
        lines.append(line); step=re.search(r'p24_step=(\S+)',line)
        if step: marks.append((step[1],time.monotonic()))
    child.wait(); expired=not timer.is_alive(); timer.cancel(); out=''.join(lines); marks.append(('end',time.monotonic()))
    if expired: adb('shell','am','force-stop',P); adb('shell','am','force-stop',P+'.test')
    result=lab.deadline_summary(out,240) if expired else lab.summarize(out)
    print('S04T',i+1,' '.join(f'{a[0]}={b[1]-a[1]:.0f}' for a,b in zip(marks,marks[1:])),flush=True)
    print('S04',json.dumps({'iteration':i+1,'status':result['status'],'seconds':round(time.monotonic()-start)}),flush=True)
    log=adb('logcat','-d','-v','time','-b','main,system,crash')
    print('S04N',i+1,json.dumps(lab.native_faults(log)),flush=True)
    if result['status']!='PASS':
        print('S04F',json.dumps(lab.failure_digest(result)),flush=True)
        first=[l for l in log.splitlines() if re.search(r'EmulatedCamera|Camera3-Device|CameraService|CXCP.*(state updated|onError|Opening|Closing|Configuration|createCaptureSession)|lowmemory|lmkd|ANR|AndroidRuntime|MediaCodec.*error',l) and 'flush: Not implemented' not in l]
        for l in first[:220]: print('S04L',l[:230],flush=True)
