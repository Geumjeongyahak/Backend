#!/usr/bin/env bash
# 앱 jar 를 커밋 SHA 단위 릴리스로 바꿔 끼운다. 배포와 되돌리기가 같은 절차다.
#
#   02_switch-release.sh <sha>             releases/<sha>.jar 로 전환
#   02_switch-release.sh --list            보관된 릴리스와 지금 릴리스
#
# 배치 (APP_DIR, 기본 ~/app-dev):
#   releases/<sha>.jar   CI가 초록인 커밋의 jar
#   releases/.history    헬스 체크를 통과한 릴리스, 한 줄에 하나. 최근 RELEASES_KEEP 개의 jar 만 남긴다
#                        (지금 릴리스와 전환 대상은 개수와 상관없이 남긴다. 한 번도 뜨지 못한 jar 는 지운다)
#   app.jar -> releases/<sha>.jar   systemd 가 띄우는 경로 (01_install-app-service.sh 의 JAR_PATH)
#
# 전환 전에 디스크를 정리한다 (#259): 오래된 jar, apt 캐시, journal, 쓰지 않는 커널.
# 정리하고도 여유가 MIN_FREE_MB 보다 적으면 전환하지 않고 실패한다. 지금 릴리스는 그대로 돈다.
#
# 전환 뒤 헬스 체크가 실패하면 바로 이전 릴리스로 되돌리고 실패로 끝난다.
# DB 마이그레이션은 되돌리지 않는다. 마이그레이션은 이전 코드가 견디는 모양(컬럼 추가 등)으로만 쓴다.
# Flyway 는 모르는 미래 마이그레이션을 기본으로 무시하므로(ignoreMigrationPatterns=*:future) 옛 jar 도 뜬다.
set -euo pipefail

APP_DIR="${APP_DIR:-$HOME/app-dev}"
SERVICE_NAME="${SERVICE_NAME:-gjlearn-app}"
HEALTH_URL="${HEALTH_URL:-http://127.0.0.1:9090/actuator/health}"
HEALTH_TIMEOUT_SECONDS="${HEALTH_TIMEOUT_SECONDS:-120}"
RELEASES_KEEP="${RELEASES_KEEP:-5}"
MIN_FREE_MB="${MIN_FREE_MB:-1024}"
JOURNAL_MAX_SIZE="${JOURNAL_MAX_SIZE:-200M}"
APT_LOCK_TIMEOUT="${APT_LOCK_TIMEOUT:-120}"
INSTALL_SCRIPT="${INSTALL_SCRIPT:-${APP_DIR}/01_install-app-service.sh}"

RELEASES_DIR="${APP_DIR}/releases"
HISTORY="${RELEASES_DIR}/.history"
APP_JAR="${APP_DIR}/app.jar"

current_release() {
  if [[ -L "${APP_JAR}" ]]; then
    basename "$(readlink "${APP_JAR}")" .jar
  fi
}

list_releases() {
  local current
  current="$(current_release)"
  echo "current: ${current:-(none)}"
  ls -1t "${RELEASES_DIR}"/*.jar 2>/dev/null | while read -r jar; do
    local sha
    sha="$(basename "${jar}" .jar)"
    printf '%s %s\n' "$([[ "${sha}" == "${current}" ]] && echo '*' || echo ' ')" "${sha}"
  done
}

# 처음 한 번: 예전 배포가 남긴 진짜 파일 app.jar 를 릴리스로 옮겨 되돌릴 자리를 만든다
adopt_legacy_jar() {
  if [[ -f "${APP_JAR}" && ! -L "${APP_JAR}" ]]; then
    mv "${APP_JAR}" "${RELEASES_DIR}/legacy.jar"
    ln -s "releases/legacy.jar" "${APP_JAR}"
    echo "adopted existing app.jar as release 'legacy'"
  fi
}

point_to() {
  ln -sfn "releases/$1.jar" "${APP_DIR}/app.jar.next"
  mv -T "${APP_DIR}/app.jar.next" "${APP_JAR}"
}

restart() {
  if [[ -x "${INSTALL_SCRIPT}" ]]; then
    (cd "${APP_DIR}" && "${INSTALL_SCRIPT}")
  else
    sudo systemctl restart "${SERVICE_NAME}.service"
  fi
}

wait_healthy() {
  local deadline=$((SECONDS + HEALTH_TIMEOUT_SECONDS))
  while (( SECONDS < deadline )); do
    if curl -fsS "${HEALTH_URL}" >/dev/null 2>&1 && sudo systemctl is-active --quiet "${SERVICE_NAME}"; then
      return 0
    fi
    sleep 3
  done
  return 1
}

# 이력 파일이 없던 VM(이 기능 이전 배포)은 지금 있는 jar 를 오래된 순으로 이력에 올린다.
# 전환 대상은 아직 뜬 적이 없으므로 넣지 않는다. 임시 파일에 다 쓴 뒤에 바꿔 끼운다
seed_history() {
  local target="${1:-}"
  [[ -f "${HISTORY}" ]] && return 0
  local tmp="${HISTORY}.tmp"
  ls -1tr "${RELEASES_DIR}"/*.jar 2>/dev/null | while read -r jar; do
    local sha
    sha="$(basename "${jar}" .jar)"
    [[ "${sha}" == "${target}" ]] || echo "${sha}"
  done >"${tmp}"
  mv -f "${tmp}" "${HISTORY}"
}

# 기록에 실패해도(디스크 부족) 이미 건강한 전환을 실패로 만들지 않는다.
# 이력이 아직 없으면(첫 정리에서 만들지 못했으면) 먼저 지금 있는 jar 로 만든다.
# 새 SHA 하나만 든 이력이 생기면 다음 정리가 이전 정상 jar 를 모두 지운다
record_release() {
  if ! seed_history; then
    echo "warning: could not seed ${HISTORY}; not recording $1" >&2
    return 0
  fi
  if ! echo "$1" >>"${HISTORY}"; then
    echo "warning: could not record $1 in ${HISTORY}" >&2
  fi
}

# 이력에서 최근에 뜬 RELEASES_KEEP 개 (같은 SHA 는 한 번만)
recent_releases() {
  awk '{ line[NR] = $0 } END { for (i = NR; i > 0; i--) if (!seen[line[i]]++) print line[i] }' "${HISTORY}" \
    | head -n "${RELEASES_KEEP}"
}

# 지킬 것: 최근에 뜬 RELEASES_KEEP 개, 지금 릴리스, 인자로 받은 릴리스(전환 대상).
# 그 밖의 jar 는 지운다. 업로드만 되고 한 번도 뜨지 못한 jar 가 되돌리기 후보를 밀어내지 않는다
prune() {
  local keep_target="${1:-}" keep
  if ! seed_history "${keep_target}"; then
    echo "warning: could not seed ${HISTORY}; skipping release prune" >&2
    return 0
  fi
  # 이력이 비어 있으면 무엇이 되돌리기 후보인지 모른다. 지우지 않는다
  if [[ ! -s "${HISTORY}" ]]; then
    echo "warning: ${HISTORY} is empty; skipping release prune" >&2
    return 0
  fi
  keep="$(recent_releases; current_release; echo "${keep_target}")"
  local jar sha
  for jar in "${RELEASES_DIR}"/*.jar; do
    [[ -e "${jar}" ]] || continue
    sha="$(basename "${jar}" .jar)"
    grep -Fqx -- "${sha}" <<<"${keep}" && continue
    rm -f "${jar}"
    echo "pruned ${sha}"
  done
}

free_mb() {
  df -Pm "${APP_DIR}" | awk 'NR == 2 { print $4 }'
}

# 정리 단계 하나가 실패해도(apt 잠금, 깨진 패키지) 배포를 막지 않는다. 막는 판단은 남은 공간 하나로 한다
try_cleanup() {
  if ! "$@"; then
    echo "warning: cleanup step failed: $*" >&2
  fi
}

cleanup_disk() {
  local target="$1"
  echo "disk before cleanup: $(free_mb)MB free"
  local apt_lock=(-o "DPkg::Lock::Timeout=${APT_LOCK_TIMEOUT}")
  prune "${target}"
  try_cleanup sudo apt-get "${apt_lock[@]}" clean
  try_cleanup sudo journalctl --vacuum-size="${JOURNAL_MAX_SIZE}"
  # 커널 업데이트가 중간에 멈춘 VM 은 dpkg 를 먼저 끝내야 autoremove 가 돈다
  try_cleanup sudo DEBIAN_FRONTEND=noninteractive dpkg --configure -a
  if ! sudo DEBIAN_FRONTEND=noninteractive apt-get "${apt_lock[@]}" -f install -y; then
    # 인덱스가 낡아 받을 패키지가 미러에서 사라졌으면(404) 갱신하고 한 번 더 시도한다
    try_cleanup sudo apt-get "${apt_lock[@]}" update
    try_cleanup sudo DEBIAN_FRONTEND=noninteractive apt-get "${apt_lock[@]}" -f install -y
  fi
  # 이미지에 따라 JRE 가 자동 설치로 표시돼 있으면 autoremove 가 앱 런타임을 지운다. 먼저 수동으로 못박는다
  try_cleanup sudo apt-mark manual openjdk-21-jre-headless
  try_cleanup sudo DEBIAN_FRONTEND=noninteractive apt-get "${apt_lock[@]}" autoremove --purge -y
  try_cleanup sudo apt-get "${apt_lock[@]}" clean

  local free
  free="$(free_mb)"
  echo "disk after cleanup: ${free}MB free"
  if (( free < MIN_FREE_MB )); then
    echo "not enough disk: ${free}MB free after cleanup, need ${MIN_FREE_MB}MB. not switching" >&2
    return 1
  fi
}

main() {
  if [[ "${1:-}" == "--list" ]]; then
    list_releases
    return 0
  fi

  local target="${1:-}"
  if [[ ! "${target}" =~ ^([0-9a-f]{40}|legacy)$ ]]; then
    echo "usage: $0 <commit sha (40 hex)> | legacy | --list" >&2
    return 2
  fi

  mkdir -p "${RELEASES_DIR}"
  adopt_legacy_jar

  if [[ ! -f "${RELEASES_DIR}/${target}.jar" ]]; then
    echo "release not found: ${target}" >&2
    list_releases >&2
    return 1
  fi

  cleanup_disk "${target}"

  local previous
  previous="$(current_release)"
  if [[ "${previous}" == "${target}" ]]; then
    echo "already on ${target}; restarting"
  fi

  echo "switch: ${previous:-(none)} -> ${target}"
  point_to "${target}"

  # 재시작(설치 스크립트)이 실패해도 헬스 체크 실패와 똑같이 이전 릴리스로 되돌린다.
  # 그냥 끝내면 검증 안 된 릴리스를 app.jar 가 가리킨 채 남는다
  if restart && wait_healthy; then
    echo "healthy on ${target}"
    record_release "${target}"
    prune
    return 0
  fi

  echo "restart failed or unhealthy on ${target} within ${HEALTH_TIMEOUT_SECONDS}s" >&2
  if [[ -n "${previous}" && "${previous}" != "${target}" ]]; then
    echo "rolling back to ${previous}" >&2
    point_to "${previous}"
    if restart && wait_healthy; then
      echo "rolled back to ${previous}" >&2
    else
      echo "rollback to ${previous} is also unhealthy" >&2
    fi
  fi
  return 1
}

# source 했을 때는 함수만 정의한다 (scripts/gcp/tests/release-cleanup-test.sh)
if [[ "${BASH_SOURCE[0]}" == "$0" ]]; then
  main "$@"
fi
