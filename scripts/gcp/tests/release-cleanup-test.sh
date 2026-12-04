#!/usr/bin/env bash
# 02_switch-release.sh 의 전환 전 디스크 정리와 01_install-app-service.sh 의 apt 자가 복구를 본다 (#259).
# VM 명령(sudo, apt-get, journalctl)은 PATH shim 으로 바꿔 호출만 기록한다.
set -euo pipefail

ROOT_DIR="$(git -C "$(dirname "${BASH_SOURCE[0]}")" rev-parse --show-toplevel)"
SWITCH="${ROOT_DIR}/scripts/gcp/05_app/02_switch-release.sh"
APP_INSTALL="${ROOT_DIR}/scripts/gcp/05_app/01_install-app-service.sh"

WORK="$(mktemp -d)"
trap 'rm -rf "${WORK}"' EXIT

fail() {
  echo "FAIL: $*" >&2
  exit 1
}

# --- shim: sudo 는 그대로 넘기고, apt-get·apt-mark·journalctl·dpkg 는 기록만 한다 ---------------
SHIM="${WORK}/bin"
mkdir -p "${SHIM}"
CALLS="${WORK}/calls.log"
cat >"${SHIM}/sudo" <<'EOF'
#!/usr/bin/env bash
exec env "$@"
EOF
for cmd in apt-get apt-mark journalctl dpkg; do
  cat >"${SHIM}/${cmd}" <<EOF
#!/usr/bin/env bash
echo "${cmd} \$*" >> "${CALLS}"
if [[ -n "\${SHIM_FAIL:-}" ]]; then exit 1; fi
EOF
done
# BSD mv(macOS)에는 -T 가 없다. 대상이 파일 심링크라 -T 를 빼도 같은 동작이다
cat >"${SHIM}/mv" <<'EOF'
#!/usr/bin/env bash
args=()
for a in "$@"; do [[ "${a}" == "-T" ]] || args+=("${a}"); done
exec /bin/mv "${args[@]}"
EOF
chmod +x "${SHIM}"/*

new_app_dir() {
  local dir="${WORK}/app-$1"
  mkdir -p "${dir}/releases"
  # 오래된 것부터 r01..r10. mtime 으로 순서를 매긴다
  local i
  for i in $(seq -w 1 10); do
    : >"${dir}/releases/r${i}.jar"
    touch -t "2026010100${i}" "${dir}/releases/r${i}.jar"
  done
  ln -s "releases/r01.jar" "${dir}/app.jar"
  echo "${dir}"
}

run_switch_fn() {
  # 스크립트를 source 해서 함수만 부른다. source 로는 main 이 돌면 안 된다
  local app_dir="$1"
  shift
  (
    export PATH="${SHIM}:${PATH}"
    export APP_DIR="${app_dir}"
    # shellcheck disable=SC1090
    source "${SWITCH}"
    "$@"
  )
}

# 1. source 만으로는 아무것도 하지 않는다 -----------------------------------------
dir="$(new_app_dir source)"
out="$(run_switch_fn "${dir}" true 2>&1)" || fail "sourcing the script failed: ${out}"
[[ -z "${out}" ]] || fail "sourcing the script ran main: ${out}"
[[ "$(readlink "${dir}/app.jar")" == "releases/r01.jar" ]] || fail "sourcing switched the release"

# 2. 정리: 최신 5개 + 지금 릴리스(r01) + 전환 대상(r02) 만 남는다 ---------------------
dir="$(new_app_dir prune)"
: >"${CALLS}"
RELEASES_KEEP=5 MIN_FREE_MB=0 run_switch_fn "${dir}" cleanup_disk r02 >/dev/null 2>&1 \
  || fail "cleanup_disk failed with enough space"
left="$(cd "${dir}/releases" && ls -1 | sort | tr '\n' ' ')"
[[ "${left}" == "r01.jar r02.jar r06.jar r07.jar r08.jar r09.jar r10.jar " ]] \
  || fail "unexpected releases after prune: ${left}"
grep -q '^apt-get .*clean' "${CALLS}" || fail "apt-get clean not called"
grep -q '^journalctl --vacuum-size=' "${CALLS}" || fail "journalctl vacuum not called"
grep -q '^apt-get .*autoremove --purge' "${CALLS}" || fail "apt-get autoremove --purge not called"
# 멈춘 dpkg 를 먼저 끝내야 autoremove 가 돈다
dpkg_at="$(grep -n '^dpkg --configure -a' "${CALLS}" | head -1 | cut -d: -f1 || true)"
fix_at="$(grep -n '^apt-get .*-f install -y' "${CALLS}" | head -1 | cut -d: -f1 || true)"
autoremove_at="$(grep -n '^apt-get .*autoremove' "${CALLS}" | head -1 | cut -d: -f1 || true)"
[[ -n "${dpkg_at}" && -n "${fix_at}" ]] || fail "cleanup must repair dpkg: $(cat "${CALLS}")"
(( dpkg_at < autoremove_at && fix_at < autoremove_at )) || fail "dpkg repair must run before autoremove"
# autoremove 가 앱 런타임(JRE)을 지우지 않게 먼저 수동 설치로 표시한다
mark_at="$(grep -n '^apt-mark manual openjdk-21-jre-headless' "${CALLS}" | head -1 | cut -d: -f1 || true)"
[[ -n "${mark_at}" ]] && (( mark_at < autoremove_at )) || fail "JRE must be marked manual before autoremove"

# 3. 기본 보관 개수는 5개다 -------------------------------------------------------
dir="$(new_app_dir default-keep)"
MIN_FREE_MB=0 run_switch_fn "${dir}" cleanup_disk r01 >/dev/null 2>&1 || fail "cleanup_disk failed"
count="$(ls -1 "${dir}/releases" | wc -l | tr -d ' ')"
[[ "${count}" == "6" ]] || fail "default RELEASES_KEEP should keep 5 + current, got ${count}"

# 4. apt·journalctl 이 실패해도 정리는 계속된다 --------------------------------------
dir="$(new_app_dir apt-broken)"
SHIM_FAIL=1 MIN_FREE_MB=0 run_switch_fn "${dir}" cleanup_disk r01 >/dev/null 2>&1 \
  || fail "cleanup_disk should not fail when apt/journalctl fail"

# 5. 정리하고도 여유가 모자라면 실패하고, 전환은 일어나지 않는다 -------------------
dir="$(new_app_dir no-space)"
sha="$(printf 'a%.0s' $(seq 1 40))"
: >"${dir}/releases/${sha}.jar"
if out="$(PATH="${SHIM}:${PATH}" APP_DIR="${dir}" MIN_FREE_MB=999999999 \
  INSTALL_SCRIPT=/nonexistent "${SWITCH}" "${sha}" 2>&1)"; then
  fail "switch should fail when disk space is too low"
fi
grep -q 'free' <<<"${out}" || fail "low-space failure should report free space: ${out}"
[[ "$(readlink "${dir}/app.jar")" == "releases/r01.jar" ]] || fail "release switched despite low disk"

# 7. 한 번도 뜨지 못한 업로드가 되돌리기 후보(이력)를 밀어내지 않는다 ----------------
dir="${WORK}/app-history"
mkdir -p "${dir}/releases"
n=0
for sha in g1 g2 g3 f1 f2 f3 f4 f5 f6 f7; do
  n=$((n + 1))
  : >"${dir}/releases/${sha}.jar"
  touch -t "$(printf '20260101%04d' "${n}")" "${dir}/releases/${sha}.jar"
done
printf 'g1\ng2\ng3\n' >"${dir}/releases/.history"
ln -s "releases/g3.jar" "${dir}/app.jar"
RELEASES_KEEP=5 MIN_FREE_MB=0 run_switch_fn "${dir}" cleanup_disk f7 >/dev/null 2>&1 || fail "cleanup_disk failed"
left="$(cd "${dir}/releases" && ls -1 *.jar | sort | tr '\n' ' ')"
[[ "${left}" == "f7.jar g1.jar g2.jar g3.jar " ]] || fail "failed uploads should not evict healthy releases: ${left}"

# 8. 헬스 체크를 통과한 릴리스는 이력에 남고, 같은 SHA 는 한 번만 센다 -------------
run_switch_fn "${dir}" record_release f7
run_switch_fn "${dir}" record_release g1
recent="$(RELEASES_KEEP=3 run_switch_fn "${dir}" recent_releases | tr '\n' ' ')"
[[ "${recent}" == "g1 f7 g3 " ]] || fail "recent_releases should be newest-first and unique: ${recent}"

# 9. 이력이 없던 VM: 방금 올린 전환 대상은 이력에 넣지 않는다 ----------------------
dir="${WORK}/app-seed"
mkdir -p "${dir}/releases"
n=0
for sha in g1 g2 g3 g4 g5 g6 new; do
  n=$((n + 1))
  : >"${dir}/releases/${sha}.jar"
  touch -t "$(printf '20260101%04d' "${n}")" "${dir}/releases/${sha}.jar"
done
ln -s "releases/g6.jar" "${dir}/app.jar"
RELEASES_KEEP=5 MIN_FREE_MB=0 run_switch_fn "${dir}" cleanup_disk new >/dev/null 2>&1 || fail "cleanup_disk failed"
grep -qx new "${dir}/releases/.history" && fail "seed must not record the unswitched target"
left="$(cd "${dir}/releases" && ls -1 *.jar | sort | tr '\n' ' ')"
[[ "${left}" == "g2.jar g3.jar g4.jar g5.jar g6.jar new.jar " ]] \
  || fail "first cleanup should keep 5 healthy releases + target: ${left}"

# 10. 이력 파일이 비어 있으면 아무 jar 도 지우지 않는다 -------------------------------
dir="$(new_app_dir empty-history)"
: >"${dir}/releases/.history"
RELEASES_KEEP=1 MIN_FREE_MB=0 run_switch_fn "${dir}" cleanup_disk r02 >/dev/null 2>&1 || fail "cleanup_disk failed"
count="$(ls -1 "${dir}/releases"/*.jar | wc -l | tr -d ' ')"
[[ "${count}" == "10" ]] || fail "empty history must not prune anything, ${count} left"

# 11. 재시작(설치 스크립트)이 실패하면 이전 릴리스로 되돌리고 실패한다 -------------
dir="$(new_app_dir restart-fails)"
prev="$(printf 'b%.0s' $(seq 1 40))"
next="$(printf 'c%.0s' $(seq 1 40))"
: >"${dir}/releases/${prev}.jar"
: >"${dir}/releases/${next}.jar"
ln -sfn "releases/${prev}.jar" "${dir}/app.jar"
printf '#!/usr/bin/env bash\nexit 2\n' >"${WORK}/failing-install.sh"
chmod +x "${WORK}/failing-install.sh"
if out="$(PATH="${SHIM}:${PATH}" APP_DIR="${dir}" MIN_FREE_MB=0 HEALTH_TIMEOUT_SECONDS=0 \
  INSTALL_SCRIPT="${WORK}/failing-install.sh" "${SWITCH}" "${next}" 2>&1)"; then
  fail "switch should fail when restart fails"
fi
[[ "$(readlink "${dir}/app.jar")" == "releases/${prev}.jar" ]] \
  || fail "restart failure must roll app.jar back: $(readlink "${dir}/app.jar") / ${out}"

# 12. 정리 중 -f install 이 실패하면 인덱스를 갱신하고 다시 시도한다 -----------------
dir="$(new_app_dir stale-index)"
: >"${CALLS}"
SHIM_FAIL=1 MIN_FREE_MB=0 run_switch_fn "${dir}" cleanup_disk r01 >/dev/null 2>&1 || fail "cleanup_disk failed"
grep -q '^apt-get .* update$' "${CALLS}" || fail "cleanup must refresh apt index when -f install fails"
[[ "$(grep -c -- '-f install -y' "${CALLS}")" == "2" ]] || fail "cleanup must retry -f install once"

# 13. 이력이 없는 채로 기록하면 먼저 지금 있는 jar 로 이력을 만든다 ----------------
dir="$(new_app_dir record-seeds)"
run_switch_fn "${dir}" record_release r10
lines="$(wc -l <"${dir}/releases/.history" | tr -d ' ')"
[[ "${lines}" -ge 10 ]] || fail "record_release must seed history before appending, got ${lines} line(s)"
RELEASES_KEEP=5 MIN_FREE_MB=0 run_switch_fn "${dir}" prune r10 >/dev/null 2>&1
count="$(ls -1 "${dir}/releases"/*.jar | wc -l | tr -d ' ')"
[[ "${count}" == "6" ]] || fail "prune after seeded record should keep 5 + current, got ${count}"

# 6. apt 자가 복구가 기본 패키지 설치보다 앞에 있다 --------------------------------
line_of() { grep -n -F -- "$1" "${APP_INSTALL}" | head -1 | cut -d: -f1 || true; }
configure_line="$(line_of 'dpkg --configure -a')"
fix_line="$(line_of '-f install -y')"
install_line="$(line_of 'install -y "${BASE_PACKAGES[@]}"')"
[[ -n "${configure_line}" ]] || fail "01_install-app-service.sh must run dpkg --configure -a"
[[ -n "${fix_line}" ]] || fail "01_install-app-service.sh must run apt-get -f install"
[[ -n "${install_line}" ]] || fail "01_install-app-service.sh must install BASE_PACKAGES"
(( configure_line < install_line && fix_line < install_line )) \
  || fail "apt self-repair must come before installing base packages"
# 의존 패키지가 빠져 dpkg --configure -a 가 실패해도 -f install 까지 간다
grep -Fq 'if ! sudo DEBIAN_FRONTEND=noninteractive dpkg --configure -a' "${APP_INSTALL}" \
  || fail "first dpkg --configure -a must not abort the script"
# -f install 이 실패하면 인덱스를 갱신하고 다시 시도한다
grep -Fq 'if ! sudo DEBIAN_FRONTEND=noninteractive apt-get "${APT_OPTS[@]}" -f install -y' "${APP_INSTALL}" \
  || fail "apt-get -f install failure must refresh the index and retry"
# 본문 apt-get update 를 건너뛸 수 있으므로 Caddy 설치는 스스로 인덱스를 갱신한다
caddy_update="$(grep -n -A2 'command -v caddy' "${APP_INSTALL}" | grep -m1 'apt-get update' || true)"
[[ -n "${caddy_update}" ]] || fail "configure_caddy must apt-get update before installing prerequisites"

echo "ok release-cleanup-test"
