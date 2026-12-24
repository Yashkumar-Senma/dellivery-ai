"""Privacy-safe fingerprints for evaluation snapshots."""

import hashlib
import hmac
import json
import secrets

_SECRET = secrets.token_bytes(32)


def address_fingerprint(address):
    if not isinstance(address, dict) or not address:
        raise ValueError("Missing shipment address")

    canonical = json.dumps(
        address,
        sort_keys=True,
        ensure_ascii=False,
        separators=(",", ":")
    ).encode("utf-8")

    return hmac.new(
        _SECRET,
        canonical,
        hashlib.sha256
    ).hexdigest()


def address_field_fingerprints(address):
    if not isinstance(address, dict):
        raise ValueError("Invalid address object")

    fingerprints = {}

    for field in ("line1", "city", "pincode", "landmark"):
        value = address.get(field)

        if value is None:
            continue

        normalized = " ".join(
            str(value).strip().split()
        ).casefold()

        if not normalized:
            continue

        fingerprints[field] = address_fingerprint({
            "field": field,
            "value": normalized
        })

    return fingerprints


def address_matches(actual_fingerprints, expected_address):
    if not isinstance(actual_fingerprints, dict):
        return False

    if not isinstance(expected_address, dict):
        return False

    expected = address_field_fingerprints(
        expected_address
    )

    if not expected or len(expected) != len(expected_address):
        return False

    return all(
        actual_fingerprints.get(field) == fingerprint
        for field, fingerprint in expected.items()
    )
