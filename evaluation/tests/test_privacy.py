import sys
import unittest

from pathlib import Path

sys.path.insert(
    0,
    str(Path(__file__).resolve().parents[1])
)

from privacy import address_fingerprint
import test_assertions


class AddressPrivacyTests(unittest.TestCase):

    def setUp(self):
        self.address = {
            "line1": "12 Example Road",
            "city": "Pune",
            "pincode": "411001"
        }

    def test_same_address_same_fingerprint(self):
        self.assertEqual(
            address_fingerprint(self.address),
            address_fingerprint(dict(self.address))
        )

    def test_field_order_does_not_matter(self):
        reordered = dict(
            reversed(list(self.address.items()))
        )

        self.assertEqual(
            address_fingerprint(self.address),
            address_fingerprint(reordered)
        )

    def test_changed_address_changes_fingerprint(self):
        changed = dict(self.address)
        changed["line1"] = "99 Sample Road"

        self.assertNotEqual(
            address_fingerprint(self.address),
            address_fingerprint(changed)
        )

    def test_fingerprint_does_not_contain_raw_address(self):
        fingerprint = address_fingerprint(self.address)

        self.assertEqual(len(fingerprint), 64)

        self.assertNotIn(
            self.address["line1"],
            fingerprint
        )

    def test_missing_address_rejected(self):
        for value in (None, {}, "invalid"):
            with self.subTest(value=value):
                with self.assertRaises(ValueError):
                    address_fingerprint(value)

    def test_unintended_address_mutation_detected(self):
        fixture = test_assertions.BusinessAssertionTests()
        fixture.setUp()

        fixture.result["after"]["address_fingerprint"] = (
            "different-address"
        )

        self.assertEqual(
            fixture.evaluate()["status"],
            "FAIL"
        )


# Avoid rediscovering the imported test class.
