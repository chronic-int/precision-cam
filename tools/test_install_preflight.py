import unittest
from apk_install_preflight import evaluate, PACKAGE

class InstallPreflightTest(unittest.TestCase):
    def setUp(self):
        self.apk = dict(application_id=PACKAGE, certificate_sha256='a' * 64, version_code=7, min_sdk=23)
    def test_matching_certificate_and_retained_media_allow_only_owner_install(self):
        result = evaluate(self.apk, self.apk, 'PRESENT', 29)
        self.assertEqual(result['status'], 'READY_FOR_OWNER_INSTALL')
        self.assertFalse(result['installation_performed'])
        self.assertFalse(result['data_modified'])
    def test_signature_mismatch_blocks_even_with_no_retained_media(self):
        self.assertIn('SIGNING_MISMATCH_OWNER_DECISION_REQUIRED', evaluate(self.apk, self.apk | dict(certificate_sha256='b' * 64), 'NONE')['blockers'])
    def test_unknown_retention_downgrade_and_normal_package_block(self):
        self.assertEqual(evaluate(self.apk, self.apk, 'UNKNOWN')['status'], 'BLOCKED')
        self.assertIn('VERSION_DOWNGRADE', evaluate(self.apk, self.apk | dict(version_code=8), 'NONE')['blockers'])
        self.assertEqual(evaluate(self.apk | dict(application_id='com.precisioncam.app'), None, 'NONE')['status'], 'BLOCKED')
    def test_absent_lab_does_not_target_normal_app_and_api_still_applies(self):
        self.assertEqual(evaluate(self.apk, None, 'NONE', 29)['status'], 'READY_FOR_OWNER_INSTALL')
        self.assertIn('UNSUPPORTED_ANDROID_API', evaluate(self.apk, None, 'NONE', 22)['blockers'])
    def test_p23_coexistence_requires_explicit_identity_and_preserves_signature_gate(self):
        package = 'com.precisioncam.app.lab.p23'
        apk = self.apk | dict(application_id=package)
        self.assertEqual(evaluate(apk, None, 'NONE', 36)['status'], 'BLOCKED')
        self.assertEqual(evaluate(apk, None, 'NONE', 36, package)['status'], 'READY_FOR_OWNER_INSTALL')
        old = apk | dict(certificate_sha256='b' * 64)
        self.assertIn('SIGNING_MISMATCH_OWNER_DECISION_REQUIRED', evaluate(apk, old, 'PRESENT', 36, package)['blockers'])
        self.assertEqual(evaluate(self.apk, None, 'NONE', 36, 'com.precisioncam.app')['status'], 'BLOCKED')
