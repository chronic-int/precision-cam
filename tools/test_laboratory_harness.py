import unittest
from run_android_laboratories import summarize, observations, deadline_summary, ui_capture_allowed, stability_result, STABILITY_CASE
import json


class LaboratoryHarnessTest(unittest.TestCase):
    def test_stability_repeat_requires_exact_executed_case(self):
        raw = self.output().replace('test=case', 'test='+STABILITY_CASE)
        self.assertEqual('PASS', stability_result(raw)['status'])
        self.assertEqual('FAIL', stability_result(self.output())['status'])
    def test_stability_repeat_cannot_treat_skip_as_pass(self):
        raw = self.output(-3).replace('test=case', 'test='+STABILITY_CASE)
        self.assertEqual('FAIL', stability_result(raw)['status'])
        self.assertEqual('FAIL', stability_result('')['status'])
    def test_failure_retains_only_project_source_site_without_raw_diagnostics(self):
        raw = ('INSTRUMENTATION_STATUS: numtests=1\n'
            'INSTRUMENTATION_STATUS: class=com.precisioncam.app.ObsidianUiTest\n'
            'INSTRUMENTATION_STATUS: test=case\n'
            'INSTRUMENTATION_STATUS: stack=java.lang.AssertionError: secret /sdcard/private.jpg\n'
            ' at third.party.Class.method(Unknown.java:123)\n'
            ' at com.precisioncam.app.ObsidianUiTest.find(ObsidianUiTest.kt:60)\n'
            'INSTRUMENTATION_STATUS_CODE: -2\nFAILURES!!!\n')
        result = summarize(raw)
        self.assertEqual('FAIL', result['status'])
        self.assertEqual({'class':'com.precisioncam.app.ObsidianUiTest','method':'find','source_file':'ObsidianUiTest.kt','line':60}, result['tests'][0]['failure_site'])
        self.assertNotIn('secret', str(result)); self.assertNotIn('/sdcard', str(result))
        self.assertNotIn('third.party', str(result))
    def test_source_site_is_not_carried_to_a_later_pass(self):
        raw = ('INSTRUMENTATION_STATUS: stack=private\n'
               ' at com.precisioncam.app.ObsidianUiTest.find(ObsidianUiTest.kt:60)\n'
               'INSTRUMENTATION_STATUS_CODE: 1\n') + self.output()
        self.assertNotIn('failure_site', summarize(raw)['tests'][0])
    def output(self, code=0, end='OK (1 test)', count=1):
        return f'INSTRUMENTATION_STATUS: numtests={count}\nINSTRUMENTATION_STATUS: class=com.precisioncam.test\nINSTRUMENTATION_STATUS: test=case\nINSTRUMENTATION_STATUS_CODE: {code}\n{end}\n'
    def test_exit_zero_from_adb_cannot_mask_junit_failure(self):
        self.assertEqual('PASS',summarize(self.output())['status'])
        self.assertEqual('FAIL',summarize(self.output(-2,'FAILURES!!!'))['status'])
        self.assertEqual('FAIL',summarize(self.output(0,'Process crashed'))['status'])
        self.assertEqual('FAIL',summarize(self.output(count=2))['status'])
    def test_assumption_exclusions_are_not_passes_or_failures(self):
        for code in [-3,-4]:
            result=summarize(self.output(code));self.assertEqual(0,result['passed']);self.assertEqual(0,result['failed']);self.assertEqual(1,result['not_run'])
    def test_incomplete_or_empty_instrumentation_is_never_pass(self):
        self.assertEqual('FAIL',summarize('')['status'])
        self.assertEqual('FAIL',summarize(self.output(1))['status'])
    def test_unknown_diagnostic_fields_and_controls_are_rejected(self):
        for data in ['{"control":"identity","serial_number":"private"}','{"control":"trained_model"}']:
            with self.assertRaises(ValueError):observations(data)
        self.assertEqual([{'control':'identity','photographic_enhancement':False}],observations('---- beginning\n{"control":"identity","photographic_enhancement":false}'))
    def test_deadline_preserves_completed_cases_and_only_controlled_progress(self):
        partial = self.output(end='', count=2) + ('INSTRUMENTATION_STATUS: class=com.precisioncam.app.ObsidianUiTest\n'
            'INSTRUMENTATION_STATUS: test=doubleFontScaleKeepsShutterAndSheetDismissAccessible\n'
            'INSTRUMENTATION_STATUS: stack=private path and raw diagnostics\nINSTRUMENTATION_STATUS_CODE: 1\n')
        result = deadline_summary(partial.encode(), 600)
        self.assertEqual(1, result['passed']); self.assertEqual('BLOCKED', result['status'])
        self.assertFalse(result['complete']); self.assertEqual(600, result['deadline_seconds'])
        self.assertEqual({'class':'com.precisioncam.app.ObsidianUiTest','test':'doubleFontScaleKeepsShutterAndSheetDismissAccessible'}, result['last_inflight'])
        self.assertNotIn('private path', str(result))
        unsafe = partial.replace('doubleFontScaleKeepsShutterAndSheetDismissAccessible','private/path')
        self.assertIsNone(deadline_summary(unsafe, 600)['last_inflight'])
    def test_deadline_cannot_promote_a_complete_trailer_or_empty_output_to_pass(self):
        for raw in [self.output(), b'', None]:
            result = deadline_summary(raw, 600)
            self.assertEqual('BLOCKED', result['status']); self.assertFalse(result['complete'])
    def test_cadence_is_numeric_bounded_schema_without_identifiers(self):
        cadence = dict(intervals=20,rejected_timestamps=0,median_gap_ms=16.7,p95_gap_ms=20.0,max_gap_ms=22.0)
        item = dict(phase='preview-without-shutter',ui_callback_cadence=dict(cadence),preview_result_cadence=dict(cadence))
        self.assertEqual([item],observations(json.dumps(item)))
        for bad in [dict(cadence,serial='private'),dict(cadence,intervals=True),dict(cadence,p95_gap_ms=float('nan')),dict(cadence,max_gap_ms=-1)]:
            with self.assertRaises(ValueError):observations(json.dumps(dict(item,ui_callback_cadence=bad)))
        with self.assertRaises(ValueError):observations(json.dumps(dict(item,phase='private scene')))
    def test_screenshots_require_the_fixed_ci_virtual_scene(self):
        self.assertTrue(ui_capture_allowed(True,'precision_p112','emulated','p2',False))
        for args in [(False,'precision_p112','emulated','p2',False),(True,'PrecisionCam_P2_API29','emulated','p2',False),(True,'precision_p112','environment','p2',False),(True,'precision_p112','unknown','p2',False),(True,'precision_p112','emulated','p1',False),(True,'precision_p112','emulated','p2',True)]:
            self.assertFalse(ui_capture_allowed(*args))
