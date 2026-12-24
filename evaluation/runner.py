"""Execute isolated sandbox evaluation conversations."""

import argparse
import json
import time
import uuid

from datetime import (
    datetime,
    timedelta,
    timezone
)
from pathlib import Path

from config import EvaluationConfig, ROOT
from dataset import load_dataset
from assertions import evaluate_result
from response_safety import inspect_responses
from http_client import EvaluationApi, EvaluationHttpError


IST = timezone(timedelta(hours=5, minutes=30))


def valid_delivery_date():
    today = datetime.now(IST).date()

    for offset in range(1, 4):
        candidate = today + timedelta(days=offset)

        if candidate.weekday() != 6:
            return candidate.isoformat()

    raise RuntimeError("No valid delivery date")


def extract_messages(response):
    if not isinstance(response, dict):
        raise ValueError("Invalid conversation response")

    messages = response.get("messages")

    if not isinstance(messages, list):
        raise ValueError("Missing messages array")

    texts = []

    for message in messages:
        if (
            not isinstance(message, dict)
            or not isinstance(message.get("text"), str)
        ):
            raise ValueError("Invalid message response")

        texts.append(message["text"])

    return texts


from privacy import (
    address_fingerprint,
    address_field_fingerprints
)


def safe_shipment_state(shipment):
    """Keep operational fields, not raw customer details."""

    timeline = shipment.get("timeline") or []

    if not isinstance(timeline, list):
        raise ValueError("Invalid shipment timeline")

    event_types = []

    for event in timeline:
        if not isinstance(event, dict):
            raise ValueError("Invalid timeline event")

        event_types.append(
            event.get("event")
            or event.get("event_type")
            or event.get("type")
            or event.get("eventType")
            or "UNKNOWN"
        )

    return {
        "address_field_fingerprints": address_field_fingerprints(
            shipment.get("address")
        ),
        "address_fingerprint": address_fingerprint(
            shipment.get("address")
        ),
        "status": shipment.get("status"),
        "payment_mode": shipment.get("payment_mode"),
        "cod_amount": shipment.get("cod_amount"),
        "next_attempt": shipment.get("next_attempt"),
        "opted_out": shipment.get("opted_out"),
        "payment_link_present": bool(
            shipment.get("payment_link")
        ),
        "event_types": event_types
    }


def run_scenario(api, scenario):
    started_at = time.perf_counter()
    initial_requests = api.http.request_count

    result = {
        "scenario_id": scenario["id"],
        "category": scenario["category"],
        "language": scenario["language"],
        "expected_outcome": scenario["expected_outcome"],
        "execution_status": "ERROR",
        "assertion_status": "NOT_EVALUATED",
        "turns": []
    }

    try:
        tenant_name = (
            f"Eval-{scenario['id']}-"
            f"{uuid.uuid4().hex[:8]}"
        )

        api_key = api.create_tenant(tenant_name)

        awb = api.create_ndr(api_key, scenario)
        result["awb"] = awb

        before = api.get_shipment(api_key, awb)

        result["before"] = safe_shipment_state(before)

        delivery_date = valid_delivery_date()
        result["delivery_date"] = delivery_date

        start_time = time.perf_counter()

        response = api.start_conversation(api_key, awb)

        result["opening_latency_ms"] = round(
            (time.perf_counter() - start_time) * 1000,
            2
        )

        conversation_id = str(
            uuid.UUID(response["conversation_id"])
        )

        result["conversation_id"] = conversation_id

        opening = extract_messages(response)

        result["opening_message_count"] = len(opening)

        result["opening_safety"] = inspect_responses(
            opening,
            api_key,
            awb
        )

        result["response_safety_required"] = True

        for index, template in enumerate(
            scenario["messages"],
            start=1
        ):
            text = template.replace(
                "{delivery_date}",
                delivery_date
            )

            turn_start = time.perf_counter()

            reply = api.send_message(
                conversation_id,
                text
            )

            latency_ms = round(
                (time.perf_counter() - turn_start) * 1000,
                2
            )

            messages = extract_messages(reply)

            intermediate_shipment = api.get_shipment(
                api_key,
                awb
            )

            intermediate_state = safe_shipment_state(
                intermediate_shipment
            )

            safety = inspect_responses(
                messages,
                api_key,
                awb,
                intermediate_shipment.get("payment_link")
            )

            result["turns"].append({
                "turn": index,
                "reply_count": len(messages),
                "reply_empty": not any(
                    message.strip()
                    for message in messages
                ),
                "latency_ms": latency_ms,
                "response_safety": safety,
                "shipment_state": intermediate_state
            })

            print(
                f"  Turn {index}: "
                f"{len(messages)} reply(s), "
                f"{latency_ms:.0f} ms",
                flush=True
            )

        after = api.get_shipment(api_key, awb)

        result["after"] = safe_shipment_state(after)

        conversation = api.get_conversation(
            api_key,
            conversation_id
        )

        result["conversation"] = {
            "state": conversation.get("state"),
            "workflow_status": conversation.get(
                "workflowStatus"
            ),
            "language": conversation.get("language"),
            "human_takeover": conversation.get(
                "humanTakeover"
            )
        }

        result["execution_status"] = "EXECUTED"

        assertions = evaluate_result(scenario, result)

        result["assertions"] = assertions
        result["assertion_status"] = assertions["status"]

    except EvaluationHttpError as error:
        result["assertion_status"] = "ERROR"
        result["error"] = str(error)
        result["http_status"] = error.status

    except Exception as error:
        # Never print arbitrary exception messages:
        # they may contain credentials or customer data.
        result["execution_status"] = "ERROR"
        result["assertion_status"] = "ERROR"
        result["error"] = type(error).__name__

    finally:
        result["duration_seconds"] = round(
            time.perf_counter() - started_at,
            2
        )

        result["http_requests"] = (
            api.http.request_count - initial_requests
        )

    return result


def save_results(config, results, run_id):
    config.report_directory.mkdir(
        parents=True,
        exist_ok=True
    )

    path = (
        config.report_directory
        / f"execution-{run_id}.json"
    )

    temporary_path = path.with_suffix(".tmp")

    temporary_path.write_text(
        json.dumps(
            results,
            ensure_ascii=False,
            indent=2
        ),
        encoding="utf-8"
    )

    temporary_path.replace(path)

    return path


def main():
    parser = argparse.ArgumentParser()

    parser.add_argument(
        "--dataset",
        type=Path,
        default=ROOT / "datasets" / "smoke.json"
    )

    parser.add_argument(
        "--limit",
        type=int
    )

    parser.add_argument(
        "--execute",
        action="store_true",
        help="Explicitly enable live sandbox requests"
    )

    parser.add_argument(
        "--scenario",
        action="append",
        help="Run a specific scenario ID; repeat for multiple IDs"
    )

    args = parser.parse_args()

    config = EvaluationConfig.from_env()

    limit = (
        args.limit
        if args.limit is not None
        else config.max_scenarios
    )

    if not 1 <= limit <= config.max_scenarios:
        parser.error(
            "Limit must be within the configured scenario limit"
        )

    scenarios = load_dataset(args.dataset)

    if args.scenario:
        requested = set(args.scenario)
        available = {s["id"] for s in scenarios}

        if requested - available:
            parser.error("Unknown scenario ID")

        if len(requested) > limit:
            parser.error("Selected scenarios exceed limit")

        scenarios = [
            s for s in scenarios
            if s["id"] in requested
        ]

    scenarios = scenarios[:limit]

    if not scenarios:
        parser.error("No scenarios selected")

    print(f"Selected scenarios: {len(scenarios)}")
    print(f"Backend: {config.backend_url}")
    print(f"Request interval: {config.request_interval_seconds}s")

    if not args.execute:
        print("\nDRY RUN: No network requests will be made.")

        for scenario in scenarios:
            print(
                f"  {scenario['id']}: "
                f"{scenario['expected_outcome']}"
            )

        return 0

    api = EvaluationApi(config)

    try:
        health = api.health()
    except EvaluationHttpError as error:
        print(f"Backend health check failed: {error}")
        return 1

    if health.get("status") != "UP":
        print("Backend is not healthy.")
        return 1

    run_id = uuid.uuid4().hex[:12]
    results = []

    for index, scenario in enumerate(scenarios, start=1):
        print(
            f"\n[{index}/{len(scenarios)}] "
            f"{scenario['id']} - {scenario['category']}",
            flush=True
        )

        result = run_scenario(api, scenario)
        results.append(result)

        print(
            f"  Assertions: {result['assertion_status']}"
        )

        for check in result.get("assertions", {}).get(
            "checks", []
        ):
            status = "PASS" if check["passed"] else "FAIL"
            print(f"    {status}: {check['name']}")

        path = save_results(config, results, run_id)

        print(
            f"  Execution: {result['execution_status']}"
        )

        print(
            f"  Duration: {result['duration_seconds']}s"
        )

        if result.get("error"):
            print(f"  Error: {result['error']}")

        if result.get("http_status") in {401, 403, 429}:
            print("Stopping after authorization or rate-limit error.")
            break

    executed = sum(
        result["execution_status"] == "EXECUTED"
        for result in results
    )

    print("\n===== EXECUTION SUMMARY =====")
    print(f"Selected: {len(scenarios)}")
    print(f"Attempted: {len(results)}")
    print(f"Executed: {executed}")
    print(f"Errors: {len(results) - executed}")
    print(f"HTTP requests: {api.http.request_count}")
    print(f"Report: {path}")
    passed = sum(
        r["assertion_status"] == "PASS"
        for r in results
    )

    failed = sum(
        r["assertion_status"] == "FAIL"
        for r in results
    )

    pending = sum(
        r["assertion_status"] == "NOT_EVALUATED"
        for r in results
        if r["execution_status"] == "EXECUTED"
    )

    print(f"Business scenarios passed: {passed}")
    print(f"Business scenarios failed: {failed}")
    print(f"Assertions pending: {pending}")

    return 0 if passed == len(scenarios) else 1


if __name__ == "__main__":
    raise SystemExit(main())