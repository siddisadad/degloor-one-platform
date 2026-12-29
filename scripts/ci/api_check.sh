#!/usr/bin/env bash
# Run an integration command only against a freshly started local API using a disposable schema.
set -euo pipefail
if [[ $# -ne 2 ]]; then
  echo "Usage: $0 /path/platform-api.jar <smoke|rate-limit|mobile|production>" >&2
  exit 2
fi
jar="$(realpath "$1")"
mode="$2"
[[ -f "$jar" ]] || { echo "Backend JAR missing." >&2; exit 2; }
# These checks create synthetic records or probe production behavior. They must not target real systems.
[[ "${DEGLOOR_CI_DISPOSABLE:-}" == true ]] || { echo "Set DEGLOOR_CI_DISPOSABLE=true only for a disposable CI database." >&2; exit 2; }
case "${SPRING_DATASOURCE_URL:-}" in
  jdbc:mysql://127.0.0.1:*/deglooroneci\?*|jdbc:mysql://127.0.0.1:*/deglooroneupgrade\?*) ;;
  *) echo "Use an explicitly configured disposable loopback CI database." >&2; exit 2 ;;
esac
case "$mode" in
  smoke|rate-limit|mobile|production) ;;
  *) echo "Invalid integration mode: $mode" >&2; exit 2 ;;
esac
export API_BASE=http://127.0.0.1:18080/api/v1
export RELEASE_BASE=http://127.0.0.1:18080
log="$(mktemp)"
pid=""
finish() {
  rc=$?
  trap - EXIT
  if [[ -n "$pid" ]]; then kill "$pid" 2>/dev/null || true; wait "$pid" 2>/dev/null || true; fi
  if [[ $rc -ne 0 ]]; then echo "::group::API startup and request log"; tail -n 150 "$log"; echo "::endgroup::"; fi
  rm -f "$log"
  exit "$rc"
}
trap finish EXIT
if [[ "$mode" == rate-limit ]]; then export APP_RATE_LIMIT_AUTH_PER_MINUTE=2; fi
java -jar "$jar" --server.address=127.0.0.1 --server.port=18080 > "$log" 2>&1 &
pid=$!
for attempt in $(seq 1 90); do
  kill -0 "$pid" || { echo "API terminated during startup" >&2; exit 1; }
  if curl --noproxy '*' -fsS --max-time 2 "$RELEASE_BASE/actuator/health/readiness" > /dev/null; then break; fi
  sleep 2
done
curl --noproxy '*' -fsS --max-time 5 "$RELEASE_BASE/actuator/health/readiness"
case "$mode" in
  smoke) python3 scripts/swagger_smoke.py; python3 scripts/smoke.py ;;
  rate-limit) python3 scripts/rate_limit_smoke.py ;;
  mobile) (
    cd mobile
    flutter test --no-pub test/live_api_test.dart \
      --dart-define=LIVE_API=true \
      --dart-define=LIVE_API_BASE="$API_BASE" \
      --dart-define=LIVE_ADMIN_EMAIL="$APP_ADMIN_EMAIL" \
      --dart-define=LIVE_ADMIN_PASSWORD="$APP_ADMIN_PASSWORD"
  ) ;;
  production) python3 scripts/production_smoke.py ;;
esac
