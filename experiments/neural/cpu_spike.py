"""Isolated host CPU inference. Never imported by Android or a production photo path."""
from dataclasses import dataclass, field
from pathlib import Path
import hashlib
import json
import time
from typing import Callable

import numpy as np
from ai_edge_litert.interpreter import Interpreter, OpResolverType
from control_models import TILE, build_model

MANIFEST = json.loads(Path(__file__).with_name('model_manifest.json').read_text())
TENSOR_BYTES = ((TILE + 2) ** 2 + TILE ** 2) * 3 * 4
RUNTIME_RESERVE = 32 * 1024 * 1024  # Policy reserve, NOT a measured native peak.
MAX_TEST_PIXELS = 262144


@dataclass
class Result:
    pixels: np.ndarray = field(repr=False)
    status: str = 'BASELINE'
    reason: str | None = None
    metrics: dict = field(default_factory=dict)


def registered_model(name: str) -> tuple[bytes, str]:
    item = MANIFEST['models'][name]
    data = build_model(item['strength'])
    if len(data) != item['bytes'] or hashlib.sha256(data).hexdigest() != item['sha256']:
        raise ValueError('Control generator/manifest mismatch')
    return data, item['sha256']


def reference(image: np.ndarray, strength: float) -> np.ndarray:
    """Independent NumPy expression; no LiteRT execution, no learned ground truth."""
    padded = np.pad(image, ((1, 1), (1, 1), (0, 0)), mode='edge')
    result = np.zeros_like(image)
    coefficients = np.outer([1, 2, 1], [1, 2, 1]).astype(np.float32) / 16
    coefficients *= strength
    coefficients[1, 1] += 1 - strength
    height, width, _ = image.shape
    for y in range(3):
        for x in range(3):
            result += padded[y:y + height, x:x + width] * coefficients[y, x]
    return result


def run_control(image: np.ndarray, model: bytes, expected_hash: str, *,
                memory_budget: int = 64 * 1024 * 1024, deadline_ms: int = 5000,
                cancelled: Callable[[], bool] = lambda: False,
                clock: Callable[[], int] = time.monotonic_ns,
                factory=Interpreter) -> Result:
    """Cooperative deadline at tile boundaries. A native invoke cannot be preempted here.
    Failure always returns the exact original object; no partial derived output escapes.
    The full output is bounded to small TEST images. Large-image spooling is not implemented.
    """
    started = clock()
    if cancelled():
        return Result(image, reason='CANCELLED')
    if deadline_ms <= 0:
        return Result(image, reason='DEADLINE')
    if hashlib.sha256(model).hexdigest() != expected_hash or expected_hash not in {m['sha256'] for m in MANIFEST['models'].values()}:
        return Result(image, reason='MODEL_INTEGRITY')
    if not isinstance(image, np.ndarray) or image.dtype != np.float32 or image.ndim != 3 or image.shape[2] != 3 or min(image.shape[:2]) < 1:
        return Result(image, reason='INPUT_FORMAT')
    if image.shape[0] * image.shape[1] > MAX_TEST_PIXELS:
        return Result(image, reason='TEST_SIZE_LIMIT')
    required = image.nbytes * 3 + TENSOR_BYTES + len(model) + RUNTIME_RESERVE
    if required > memory_budget:
        return Result(image, reason='MEMORY')
    if not np.isfinite(image).all() or image.min() < 0 or image.max() > 1:
        return Result(image, reason='PIXEL_RANGE')
    deadline = started + deadline_ms * 1_000_000
    try:
        interpreter = factory(model_content=model, num_threads=1,
                              experimental_op_resolver_type=OpResolverType.BUILTIN_REF)
        interpreter.allocate_tensors()
        input_id = interpreter.get_input_details()[0]['index']
        output_id = interpreter.get_output_details()[0]['index']
        setup_ms = (clock() - started) / 1_000_000
        output = np.empty_like(image)
        height, width, _ = image.shape
        timings = []
        for y in range(0, height, TILE):
            for x in range(0, width, TILE):
                if cancelled():
                    return Result(image, reason='CANCELLED')
                if clock() >= deadline:
                    return Result(image, reason='DEADLINE')
                # Only a tile plus its 1-pixel halo; global edges are replicated.
                yy = np.clip(np.arange(y - 1, y + TILE + 1), 0, height - 1)
                xx = np.clip(np.arange(x - 1, x + TILE + 1), 0, width - 1)
                tile = image[yy[:, None], xx[None, :]][None, ...]
                interpreter.set_tensor(input_id, tile)
                invoke_start = clock()
                interpreter.invoke()
                timings.append((clock() - invoke_start) / 1_000_000)
                if cancelled():
                    return Result(image, reason='CANCELLED')
                if clock() >= deadline:
                    return Result(image, reason='DEADLINE')
                inferred = interpreter.get_tensor(output_id)[0]
                if not np.isfinite(inferred).all() or inferred.min() < -1e-6 or inferred.max() > 1 + 1e-6:
                    return Result(image, reason='OUTPUT_RANGE')
                rows, cols = min(TILE, height - y), min(TILE, width - x)
                output[y:y + rows, x:x + cols] = inferred[:rows, :cols]
        return Result(output, status='COMPLETED_CONTROL', metrics={
            'backend': 'LiteRT Interpreter CPU BUILTIN_REF, one thread', 'tiles': len(timings),
            'setup_ms': setup_ms, 'invoke_ms': timings, 'total_ms': (clock() - started) / 1_000_000,
            'input_output_tensor_bytes': TENSOR_BYTES, 'policy_required_bytes': required,
            'runtime_reserve_is_measurement': False, 'trained_enhancement': False})
    except (RuntimeError, ValueError, MemoryError):
        return Result(image, reason='ENGINE_FAILURE')


def registered_psnr(truth: np.ndarray, output: np.ndarray) -> float | None:
    if truth.shape != output.shape:
        raise ValueError('Ground truth must be registered with identical dimensions')
    mse = float(np.mean((truth.astype(np.float64) - output) ** 2))
    return None if mse == 0 else float(-10 * np.log10(mse))
