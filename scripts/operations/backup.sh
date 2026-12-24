#!/usr/bin/env bash
# Uses libpq PGHOST, PGPORT, PGDATABASE, PGUSER and PGPASSFILE/.pgpass.
# Do not put a password in a connection URL or command-line argument.
set -euo pipefail
umask 077
if [[ $# != 1 || -z "${PGDATABASE:-}" ]]; then
  echo "Usage: PGDATABASE=source scripts/operations/backup.sh /secure/path/backup.dump" >&2
  exit 2
fi
command -v pg_dump >/dev/null; command -v pg_restore >/dev/null; command -v sha256sum >/dev/null
destination=$1
if [[ -e "$destination" || -L "$destination" || -e "$destination.sha256" || -L "$destination.sha256" ]]; then
  echo "Refusing to overwrite an existing archive or checksum." >&2; exit 2
fi
temporary=$(mktemp -- "${destination}.partial.XXXXXXXX")
trap 'rm -f -- "$temporary"' EXIT
pg_dump --format=custom --no-owner --no-privileges --file="$temporary"
pg_restore --list "$temporary" >/dev/null
# Hard link atomically publishes the complete dump without clobber.
ln -- "$temporary" "$destination"
( set -o noclobber; sha256sum -- "$destination" > "$destination.sha256" )
echo "Archive and SHA-256 checksum created. Store securely and test restore to a separate database."
