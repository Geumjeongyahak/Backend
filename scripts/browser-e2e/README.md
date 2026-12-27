# 브라우저 테스트용 API

JDK 21, Docker Compose v2 이상, Bash, Python 3가 필요합니다. 저장소 루트에서 실행합니다.

```bash
bash scripts/browser-e2e.sh up
# 다른 터미널에서 FE Playwright를 실행합니다.
bash scripts/browser-e2e.sh down
```

API 주소는 `http://127.0.0.1:18080/api/v1`입니다. 관리자 `admin@example.test`와
방문자 `guest@example.test`의 테스트 암호는 `BrowserOnly1!`입니다.
시작 시 새 PostgreSQL 16에 Flyway를 적용하고 두 계정과 테스트분반, 테스트학생을 생성합니다.
두 계정으로 로그인 후 관리자의 학생 조회와 방문자의 403 응답까지 확인한 뒤 준비가 끝납니다.

서버와 DB는 외부 경로가 없는 Docker 내부 네트워크에 연결됩니다. 고정 대상만 전달하는
Nginx 게이트웨이가 루프백에서 요청을 받습니다. 메일, Google OAuth, Drive와 Storage는
테스트 대역을 쓰고 Firebase는 끕니다. 계정과 DB는 테스트 전용이며 다른 환경에서 사용하지 마세요.
DB 저장소는 tmpfs입니다. 실패하거나 중단한 뒤에도 `down`으로 정리할 수 있습니다.

실행기와 테스트 대역은 테스트 소스에만 있습니다. 별도 Gradle 초기화 스크립트로 실행 파일을
준비하므로 기존 운영 JAR과 H2 테스트 설정은 그대로 유지합니다.
