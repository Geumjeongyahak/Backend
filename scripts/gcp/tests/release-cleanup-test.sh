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

# --- shim: sudo 는 그대로 넘기고, apt-get·journalctl 은 기록만 한다 ---------------
SHIM="${WORK}/bin"
mkdir -p "${SHIM}"
CALLS="${WORK}/calls.log"
cat >"${SHIM}/sudo" <<'EOF'
#!/usr/bin/env bash
exec env "$@"
EOF
for cmd in apt-get journalctl; do
  cat >"${SHIM}/${cmd}" <<EOF
#!/usr/bin/env bash
echo "${cmd} \$*" >> "${CALLS}"
if [[ -n "\${SHIM_FAIL:-}" ]]; then exit 1; fi
EOF
done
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

echo "ok release-cleanup-test"
