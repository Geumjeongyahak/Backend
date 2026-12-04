# #259 검토 기록

## 규칙 1차 검증

| 문서 | 판정 | 근거 |
|---|---|---|
| CLAUDE.md (도메인 경계·응답·BaseEntity·권한) | 해당 없음 | 바뀐 것은 `scripts/` 셸과 검사뿐. `src/` 무변경 |
| CLAUDE.md (커밋 scope) | 지킴 | 배포 스크립트는 `global` (최근 `fix(global): prod 배포 …`와 같음) |
| rules/writing-a-plan | 지킴 | 실패 경로(정리 단계 실패=경고, 여유 부족=전환 전 실패, apt 잠금 120초)를 plan에 적음. 구현 중 바뀐 것은 아래 «계획과 달라진 것» |
| rules/changing-code | 지킴 | `02_switch-release.sh` 호출자 3곳(deploy-dev·deploy-prod·rollback) 모두 인자 형태 그대로. `prune` 호출자 2곳(전환 전·헬스 뒤) |
| rules/testing | 지킴 | 새 단언 모두 고치기 전 스크립트에서 실패 확인(`git stash -- scripts/gcp/05_app`). VM 명령은 PATH shim으로 호출만 기록 |
| rules/diff-signals | 해당 없음 | Java 변경 없음 |

## 계획과 달라진 것

- 보관 기준을 jar mtime에서 `releases/.history`(헬스 체크를 통과한 릴리스)로 바꿨다. 한 번도 뜨지 못한 업로드가 되돌리기 후보를 밀어내기 때문(codex 1회차)
- 재시작(설치 스크립트) 실패도 헬스 체크 실패처럼 이전 릴리스로 되돌린다(codex 3회차). 원래 있던 빈틈이지만 이번에 실패 지점(dpkg 복구)이 늘어서 같이 막았다

## 검사

- `scripts/harness/verify.sh` 통과 (새 `release-cleanup-test.sh` 포함, Java 무변경)
- dev VM에서 `df -Pm`·`dpkg-query` 출력 형식 확인 (읽기만)

## codex 리뷰

| 회차 | 범위 | P1 | P2 | 수용 | 반려 | 남은 P1·P2 |
|---|---|---|---|---|---|---|
| 1 | `dev`(cb18e4a6) 대비 전체 | 1 | 3 | 4 | 0 | 0 |
| 2 | 전체 | 1 | 2 | 3 | 0 | 0 |
| 3 | 전체 | 0 | 3 | 2 | 0 | 1 (local, 후속) |
| 확인 1 | `scripts/gcp/05_app` (전체 범위 회차가 10분을 넘어 좁힘) | 0 | 2 | 1 | 1 | 0 |
| 확인 2 | `scripts/gcp/05_app` | 0 | 2 | 1 | 1 | 0 |

확인 2의 이력 지적은 같은 자리 세 번째라 패치를 멈추고 사람에게 물었다. 답: 이력 방식 유지 + 한 줄 수정(A). 이력이 없는 상태는 dev·prod 첫 배포 한 번뿐이라 경계 사례가 닫힌다.

3회차 `local` 1건(이력이 없는 VM에서 첫 전환이 검증된 SHA로의 롤백이고 그것이 공간 부족으로 중단되면 그 SHA가 이력에 안 남음)은 예산 규칙대로 원장에 적고 후속으로 둔다.
