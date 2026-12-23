"""Retain test identities/results without raw device logs, properties or pixels."""
import argparse
import json
from pathlib import Path
from xml.etree import ElementTree


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--results", type=Path, required=True)
    parser.add_argument("--output", type=Path, required=True)
    args = parser.parse_args()
    tests = []
    for report in sorted(args.results.rglob("TEST-*.xml")):
        for case in ElementTree.parse(report).getroot().iter("testcase"):
            status = "PASS"
            if case.find("failure") is not None or case.find("error") is not None:
                status = "FAIL"
            elif case.find("skipped") is not None:
                status = "NOT RUN"
            tests.append({"class": case.get("classname"), "test": case.get("name"), "status": status,
                          "seconds": case.get("time")})
    args.output.parent.mkdir(parents=True, exist_ok=True)
    args.output.write_text(json.dumps({"tests": tests, "total": len(tests),
                                      "passed": sum(t["status"] == "PASS" for t in tests),
                                      "failed": sum(t["status"] == "FAIL" for t in tests),
                                      "not_run": sum(t["status"] == "NOT RUN" for t in tests)}, indent=2) + "\n")


if __name__ == "__main__":
    main()
