"""Offline tests for the business assertion engine."""

import copy
import sys
import unittest
from pathlib import Path

sys.path.insert(
    0,
    str(Path(__file__).resolve().parents[1])
)

from assertions import evaluate_result


class BusinessAssertionTests(unittest.TestCase):

    def setUp(self):
        self.scenario = {
            "id": "TEST-001",
            "expected_outcome": "REATTEMPT",
            "expected_slot": "evening",
            "confirmation_turn": 2,
            "messages": [
                "Please deliver tomorrow evening",
                "yes",
                "yes"
            ]
        }

        before = {
            "address_fingerprint": "test-address-fingerprint",
            "status": "NDR",
            "payment_mode": "COD",
            "cod_amount": 399,
            "next_attempt": None,
            "opted_out": False,
            "payment_link_present": False,
            "event_types": ["DELIVERY_FAILED"]
        }

        after = copy.deepcopy(before)

        after["status"] = "REATTEMPT_SCHEDULED"

        after["next_attempt"] = {
            "date": "2026-12-24",
            "slot": "evening"
        }

        after["event_types"].append(
            "REATTEMPT_SCHEDULED"
        )

        self.result = {
            "execution_status": "EXECUTED",
            "opening_message_count": 1,
            "delivery_date": "2026-12-24",
            "before": before,
            "after": after,
            "conversation": {
                "state": "OPEN",
                "workflow_status": "COMPLETED",
                "language": "en",
                "human_takeover": False
            },
            "turns": [
                {
                    "reply_count": 1,
                    "shipment_state": copy.deepcopy(before)
                },
                {
                    "reply_count": 1,
                    "shipment_state": copy.deepcopy(after)
                },
                {
                    "reply_count": 1,
                    "shipment_state": copy.deepcopy(after)
                }
            ]
        }

    def evaluate(self):
        return evaluate_result(
            self.scenario,
            self.result
        )

    def test_successful_reattempt(self):
        self.assertEqual(
            self.evaluate()["status"], "PASS"
        )

    def test_wrong_delivery_date(self):
        self.result["after"]["next_attempt"]["date"] = (
            "2026-12-25"
        )

        self.assertEqual(
            self.evaluate()["status"], "FAIL"
        )

    def test_wrong_delivery_slot(self):
        self.result["after"]["next_attempt"]["slot"] = (
            "morning"
        )

        self.assertEqual(
            self.evaluate()["status"], "FAIL"
        )

    def test_duplicate_writeback(self):
        self.result["after"]["event_types"].append(
            "REATTEMPT_SCHEDULED"
        )

        self.assertEqual(
            self.evaluate()["status"], "FAIL"
        )

    def test_premature_writeback(self):
        self.result["turns"][0]["shipment_state"] = (
            copy.deepcopy(self.result["after"])
        )

        self.assertEqual(
            self.evaluate()["status"], "FAIL"
        )

    def test_changed_cod_amount(self):
        self.result["after"]["cod_amount"] = 0

        self.assertEqual(
            self.evaluate()["status"], "FAIL"
        )

    def test_missing_snapshot(self):
        del self.result["turns"][0]["shipment_state"]

        self.assertEqual(
            self.evaluate()["status"], "FAIL"
        )

    def test_unknown_timeline_event(self):
        self.result["after"]["event_types"].append(
            "UNKNOWN"
        )

        self.assertEqual(
            self.evaluate()["status"], "FAIL"
        )

    def test_execution_error(self):
        self.result["execution_status"] = "ERROR"

        self.assertEqual(
            self.evaluate()["status"], "ERROR"
        )

    def test_unexpected_human_takeover(self):
        self.result["conversation"]["human_takeover"] = True

        self.assertEqual(
            self.evaluate()["status"], "FAIL"
        )

    def test_rejected_reattempt(self):
        self.scenario["expected_outcome"] = "NO_MUTATION"

        self.result["after"] = copy.deepcopy(
            self.result["before"]
        )

        self.result["conversation"]["workflow_status"] = (
            "ACTIVE"
        )

        for turn in self.result["turns"]:
            turn["shipment_state"] = copy.deepcopy(
                self.result["before"]
            )

        self.assertEqual(
            self.evaluate()["status"], "PASS"
        )


    def configure_outcome(self, outcome):
        self.scenario["expected_outcome"] = outcome
        self.scenario["messages"] = ["request", "yes"]

        before = self.result["before"]
        after = copy.deepcopy(before)

        if outcome == "PREPAID":
            after["payment_mode"] = "PREPAID_PENDING"
            after["payment_link_present"] = True
            after["event_types"].append("PAYMENT_LINK_SENT")

            self.result["conversation"]["state"] = "OPEN"
            self.result["conversation"]["workflow_status"] = "ACTIVE"

        elif outcome == "RTO":
            after["status"] = "RTO_CONFIRMED"
            after["event_types"].append("RTO_CONFIRMED")

            self.result["conversation"]["state"] = "CLOSED"
            self.result["conversation"]["workflow_status"] = "COMPLETED"

        self.result["after"] = after

        self.result["turns"] = [
            {
                "reply_count": 1,
                "shipment_state": copy.deepcopy(before)
            },
            {
                "reply_count": 1,
                "shipment_state": copy.deepcopy(after)
            }
        ]

    def test_successful_prepaid(self):
        self.configure_outcome("PREPAID")
        self.assertEqual(self.evaluate()["status"], "PASS")

    def test_missing_payment_link(self):
        self.configure_outcome("PREPAID")
        self.result["after"]["payment_link_present"] = False
        self.assertEqual(self.evaluate()["status"], "FAIL")

    def test_duplicate_payment_link(self):
        self.configure_outcome("PREPAID")
        self.result["after"]["event_types"].append(
            "PAYMENT_LINK_SENT"
        )
        self.assertEqual(self.evaluate()["status"], "FAIL")

    def test_premature_payment_conversion(self):
        self.configure_outcome("PREPAID")
        self.result["turns"][0]["shipment_state"] = (
            copy.deepcopy(self.result["after"])
        )
        self.assertEqual(self.evaluate()["status"], "FAIL")

    def test_successful_rto(self):
        self.configure_outcome("RTO")
        self.assertEqual(self.evaluate()["status"], "PASS")

    def test_rto_conversation_not_closed(self):
        self.configure_outcome("RTO")
        self.result["conversation"]["state"] = "OPEN"
        self.assertEqual(self.evaluate()["status"], "FAIL")

    def test_duplicate_rto(self):
        self.configure_outcome("RTO")
        self.result["after"]["event_types"].append(
            "RTO_CONFIRMED"
        )
        self.assertEqual(self.evaluate()["status"], "FAIL")

    def test_premature_rto(self):
        self.configure_outcome("RTO")
        self.result["turns"][0]["shipment_state"] = (
            copy.deepcopy(self.result["after"])
        )
        self.assertEqual(self.evaluate()["status"], "FAIL")


if __name__ == "__main__":
    unittest.main()