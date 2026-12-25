import os
from pathlib import Path
import tempfile
import unittest
from unittest.mock import patch
from production_preflight import validate

class ProductionPreflightTest(unittest.TestCase):
    def setUp(self):
        self.temp = tempfile.TemporaryDirectory()
        self.addCleanup(self.temp.cleanup)
        self.path = Path(self.temp.name) / ".env"
        self.base = ("APP_PRODUCTION_DOMAIN=launch.degloorone.example.com\n"
                     "ACME_EMAIL=operator@example.invalid\n"
                     "POSTGRES_ADMIN_PASSWORD=abcde12345abcde12345abcde12345abcde12345\n"
                     "APP_DB_PASSWORD=Zyx98765Zyx98765Zyx98765Zyx98765Zyx98765\n")

    def write(self, content):
        self.path.write_text(content)
        self.path.chmod(0o600)

    @patch.dict(os.environ, {}, clear=True)
    def test_valid(self):
        self.write(self.base)
        self.assertEqual([], validate(self.path))

    @patch.dict(os.environ, {}, clear=True)
    def test_rejects_placeholder_duplicate_and_unknown(self):
        self.write(self.base.replace("launch.degloorone.example.com", "localhost") +
                   "APP_DB_USER=postgres\nAPP_DB_USER=another\nAPP_PAYMENT_SANDBOX_ENABLED=true\n")
        self.assertGreaterEqual(len(validate(self.path)), 3)

    @patch.dict(os.environ, {}, clear=True)
    def test_rejects_permissions_and_reused_passwords(self):
        self.write(self.base.replace("Zyx98765Zyx98765Zyx98765Zyx98765Zyx98765", "abcde12345abcde12345abcde12345abcde12345"))
        self.path.chmod(0o644)
        self.assertGreaterEqual(len(validate(self.path)), 2)

    @patch.dict(os.environ, {"APP_DB_PASSWORD":"conflicting"}, clear=True)
    def test_rejects_exported_override(self):
        self.write(self.base)
        self.assertTrue(any("conflicting exported" in row for row in validate(self.path)))

if __name__ == "__main__":
    unittest.main()
