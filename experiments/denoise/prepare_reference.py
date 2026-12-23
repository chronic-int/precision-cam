"""Reproduce a registered DnCNN CPU reference on authored, non-private chart data.

Optional host environment only: onnxruntime==1.27.0, numpy==2.5.4.
No pickle, training code, external delegate, camera input or user image is loaded.
The model publisher points to KAIR's MIT licence. Keep its copyright/notice.
"""
import argparse
import hashlib
import io
import json
from pathlib import Path
import time
import urllib.request
import zipfile
import numpy as np
import onnxruntime as ort

BASE = 'https://qaihub-public-assets.s3.us-west-2.amazonaws.com/qai-hub-models/models/dncnn/releases/v0.64.0/'
HASHES = {
    'dncnn.tflite': '59bc280342afd08357282232784d135c29a4ec64cd61b5172921e4d3d881d9fd',
    'dncnn.onnx': '8737c82a848de49a3bff3456e61d1acef6f10238be1dddbdaf65279abfb060ee',
    'dncnn.data': '025034640eec75077202afb8bc12d96a2ed406ae09fd8833503700031e096406',
}
LICENSE_URL = 'https://raw.githubusercontent.com/cszn/KAIR/8c753aee63972ddde041200ca93f4be40213db04/LICENSE'
LICENSE_HASH = '448e69b705d64f21bf8cb86562301e0edd99ac79026064ddd75af8242b067be5'

def digest(data): return hashlib.sha256(data).hexdigest()
def write_verified(path, data, expected=None):
    if expected is not None and digest(data) != expected: raise ValueError('Trusted asset hash mismatch')
    if path.exists() and path.read_bytes() != data: raise ValueError('Refusing to replace different generated/reference bytes')
    path.write_bytes(data)

def fetch(output):
    for kind, files in [('tflite', ['dncnn.tflite']), ('onnx', ['dncnn.onnx', 'dncnn.data'])]:
        if all((output / name).exists() and digest((output / name).read_bytes()) == HASHES[name] for name in files): continue
        with urllib.request.urlopen(BASE + 'dncnn-' + kind + '-float.zip', timeout=45) as source:
            payload = source.read(16 * 1024 * 1024 + 1)
        if len(payload) > 16 * 1024 * 1024: raise ValueError('Model download exceeds bound')
        with zipfile.ZipFile(io.BytesIO(payload)) as archive:
            for name in files:
                member = 'dncnn-' + kind + '-float/' + name
                if archive.getinfo(member).file_size > 4 * 1024 * 1024: raise ValueError('Model member exceeds bound')
                write_verified(output / name, archive.read(member), HASHES[name])
    with urllib.request.urlopen(LICENSE_URL, timeout=30) as source: licence = source.read(4097)
    write_verified(output / 'LICENSE-DNCNN.txt', licence, LICENSE_HASH)

def fixture():
    y, x = np.mgrid[:256, :256]
    clean = (0.2 + 0.6 * x / 255).astype(np.float32)
    clean[24:120, 24:120] = 0.5
    # Registered high-contrast fine texture and straight strokes, not a photograph.
    clean[144:240, 144:240] = np.where(((x[144:240, 144:240] // 2 + y[144:240, 144:240] // 2) % 2) == 0, 0.2, 0.8)
    for left in (24, 48, 72, 96):
        clean[160:224, left:left+3] = 0.2
        clean[160:163, left:left+18] = 0.2
        clean[190:193, left:left+16] = 0.2
    noise = np.random.Generator(np.random.PCG64(2223)).normal(0, 25/255, clean.shape)
    noisy = np.clip(clean + noise, 0, 1).astype(np.float32)
    return clean, noisy

def metrics(clean, noisy, inferred):
    def psnr(value): return float(-10 * np.log10(np.mean((value.astype(np.float64)-clean)**2)))
    patch = inferred[144:240, 144:240]
    truth = clean[144:240, 144:240]
    contrast = float((np.mean(patch[truth > .5])-np.mean(patch[truth < .5])) / .6)
    shift = float(abs(np.mean(inferred[24:120, 24:120]) - .5))
    return {'input_psnr_db': psnr(noisy), 'output_psnr_db': psnr(inferred), 'texture_contrast_ratio': contrast,
            'flat_patch_mean_shift': shift, 'scope': 'registered synthetic chart with known ground truth; not a universal quality score'}

def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--output', type=Path, required=True)
    parser.add_argument('--download-reviewed-models', action='store_true')
    args = parser.parse_args(); args.output.mkdir(parents=True, exist_ok=True)
    if args.download_reviewed_models: fetch(args.output)
    for name, expected in HASHES.items():
        if digest((args.output / name).read_bytes()) != expected: raise ValueError('Missing or mismatched model/reference weights')
    clean, noisy = fixture()
    options = ort.SessionOptions(); options.intra_op_num_threads = 1; options.inter_op_num_threads = 1
    started = time.perf_counter()
    session = ort.InferenceSession(str(args.output / 'dncnn.onnx'), sess_options=options, providers=['CPUExecutionProvider'])
    initialization_ms = (time.perf_counter()-started)*1000
    if session.get_inputs()[0].shape != [1, 1, 256, 256]: raise ValueError('Unexpected reference shape')
    started = time.perf_counter()
    inferred = session.run(None, {session.get_inputs()[0].name: noisy[None, None]})[0].reshape(256, 256)
    inference_ms = (time.perf_counter()-started)*1000
    if not np.isfinite(inferred).all(): raise ValueError('Nonfinite reference output')
    assets = {}
    for name, array in [('clean.bin', clean), ('input.bin', noisy), ('reference.bin', inferred)]:
        payload = array.astype('<f4').tobytes(order='C'); write_verified(args.output / name, payload)
        assets[name] = {'sha256': digest(payload), 'bytes': len(payload)}
    report = {'schema': 1, 'model': 'DnCNN grayscale sigma25', 'source_revision': 'c6e2756ee2c6efe050a3184497163a77c589768f',
              'release': '0.64.0', 'source': 'https://huggingface.co/qualcomm/DnCNN', 'model_hashes': HASHES,
              'license_url': LICENSE_URL, 'license_sha256': LICENSE_HASH,
              'reference_runtime': 'ONNX Runtime ' + ort.__version__ + ' CPU, one thread', 'numpy': np.__version__,
              'initialization_ms': initialization_ms, 'inference_ms': inference_ms,
              'input_layout_android': 'NHWC float32 [1,256,256,1], grayscale [0,1]', 'output': 'denoised image, not residual',
              'fixture': 'authored ramp, flat patch, 2px checker texture and strokes + seeded Gaussian noise; NOT camera evidence',
              'assets': assets, 'metrics': metrics(clean, noisy, inferred),
              'registered_android_tolerance': 0.0002, 'registered_chart_gates': {'psnr_gain_db_minimum': 0.5, 'texture_contrast_ratio_minimum': 0.85, 'flat_patch_mean_shift_maximum': 0.02},
              'tiling': '256px laboratory only; proposed17px halo/222px interior needs boundary and stitching validation before larger imagery',
              'peak_memory': 'NOT MEASURED; two64-channel float32 activations alone32MiB; runtime may require substantially more',
              'photographic_qualification': False, 'camera_pipeline_enabled': False}
    (args.output / 'reference-manifest.json').write_text(json.dumps(report, indent=2)+'\n', encoding='utf-8')
    print(json.dumps(report, indent=2))

if __name__ == '__main__': main()
