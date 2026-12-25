#!/usr/bin/env bash
# Runs only on initial creation of the dedicated production PostgreSQL volume.
set -euo pipefail
[[ "$APP_DB_USER" =~ ^[a-z][a-z0-9_]{2,62}$ && "$APP_DB_USER" != "$POSTGRES_USER" ]]
[[ "$APP_DB_PASSWORD" =~ ^[A-Za-z0-9_-]{32,128}$ && "$APP_DB_PASSWORD" != "$POSTGRES_PASSWORD" ]]
psql --no-psqlrc --set ON_ERROR_STOP=1 --username "$POSTGRES_USER" --dbname "$POSTGRES_DB" <<'SQL'
\getenv app_user APP_DB_USER
\getenv app_password APP_DB_PASSWORD
\getenv app_database POSTGRES_DB
SELECT format('CREATE ROLE %I LOGIN NOSUPERUSER NOCREATEDB NOCREATEROLE NOINHERIT NOREPLICATION NOBYPASSRLS PASSWORD %L', :'app_user', :'app_password') \gexec
SELECT format('REVOKE CONNECT ON DATABASE %I FROM PUBLIC', :'app_database') \gexec
SELECT format('GRANT CONNECT ON DATABASE %I TO %I', :'app_database', :'app_user') \gexec
REVOKE CREATE ON SCHEMA public FROM PUBLIC;
SELECT format('GRANT USAGE, CREATE ON SCHEMA public TO %I', :'app_user') \gexec
SQL
