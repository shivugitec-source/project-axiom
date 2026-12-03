"""Validation tests for the privileged CI incident receiver URL."""

import importlib.util
from pathlib import Path
import unittest


ROOT = Path(__file__).resolve().parents[1]
SCRIPT = ROOT / "validate-incident-webhook-url.py"
SPEC = importlib.util.spec_from_file_location("incident_webhook_url", SCRIPT)
MODULE = importlib.util.module_from_spec(SPEC)
SPEC.loader.exec_module(MODULE)


class IncidentWebhookUrlTests(unittest.TestCase):
    def test_accepts_https_url_with_host_path_query_and_port(self):
        MODULE.validate_webhook_url("https://receiver.example:8443/hooks/axiom?source=ci")

    def test_accepts_ip_literal_receivers(self):
        for value in ("https://192.0.2.10/hook", "https://[2001:db8::1]/hook"):
            with self.subTest(value=value):
                MODULE.validate_webhook_url(value)

    def test_rejects_non_https_schemes(self):
        for value in ("http://receiver.example/hook", "ftp://receiver.example/hook"):
            with self.subTest(value=value), self.assertRaises(ValueError):
                MODULE.validate_webhook_url(value)

    def test_rejects_missing_host_and_empty_authority(self):
        for value in ("https://", "https:///hook", "https://?token=hidden"):
            with self.subTest(value=value), self.assertRaises(ValueError):
                MODULE.validate_webhook_url(value)

    def test_rejects_embedded_credentials(self):
        for value in ("https://user@receiver.example/hook", "https://user:pass@receiver.example/hook"):
            with self.subTest(value=value), self.assertRaises(ValueError):
                MODULE.validate_webhook_url(value)

    def test_rejects_fragments_whitespace_and_invalid_ports(self):
        for value in (
            "https://receiver.example/hook#fragment",
            "https://receiver.example/hook\n",
            "https://receiver.example:99999/hook",
            "https://receiver.example:/hook",
            "https://[invalid-ipv6/hook",
        ):
            with self.subTest(value=value), self.assertRaises(ValueError):
                MODULE.validate_webhook_url(value)

    def test_rejects_invalid_dns_hostnames(self):
        for value in (
            "https://receiver_name.example/hook",
            "https://-receiver.example/hook",
            "https://receiver-.example/hook",
            "https://receiver..example/hook",
            "https://receiver.example..com/hook",
        ):
            with self.subTest(value=value), self.assertRaises(ValueError):
                MODULE.validate_webhook_url(value)

    def test_rejects_ambiguous_noncanonical_ipv4_host_notation(self):
        for value in (
            "https://127.1/hook",
            "https://0177.0.0.1/hook",
            "https://2130706433/hook",
            "https://0x7f000001/hook",
        ):
            with self.subTest(value=value), self.assertRaises(ValueError):
                MODULE.validate_webhook_url(value)


if __name__ == "__main__":
    unittest.main()
