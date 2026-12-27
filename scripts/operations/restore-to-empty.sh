#!/usr/bin/env bash
# Only restore operator-created, trusted SQL to an isolated empty recovery schema.
set -euo pipefail
umask 077
if [[ $# != 2 || "${MYSQL_DATABASE:-}" != "$2" || ! "$2" =~ ^recovery_[A-Za-z0-9_]+$ || -z "${MYSQL_DEFAULTS_FILE:-}" || ! -f "${MYSQL_DEFAULTS_FILE}" ]]; then
  echo "Usage: MYSQL_DEFAULTS_FILE=/secure/recovery.cnf MYSQL_DATABASE=recovery_unique $0 /secure/backup.sql recovery_unique" >&2
  exit 2
fi
[[ $(stat -c '%a' "$MYSQL_DEFAULTS_FILE") =~ ^[46]00$ ]] || { echo "Client credential file must be mode 400 or 600." >&2; exit 2; }
[[ $(mysql --version) == *"8.4."* ]] || { echo "Use MySQL 8.4 client." >&2; exit 2; }
archive=$1
[[ -f "$archive" && -f "$archive.sha256" ]] || { echo "Backup or checksum missing." >&2; exit 2; }
[[ $(cut -d ' ' -f1 -- "$archive.sha256") == "$(sha256sum -- "$archive" | cut -d ' ' -f1)" ]] || { echo "Checksum mismatch; restore stopped." >&2; exit 2; }
db=(mysql --defaults-file="$MYSQL_DEFAULTS_FILE" --batch --skip-column-names "$MYSQL_DATABASE")
[[ $("${db[@]}" -e 'SELECT VERSION()') == 8.4.* && $("${db[@]}" -e 'SELECT DATABASE()') == "$MYSQL_DATABASE" ]] || { echo "Unexpected server or database." >&2; exit 2; }
[[ $("${db[@]}" -e "SELECT (SELECT COUNT(*) FROM information_schema.tables WHERE table_schema=DATABASE())+(SELECT COUNT(*) FROM information_schema.routines WHERE routine_schema=DATABASE())+(SELECT COUNT(*) FROM information_schema.events WHERE event_schema=DATABASE())+(SELECT COUNT(*) FROM information_schema.triggers WHERE trigger_schema=DATABASE())") == 0 ]] || { echo "Recovery database is not empty; restore stopped." >&2; exit 2; }
# MySQL DDL commits implicitly. A failed restore must be discarded, not retried in place.
mysql --defaults-file="$MYSQL_DEFAULTS_FILE" --binary-mode "$MYSQL_DATABASE" < "$archive"
echo "Restore completed in $MYSQL_DATABASE. Validate counts, checksums, access and workflows before promotion."
