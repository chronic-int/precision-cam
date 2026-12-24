"""Fail-closed artifact policy tests. No device or signing credentials used."""

import unittest
from types import SimpleNamespace
from unittest.mock import patch

from apk_bundle import manifest_policy, prepare, signature_policy, source_context

BADGING = """package: name='com.precisioncam.app' versionCode='1' versionName='0.0.1-p0-dev'
minSdkVersion:'23'
targetSdkVersion:'37'
uses-permission: name='com.precisioncam.app.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION'
application-label:'Precision Cam'
application-debuggable
native-code: 'arm64-v8a' 'armeabi-v7a' 'x86' 'x86_64'
"""
SIGNING = """Verified using v1 scheme (JAR signing): true
Verified using v2 scheme (APK Signature Scheme v2): true
Signer #1 certificate SHA-256 digest: """ + "ab" * 32 + "\n"


class ApkPolicyTest(unittest.TestCase):
    def test_localized_label_cannot_hide_the_coexistence_laboratory(self):
        text = BADGING.replace('com.precisioncam.app', 'com.precisioncam.app.lab.p23').replace("versionCode='1'", "versionCode='8'").replace('0.0.1-p0-dev', '0.2.3-p2-lab-p23-dev').replace('Precision Cam', 'Precision Cam P2.3 Lab') + "uses-permission: name='android.permission.CAMERA'\n"
        self.assertTrue(manifest_policy(text + "application-label-pt-PT:'Precision Cam P2.3 Lab'\n", '', 'labP23', 'p2')['localized_labels_verified'])
        with self.assertRaises(ValueError):
            manifest_policy(text + "application-label-pt-PT:'Precision Cam'\n", '', 'labP23', 'p2')

    def test_coexistence_manifest_identity_and_labelling_are_explicit(self):
        text = BADGING.replace('com.precisioncam.app', 'com.precisioncam.app.lab.p23').replace("versionCode='1'", "versionCode='8'").replace('0.0.1-p0-dev', '0.2.3-p2-lab-p23-dev').replace('Precision Cam', 'Precision Cam P2.3 Lab') + "uses-permission: name='android.permission.CAMERA'\n"
        self.assertEqual(manifest_policy(text, '', 'labP23', 'p2')['application_id'], 'com.precisioncam.app.lab.p23')
        for changed in [text.replace('.lab.p23', '.lab'), text.replace('P2.3 Lab', 'Lab')]:
            with self.assertRaises(ValueError): manifest_policy(changed, '', 'labP23', 'p2')
        with self.assertRaises(ValueError): manifest_policy(text, '', 'labP23', 'p1')

    def p1_badging(self):
        return BADGING.replace("versionCode='1'", "versionCode='2'").replace("0.0.1-p0", "0.1.0-p1") + "uses-permission: name='android.permission.CAMERA'\n"

    def test_p1_requires_camera_permission(self):
        text = self.p1_badging()
        self.assertIn("android.permission.CAMERA", manifest_policy(text, "", "debug", "p1")["permissions"])
        with self.assertRaises(ValueError):
            manifest_policy(text.replace("uses-permission: name='android.permission.CAMERA'\n", ""), "", "debug", "p1")

    def test_p1_legacy_write_permission_is_bounded_to_api28(self):
        text = self.p1_badging() + "uses-permission: name='android.permission.WRITE_EXTERNAL_STORAGE' maxSdkVersion='28'\n"
        manifest_policy(text, "", "debug", "p1")
        for changed in [text.replace(" maxSdkVersion='28'", ""), text.replace("maxSdkVersion='28'", "maxSdkVersion='29'")]:
            with self.assertRaises(ValueError):
                manifest_policy(changed, "", "debug", "p1")

    def test_p1_still_rejects_unnecessary_permissions(self):
        for name in ["INTERNET", "RECORD_AUDIO", "ACCESS_FINE_LOCATION", "READ_MEDIA_IMAGES", "READ_EXTERNAL_STORAGE"]:
            with self.subTest(permission=name), self.assertRaises(ValueError):
                manifest_policy(self.p1_badging() + f"uses-permission: name='android.permission.{name}'\n", "", "debug", "p1")

    def test_p1_cannot_be_misattributed_to_a_p0_version(self):
        for text in [self.p1_badging().replace("0.1.0-p1", "0.0.1-p0"), self.p1_badging().replace("versionCode='2'", "versionCode='1'")]:
            with self.assertRaises(ValueError):
                manifest_policy(text, "", "debug", "p1")

    def test_unknown_phase_fails_closed(self):
        with self.assertRaises(ValueError):
            manifest_policy(self.p1_badging(), "", "debug", "unreviewed")

    def test_p1_bounded_android_implied_legacy_read_is_recorded(self):
        text = self.p1_badging() + "uses-permission: name='android.permission.WRITE_EXTERNAL_STORAGE' maxSdkVersion='28'\nuses-permission: name='android.permission.READ_EXTERNAL_STORAGE' maxSdkVersion='28'\nuses-implied-permission: name='android.permission.READ_EXTERNAL_STORAGE' maxSdkVersion='28' reason='requested WRITE_EXTERNAL_STORAGE'\n"
        self.assertIn("android.permission.READ_EXTERNAL_STORAGE", manifest_policy(text, "", "debug", "p1")["permissions"])
        with self.assertRaises(ValueError):
            manifest_policy(text, "android.permission.READ_EXTERNAL_STORAGE", "debug", "p1")
        with self.assertRaises(ValueError):
            manifest_policy(text.replace("uses-permission: name='android.permission.WRITE_EXTERNAL_STORAGE' maxSdkVersion='28'\n", ""), "", "debug", "p1")

    def test_p1_explicit_or_unbounded_legacy_read_is_rejected(self):
        for line in ["uses-permission: name='android.permission.READ_EXTERNAL_STORAGE'", "uses-permission: name='android.permission.READ_EXTERNAL_STORAGE' maxSdkVersion='28'"]:
            with self.subTest(line=line), self.assertRaises(ValueError):
                manifest_policy(self.p1_badging() + line + "\n", "", "debug", "p1")

    def test_p1_network_state_permission_is_rejected(self):
        with self.assertRaises(ValueError):
            manifest_policy(self.p1_badging() + "uses-permission: name='android.permission.ACCESS_NETWORK_STATE'\n", "", "debug", "p1")

    def test_p1_internal_candidate_needs_an_allocated_later_code(self):
        text = self.p1_badging().replace("-dev", "-internal").replace("label:'Precision Cam'", "label:'Precision Cam Internal Preview'").replace("application-debuggable\n", "")
        with self.assertRaises(ValueError):
            manifest_policy(text, "", "internalTesting", "p1")
        manifest_policy(text.replace("versionCode='2'", "versionCode='6'"), "", "internalTesting", "p1")
        with self.assertRaises(ValueError):
            manifest_policy(text.replace("versionCode='2'", "versionCode='5'"), "", "internalTesting", "p1")
        with self.assertRaises(ValueError):
            manifest_policy(text.replace("versionCode='2'", "versionCode='4'"), "", "internalTesting", "p1")
        with self.assertRaises(ValueError):
            manifest_policy(text.replace("versionCode='2'", "versionCode='3'"), "", "internalTesting", "p1")

    def test_debug_manifest_reports_identity_and_internal_permission(self):
        result = manifest_policy(BADGING, "", "debug")
        self.assertEqual(result["version_code"], 1)
        self.assertEqual(len(result["permissions"]), 1)
        self.assertEqual(result["native_abis"], ["arm64-v8a", "armeabi-v7a", "x86", "x86_64"])

    def test_wrong_identity_sdk_label_and_version_are_rejected(self):
        for old, new in [("com.precisioncam.app'", "com.other.app'"), ("minSdkVersion:'23'", "minSdkVersion:'24'"),
                         ("targetSdkVersion:'37'", "targetSdkVersion:'38'"), ("versionCode='1'", "versionCode='0'"),
                         ("0.0.1-p0-dev", "0.0.1"), ("label:'Precision Cam'", "label:'Precision Cam Dev Preview'")]:
            with self.subTest(change=new), self.assertRaises(ValueError):
                manifest_policy(BADGING.replace(old, new), "", "debug")

    def test_camera_network_and_new_permission_types_are_rejected(self):
        for permission in ["uses-permission", "uses-permission-sdk-23"]:
            for name in ["android.permission.CAMERA", "android.permission.INTERNET", "android.permission.RECORD_AUDIO"]:
                with self.subTest(permission=permission, name=name), self.assertRaises(ValueError):
                    manifest_policy(BADGING + f"{permission}: name='{name}'\n", "", "debug")

    def test_android_studio_test_only_apk_is_rejected(self):
        with self.assertRaises(ValueError):
            manifest_policy(BADGING, ":testOnly(0x01010272)=true", "debug")

    def test_debug_flag_is_required_only_for_debug(self):
        with self.assertRaises(ValueError):
            manifest_policy(BADGING.replace("application-debuggable\n", ""), "", "debug")
        with self.assertRaises(ValueError):
            manifest_policy(BADGING, "", "internalTesting")

    def test_controlled_manifest_is_separate_non_debuggable_preview(self):
        internal = BADGING.replace("-dev", "-internal").replace("label:'Precision Cam'", "label:'Precision Cam Internal Preview'")
        internal = internal.replace("versionCode='1'", "versionCode='2'").replace("application-debuggable\n", "")
        self.assertFalse(manifest_policy(internal, "", "internalTesting")["debuggable"])
        with self.assertRaises(ValueError):
            manifest_policy(internal.replace("versionCode='2'", "versionCode='1'"), "", "internalTesting")

    def test_owner_fingerprint_pin_accepts_colon_separated_hex(self):
        signature_policy(SIGNING, ":".join(["AB"] * 32))

    def test_wrong_or_incomplete_fingerprint_is_rejected(self):
        for value in ["cd" * 32, "ab12"]:
            with self.subTest(value=value), self.assertRaises(ValueError):
                signature_policy(SIGNING, value)

    def test_missing_or_multiple_signers_are_rejected(self):
        for value in ["", SIGNING + "Signer #2 certificate SHA-256 digest: " + "cd" * 32 + "\n"]:
            with self.assertRaises(ValueError):
                signature_policy(value)

    def test_api23_and_whole_apk_signatures_are_required(self):
        for scheme in ["v1", "v2"]:
            with self.subTest(scheme=scheme), self.assertRaises(ValueError):
                signature_policy(SIGNING.replace(f"Verified using {scheme} scheme", "Unavailable scheme"))

    def test_dirty_source_requires_explicit_local_experiment(self):
        with patch("apk_bundle.run", side_effect=[("a" * 40, ""), (" M app/build.gradle.kts", "")]):
            with self.assertRaises(ValueError):
                source_context("a" * 40, False)
        with patch("apk_bundle.run", side_effect=[("a" * 40, ""), (" M app/build.gradle.kts", "")]):
            self.assertTrue(source_context("a" * 40, True)["source_dirty"])

    def test_a_different_commit_cannot_be_attributed_to_head(self):
        with patch("apk_bundle.run", return_value=("b" * 40, "")):
            with self.assertRaises(ValueError):
                source_context("a" * 40, False)

    def test_controlled_signing_without_owner_pin_is_blocked_before_output(self):
        args = SimpleNamespace(commit="a" * 40, allow_dirty=False,
                               variant="internalTesting", expected_certificate_sha256=None)
        with patch("apk_bundle.source_context", return_value={}), self.assertRaisesRegex(ValueError, "BLOCKED"):
            prepare(args)

    def test_controlled_channel_cannot_override_dirty_source(self):
        args = SimpleNamespace(commit="a" * 40, allow_dirty=True, variant="internalTesting")
        with patch("apk_bundle.source_context", return_value={}), self.assertRaisesRegex(ValueError, "clean committed"):
            prepare(args)


if __name__ == "__main__":
    unittest.main()
