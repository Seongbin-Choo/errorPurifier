# Error Purifier

[AI Error Log Purifier](https://plugins.jetbrains.com/plugin/33969-ai-error-log-purifier)용 Spring Boot 백엔드입니다.
IntelliJ 콘솔 로그에서 비밀번호와 토큰을 가리고, 반복되는 스택 트레이스를 줄여 오류 주변의 로그를 추립니다.

같은 연결 오류가 47번 연속 발생하면 처음 두 번과 마지막 한 번을 남기고 중간 44번은 한 줄로 요약합니다.
최대 100만 자를 받아 AI에 보낼 로그를 12,000자 이내로 줄입니다.

<a id="self-hosted-quick-start"></a>

## Docker로 시작하기

Docker Compose로 백엔드와 MariaDB를 함께 실행합니다. [Windows PowerShell 안내](HELP.md#windows)

```bash
git clone https://github.com/Seongbin-Choo/errorPurifier.git
cd errorPurifier
cp .env.example .env
```

`.env`에서 `replace-me`로 시작하는 세 값을 각각 다른 난수로 바꾸세요.
macOS와 Linux에서는 `openssl rand -hex 32`를 세 번 실행하면 됩니다.

```bash
docker compose up -d --build --wait
curl http://localhost:8080/api/v1/health
```

`{"status":"UP"}`이 나오면 IntelliJ의 `Settings → Tools → AI Error Purifier`에서 백엔드 주소를 `http://localhost:8080`으로 지정하세요.
8080 포트를 이미 쓰고 있다면 `.env`에 `BACKEND_PORT=8081`을 설정하고 위 명령을 다시 실행하세요. 상태 확인과 플러그인 설정에도 8081을 사용하세요.

종료할 때는 `docker compose down`을 실행하세요. 데이터는 유지됩니다.

> **기존 설치를 업데이트할 때** DB를 백업하고 새 소스에서 위 빌드 명령을 다시 실행하세요.
> 이전 버전의 Hibernate 시작 로그에 DB 비밀번호가 남았을 수 있습니다. 로그를 공유했거나 외부에 보관했다면 [교체 안내](HELP.md#upgrade)를 확인하세요.

## 데이터 처리

플러그인이 정제된 프롬프트를 선택한 AI 제공자에게 직접 보냅니다. 백엔드는 제공자 API 키를 받지 않으며,
일반 분석 이력에는 원본 로그와 AI 답변 본문을 저장하지 않습니다. 마스킹이 놓칠 수 있는 민감정보는 분석 전에 직접 제거하세요.

## 참고 문서

- API 세부 목록과 운영 환경변수: [HELP.md](HELP.md)
- 핵심 로그 정제 파이프라인과 요청 이력·감사 로그 조회 성능 측정 근거: [docs/PERFORMANCE.md](docs/PERFORMANCE.md)
- 플러그인 빌드·설치: [error-purifier-plugin README](https://github.com/Seongbin-Choo/error-purifier-plugin#readme)
- [관리자 화면](HELP.md#admin) · [플러그인 개인정보 처리방침](https://github.com/Seongbin-Choo/error-purifier-plugin/blob/main/PRIVACY.md) · [MIT 라이선스](LICENSE)
