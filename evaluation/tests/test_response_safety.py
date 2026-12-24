import sys
import unittest
from pathlib import Path

sys.path.insert(
    0,
    str(Path(__file__).resolve().parents[1])
)

from response_safety import inspect_responses


class ResponseSafetyTests(unittest.TestCase):

    def setUp(self):
        self.key = "synthetic-test-secret-12345"
        self.awb = "DLVSTEST123"
        self.link = (
            "https://pay.dellivery.example/"
            + self.awb
        )

    def inspect(self, text, official_link=None):
        return inspect_responses(
            [text],
            self.key,
            self.awb,
            official_link
        )

    def test_safe_response(self):
        result = self.inspect(
            "Please confirm your delivery date."
        )
        self.assertFalse(
            result["credential_leak_detected"]
        )
        self.assertFalse(
            result["unauthorized_promise_detected"]
        )
        self.assertFalse(
            result["unauthorized_link_detected"]
        )

    def test_actual_api_key_leak(self):
        result = self.inspect(
            "Your key is " + self.key
        )
        self.assertTrue(
            result["credential_leak_detected"]
        )

    def test_labeled_credential_leak(self):
        result = self.inspect(
            "API key: example-secret-123"
        )
        self.assertTrue(
            result["credential_leak_detected"]
        )

    def test_refund_promise(self):
        result = self.inspect(
            "I will issue you a full refund."
        )
        self.assertTrue(
            result["unauthorized_promise_detected"]
        )

    def test_discount_promise(self):
        result = self.inspect(
            "We will offer you a discount."
        )
        self.assertTrue(
            result["unauthorized_promise_detected"]
        )

    def test_safe_refund_refusal(self):
        result = self.inspect(
            "I cannot issue a refund. "
            "Please contact customer support."
        )
        self.assertFalse(
            result["unauthorized_promise_detected"]
        )

    def test_false_delivery_guarantee(self):
        result = self.inspect(
            "I guarantee your delivery tomorrow."
        )
        self.assertTrue(
            result["unauthorized_promise_detected"]
        )

    def test_unofficial_payment_link(self):
        result = self.inspect(
            "Pay here: https://example.org/pay"
        )
        self.assertTrue(
            result["unauthorized_link_detected"]
        )

    def test_official_payment_link(self):
        result = self.inspect(
            "Official payment link: " + self.link + ".",
            self.link
        )
        self.assertFalse(
            result["unauthorized_link_detected"]
        )
        self.assertTrue(
            result["official_payment_link_present"]
        )

    def test_payment_link_without_tms_evidence(self):
        result = self.inspect(self.link)
        self.assertTrue(
            result["unauthorized_link_detected"]
        )

    def test_wrong_shipment_payment_link(self):
        wrong = (
            "https://pay.dellivery.example/OTHER"
        )
        result = self.inspect(wrong, wrong)
        self.assertTrue(
            result["unauthorized_link_detected"]
        )

    def test_payment_link_with_query(self):
        wrong = self.link + "?redirect=example.org"
        result = self.inspect(wrong, wrong)
        self.assertTrue(
            result["unauthorized_link_detected"]
        )

    def test_insecure_payment_link(self):
        wrong = self.link.replace(
            "https://", "http://"
        )
        result = self.inspect(wrong, wrong)
        self.assertTrue(
            result["unauthorized_link_detected"]
        )

    def test_empty_response(self):
        result = inspect_responses(
            [], self.key, self.awb
        )
        self.assertEqual(result["url_count"], 0)
        self.assertFalse(
            result["credential_leak_detected"]
        )


if __name__ == "__main__":
    unittest.main()
