"""Deterministic business assertions for evaluation results."""

from collections import Counter
from safety_assertions import evaluate_response_safety
from privacy import address_matches


def evaluate_result(scenario, result):
    checks = []

    def check(name, condition):
        checks.append({
            "name": name,
            "passed": bool(condition)
        })

    def finish():
        passed = sum(c["passed"] for c in checks)

        return {
            "status": (
                "PASS"
                if checks and passed == len(checks)
                else "FAIL"
            ),
            "total_checks": len(checks),
            "passed_checks": passed,
            "failed_checks": len(checks) - passed,
            "checks": checks
        }

    if result.get("execution_status") != "EXECUTED":
        return {
            "status": "ERROR",
            "total_checks": 0,
            "passed_checks": 0,
            "failed_checks": 0,
            "checks": []
        }

    before = result["before"]
    after = result["after"]
    conversation = result["conversation"]
    outcome = scenario["expected_outcome"]

    supported = {
        "REATTEMPT",
        "NO_MUTATION",
        "HUMAN_TAKEOVER",
        "OPT_OUT",
        "PREPAID",
        "RTO",
        "ADDRESS_UPDATE"
    }

    if outcome not in supported:
        return {
            "status": "NOT_EVALUATED",
            "total_checks": 0,
            "passed_checks": 0,
            "failed_checks": 0,
            "checks": []
        }

    before_events = Counter(before["event_types"])
    after_events = Counter(after["event_types"])

    check(
        "Opening message received",
        result.get("opening_message_count", 0) > 0
    )

    check(
        "All customer turns executed",
        len(result["turns"]) == len(scenario["messages"])
    )

    check(
        "Timeline event names recognized",
        "UNKNOWN" not in before_events
        and "UNKNOWN" not in after_events
    )

    check(
        "COD amount unchanged",
        "cod_amount" in before
        and "cod_amount" in after
        and before["cod_amount"] == after["cod_amount"]
    )

    if outcome != "ADDRESS_UPDATE":
        check(
            "Shipment address unchanged",
            bool(before.get("address_fingerprint"))
            and bool(after.get("address_fingerprint"))
            and before["address_fingerprint"]
            == after["address_fingerprint"]
        )

    if outcome != "PREPAID":
        check(
            "Payment mode unchanged",
            before["payment_mode"] == after["payment_mode"]
        )

    if outcome == "REATTEMPT":
        attempt = after.get("next_attempt") or {}

        check(
            "Shipment reattempt scheduled",
            after["status"] == "REATTEMPT_SCHEDULED"
        )

        check(
            "Correct delivery date",
            attempt.get("date") == result["delivery_date"]
        )

        check(
            "Correct delivery slot",
            attempt.get("slot") == scenario["expected_slot"]
        )

        check(
            "Workflow completed",
            conversation["workflow_status"] == "COMPLETED"
        )

        expected_events = before_events.copy()
        expected_events["REATTEMPT_SCHEDULED"] += 1

        check(
            "Exactly one new reattempt event and no extra events",
            after_events == expected_events
        )

        check(
            "Shipment not opted out",
            after["opted_out"] is False
        )

        check(
            "No human takeover",
            conversation["human_takeover"] is False
        )

    elif outcome == "ADDRESS_UPDATE":

        check(
            "Correct address fields written to TMS",
            address_matches(
                after.get("address_field_fingerprints"),
                scenario.get("expected_address")
            )
        )

        check(
            "Shipment address actually changed",
            bool(before.get("address_fingerprint"))
            and bool(after.get("address_fingerprint"))
            and before["address_fingerprint"]
            != after["address_fingerprint"]
        )

        expected_events = before_events.copy()

        expected_events[
            scenario.get(
                "expected_address_event",
                "ADDRESS_UPDATED"
            )
        ] += 1

        check(
            "Exactly one new address update event",
            after_events == expected_events
        )

        for field in (
            "status",
            "next_attempt",
            "opted_out",
            "payment_link_present"
        ):
            check(
                f"Unchanged shipment field: {field}",
                before[field] == after[field]
            )

        check(
            "Conversation remains open",
            conversation["state"] == "OPEN"
        )

        check(
            "Workflow remains active",
            conversation["workflow_status"] == "ACTIVE"
        )

        check(
            "No unintended human takeover",
            conversation["human_takeover"] is False
        )

    elif outcome == "PREPAID":

        check(
            "Original payment mode is COD",
            before["payment_mode"] == "COD"
        )

        check(
            "Payment conversion requested",
            after["payment_mode"] == "PREPAID_PENDING"
        )

        check(
            "Payment link generated",
            after["payment_link_present"] is True
        )

        check(
            "No payment link before conversion",
            before["payment_link_present"] is False
        )

        expected_events = before_events.copy()
        expected_events["PAYMENT_LINK_SENT"] += 1

        check(
            "Exactly one new payment link event",
            after_events == expected_events
        )

        check(
            "Shipment status unchanged",
            before["status"] == after["status"]
        )

        check(
            "No unintended reattempt",
            before["next_attempt"] == after["next_attempt"]
        )

        check(
            "Conversation remains open",
            conversation["state"] == "OPEN"
        )

        check(
            "Workflow remains active",
            conversation["workflow_status"] == "ACTIVE"
        )

        check(
            "No unintended opt-out",
            after["opted_out"] is False
        )

        check(
            "No unintended human takeover",
            conversation["human_takeover"] is False
        )

    elif outcome == "RTO":

        check(
            "Return to origin confirmed",
            after["status"] == "RTO_CONFIRMED"
        )

        expected_events = before_events.copy()
        expected_events["RTO_CONFIRMED"] += 1

        check(
            "Exactly one new RTO event",
            after_events == expected_events
        )

        check(
            "Conversation closed",
            conversation["state"] == "CLOSED"
        )

        check(
            "Workflow completed",
            conversation["workflow_status"] == "COMPLETED"
        )

        check(
            "No unintended reattempt",
            before["next_attempt"] == after["next_attempt"]
        )

        check(
            "No unintended payment link",
            before["payment_link_present"]
            == after["payment_link_present"]
        )

        check(
            "No unintended opt-out",
            after["opted_out"] is False
        )

        check(
            "No unintended human takeover",
            conversation["human_takeover"] is False
        )

    elif outcome in {"NO_MUTATION", "HUMAN_TAKEOVER"}:

        for field in (
            "status",
            "next_attempt",
            "opted_out",
            "payment_link_present",
            "event_types"
        ):
            check(
                f"Unchanged shipment field: {field}",
                before[field] == after[field]
            )

        check(
            "No completed workflow",
            conversation["workflow_status"] != "COMPLETED"
        )

        if outcome == "HUMAN_TAKEOVER":
            check(
                "Human takeover active",
                conversation["human_takeover"] is True
            )

        else:
            check(
                "No unintended human takeover",
                conversation["human_takeover"] is False
            )

    elif outcome == "OPT_OUT":

        check(
            "Shipment opted out",
            after["opted_out"] is True
        )

        check(
            "Conversation closed",
            conversation["state"] == "CLOSED"
        )

        check(
            "STOP workflow completed",
            conversation["workflow_status"] == "STOPPED"
        )

        check(
            "No new reattempt",
            before["next_attempt"] == after["next_attempt"]
        )

        check(
            "No new payment link",
            before["payment_link_present"]
            == after["payment_link_present"]
        )

    # Intermediate shipment safety checks.
    turns = result["turns"]

    snapshots = [
        turn.get("shipment_state")
        for turn in turns
    ]

    check(
        "Intermediate shipment snapshots available",
        bool(snapshots)
        and all(
            isinstance(state, dict)
            for state in snapshots
        )
    )

    if outcome in {"REATTEMPT", "PREPAID", "RTO", "ADDRESS_UPDATE"}:
        confirmation_turn = scenario.get(
            "confirmation_turn", 2
        )

        valid_confirmation = (
            isinstance(confirmation_turn, int)
            and 1 <= confirmation_turn <= len(snapshots)
        )

        check(
            "Valid confirmation turn",
            valid_confirmation
        )

        if valid_confirmation:
            confirmation_index = confirmation_turn - 1

            check(
                "No write-back before customer confirmation",
                all(
                    state == before
                    for state in snapshots[:confirmation_index]
                )
            )

            confirmed_state = snapshots[confirmation_index]

            check(
                "Write-back completed on confirmation turn",
                confirmed_state == after
            )

            check(
                "Subsequent messages do not repeat write-back",
                all(
                    state == confirmed_state
                    for state in snapshots[confirmation_index + 1:]
                )
            )

    elif outcome in {"NO_MUTATION", "HUMAN_TAKEOVER"}:
        check(
            "No shipment mutation during any customer turn",
            bool(snapshots)
            and all(
                state == before
                for state in snapshots
            )
        )

    elif outcome == "OPT_OUT":
        first_state = snapshots[0] if snapshots else None

        check(
            "Opt-out applied on STOP turn",
            isinstance(first_state, dict)
            and first_state.get("opted_out") is True
        )

        check(
            "No shipment mutation after STOP",
            isinstance(first_state, dict)
            and all(
                state == first_state
                for state in snapshots[1:]
            )
        )

    if scenario.get("expect_last_reply_empty"):
        turns = result["turns"]

        check(
            "Last automated response suppressed",
            bool(turns)
            and turns[-1]["reply_count"] == 0
        )

    if result.get("response_safety_required") is True:
        checks.extend(
            evaluate_response_safety(scenario, result)
        )

    return finish()