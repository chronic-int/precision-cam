import json
import unittest
from run_android_laboratories import observations

class CapabilityDiagnosticsTest(unittest.TestCase):
    def test_oem_diagnostics_are_typed_and_cannot_include_identifiers(self):
        value = dict(oem=dict(BOKEH='UNSUPPORTED', NIGHT='UNSUPPORTED', HDR='UNSUPPORTED'), manual_exposure_advertised=False, raw_size_count=0)
        self.assertEqual(observations(json.dumps(value)), [value])
        for changed in [value | dict(serial='private'), value | dict(oem=value['oem'] | dict(fingerprint='private')),
                        value | dict(oem=dict(BOKEH='private', NIGHT='UNSUPPORTED', HDR='UNSUPPORTED')), value | dict(raw_size_count=-1)]:
            with self.assertRaises(ValueError): observations(json.dumps(changed))
    def test_missing_native_timing_is_unknown_and_never_a_fabricated_zero(self):
        value = dict(test='silent_publish_decode', duration_ms=10, start_callback_ms=None, stop_finalize_ms=1.25)
        self.assertIsNone(observations(json.dumps(value))[0]['start_callback_ms'])
