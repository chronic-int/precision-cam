"""Binary/identity security gates for the separately installable P1.12 experiments."""
import hashlib
import json
from pathlib import Path
import re
import tempfile
import unittest
import zipfile
from apk_bundle import manifest_policy, payload_policy
from test_apk_bundle import BADGING


class LaboratoryPolicyTest(unittest.TestCase):
    def test_only_the_version_check_and_the_wanted_update_touch_the_network(self):
        source = Path(__file__).resolve().parents[1]
        network = re.compile(r"java\.net\.|HttpURLConnection|HttpsURLConnection|okhttp|openConnection|DownloadManager|WebView|Socket\(")
        users = [p for root in ("app/src/main", "core/contracts/src/main") for p in (source / root).rglob("*.kt") if network.search(p.read_text("utf-8"))]
        texts = {p.name: p.read_text("utf-8") for p in users}
        self.assertEqual({"UpdateCheck.kt", "UpdateInstall.kt"}, set(texts))
        self.assertEqual({"https://chronic-int.github.io/precision-cam/"}, set(re.findall(r"https?://[^\"\s]*", "".join(texts.values()))))
        for name, text in texts.items():
            for sender in ("doOutput", "connection.outputStream", "requestMethod", "Build.MODEL", "ANDROID_ID", "Cookie"):
                self.assertNotIn(sender, text, name)
        # One address in each, below the project's site, and an update is fetched only from the button in the settings.
        self.assertEqual(["URL(address)", "URL(UpdateCheck.SITE + "], re.findall(r"\bURL\((?:address\)|UpdateCheck\.SITE \+ |[^)]*)", texts["UpdateCheck.kt"] + texts["UpdateInstall.kt"]))
        starts = {p.name for p in (source / "app/src/main").rglob("*.kt") if "UpdateInstall.start(" in p.read_text("utf-8")}
        self.assertEqual({"SettingsPage.kt"}, starts)

    def test_p2_video_audio_permission_is_explicit_and_does_not_relax_p1_or_network_policy(self):
        camera = self.camera().replace("versionCode='5'", "versionCode='6'").replace('0.1.12-p1', '0.2.1-p2')
        audio = camera + "uses-permission: name='android.permission.RECORD_AUDIO'\n"
        self.assertIn('android.permission.RECORD_AUDIO', manifest_policy(audio, '', 'lab', 'p2')['permissions'])
        with self.assertRaises(ValueError): manifest_policy(audio, '', 'lab', 'p1')
        # The camera reads the number of the newest version from the project's site, and fetches that version when its owner says so.
        manifest_policy(audio + "uses-permission: name='android.permission.INTERNET'\n", '', 'lab', 'p2')
        # A photo says where it was taken only when its owner turns that on, and only while the camera is on the screen: never in the background.
        manifest_policy(audio + "".join(f"uses-permission: name='android.permission.{name}'\n" for name in ('ACCESS_COARSE_LOCATION', 'ACCESS_FINE_LOCATION')), '', 'lab', 'p2')
        # Photos and videos of the whole phone are read only when the owner turns that on. The files' places stay hidden, and full access to files is never asked for.
        whole = audio + "".join(f"uses-permission: name='android.permission.{name}'\n" for name in ('READ_MEDIA_IMAGES', 'READ_MEDIA_VIDEO', 'READ_MEDIA_VISUAL_USER_SELECTED'))
        legacy = "uses-permission: name='android.permission.READ_EXTERNAL_STORAGE' maxSdkVersion='32'\n"; manifest_policy(whole + legacy, 'android.permission.READ_EXTERNAL_STORAGE', 'lab', 'p2')
        for loose in (legacy.replace(" maxSdkVersion='32'", ''), legacy.replace('32', '36'), legacy + legacy.replace(" maxSdkVersion='32'", '')):
            with self.subTest(loose=loose), self.assertRaises(ValueError): manifest_policy(whole + loose, 'android.permission.READ_EXTERNAL_STORAGE', 'lab', 'p2')
        with self.assertRaises(ValueError): manifest_policy(self.camera() + "uses-permission: name='android.permission.READ_MEDIA_VIDEO'\n", '', 'lab', 'p1')
        for permission in ['ACCESS_NETWORK_STATE','ACCESS_BACKGROUND_LOCATION','ACCESS_MEDIA_LOCATION','MANAGE_EXTERNAL_STORAGE','READ_MEDIA_AUDIO','FOREGROUND_SERVICE_MICROPHONE']:
            with self.subTest(permission=permission), self.assertRaises(ValueError):
                manifest_policy(audio + f"uses-permission: name='android.permission.{permission}'\n", '', 'lab', 'p2')
        for old,new in [("versionCode='6'", "versionCode='5'"), ('0.2.1-p2', '0.1.12-p1'), ("minSdkVersion:'23'", "minSdkVersion:'24'")]:
            with self.subTest(change=new), self.assertRaises(ValueError): manifest_policy(audio.replace(old,new), '', 'lab', 'p2')
        with self.assertRaises(ValueError): manifest_policy(self.neural() + "uses-permission: name='android.permission.RECORD_AUDIO'\n", '', 'neuralLab', 'p2')

    def camera(self):
        return BADGING.replace('com.precisioncam.app', 'com.precisioncam.app.lab').replace("versionCode='1'", "versionCode='5'").replace('0.0.1-p0-dev', '0.1.12-p1-lab-dev').replace('Precision Cam', 'Precision Cam Lab') + "uses-permission: name='android.permission.CAMERA'\n"

    def neural(self):
        return BADGING.replace('com.precisioncam.app', 'com.precisioncam.neurallab').replace('0.0.1-p0-dev', '0.1.12-cpu-lab-dev').replace('Precision Cam', 'Precision CPU Control Lab').replace("minSdkVersion:'23'", "minSdkVersion:'24'")

    def test_camera_lab_cannot_replace_the_base_package_or_raise_its_api(self):
        text = self.camera(); metadata = manifest_policy(text, '', 'lab', 'p1')
        self.assertEqual('com.precisioncam.app.lab', metadata['application_id'])
        self.assertEqual(23, metadata['min_sdk'])
        for old, new in [('com.precisioncam.app.lab', 'com.precisioncam.app'), ("minSdkVersion:'23'", "minSdkVersion:'24'"), ('Precision Cam Lab', 'Precision Cam')]:
            with self.assertRaises(ValueError): manifest_policy(text.replace(old,new),'','lab','p1')
        with self.assertRaises(ValueError): manifest_policy(text, '', 'debug', 'p1')
        with self.assertRaises(ValueError): manifest_policy(text, '', 'lab', 'p0')

    def test_neural_apk_is_explicitly_api24_separate_and_permission_free(self):
        text = self.neural(); metadata = manifest_policy(text, '', 'neuralLab', 'p1')
        self.assertEqual('com.precisioncam.neurallab', metadata['application_id']); self.assertEqual(24, metadata['min_sdk'])
        for permission in ['INTERNET','CAMERA','READ_MEDIA_IMAGES','FOREGROUND_SERVICE','FOREGROUND_SERVICE_DATA_SYNC','WRITE_EXTERNAL_STORAGE']:
            with self.assertRaises(ValueError): manifest_policy(text+f"uses-permission: name='android.permission.{permission}'\n",'','neuralLab','p1')
        with self.assertRaises(ValueError): manifest_policy(text.replace("minSdkVersion:'24'", "minSdkVersion:'23'"),'','neuralLab','p1')

    def test_camera_binary_gate_catches_hidden_models_and_runtime_classes(self):
        with tempfile.TemporaryDirectory() as temp:
            p=Path(temp)/'test.apk'
            for name, data in [('assets/secret.tflite',b'x'),('lib/x86_64/libLiteRt.so',b'x'),('classes.dex',b'Lcom/google/ai/edge/litert/CompiledModel;')]:
                with zipfile.ZipFile(p,'w') as archive: archive.writestr(name,data)
                for kind in ['debug','lab','internalTesting']:
                    with self.assertRaises(ValueError): payload_policy(p,kind)

    def test_only_the_authored_control_assets_can_enter_the_neural_apk(self):
        root=Path(__file__).resolve().parents[1]; assets=root/'lab/neural/src/main/assets/controls'
        manifest=json.loads((root/'experiments/neural/model_manifest.json').read_text(encoding='utf-8'))
        for name,spec in manifest['models'].items():
            data=(assets/(name+'.tflite')).read_bytes()
            self.assertEqual(spec['bytes'],len(data));self.assertEqual(spec['sha256'],hashlib.sha256(data).hexdigest())
        with tempfile.TemporaryDirectory() as temp:
            apk=Path(temp)/'test.apk'
            def write(extra=None):
                with zipfile.ZipFile(apk,'w') as z:
                    for file in assets.iterdir():z.writestr('assets/controls/'+file.name,file.read_bytes())
                    z.writestr('classes.dex',b'Lcom/google/ai/edge/litert/CompiledModel;');z.writestr('lib/x86_64/libLiteRt.so',b'fixture')
                    if extra:z.writestr(*extra)
            write();self.assertTrue(payload_policy(apk,'neuralLab')['inference_runtime_present'])
            for extra in [('assets/unreviewed.onnx',b'x'),('lib/x86_64/libgpu_delegate.so',b'x')]:
                write(extra)
                with self.assertRaises(ValueError):payload_policy(apk,'neuralLab')
