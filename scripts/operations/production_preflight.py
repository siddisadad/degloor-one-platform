#!/usr/bin/env python3
"""Validate a private, simple KEY=VALUE production env file without printing secrets."""
import os
from pathlib import Path
import re
import stat
import sys

REQUIRED = {"APP_PRODUCTION_DOMAIN", "ACME_EMAIL", "POSTGRES_ADMIN_PASSWORD", "APP_DB_PASSWORD"}
DEFAULTS = {"POSTGRES_DB": "degloorone", "POSTGRES_ADMIN_USER": "degloorone_db_admin",
            "APP_DB_USER": "degloorone_app", "APP_RATE_LIMIT_API_PER_MINUTE": "240",
            "APP_RATE_LIMIT_AUTH_PER_MINUTE": "15", "APP_RATE_LIMIT_CAPACITY": "20000"}
ALLOWED = REQUIRED | DEFAULTS.keys()
DOMAIN = re.compile(r"(?=.{4,253}$)(?:[a-zA-Z0-9](?:[a-zA-Z0-9-]{0,61}[a-zA-Z0-9])?\.)+[a-zA-Z]{2,63}")
IDENTIFIER = re.compile(r"[a-z][a-z0-9_]{2,62}")
SECRET = re.compile(r"[A-Za-z0-9_-]{32,128}")


def validate(path):
    errors = []
    if not path.is_file():
        return ["Environment file does not exist"]
    if os.name == "posix" and stat.S_IMODE(path.stat().st_mode) & 0o077:
        errors.append("Environment file must not be readable/writable by group or others (chmod 600)")
    values = dict(DEFAULTS)
    seen = set()
    for line in path.read_text().splitlines():
        line = line.strip()
        if not line or line.startswith("#"):
            continue
        key, sep, value = line.partition("=")
        if not sep or key not in ALLOWED or key in seen:
            errors.append("Unknown, duplicate or malformed environment key")
            continue
        seen.add(key)
        values[key] = value
    for key in ALLOWED:
        if key in os.environ and os.environ[key] != values.get(key, ""):
            errors.append(f"Unset conflicting exported variable {key}")
    for key in REQUIRED:
        if not values.get(key):
            errors.append(f"{key} is required")
    host = values.get("APP_PRODUCTION_DOMAIN", "")
    if not DOMAIN.fullmatch(host) or host.lower().endswith((".localhost", ".invalid", ".example", ".test")):
        errors.append("APP_PRODUCTION_DOMAIN must be a real DNS hostname, not a URL or placeholder")
    if not re.fullmatch(r"[^\s@]+@[^\s@]+\.[^\s@]+", values.get("ACME_EMAIL", "")):
        errors.append("ACME_EMAIL must be a valid operator email")
    for key in ["POSTGRES_DB", "POSTGRES_ADMIN_USER", "APP_DB_USER"]:
        if not IDENTIFIER.fullmatch(values[key]):
            errors.append(f"{key} must be a simple lower-case PostgreSQL identifier")
    if values["APP_DB_USER"] in {values["POSTGRES_ADMIN_USER"], "postgres", "root", "admin"}:
        errors.append("Use a distinct restricted application database role")
    for key in ["POSTGRES_ADMIN_PASSWORD", "APP_DB_PASSWORD"]:
        value = values.get(key, "")
        if not SECRET.fullmatch(value) or any(x in value.lower() for x in ("replace", "example", "changeme", "ci-only")):
            errors.append(f"{key} requires an independently generated 32–128 character URL-safe secret")
    if values.get("POSTGRES_ADMIN_PASSWORD") == values.get("APP_DB_PASSWORD"):
        errors.append("Database administrator and application passwords must differ")
    for key, minimum, maximum in [("APP_RATE_LIMIT_API_PER_MINUTE", 1, 1200),
                                    ("APP_RATE_LIMIT_AUTH_PER_MINUTE", 1, 60),
                                    ("APP_RATE_LIMIT_CAPACITY", 2, 200000)]:
        value = values[key]
        if not value.isascii() or not value.isdigit() or len(value) > 6 or not minimum <= int(value) <= maximum:
            errors.append(f"{key} must be in {minimum}–{maximum}")
    return errors


def main():
    if len(sys.argv) != 2:
        print("Usage: production_preflight.py /private/path/.env.production", file=sys.stderr)
        return 2
    try:
        errors = validate(Path(sys.argv[1]))
    except (OSError, UnicodeError):
        errors = ["Unable to read environment file"]
    if errors:
        for error in errors:
            print("FAIL:", error, file=sys.stderr)
        return 1
    print("PASS: production environment shape and file permissions. Verify DNS, TLS, infrastructure and release gates separately.")
    return 0


if __name__ == "__main__":
    sys.exit(main())
