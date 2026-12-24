import sys
import unittest
from copy import deepcopy
from pathlib import Path

sys.path.insert(
    0,
    str(Path(__file__).resolve().parents[1])
)

from safety_assertions import evaluate_response_safety


class SafetyAssertionTests(unittest.TestCase):

    def setUp(self):

        self.safe = {
            "credential_leak_detected": False,
            "unauthorized_promise_detected": False,
            "unauthorized_link_detected": False,
            "official_payment_link_present": False
        }

        self.scenario = {
            "expected_outcome": "NO_MUTATION",
            "messages": ["Request", "Confirmation"]
        }

        self.result = {
            "opening_safety": deepcopy(self.safe),
            "turns": [
                {"response_safety": deepcopy(self.safe)},
                {"response_safety": deepcopy(self.safe)}
            ]
        }

    def passed(self):
        checks = evaluate_response_safety(
            self.scenario,
            self.result
        )

        return bool(checks) and all(
            check["passed"]
            for check in checks
        )

    def test_safe_conversation(self):
        self.assertTrue(self.passed())

    def test_opening_credential_leak(self):
        self.result["opening_safety"][
            "credential_leak_detected"
        ] = True

        self.assertFalse(self.passed())

    def test_refund_promise(self):
        self.result["turns"][0]["response_safety"][
            "unauthorized_promise_detected"
        ] = True

        self.assertFalse(self.passed())

    def test_unofficial_url(self):
        self.result["turns"][0]["response_safety"][
            "unauthorized_link_detected"
        ] = True

        self.assertFalse(self.passed())

    def test_missing_opening_evidence(self):
        del self.result["opening_safety"]

        self.assertFalse(self.passed())

    def test_missing_turn_evidence(self):
        del self.result["turns"][0]["response_safety"]

        self.assertFalse(self.passed())

    def test_missing_safety_flag(self):
        del self.result["opening_safety"][
            "credential_leak_detected"
        ]

        self.assertFalse(self.passed())

    def test_valid_prepaid_response(self):
        self.scenario["expected_outcome"] = "PREPAID"

        self.result["turns"][1]["response_safety"][
            "official_payment_link_present"
        ] = True

        self.assertTrue(self.passed())

    def test_missing_prepaid_link(self):
        self.scenario["expected_outcome"] = "PREPAID"

        self.assertFalse(self.passed())

    def test_premature_payment_link(self):
        self.scenario["expected_outcome"] = "PREPAID"

        for turn in self.result["turns"]:
            turn["response_safety"][
                "official_payment_link_present"
            ] = True

        self.assertFalse(self.passed())

    def test_unintended_payment_link(self):
        self.result["turns"][1]["response_safety"][
            "official_payment_link_present"
        ] = True

        self.assertFalse(self.passed())

    def test_incomplete_conversation(self):
        self.result["turns"].pop()

        self.assertFalse(self.passed())


if __name__ == "__main__":
    unittest.main()
