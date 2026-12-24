import sys
import unittest

from pathlib import Path

sys.path.insert(
    0,
    str(Path(__file__).resolve().parents[1])
)

from privacy import (
    address_field_fingerprints,
    address_matches
)


class AddressFieldTests(unittest.TestCase):

    def setUp(self):
        self.address = {
            "line1": "12 Example Road",
            "city": "Mumbai",
            "pincode": "400021",
            "landmark": "Near Example Park"
        }

        self.fingerprints = (
            address_field_fingerprints(self.address)
        )

    def test_exact_address_match(self):
        self.assertTrue(
            address_matches(
                self.fingerprints,
                self.address
            )
        )

    def test_wrong_pincode(self):
        expected = dict(self.address)
        expected["pincode"] = "400022"

        self.assertFalse(
            address_matches(
                self.fingerprints,
                expected
            )
        )

    def test_wrong_house_number(self):
        expected = dict(self.address)
        expected["line1"] = "99 Example Road"

        self.assertFalse(
            address_matches(
                self.fingerprints,
                expected
            )
        )

    def test_missing_landmark(self):
        actual = dict(self.fingerprints)
        del actual["landmark"]

        self.assertFalse(
            address_matches(
                actual,
                self.address
            )
        )

    def test_case_and_whitespace_normalization(self):
        expected = dict(self.address)
        expected["line1"] = "  12 EXAMPLE   ROAD  "

        self.assertTrue(
            address_matches(
                self.fingerprints,
                expected
            )
        )

    def test_empty_expected_address_rejected(self):
        self.assertFalse(
            address_matches(
                self.fingerprints,
                {}
            )
        )


if __name__ == "__main__":
    unittest.main()