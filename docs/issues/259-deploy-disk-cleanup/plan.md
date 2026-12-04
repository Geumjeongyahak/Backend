# 배포할 때마다 VM 디스크를 정리하고, apt가 반쯤 설치된 상태면 스스로 복구한다

이슈: #259 [FIX] VM 디스크가 차면 배포가 apt 단계에서 매번 실패함
spec: [spec.md](spec.md)

도메인 코드·스키마·권한은 건드리지 않는다. 바뀌는 것은 `scripts/gcp/05_app/`의 셸 스크립트 둘과
그 테스트다.

## 1. 전환 전 디스크 정리 — `02_switch-release.sh`

`main`에서 대상 jar를 확인한 직후, `point_to` 전에 `cleanup_disk <target>`을 부른다.

| 순서 | 무엇 | 실패하면 |
|---|---|---|
| 1 | 릴리스 jar 정리: 최신 `RELEASES_KEEP`개만 남긴다. **지금 릴리스와 전환 대상은 개수와 상관없이 남긴다** | — (rm 실패는 `set -e`로 중단) |
| 2 | `apt-get clean` | 경고만 남기고 계속 |
| 3 | `journalctl --vacuum-size=${JOURNAL_MAX_SIZE:-200M}` | 경고만 남기고 계속 |
| 4 | `apt-get autoremove --purge -y` (지난 커널 등 자동 설치된 고아 패키지) | 경고만 남기고 계속 |
| 5 | 루트 여유가 `MIN_FREE_MB`(기본 1024) 미만이면 남은 MB를 찍고 **전환하지 않고** exit 1 | 배포 실패, 지금 릴리스는 그대로 돈다 |

- 2~4는 정리를 «시도»하는 것이다. apt가 다른 프로세스(unattended-upgrades)에 잠겨 있거나
  깨져 있어도 배포를 막지 않는다. 막는 판단은 5의 여유 공간 하나로 한다
- apt 잠금 대기 상한: `-o DPkg::Lock::Timeout=120`(120초). 넘으면 그 단계는 경고로 넘어간다
- `RELEASES_KEEP` 기본값을 10에서 5로 줄인다. 되돌리기는 최근 5개 커밋까지 가능해진다
- 헬스 체크 뒤의 기존 `prune`은 같은 함수를 쓴다(전환 대상이 곧 지금 릴리스)
- 되돌리기(`rollback.yml`)도 이 스크립트를 부르므로 옛 SHA로 전환할 때도 정리가 돈다.
  전환 대상을 지우지 않는 규칙이 이 경우를 막는다

판정: `scripts/gcp/tests/release-cleanup-test.sh`(새로 씀)가 통과한다.
- jar 8개 + 지금 릴리스(가장 오래됨) + 대상(두 번째로 오래됨) → keep 5 → 남는 것은 최신 5개 + 지금 + 대상
- `MIN_FREE_MB`를 아주 크게 → `cleanup_disk`가 실패하고 `app.jar`가 바뀌지 않는다
- apt/journalctl이 실패하는 shim → 경고만 남고 계속한다
- `sudo`·`apt-get`·`journalctl`은 PATH shim으로 바꿔 호출만 기록한다(실제 VM 명령은 안 돈다)

테스트할 수 있게 스크립트 끝의 `main "$@"`을 `[[ "${BASH_SOURCE[0]}" == "$0" ]] && main "$@"`로 바꿔
source해도 실행되지 않게 한다.

## 2. apt 자가 복구 — `01_install-app-service.sh`

`apt-get update` 앞에:

```bash
sudo dpkg --configure -a
sudo apt-get -f install -y
```

필요한 패키지(`ca-certificates curl gnupg openjdk-21-jre-headless`)가 전부 `install ok installed`면
`apt-get update/install`을 건너뛴다. 하나라도 없으면 지금처럼 설치한다.

- 복구가 실패하면(디스크 부족 등) `set -e`로 그 자리에서 실패한다. 이때 원인이 apt 출력에 그대로
  남는다. 1의 정리가 먼저 돌기 때문에 디스크 부족으로 여기까지 오는 일은 드물다
- 잠금 대기 상한 120초, 1과 같다

판정: `release-cleanup-test.sh`에 정적 단언 추가 — `dpkg --configure -a`와 `apt-get -f install`이
`apt-get update`보다 앞에 있다. 실제 동작은 dev VM 배포로 확인한다.

## 3. 검사에 넣기

`scripts/harness/verify.sh`의 `observability configuration contract` 옆에 새 테스트를 부른다.

판정: `scripts/harness/verify.sh` 통과.

## 확인

1. `scripts/gcp/tests/release-cleanup-test.sh`
2. `scripts/harness/verify.sh`
3. 병합 뒤 dev 배포 로그에 정리 결과(지운 jar, 남은 MB)가 찍히고 배포가 초록

## 구현 중 바뀐 것 (codex 리뷰)

- 보관 기준: jar mtime → `releases/.history`(헬스 체크를 통과한 릴리스). 이력이 없던 VM은 첫 정리 때
  있는 jar로 채운다(전환 대상 제외). 이력이 비어 있으면 jar를 지우지 않는다
- 정리 순서: jar · apt 캐시 · journal → `dpkg --configure -a` · `-f install`(404면 `update` 후 재시도) → `autoremove` → `clean`
- 재시작(설치 스크립트) 실패도 헬스 체크 실패처럼 이전 릴리스로 되돌린다
- `01_install-app-service.sh`: 첫 `dpkg --configure -a` 실패는 경고로 넘기고 `-f install`(404면 재시도) 뒤
  한 번 더 configure. Caddy 첫 설치 전 `apt-get update`
