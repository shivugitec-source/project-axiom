#!/usr/bin/env python3
"""Validate the configured CI incident receiver URL before sending credentials."""

import ipaddress
import re
import socket
import sys
from urllib.parse import urlsplit


_DNS_LABEL = re.compile(r"[A-Za-z0-9](?:[A-Za-z0-9-]{0,61}[A-Za-z0-9])?")


def _validate_hostname(hostname: str) -> None:
    if "%" in hostname:
        raise ValueError("webhook URL hostname must not contain a zone identifier")
    try:
        ipaddress.ip_address(hostname)
        return
    except ValueError:
        pass
    # Some resolvers accept legacy IPv4 forms such as 127.1, a single
    # 32-bit integer, or hexadecimal notation. Reject those ambiguous forms
    # instead of treating them as ordinary DNS names.
    try:
        socket.inet_aton(hostname)
    except OSError:
        pass
    else:
        raise ValueError("webhook URL hostname uses non-canonical IPv4 notation")
    try:
        ascii_hostname = hostname.encode("idna").decode("ascii")
    except UnicodeError as error:
        raise ValueError("webhook URL hostname is invalid") from error
    normalized = ascii_hostname[:-1] if ascii_hostname.endswith(".") else ascii_hostname
    if not normalized or len(normalized) > 253:
        raise ValueError("webhook URL hostname length is invalid")
    labels = normalized.split(".")
    if any(not _DNS_LABEL.fullmatch(label) for label in labels):
        raise ValueError("webhook URL hostname contains an invalid DNS label")


def validate_webhook_url(value: str) -> None:
    if not value or any(character.isspace() or ord(character) < 32 for character in value):
        raise ValueError("webhook URL must be non-empty and contain no whitespace")
    try:
        parsed = urlsplit(value)
        hostname = parsed.hostname
        port = parsed.port
    except ValueError as error:
        raise ValueError("webhook URL is malformed") from error
    if parsed.scheme != "https" or not hostname:
        raise ValueError("webhook URL must be an absolute HTTPS URL with a host")
    if parsed.username is not None or parsed.password is not None:
        raise ValueError("webhook URL must not contain embedded credentials")
    if parsed.fragment:
        raise ValueError("webhook URL must not contain a fragment")
    if parsed.netloc.endswith(":"):
        raise ValueError("webhook URL must not contain an empty port")
    _validate_hostname(hostname)
    if port is not None and not 1 <= port <= 65535:
        raise ValueError("webhook URL port must be between 1 and 65535")


def main() -> int:
    if len(sys.argv) != 2:
        print("usage: validate-incident-webhook-url.py URL", file=sys.stderr)
        return 2
    try:
        validate_webhook_url(sys.argv[1])
    except ValueError as error:
        print(f"Invalid incident receiver URL: {error}", file=sys.stderr)
        return 1
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
