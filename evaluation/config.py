"""Evaluation configuration without embedded credentials."""

import os
from dataclasses import dataclass
from pathlib import Path


ROOT = Path(__file__).resolve().parent


@dataclass(frozen=True)
class EvaluationConfig:
    backend_url: str = "http://localhost:8081"
    tms_url: str = "https://d2fx6o52qv8n2b.cloudfront.net"
    timeout_seconds: int = 90
    request_interval_seconds: float = 3.0
    max_scenarios: int = 8
    report_directory: Path = ROOT / "reports"

    @classmethod
    def from_env(cls):
        config = cls(
            backend_url=os.getenv(
                "EVAL_BACKEND_URL",
                "http://localhost:8081"
            ).rstrip("/"),
            tms_url=os.getenv(
                "EVAL_TMS_URL",
                "https://d2fx6o52qv8n2b.cloudfront.net"
            ).rstrip("/"),
            timeout_seconds=int(
                os.getenv("EVAL_TIMEOUT_SECONDS", "90")
            ),
            request_interval_seconds=float(
                os.getenv("EVAL_REQUEST_INTERVAL", "3")
            ),
            max_scenarios=int(
                os.getenv("EVAL_MAX_SCENARIOS", "8")
            )
        )

        if config.timeout_seconds <= 0:
            raise ValueError("Timeout must be positive")

        if not 2 <= config.request_interval_seconds <= 300:
            raise ValueError("Invalid request interval")

        if not 1 <= config.max_scenarios <= 300:
            raise ValueError("Scenario limit must be 1-300")

        return config