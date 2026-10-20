"""Host-only measurements. No camera images are read; no enhancement is qualified."""
import argparse
import ctypes
import importlib.metadata
import json
import os
from pathlib import Path
import platform
import statistics
import subprocess
import numpy as np
from cpu_spike import registered_model, run_control, reference, registered_psnr


def process_peak_bytes():
    if os.name == 'nt':
        class Counters(ctypes.Structure):
            _fields_ = [('cb', ctypes.c_ulong), ('PageFaultCount', ctypes.c_ulong)] + [(name, ctypes.c_size_t) for name in (
                'PeakWorkingSetSize', 'WorkingSetSize', 'QuotaPeakPagedPoolUsage', 'QuotaPagedPoolUsage',
                'QuotaPeakNonPagedPoolUsage', 'QuotaNonPagedPoolUsage', 'PagefileUsage', 'PeakPagefileUsage')]
        counters = Counters(); counters.cb = ctypes.sizeof(counters)
        handle = ctypes.windll.kernel32.GetCurrentProcess
        handle.restype = ctypes.c_void_p
        function = ctypes.windll.psapi.GetProcessMemoryInfo
        function.argtypes = [ctypes.c_void_p, ctypes.POINTER(Counters), ctypes.c_ulong]
        if not function(handle(), ctypes.byref(counters), counters.cb):
            raise OSError('Process counter unavailable')
        return counters.PeakWorkingSetSize
    import resource
    return resource.getrusage(resource.RUSAGE_SELF).ru_maxrss * (1 if platform.system() == 'Darwin' else 1024)


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument('--output', type=Path, required=True)
    args = parser.parse_args()
    manifest = json.loads(Path(__file__).with_name('model_manifest.json').read_text())
    source = subprocess.check_output(['git', 'rev-parse', 'HEAD'], text=True).strip()
    dirty = bool(subprocess.check_output(['git', 'status', '--porcelain'], text=True).strip())
    image = np.random.default_rng(11011).random((192, 256, 3), dtype=np.float32)
    observations = []
    for name, item in manifest['models'].items():
        model, digest = registered_model(name)
        # Warm imports/allocator once; every measured run still initializes its interpreter.
        assert run_control(image, model, digest).status == 'COMPLETED_CONTROL'
        results = [run_control(image, model, digest) for _ in range(10)]
        assert all(r.status == 'COMPLETED_CONTROL' for r in results)
        error = max(float(np.max(np.abs(r.pixels - reference(image, item['strength'])))) for r in results)
        observations.append({'model': name, 'sha256': digest, 'model_bytes': len(model),
            'input_dimensions': '256x192 RGB float32', 'source': 'seeded self-authored synthetic fixture',
            'max_absolute_error_against_numpy': error, 'samples': [r.metrics for r in results],
            'median_total_ms': statistics.median(r.metrics['total_ms'] for r in results)})
    truth = np.full((64, 64, 3), 0.5, dtype=np.float32)
    noise = np.clip(truth + np.random.default_rng(42).normal(0, 0.03, truth.shape), 0, 1).astype(np.float32)
    blur, digest = registered_model('blur_control')
    denoised = run_control(noise, blur, digest).pixels
    checker = np.repeat((np.indices((64, 64)).sum(axis=0) % 2)[..., None], 3, axis=2).astype(np.float32)
    blurred = run_control(checker, blur, digest).pixels
    result = {'schema': 1, 'source_commit': source, 'source_dirty': dirty,
        'platform_category': platform.system() + '-' + platform.machine(), 'python': platform.python_version(),
        'versions': {name: importlib.metadata.version(name) for name in ('ai-edge-litert', 'numpy', 'flatbuffers')},
        'scope': 'host CPU reference controls; NOT Android, thermal, NPU, trained model or camera qualification',
        'observations': observations,
        'registered_synthetic_flat_noise': {'noisy_psnr_db': registered_psnr(truth, noise), 'blur_psnr_db': registered_psnr(truth, denoised)},
        'registered_checkerboard': {'max_pixel_change': float(np.max(np.abs(checker - blurred))),
            'texture_integrity_gate': 'FAIL for blur control; do not promote as enhancement'},
        'process_lifetime_peak_rss_bytes': process_peak_bytes(),
        'peak_rss_scope': 'entire host process including Python/imports/fixtures; NOT per-recipe Android native peak',
        'physical_device': 'NOT RUN', 'gpu': 'NOT RUN', 'npu': 'NOT RUN', 'production_qualified': False}
    args.output.parent.mkdir(parents=True, exist_ok=True)
    args.output.write_text(json.dumps(result, indent=2, allow_nan=False) + '\n', encoding='utf-8')
    print(json.dumps({'output': str(args.output), 'source_commit': source, 'source_dirty': dirty,
        'max_reference_error': max(o['max_absolute_error_against_numpy'] for o in observations)}))


if __name__ == '__main__':
    main()
