#!/usr/bin/env bash
# MySQL 8.4, a protected client option file (not a password argument), and a trusted source.
set -euo pipefail
umask 077
if [[ $# != 1 || -z "${MYSQL_DATABASE:-}" || ! "${MYSQL_DATABASE}" =~ ^[A-Za-z0-9_]+$ || -z "${MYSQL_DEFAULTS_FILE:-}" || ! -f "${MYSQL_DEFAULTS_FILE}" ]]; then
  echo "Usage: MYSQL_DEFAULTS_FILE=/secure/client.cnf MYSQL_DATABASE=degloorone $0 /secure/backup.sql" >&2
  exit 2
fi
[[ $(stat -c '%a' "$MYSQL_DEFAULTS_FILE") =~ ^[46]00$ ]] || { echo "Client credential file must be mode 400 or 600." >&2; exit 2; }
[[ $(mysql --version) == *"8.4."* && $(mysqldump --version) == *"8.4."* ]] || { echo "Use MySQL 8.4 clients." >&2; exit 2; }
db=(mysql --defaults-file="$MYSQL_DEFAULTS_FILE" --batch --skip-column-names "$MYSQL_DATABASE")
[[ $("${db[@]}" -e 'SELECT VERSION()') == 8.4.* ]] || { echo "Use MySQL 8.4 server." >&2; exit 2; }
# Only the current InnoDB application schema is supported; protect against silently omitted objects.
[[ $("${db[@]}" -e "SELECT COUNT(*) FROM information_schema.tables WHERE table_schema=DATABASE() AND (engine IS NULL OR engine<>'InnoDB')") == 0 ]] || { echo "Unsupported table engine or view; stop and review backup." >&2; exit 2; }
[[ $("${db[@]}" -e "SELECT (SELECT COUNT(*) FROM information_schema.routines WHERE routine_schema=DATABASE())+(SELECT COUNT(*) FROM information_schema.events WHERE event_schema=DATABASE())+(SELECT COUNT(*) FROM information_schema.triggers WHERE trigger_schema=DATABASE())") == 0 ]] || { echo "Stored program objects require a reviewed backup procedure." >&2; exit 2; }
destination=$1
if [[ -e "$destination" || -L "$destination" || -e "$destination.sha256" || -L "$destination.sha256" ]]; then
  echo "Refusing to overwrite an existing archive or checksum." >&2; exit 2
fi
temporary=$(mktemp -- "${destination}.partial.XXXXXXXX")
trap 'rm -f -- "$temporary"' EXIT
mysqldump --defaults-file="$MYSQL_DEFAULTS_FILE" --single-transaction --skip-lock-tables --skip-add-locks --skip-add-drop-table --no-tablespaces --set-gtid-purged=OFF --skip-triggers --hex-blob "$MYSQL_DATABASE" > "$temporary"
[[ -s "$temporary" ]] || { echo "Empty backup; stopped." >&2; exit 2; }
ln -- "$temporary" "$destination"
( set -o noclobber; sha256sum -- "$destination" > "$destination.sha256" )
echo "Backup and SHA-256 checksum created. Store encrypted; test restoration in isolation."
