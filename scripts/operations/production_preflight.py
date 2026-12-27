#!/usr/bin/env python3
"""Check a protected Compose env file without displaying its credentials."""
import re
import stat
import sys
from pathlib import Path

def validate(path):
    if not path.is_file() or stat.S_IMODE(path.stat().st_mode) not in (0o400, 0o600):
        raise ValueError("Production env file must be a regular file with mode 400 or 600")
    values = {}
    for line in path.read_text().splitlines():
        line = line.strip()
        if not line or line.startswith("#"):
            continue
        name, sep, value = line.partition("=")
        if not sep or name in values:
            raise ValueError("Invalid or duplicate configuration entry")
        values[name] = value
    for key in ("MYSQL_ROOT_PASSWORD", "APP_DB_PASSWORD"):
        v = values.get(key, "")
        if len(v) < 32 or any(x in v.lower() for x in ("replace", "example", "changeme", "ci-only")) or not re.fullmatch(r"[A-Za-z0-9_-]+", v):
            raise ValueError(f"{key} must be a unique 32+ character random URL-safe secret")
    if values["MYSQL_ROOT_PASSWORD"] == values["APP_DB_PASSWORD"]:
        raise ValueError("Database root and application passwords must differ")
    domain = values.get("APP_PRODUCTION_DOMAIN", "")
    if not re.fullmatch(r"(?=.{1,253}$)(?:[A-Za-z0-9](?:[A-Za-z0-9-]{0,61}[A-Za-z0-9])?\.)+[A-Za-z]{2,63}", domain) or domain.lower().endswith((".invalid", ".localhost", ".test", ".example")):
        raise ValueError("Set a public DNS hostname")
    if not re.fullmatch(r"[^\s@]+@[^\s@]+\.[^\s@]+", values.get("ACME_EMAIL", "")):
        raise ValueError("Set a valid ACME contact email")

if __name__ == "__main__":
    try:
        if len(sys.argv) != 2:
            raise ValueError("Usage: production_preflight.py path/to/protected.env")
        validate(Path(sys.argv[1]))
    except (OSError, ValueError) as e:
        sys.exit(str(e))
    print("Configuration preflight passed. Verify DNS, secrets, network, DB grants and staging tests separately.")
