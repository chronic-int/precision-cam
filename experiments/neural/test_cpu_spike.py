"""Self-authored synthetic controls; these tests do not qualify photographic enhancement."""
import unittest
import numpy as np
from cpu_spike import registered_model, run_control, reference, registered_psnr, TENSOR_BYTES


class CpuSpikeTest(unittest.TestCase):
    def setUp(self):
        self.image = np.random.default_rng(11011).random((45, 67, 3), dtype=np.float32)
        self.identity, self.identity_hash = registered_model('identity')
        self.blur, self.blur_hash = registered_model('blur_control')

    def test_cpu_inference_executes_and_matches_reference_across_partial_tiles(self):
        for model, digest, strength in [(self.identity, self.identity_hash, 0.0), (self.blur, self.blur_hash, 1.0)]:
            result = run_control(self.image, model, digest)
            self.assertEqual(result.status, 'COMPLETED_CONTROL')
            self.assertEqual(result.metrics['tiles'], 6)
            np.testing.assert_allclose(result.pixels, reference(self.image, strength), atol=2e-7, rtol=0)

    def test_identity_preserves_color_text_and_edges_without_jpeg_encoding(self):
        pattern = (np.indices((48, 64)).sum(axis=0) % 2).astype(np.float32)
        image = np.stack([pattern, 1 - pattern, pattern * 0.25], axis=2)
        result = run_control(image, self.identity, self.identity_hash)
        np.testing.assert_array_equal(image, result.pixels)
        self.assertIsNone(registered_psnr(image, result.pixels))

    def test_flat_noise_reduction_does_not_hide_texture_loss(self):
        truth = np.full((64, 64, 3), 0.5, dtype=np.float32)
        noisy = np.clip(truth + np.random.default_rng(42).normal(0, 0.03, truth.shape), 0, 1).astype(np.float32)
        filtered = run_control(noisy, self.blur, self.blur_hash)
        self.assertGreater(registered_psnr(truth, filtered.pixels), registered_psnr(truth, noisy))
        texture = np.repeat((np.indices((64, 64)).sum(axis=0) % 2)[..., None], 3, axis=2).astype(np.float32)
        blurred = run_control(texture, self.blur, self.blur_hash)
        self.assertGreater(float(np.max(np.abs(blurred.pixels - texture))), 0.4)
        # This control MUST fail a pixel-exact text/texture gate. No enhancement qualification.

    def test_positive_kernel_creates_no_overshoot_on_registered_step_edge(self):
        image = np.zeros((33, 65, 3), dtype=np.float32); image[:, 32:] = 1
        result = run_control(image, self.blur, self.blur_hash)
        self.assertGreaterEqual(result.pixels.min(), 0)
        self.assertLessEqual(result.pixels.max(), 1)
        self.assertTrue(np.all(np.diff(result.pixels[16, :, 0]) >= 0))

    def test_tampered_or_unknown_model_returns_original_before_runtime_creation(self):
        def forbidden(**kwargs):
            self.fail('Untrusted model reached runtime')
        result = run_control(self.image, self.blur + b'tampered', self.blur_hash, factory=forbidden)
        self.assertIs(result.pixels, self.image); self.assertEqual(result.reason, 'MODEL_INTEGRITY')
        self.assertEqual(run_control(self.image, self.identity, '0' * 64, factory=forbidden).reason, 'MODEL_INTEGRITY')

    def test_memory_and_deadline_do_not_return_partial_output(self):
        for kwargs, expected in [({'memory_budget': 1}, 'MEMORY'), ({'deadline_ms': 0}, 'DEADLINE')]:
            result = run_control(self.image, self.identity, self.identity_hash, **kwargs)
            self.assertIs(result.pixels, self.image); self.assertEqual(result.reason, expected)
        self.assertEqual(TENSOR_BYTES, 26160)

    def test_cancellation_after_invoke_discards_all_derived_pixels(self):
        calls = [0]
        def cancelled():
            calls[0] += 1
            return calls[0] >= 3
        result = run_control(self.image, self.blur, self.blur_hash, cancelled=cancelled)
        self.assertEqual(result.reason, 'CANCELLED'); self.assertIs(result.pixels, self.image)

    def test_deadline_after_invoke_discards_all_derived_pixels(self):
        ticks = [0]
        def clock():
            ticks[0] += 1_000_000
            return ticks[0]
        result = run_control(self.image, self.blur, self.blur_hash, deadline_ms=3, clock=clock)
        self.assertEqual(result.reason, 'DEADLINE'); self.assertIs(result.pixels, self.image)

    def test_engine_failure_and_invalid_pixels_are_typed_fallbacks(self):
        def broken(**kwargs):
            raise RuntimeError('simulated test failure; no logs exported')
        self.assertEqual(run_control(self.image, self.blur, self.blur_hash, factory=broken).reason, 'ENGINE_FAILURE')
        invalid = self.image.copy(); invalid[0, 0, 0] = np.nan
        self.assertEqual(run_control(invalid, self.blur, self.blur_hash).reason, 'PIXEL_RANGE')
        self.assertEqual(run_control(self.image.astype(np.float64), self.blur, self.blur_hash).reason, 'INPUT_FORMAT')

    def test_cpu_reference_repeatability_and_channel_isolation(self):
        first = run_control(self.image, self.blur, self.blur_hash)
        second = run_control(self.image, self.blur, self.blur_hash)
        np.testing.assert_array_equal(first.pixels, second.pixels)
        red = np.zeros_like(self.image); red[:, :, 0] = 0.75
        result = run_control(red, self.blur, self.blur_hash)
        np.testing.assert_array_equal(red, result.pixels)


if __name__ == '__main__':
    unittest.main()
