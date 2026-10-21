import tempfile
from pathlib import Path
import unittest
import zipfile
from apk_bundle import manifest_policy, payload_policy
from test_apk_bundle import BADGING

class DenoisePolicyTest(unittest.TestCase):
    def test_identity_api_and_permissions_cannot_be_confused_with_camera(self):
        badging = BADGING.replace('com.precisioncam.app', 'com.precisioncam.denoiselab').replace('0.0.1-p0-dev', '0.2.3-denoise-lab-dev').replace('Precision Cam Dev Preview', 'Precision Denoiser Lab').replace("minSdkVersion:'23'", "minSdkVersion:'24'")
        self.assertEqual(manifest_policy(badging, '', 'denoiseLab', 'p2')['min_sdk'], 24)
        for variant, phase in [('lab', 'p2'), ('neuralLab', 'p2'), ('denoiseLab', 'p1')]:
            with self.assertRaises(ValueError): manifest_policy(badging, '', variant, phase)
        for permission in ['INTERNET', 'CAMERA', 'RECORD_AUDIO', 'READ_MEDIA_IMAGES']:
            with self.assertRaises(ValueError): manifest_policy(badging + f"uses-permission: name='android.permission.{permission}'\n", '', 'denoiseLab', 'p2')
    def test_trained_model_reference_and_licence_are_hash_pinned_only_in_optional_lab(self):
        assets = Path('lab/denoise/src/main/assets/denoise')
        with tempfile.TemporaryDirectory() as temporary:
            apk = Path(temporary)/'lab.apk'
            def write(change=None):
                with zipfile.ZipFile(apk, 'w') as archive:
                    for path in assets.iterdir():
                        archive.writestr('assets/denoise/' + path.name, b'changed' if path.name == change else path.read_bytes())
                    archive.writestr('classes.dex', b'Lcom/google/ai/edge/litert/CompiledModel;')
                    archive.writestr('lib/x86_64/libLiteRt.so', b'fixture')
            write(); self.assertTrue(payload_policy(apk, 'denoiseLab')['inference_runtime_present'])
            for variant in ['lab', 'debug', 'neuralLab']:
                with self.assertRaises(ValueError): payload_policy(apk, variant)
            for name in ['dncnn.tflite', 'LICENSE-DNCNN.txt', 'input.bin', 'reference.bin', 'clean.bin']:
                write(name)
                with self.assertRaises(ValueError): payload_policy(apk, 'denoiseLab')
