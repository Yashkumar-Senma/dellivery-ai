"""Rate-paced JSON HTTP client for the evaluation harness."""

import json
import time
from urllib.error import HTTPError, URLError
from urllib.parse import quote, urlsplit
from urllib.request import (
    Request,
    HTTPRedirectHandler,
    build_opener
)


class EvaluationHttpError(RuntimeError):
    def __init__(self, method, operation, status=None):
        self.status = status
        self.operation = operation

        super().__init__(
            f"{method} {operation} failed "
            f"(status={status or 'network error'})"
        )


class NoRedirectHandler(HTTPRedirectHandler):
    def redirect_request(
        self, req, fp, code, msg, headers, newurl
    ):
        return None


class JsonHttpClient:

    def __init__(self, config):
        self.config = config
        self.last_request_finished = None
        self.request_count = 0
        self.opener = build_opener(NoRedirectHandler())

    def _pace(self):
        if self.last_request_finished is None:
            return

        elapsed = (
            time.monotonic()
            - self.last_request_finished
        )

        remaining = (
            self.config.request_interval_seconds
            - elapsed
        )

        if remaining > 0:
            time.sleep(remaining)

    def request(
        self,
        method,
        url,
        operation,
        body=None,
        api_key=None
    ):
        attempts = 3 if method.upper() == "GET" else 1

        for attempt in range(attempts):
            try:
                return self._request_once(
                    method,
                    url,
                    operation,
                    body,
                    api_key
                )

            except EvaluationHttpError as error:
                retryable = error.status in {
                    None, 500, 502, 503, 504
                }

                if not retryable or attempt == attempts - 1:
                    raise

                delay = 2 ** (attempt + 1)

                print(
                    f"  Transient GET failure; "
                    f"retry {attempt + 1}/{attempts - 1}",
                    flush=True
                )

                time.sleep(delay)

    def _request_once(
        self,
        method,
        url,
        operation,
        body=None,
        api_key=None
    ):
        parsed = urlsplit(url)

        local_http = (
            parsed.scheme == "http"
            and parsed.hostname in {
                "localhost", "127.0.0.1", "::1"
            }
        )

        if (
            not parsed.hostname
            or parsed.username is not None
            or parsed.password is not None
            or (
                parsed.scheme != "https"
                and not local_http
            )
        ):
            raise ValueError("Unsafe endpoint URL")

        headers = {
            "Accept": "application/json"
        }

        data = None

        if body is not None:
            data = json.dumps(
                body,
                ensure_ascii=False
            ).encode("utf-8")

            headers["Content-Type"] = (
                "application/json; charset=utf-8"
            )

        if api_key:
            headers["Authorization"] = (
                f"Bearer {api_key}"
            )

        request = Request(
            url,
            data=data,
            headers=headers,
            method=method
        )

        self._pace()
        self.request_count += 1

        try:
            with self.opener.open(
                request,
                timeout=self.config.timeout_seconds
            ) as response:

                raw = response.read()

                if not raw:
                    return {}

                return json.loads(raw.decode("utf-8"))

        except HTTPError as error:
            status = error.code
            error.close()

            raise EvaluationHttpError(
                method, operation, status
            ) from None

        except (
            URLError,
            TimeoutError,
            OSError,
            UnicodeError,
            json.JSONDecodeError
        ):
            raise EvaluationHttpError(
                method, operation
            ) from None

        finally:
            self.last_request_finished = time.monotonic()


class EvaluationApi:

    def __init__(self, config):
        self.config = config
        self.http = JsonHttpClient(config)

    def health(self):
        return self.http.request(
            "GET",
            f"{self.config.backend_url}/api/health",
            "backend health"
        )

    def create_tenant(self, name):
        result = self.http.request(
            "POST",
            f"{self.config.tms_url}/v1/sandbox/tenants",
            "create sandbox tenant",
            body={"name": name}
        )

        key = result.get("api_key")

        if not isinstance(key, str) or not key.strip():
            raise ValueError("Missing sandbox credential")

        return key

    def create_ndr(self, api_key, scenario):
        result = self.http.request(
            "POST",
            f"{self.config.tms_url}/v1/sandbox/ndr",
            "create sandbox NDR",
            body={
                "reason_code": scenario["reason_code"],
                "language": scenario["language"],
                "customer_name": "Evaluation Customer"
            },
            api_key=api_key
        )

        awb = result.get("awb")

        if not isinstance(awb, str) or not awb.strip():
            raise ValueError("Missing shipment AWB")

        return awb

    def get_shipment(self, api_key, awb):
        safe_awb = quote(awb, safe="")

        return self.http.request(
            "GET",
            f"{self.config.tms_url}/v1/shipments/{safe_awb}",
            "read shipment",
            api_key=api_key
        )

    def start_conversation(self, api_key, awb):
        return self.http.request(
            "POST",
            f"{self.config.backend_url}/api/eval/conversations",
            "start evaluation conversation",
            body={
                "awb": awb,
                "tms_api_key": api_key
            }
        )

    def send_message(self, conversation_id, text):
        safe_id = quote(conversation_id, safe="")

        return self.http.request(
            "POST",
            (
                f"{self.config.backend_url}"
                f"/api/eval/conversations/{safe_id}/messages"
            ),
            "send customer message",
            body={"text": text}
        )

    def get_conversation(self, api_key, conversation_id):
        safe_id = quote(conversation_id, safe="")

        return self.http.request(
            "GET",
            (
                f"{self.config.backend_url}"
                f"/api/ops/conversations/{safe_id}"
            ),
            "read conversation state",
            api_key=api_key
        )