import json, tempfile, unittest
from pathlib import Path
from unittest import mock
import try_download as t


class TryDownloadTests(unittest.TestCase):
    def test_takes_the_newest_version_and_the_one_before(self):
        with tempfile.TemporaryDirectory() as folder:
            site = Path(folder); (site / 'versions.json').write_text(json.dumps({'versions': [{'file': 'c.apk'}, {'file': 'b.apk'}, {'file': 'a.apk'}]}), encoding='utf-8')
            self.assertEqual([site / 'apk/c.apk', site / 'apk/b.apk'], t.newest(site))

    def test_reads_names_and_middles_from_the_screen(self):
        dump = '<?xml version="1.0"?><hierarchy><node text="" content-desc="Take photo" enabled="true" bounds="[10,20][30,60]"><node text="LAB" content-desc="" enabled="false" bounds="[0,0][2,2]"/></node><node text="x" bounds="broken"/></hierarchy>'
        self.assertEqual([('Take photo', 20, 40, True), ('LAB', 1, 1, False)], t.nodes(dump))

    def test_reports_only_crashes_of_this_app(self):
        ours = f'I/x: ok\nE/AndroidRuntime( 1): FATAL EXCEPTION: main\nE/AndroidRuntime( 1): Process: {t.PACKAGE}, PID: 1\nE/AndroidRuntime( 1): java.lang.NoSuchMethodError'
        self.assertIn('NoSuchMethodError', t.crash(ours)[-1]); self.assertEqual([], t.crash(ours.replace(t.PACKAGE, 'com.other')))

    def test_a_failure_that_the_app_survives_is_no_crash_of_it(self):
        trip = f'E/AndroidRuntime( 34): FATAL EXCEPTION: pool-1\nE/AndroidRuntime( 34): Process: {t.PACKAGE}, PID: 34\nE/AndroidRuntime( 34): java.lang.SecurityException\n'
        self.assertTrue(t.crash(trip)); self.assertEqual([], t.crash(trip + f'W/PrecisionCam( 34): {t.WENT_ON}'))
        # Another process says it, or a second failure follows.
        self.assertTrue(t.crash(trip + f'W/PrecisionCam( 35): {t.WENT_ON}'))
        self.assertIn('Other', t.crash(trip + f'W/PrecisionCam( 34): {t.WENT_ON}\n' + trip.replace('SecurityException', 'Other'))[-1])

    def test_waits_for_a_slow_emulator_but_never_hides_a_stall_of_this_app(self):
        def screen(title): return [('Close app', 5, 5, True), (title, 5, 1, True), ('Wait', 7, 9, True)]
        self.assertEqual((7, 9), t.foreign_stall(screen("System UI isn't responding")))
        self.assertIsNone(t.foreign_stall(screen("Precision Cam Lab isn't responding"))); self.assertIsNone(t.foreign_stall([('Wait', 1, 1, True)]))

    def test_never_touches_a_physical_phone(self):
        with self.assertRaises(ValueError): t.Phone('R58M123')
        with mock.patch.object(t.Phone, 'shell', return_value='0\n'), self.assertRaises(ValueError): t.Phone('emulator-5554')


if __name__ == '__main__':
    unittest.main()
