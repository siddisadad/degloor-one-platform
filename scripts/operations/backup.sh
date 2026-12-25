#!/usr/bin/env bash
# Uses libpq PGHOST, PGPORT, PGDATABASE, PGUSER and PGPASSFILE/.pgpass.
# Do not put a password in a connection URL or command-line argument.
set -euo pipefail
umask 077
if [[ $# != 1 || -z "${PGDATABASE:-}" ]]; then
  echo "Usage: PGDATABASE=source scripts/operations/backup.sh /secure/path/backup.dump" >&2
  exit 2
fi
command -v pg_dump >/dev/null; command -v pg_restore >/dev/null; command -v psql >/dev/null; command -v sha256sum >/dev/null
# Same-major tools are required for a same-major recovery drill. Newer clients can
# emit settings or archive formats that the older server cannot restore.
version_num=$(psql --no-psqlrc --tuples-only --no-align --set=ON_ERROR_STOP=1 -c 'SHOW server_version_num')
[[ "$version_num" =~ ^[0-9]+$ ]] || { echo "Unable to determine server version." >&2; exit 2; }
server_major=$((version_num / 10000))
for tool in pg_dump pg_restore psql; do
  client_major=$("$tool" --version | sed -nE 's/^.*\(PostgreSQL\) ([0-9]+)\..*/\1/p')
  [[ "$client_major" == "$server_major" ]] || { echo "Client/server major version mismatch ($tool); backup stopped." >&2; exit 2; }
done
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
