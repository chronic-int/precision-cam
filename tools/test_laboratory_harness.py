import unittest
from run_android_laboratories import summarize, observations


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
