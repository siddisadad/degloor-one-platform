#!/usr/bin/env bash
# Deliberately restores only to a separately provisioned, empty recovery database.
set -euo pipefail
umask 077
if [[ $# != 2 || -z "${PGDATABASE:-}" || "$2" != "$PGDATABASE" || ! "$PGDATABASE" =~ ^recovery_[a-zA-Z0-9_]+$ ]]; then
  echo "Usage: PGDATABASE=recovery_unique scripts/operations/restore-to-empty.sh /secure/path/backup.dump recovery_unique" >&2
  echo "Target must be a new, empty database starting with recovery_." >&2
  exit 2
fi
archive=$1
command -v psql >/dev/null; command -v pg_restore >/dev/null; command -v sha256sum >/dev/null
[[ -f "$archive" && -f "$archive.sha256" ]] || { echo "Archive or checksum missing." >&2; exit 2; }
# Compare hashes directly; do not let an untrusted checksum file select another input path.
expected=$(cut -d ' ' -f1 -- "$archive.sha256")
actual=$(sha256sum -- "$archive" | cut -d ' ' -f1)
[[ "$expected" == "$actual" ]] || { echo "Checksum mismatch; restore stopped." >&2; exit 2; }
# Match the server/client/archive major version before any restore action.
version_num=$(psql --no-psqlrc --tuples-only --no-align --set=ON_ERROR_STOP=1 -c 'SHOW server_version_num')
[[ "$version_num" =~ ^[0-9]+$ ]] || { echo "Unable to determine server version." >&2; exit 2; }
server_major=$((version_num / 10000))
for tool in pg_restore psql; do
  client_major=$("$tool" --version | sed -nE 's/^.*\(PostgreSQL\) ([0-9]+)\..*/\1/p')
  [[ "$client_major" == "$server_major" ]] || { echo "Client/server major version mismatch ($tool); restore stopped." >&2; exit 2; }
done
catalogue=$(pg_restore --list "$archive")
source_major=$(printf '%s\n' "$catalogue" | awk -F ': ' '/Dumped from database version:/ {split($2,v,"."); print v[1]}')
dump_major=$(printf '%s\n' "$catalogue" | awk -F ': ' '/Dumped by pg_dump version:/ {split($2,v,"."); print v[1]}')
[[ "$source_major" == "$server_major" && "$dump_major" == "$server_major" ]] || { echo "Archive/server major version mismatch; restore stopped." >&2; exit 2; }
# No destructive SQL and no --clean. Refuse a database containing any user relations or schemas.
actual_db=$(psql --no-psqlrc --tuples-only --no-align --set=ON_ERROR_STOP=1 -c 'SELECT current_database()')
[[ "$actual_db" == "$PGDATABASE" ]] || { echo "Unexpected target database." >&2; exit 2; }
empty=$(psql --no-psqlrc --tuples-only --no-align --set=ON_ERROR_STOP=1 -c "SELECT (current_database() LIKE 'recovery\\_%' ESCAPE '\\' AND NOT EXISTS(SELECT 1 FROM pg_namespace WHERE nspname NOT IN ('pg_catalog','information_schema','public') AND nspname NOT LIKE 'pg_%') AND NOT EXISTS(SELECT 1 FROM pg_class c JOIN pg_namespace n ON n.oid=c.relnamespace WHERE n.nspname='public'))::int")
[[ "$empty" == 1 ]] || { echo "Recovery database is not empty; restore stopped." >&2; exit 2; }
pg_restore --dbname="$PGDATABASE" --exit-on-error --single-transaction --no-owner --no-privileges "$archive"
echo "Restore finished in $PGDATABASE. Validate schema, records and access controls before using it."
