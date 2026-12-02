"""Native subscription parser and HTTPS URL boundary tests with synthetic data."""
from pathlib import Path
import base64
import os
import subprocess
import tempfile
import unittest

SOURCE = Path(__file__).resolve().parent / "a1-subscription.c"

class Subscription(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.temp = tempfile.TemporaryDirectory()
        cls.binary = str(Path(cls.temp.name) / "subscription")
        subprocess.run(["cc", "-std=c99", "-Wall", "-Wextra", "-Werror", str(SOURCE),
                        "-lcurl", "-o", cls.binary], check=True)

    @classmethod
    def tearDownClass(cls):
        cls.temp.cleanup()

    def call(self, cmd, data, ok=True):
        if isinstance(data, str): data = data.encode()
        result = subprocess.run([self.binary, cmd], input=data, capture_output=True, timeout=5)
        self.assertEqual(result.returncode == 0, ok, (cmd, result.returncode, result.stderr))
        return result.stdout.decode()

    @staticmethod
    def link(host):
        return ("vless://11111111-2222-4333-8444-555555555555@" + host +
                ":443?security=reality&type=raw&sni=example.com&fp=firefox&pbk=" +
                "A"*43 + "&sid=0123&flow=&encryption=none#test")

    def test_multiple_and_base64(self):
        data = "\n".join(self.link(f"server{i}.example") for i in range(1,6))
        expected = self.call("parse", data)
        self.assertTrue(expected.startswith("batch 0\n5\nserver1.example\n443\n"))
        self.assertEqual(expected, self.call("parse", base64.b64encode(data.encode())))
        self.assertEqual(expected, self.call("parse", base64.urlsafe_b64encode(data.encode()).rstrip(b"=")))
        self.assertEqual(len(expected.splitlines()), 42)

    def test_duplicate_and_unsupported(self):
        one = self.link("one.example")
        result = self.call("parse", one + "\n" + one)
        self.assertTrue(result.startswith("batch 0\n1\n"))
        self.call("parse", one + "\n" + one.replace("fp=firefox","fp=chrome"), False)
        self.call("parse", one + "\n" + "vless://invalid", False)
        self.call("parse", "\n".join(self.link(f"s{i}.example") for i in range(6)), False)
        self.call("parse", "\n".join(self.link(f"s{i}.example") for i in range(5)) + "\n" +
                  self.link("s1.example").replace("type=raw", "type=ws"), False)
        self.call("parse", one.replace("type=raw","type=ws"), False)
        self.call("parse", one.replace("sid=0123","sid=1"), False)
        self.call("parse", one.replace("flow=","flow=%0a"), False)
        self.call("parse", one.replace("&sid=0123","&sid=0123&sid=abcd"), False)
        self.call("parse", one.replace("&encryption=none","&encryption=none&unknown=x"), False)
        self.call("parse", b"x"*65537, False)

    def test_url_validation(self):
        self.call("validate-url", "https://sub.example:8443/path?token=synthetic")
        for bad in ("http://sub.example/path", "https://u:p@sub.example/",
                    "https://127.0.0.1/", "https://192.168.1.1/",
                    "https://169.254.169.254/", "https://localhost/",
                    "https://2130706433/", "https://[::1]/",
                    "https://sub.example/#x", "https://sub.example/\nhttps://evil.example/"):
            self.call("validate-url", bad, False)

    def test_private_fetch_rejected_before_connection(self):
        self.call("fetch", "https://127.0.0.1/", False)

if __name__ == "__main__":
    unittest.main()
