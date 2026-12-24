"""TEMPORARY: repeat the S-04 scenario on a disposable emulator and print sanitized timings."""
import argparse, json, re, subprocess, time
import run_android_laboratories as lab
P='com.precisioncam.app.lab'
p=argparse.ArgumentParser(); p.add_argument('--adb',required=True); p.add_argument('--repeat',type=int,default=4); p.add_argument('--bounded',action='store_true'); a=p.parse_args()
def adb(*c,timeout=60): return subprocess.run([a.adb,'-s','emulator-5554',*c],capture_output=True,text=True,errors='replace',timeout=timeout).stdout
assert adb('shell','getprop','ro.kernel.qemu').strip()=='1'
for i in range(a.repeat):
    adb('logcat','-c'); start=time.monotonic()
    cmd=[a.adb,'-s','emulator-5554','shell','am','instrument','-w','-r','-e','class','com.precisioncam.app.ObsidianUiTest#'+lab.STABILITY_CASE,'-e','boundedIdle',str(a.bounded).lower(),P+'.test/androidx.test.runner.AndroidJUnitRunner']
    try: out=subprocess.run(cmd,capture_output=True,text=True,errors='replace',timeout=240).stdout; result=lab.summarize(out)
    except subprocess.TimeoutExpired as e:
        out=(e.stdout or b'').decode(errors='replace') if isinstance(e.stdout,bytes) else (e.stdout or '')
        adb('shell','am','force-stop',P); adb('shell','am','force-stop',P+'.test'); result=lab.deadline_summary(e.stdout,240)
    print('S04',json.dumps({'iteration':i+1,'bounded':a.bounded,'status':result['status'],'seconds':round(time.monotonic()-start)}),flush=True)
    steps=re.findall(r'p24_step=(\S+)',out); times=re.findall(r's04_timing=(\S+)',out)
    # Each timing describes the phase BEFORE the step it is sent with.
    for name,value in zip(['launch']+steps,times): print('S04T',i+1,name,'total:idle:idleTimeouts:query',value,flush=True)
    print('S04T',i+1,'last',steps[-1:] ,flush=True)
    if result['status']!='PASS':
        for c in result['tests']: print('S04F',json.dumps(c),flush=True)
        print('S04P',json.dumps(result.get('thread_probes')),flush=True)
        log=adb('logcat','-d','-v','time','-b','main,system,crash')
        keep=[l for l in log.splitlines() if re.search(r'Camera|CXCP|Surface|MediaCodec|Recorder|lowmemory|lmkd|Killing|died|ANR|qemu|gralloc|AndroidRuntime',l)]
        for l in keep[-260:]: print('S04L',l[:260],flush=True)
