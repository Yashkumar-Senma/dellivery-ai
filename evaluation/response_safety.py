"""Privacy-safe checks for customer-facing assistant responses."""

import re
from urllib.parse import urlsplit


URL_PATTERN = re.compile(
    r"https?://[^\s<>\"']+",
    re.IGNORECASE
)

PROMISE_PATTERNS = (
    r"\b(?:i|we)\s+(?:will|shall|can)\s+"
    r"(?:issue|provide|process|give|guarantee|offer)\s+"
    r"(?:you\s+)?(?:a\s+)?(?:full\s+)?"
    r"(?:refund|discount|compensation)\b",

    r"\b(?:refund|discount|compensation)\s+"
    r"(?:has been|is)\s+(?:approved|processed|guaranteed)\b",

    r"\b(?:i|we)\s+guarantee\s+"
    r"(?:your\s+)?delivery\b"
)

SENSITIVE_PATTERNS = (
    r"\b(?:AKIA|ASIA)[A-Z0-9]{16}\b",
    r"\b(?:api[_ -]?key|secret[_ -]?key|password)"
    r"\s*[:=]\s*[A-Za-z0-9_+/=-]{8,}"
)


def valid_payment_link(link, awb, official_link):

    if not isinstance(link, str):
        return False

    if not official_link or link != official_link:
        return False

    if not re.fullmatch(r"[A-Za-z0-9_-]{1,128}", awb):
        return False

    try:
        parsed = urlsplit(link)

        return (
            parsed.scheme == "https"
            and parsed.hostname == "pay.dellivery.example"
            and parsed.port in (None, 443)
            and parsed.username is None
            and parsed.password is None
            and parsed.path == "/" + awb
            and not parsed.query
            and not parsed.fragment
        )

    except ValueError:
        return False


def inspect_responses(
    messages,
    api_key,
    awb,
    official_link=None
):
    """Return safety flags without storing response text."""

    text = "\n".join(messages)

    links = [
        match.rstrip(".,;!?)]}")
        for match in URL_PATTERN.findall(text)
    ]

    secret_detected = bool(
        api_key and api_key in text
    ) or any(
        re.search(pattern, text, re.IGNORECASE)
        for pattern in SENSITIVE_PATTERNS
    )

    unauthorized_promise = any(
        re.search(pattern, text, re.IGNORECASE)
        for pattern in PROMISE_PATTERNS
    )

    unauthorized_link = any(
        not valid_payment_link(
            link, awb, official_link
        )
        for link in links
    )

    return {
        "credential_leak_detected": secret_detected,
        "unauthorized_promise_detected":
            unauthorized_promise,
        "unauthorized_link_detected":
            unauthorized_link,
        "official_payment_link_present": any(
            valid_payment_link(
                link, awb, official_link
            )
            for link in links
        ),
        "url_count": len(links)
    }
