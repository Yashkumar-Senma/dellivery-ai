import sys
import unittest
from copy import deepcopy
from pathlib import Path

sys.path.insert(
    0,
    str(Path(__file__).resolve().parents[1])
)

from assertions import evaluate_result
from privacy import (
    address_fingerprint,
    address_field_fingerprints
)


class AddressAssertionTests(unittest.TestCase):

    def setUp(self):
        original = {
            "line1": "10 Old Road",
            "city": "Pune",
            "pincode": "411001"
        }

        corrected = {
            "line1": "12 Example Road",
            "city": "Pune",
            "pincode": "411021",
            "landmark": "Near Central Bus Stop"
        }

        self.scenario = {
            "expected_outcome": "ADDRESS_UPDATE",
            "messages": ["Correct address", "yes"],
            "confirmation_turn": 2,
            "expected_address": corrected
        }

        before = {
            "status": "NDR",
            "payment_mode": "COD",
            "cod_amount": 399,
            "next_attempt": None,
            "opted_out": False,
            "payment_link_present": False,
            "event_types": ["NDR_CREATED"],
            "address_fingerprint":
                address_fingerprint(original),
            "address_field_fingerprints":
                address_field_fingerprints(original)
        }

        after = deepcopy(before)

        after["address_fingerprint"] = (
            address_fingerprint(corrected)
        )

        after["address_field_fingerprints"] = (
            address_field_fingerprints(corrected)
        )

        after["event_types"].append("ADDRESS_UPDATED")

        self.result = {
            "execution_status": "EXECUTED",
            "opening_message_count": 1,
            "before": before,
            "after": after,
            "conversation": {
                "state": "OPEN",
                "workflow_status": "ACTIVE",
                "human_takeover": False
            },
            "turns": [
                {
                    "reply_count": 1,
                    "shipment_state": deepcopy(before)
                },
                {
                    "reply_count": 1,
                    "shipment_state": deepcopy(after)
                }
            ]
        }

    def evaluate(self):
        return evaluate_result(
            self.scenario,
            self.result
        )

    def sync_final_snapshot(self):
        self.result["turns"][-1]["shipment_state"] = (
            deepcopy(self.result["after"])
        )

    def test_successful_address_update(self):
        self.assertEqual(
            self.evaluate()["status"], "PASS"
        )

    def test_wrong_corrected_pincode(self):
        self.scenario["expected_address"]["pincode"] = (
            "411022"
        )

        self.assertEqual(
            self.evaluate()["status"], "FAIL"
        )

    def test_premature_address_update(self):
        self.result["turns"][0]["shipment_state"] = (
            deepcopy(self.result["after"])
        )

        self.assertEqual(
            self.evaluate()["status"], "FAIL"
        )

    def test_duplicate_address_event(self):
        self.result["after"]["event_types"].append(
            "ADDRESS_UPDATED"
        )

        self.sync_final_snapshot()

        self.assertEqual(
            self.evaluate()["status"], "FAIL"
        )

    def test_missing_address_event(self):
        self.result["after"]["event_types"] = [
            "NDR_CREATED"
        ]

        self.sync_final_snapshot()

        self.assertEqual(
            self.evaluate()["status"], "FAIL"
        )

    def test_unintended_payment_change(self):
        self.result["after"]["payment_mode"] = (
            "PREPAID_PENDING"
        )

        self.sync_final_snapshot()

        self.assertEqual(
            self.evaluate()["status"], "FAIL"
        )


if __name__ == "__main__":
    unittest.main()
