import unittest
from run_android_laboratories import summarize, observations, deadline_summary


class LaboratoryHarnessTest(unittest.TestCase):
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
