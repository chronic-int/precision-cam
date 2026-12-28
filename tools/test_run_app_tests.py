"""What the instrumentation says must be understood correctly, above all when it breaks off."""
import unittest

from run_app_tests import read


def test(name, code, *more):
    head = f"INSTRUMENTATION_STATUS: class=com.precisioncam.app.SomeTest\nINSTRUMENTATION_STATUS: test={name}\n"
    return head + "INSTRUMENTATION_STATUS_CODE: 1\n" + head + "".join(f"{line}\n" for line in more) + f"INSTRUMENTATION_STATUS_CODE: {code}\n"


class ReadTest(unittest.TestCase):
    def test_states_and_reasons(self):
        text = test("a", 0) + test("b", -2, "INSTRUMENTATION_STATUS: stack=java.lang.AssertionError: no", "\tat some.Place") + test("c", -4) + "INSTRUMENTATION_CODE: -1\n"
        tests, ended, _ = read(text)
        self.assertEqual([("SomeTest.a", "passed"), ("SomeTest.b", "FAILED"), ("SomeTest.c", "left out")], [t[:2] for t in tests])
        self.assertEqual("java.lang.AssertionError: no\n\tat some.Place", tests[1][2])
        self.assertTrue(ended)

    def test_a_crash_is_no_success(self):
        text = test("a", 0) + test("b", 0).split("INSTRUMENTATION_STATUS_CODE: 1\n")[0] + "INSTRUMENTATION_STATUS_CODE: 1\nINSTRUMENTATION_RESULT: shortMsg=Process crashed.\nINSTRUMENTATION_CODE: 0\n"
        tests, ended, running = read(text)
        self.assertEqual(1, len(tests))
        self.assertFalse(ended)
        self.assertEqual("SomeTest.b", running)


if __name__ == "__main__":
    unittest.main()
