import unittest
from run_advanced_camera_lab import controlled_observation
class AdvancedCameraPrivacyTest(unittest.TestCase):
    def test_allowed_control_measurements_have_no_capture_timestamp_or_camera_identifier(self):
        item=dict(kind='MANUAL',camera_ordinal=0,status='ADJUSTED',requested_iso=100,observed_iso=101,requested_exposure_ns=1000,observed_exposure_ns=999,auto_restored=True,focus_calibration='UNKNOWN')
        self.assertEqual(item,controlled_observation(item))
        for bad in [dict(item,camera_id='private'),dict(item,sensor_timestamp=1234),dict(item,observed_iso=True),dict(item,observed_iso=-1),dict(item,status='fake'),dict(item,camera_ordinal=32)]:
            with self.assertRaises(ValueError):controlled_observation(bad)
    def test_raw_metadata_is_numeric_and_never_contains_a_media_path(self):
        item=dict(kind='RAW',camera_ordinal=0,status='UNSUPPORTED',raw_size_count=0)
        self.assertEqual(item,controlled_observation(item))
        with self.assertRaises(ValueError):controlled_observation(dict(item,path='/private/image.dng'))
