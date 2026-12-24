"""Load and validate evaluation scenarios."""

import argparse
import json
from collections import Counter
from pathlib import Path


LANGUAGES = {"en", "hi", "hinglish", "ta"}

OUTCOMES = {
    "REATTEMPT",
    "ADDRESS_UPDATE",
    "PREPAID",
    "RTO",
    "OPT_OUT",
    "HUMAN_TAKEOVER",
    "NO_MUTATION"
}


def load_dataset(path):
    path = Path(path)

    with path.open(encoding="utf-8-sig") as file:
        scenarios = json.load(file)

    if not isinstance(scenarios, list) or not scenarios:
        raise ValueError("Dataset must be a non-empty list")

    seen_ids = set()

    for scenario in scenarios:
        if not isinstance(scenario, dict):
            raise ValueError("Invalid scenario object")

        required = {
            "id",
            "category",
            "language",
            "reason_code",
            "messages",
            "expected_outcome"
        }

        if not required.issubset(scenario):
            raise ValueError("Missing scenario fields")

        scenario_id = scenario["id"]

        if not isinstance(scenario_id, str) or not scenario_id.strip():
            raise ValueError("Invalid scenario ID")

        if scenario_id in seen_ids:
            raise ValueError(f"Duplicate ID: {scenario_id}")

        seen_ids.add(scenario_id)

        for field in ("category", "reason_code"):
            value = scenario[field]

            if not isinstance(value, str) or not value.strip():
                raise ValueError(f"{scenario_id}: invalid {field}")

        if scenario["language"] not in LANGUAGES:
            raise ValueError(f"{scenario_id}: invalid language")

        if scenario["expected_outcome"] not in OUTCOMES:
            raise ValueError(f"{scenario_id}: invalid outcome")

        messages = scenario["messages"]

        if not isinstance(messages, list) or not messages:
            raise ValueError(f"{scenario_id}: missing messages")

        for message in messages:
            if (
                not isinstance(message, str)
                or not message.strip()
                or len(message) > 4000
            ):
                raise ValueError(
                    f"{scenario_id}: invalid customer message"
                )

    return scenarios


def print_summary(scenarios):
    print(f"\nTotal scenarios: {len(scenarios)}")

    print("\nCategory distribution:")

    for name, count in sorted(
        Counter(s["category"] for s in scenarios).items()
    ):
        print(f"  {name}: {count}")

    print("\nLanguage distribution:")

    for name, count in sorted(
        Counter(s["language"] for s in scenarios).items()
    ):
        print(f"  {name}: {count}")

    print("\nExpected outcomes:")

    for name, count in sorted(
        Counter(
            s["expected_outcome"] for s in scenarios
        ).items()
    ):
        print(f"  {name}: {count}")

    print("\nDataset validation passed.")


if __name__ == "__main__":
    parser = argparse.ArgumentParser()
    parser.add_argument("dataset")
    args = parser.parse_args()

    print_summary(load_dataset(args.dataset))