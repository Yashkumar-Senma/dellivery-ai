"""Offline HTTP resilience tests."""

import sys
import unittest

from pathlib import Path
from unittest.mock import patch

sys.path.insert(
    0,
    str(Path(__file__).resolve().parents[1])
)

from config import EvaluationConfig
from http_client import (
    JsonHttpClient,
    EvaluationHttpError
)


class HttpClientTests(unittest.TestCase):

    def setUp(self):
        self.client = JsonHttpClient(
            EvaluationConfig()
        )

        self.url = "https://example.com/test"

    @patch("http_client.time.sleep")
    def test_successful_get(self, sleep):
        with patch.object(
            self.client,
            "_request_once",
            return_value={"status": "OK"}
        ) as request:

            result = self.client.request(
                "GET", self.url, "test"
            )

            self.assertEqual(
                result, {"status": "OK"}
            )

            self.assertEqual(request.call_count, 1)
            sleep.assert_not_called()

    @patch("http_client.time.sleep")
    def test_get_recovers_after_500(self, sleep):
        with patch.object(
            self.client,
            "_request_once",
            side_effect=[
                EvaluationHttpError("GET", "test", 500),
                {"status": "OK"}
            ]
        ) as request:

            result = self.client.request(
                "GET", self.url, "test"
            )

            self.assertEqual(result["status"], "OK")
            self.assertEqual(request.call_count, 2)
            sleep.assert_called_once_with(2)

    @patch("http_client.time.sleep")
    def test_get_retry_limit(self, sleep):
        with patch.object(
            self.client,
            "_request_once",
            side_effect=EvaluationHttpError(
                "GET", "test", 503
            )
        ) as request:

            with self.assertRaises(EvaluationHttpError):
                self.client.request(
                    "GET", self.url, "test"
                )

            self.assertEqual(request.call_count, 3)

            self.assertEqual(
                [c.args[0] for c in sleep.call_args_list],
                [2, 4]
            )

    @patch("http_client.time.sleep")
    def test_network_failure_recovery(self, sleep):
        with patch.object(
            self.client,
            "_request_once",
            side_effect=[
                EvaluationHttpError("GET", "test"),
                {"status": "OK"}
            ]
        ) as request:

            result = self.client.request(
                "GET", self.url, "test"
            )

            self.assertEqual(result["status"], "OK")
            self.assertEqual(request.call_count, 2)

    @patch("http_client.time.sleep")
    def test_post_is_never_retried(self, sleep):
        with patch.object(
            self.client,
            "_request_once",
            side_effect=EvaluationHttpError(
                "POST", "test", 500
            )
        ) as request:

            with self.assertRaises(EvaluationHttpError):
                self.client.request(
                    "POST",
                    self.url,
                    "test",
                    body={"text": "yes"}
                )

            self.assertEqual(request.call_count, 1)
            sleep.assert_not_called()

    @patch("http_client.time.sleep")
    def test_non_retryable_http_errors(self, sleep):
        for status in (400, 401, 403, 404, 409, 429):
            with self.subTest(status=status):
                with patch.object(
                    self.client,
                    "_request_once",
                    side_effect=EvaluationHttpError(
                        "GET", "test", status
                    )
                ) as request:

                    with self.assertRaises(
                        EvaluationHttpError
                    ):
                        self.client.request(
                            "GET", self.url, "test"
                        )

                    self.assertEqual(
                        request.call_count, 1
                    )

        sleep.assert_not_called()

    def test_rejects_insecure_remote_url(self):
        with self.assertRaises(ValueError):
            self.client.request(
                "GET",
                "http://example.com/test",
                "test"
            )

    def test_rejects_url_credentials(self):
        with self.assertRaises(ValueError):
            self.client.request(
                "GET",
                "https://user:password@example.com",
                "test"
            )


if __name__ == "__main__":
    unittest.main()