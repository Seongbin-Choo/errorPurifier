# Error Purifier 실행 및 API 안내

[Docker로 시작하기](README.md#self-hosted-quick-start) · [API](#api) · [관리자 화면](#admin)

<a id="windows"></a>

## Windows PowerShell에서 실행하기

저장소를 복제한 뒤 프로젝트 폴더에서 아래 명령으로 `.env` 파일과 임의의 값 세 개를 만듭니다. 기존 `.env` 파일이 있다면 복사 단계는 건너뛰세요.

```powershell
Copy-Item .env.example .env
$rng = [Security.Cryptography.RandomNumberGenerator]::Create()
try {
    1..3 | ForEach-Object {
        $bytes = New-Object byte[] 32
        $rng.GetBytes($bytes)
        [Convert]::ToBase64String($bytes)
    }
} finally {
    $rng.Dispose()
}
```

출력된 값을 `.env`의 `DB_PASSWORD`, `DB_ROOT_PASSWORD`, `ERROR_PURIFIER_ADMIN_TOKEN`에 하나씩 넣고 저장하세요.

```powershell
docker compose up -d --build --wait
Invoke-RestMethod http://localhost:8080/api/v1/health
```

## Docker Compose 환경변수

| 이름 | 필수 여부 | 용도 |
| --- | --- | --- |
| `DB_USERNAME` | 필수 | Compose가 생성하고 백엔드가 사용하는 MariaDB 사용자 |
| `DB_PASSWORD` | 필수 | 애플리케이션 DB 사용자 비밀번호 |
| `DB_ROOT_PASSWORD` | Compose에서 필수 | MariaDB 초기화 전용 root 비밀번호. 백엔드에는 전달되지 않음 |
| `ERROR_PURIFIER_ADMIN_TOKEN` | 필수 | 관리자 API와 관리자 화면 인증 토큰 |
| `BACKEND_BIND_ADDRESS` | 선택 | 호스트 바인딩 주소. 기본값 `127.0.0.1` |
| `BACKEND_PORT` | 선택 | 호스트에 공개할 백엔드 포트. 기본값 `8080` |

`DB_URL`은 Compose 내부에서 `jdbc:mariadb://db:3306/error_purifier_db`로 고정되며 MariaDB 포트는 호스트에 공개되지 않습니다. Compose는 Spring Boot를 `prod` 프로필로 실행합니다.

백엔드는 기본적으로 로컬 컴퓨터에서만 접근할 수 있습니다. 외부 접근을 허용하기 전에 HTTPS, 인증, 접근 제어와 백업·복구 절차를 준비하세요. 디바이스, 사용량, 이력, 피드백에는 자동 삭제 기한이 없습니다. 보관 기간과 삭제 절차는 운영자가 관리합니다.

`docker compose down`은 데이터를 보존합니다. **`docker compose down -v`는 MariaDB 볼륨과 모든 데이터를 영구 삭제합니다.**

<a id="upgrade"></a>

## 기존 설치 업데이트

1. DB를 백업하고 복구할 수 있는지 확인하세요. 플러그인과 백엔드는 따로 업데이트합니다.
2. 이전 Hibernate 시작 로그에 JDBC 접속 정보가 포함됐을 수 있습니다. 로그 접근 범위를 확인하고, 노출 가능성이 있는 비밀번호는 MariaDB 계정과 실행 설정 양쪽에서 교체하세요. 이미 초기화한 DB는 `.env`만 수정해도 계정 비밀번호가 바뀌지 않습니다.
3. 업데이트한 소스에서 `docker compose up -d --build --wait`를 실행하세요. `GET /api/v1/health`는 서버와 DB가 준비되면 200과 `{"status":"UP"}`, DB에 연결할 수 없으면 503과 `{"status":"DOWN"}`을 반환합니다.

### 데이터베이스와 시간대

Flyway는 빈 DB에 스키마를 생성합니다. 기존 DB에 Flyway 이력이 없으면 `dev`에서는 버전 0을 기준으로 마이그레이션을 시작할 수 있고, `prod`에서는 기동이 중단됩니다. DB를 이전하기 전에 스키마와 이력을 확인하세요.

JVM과 Hibernate JDBC, Compose 컨테이너는 UTC를 사용합니다. `DATETIME(6)`은 UTC로 해석하며 일일 요청 한도는 UTC 자정에 초기화됩니다. 기존 시간값은 자동 변환하지 않습니다. 로컬 JVM과 Docker의 과거 시간대가 다를 수 있으므로 일괄적으로 9시간을 빼지 마세요. 원본 시간대를 확인하고 백업 복사본에서 변환 결과를 검증하세요.

## Docker 없이 실행하기

Java 21과 MariaDB가 필요합니다. 기본 `dev` 프로필은 `jdbc:mariadb://localhost:3306/error_purifier_db`에 접속합니다. 로컬 DB와 계정을 준비하고 `DB_USERNAME`, `DB_PASSWORD`, `ERROR_PURIFIER_ADMIN_TOKEN`을 환경변수 또는 프로젝트 루트의 `.env`에 설정하세요. 환경변수가 우선하며 `.env`는 커밋하지 마세요.

다른 DB에 연결하려면 `dev`에서는 `SPRING_DATASOURCE_URL`을 지정하세요. `prod`로 직접 실행할 때는 `SPRING_PROFILES_ACTIVE=prod`와 `DB_URL`을 설정하세요.

```bash
./gradlew bootRun
```

테스트와 실행 JAR 빌드는 `./gradlew test bootJar`로 실행합니다. `DB_USERNAME`과 `DB_PASSWORD`가 환경변수에 설정되어 있으면 실제 DB를 사용하는 테스트도 실행되므로 별도의 테스트 DB를 지정하세요.

## API

일반 클라이언트 API는 `X-Device-UUID` 헤더를 사용합니다. 처음에는 `POST /api/v1/client/sync`로 디바이스 UUID를 발급받습니다.

| 메서드 | 경로 | 용도 |
| --- | --- | --- |
| POST | `/api/v1/client/sync` | 디바이스 등록·동기화 및 활성 파싱 룰 수신 |
| GET | `/api/v1/health` | 서버 및 DB 연결 준비 상태 조회 |
| POST | `/api/v1/prompt/prepare` | 최대 1,000,000자의 로그 정제, 캐시 확인, LLM 프롬프트 준비 |
| POST | `/api/v1/prompt/processes` | 캐시 미스 후 검증된 프로세스 템플릿 등록 |
| POST | `/api/v1/usage` | LLM 호출 메타데이터 기록 |
| PATCH | `/api/v1/usage/{usageId}/feedback` | 호출 결과 피드백 기록 |
| GET | `/api/v1/usage/summary` | 현재 디바이스의 사용량 요약 조회 |
| POST | `/api/v1/refinement-feedback` | 로그 정제 품질 피드백 기록 |
| POST | `/api/v1/audit` | 정제 오류·저압축 사례 보고 |

관리자 API는 `ERROR_PURIFIER_ADMIN_TOKEN` 환경변수로 구성한 `X-Admin-Token` 헤더가 필요합니다.

<a id="admin"></a>

## 진단 플레이북 관리자 화면

백엔드를 실행한 뒤 `http://localhost:8080/admin/`에서 플레이북을 관리할 수 있습니다. 관리자 토큰을 입력하면 전체 목록을 불러오고, 플레이북을 추가·수정하거나 활성화·비활성화할 수 있습니다.

토큰은 페이지 메모리에만 두며 브라우저 저장소에 저장하지 않습니다. `적용 N회`는 해당 플레이북이 실제 분석 프롬프트에 포함된 누적 횟수이며, 원본 오류 로그나 AI 답변은 기록하지 않습니다.

운영 시에는 정규식을 넓게 작성하기보다 특정 예외명·메시지 조합으로 제한하고, 새 플레이북은 낮은 우선순위에서 시작해 적용 횟수와 AI 답변 품질을 확인한 뒤 조정하세요.

| 메서드 | 경로 | 용도 |
| --- | --- | --- |
| GET | `/api/v1/rule` | 전체 파싱 룰 조회 |
| POST | `/api/v1/rule` | 파싱 룰 추가 |
| PUT | `/api/v1/rule/{ruleId}` | 파싱 룰 수정 |
| PATCH | `/api/v1/rule/{ruleId}/active` | 파싱 룰 활성화·비활성화 |
| GET/POST | `/api/v1/admin/diagnostic-playbooks` | 진단 플레이북 조회·추가 |
| PUT | `/api/v1/admin/diagnostic-playbooks/{playbookId}` | 진단 플레이북 수정 |
| PATCH | `/api/v1/admin/diagnostic-playbooks/{playbookId}/active` | 진단 플레이북 활성화·비활성화 |
| POST | `/api/v1/admin/diagnostic-playbooks/preview` | 활성 플레이북 매칭 미리보기 |
| POST | `/api/v1/admin/diagnostic-playbooks/preview-pattern` | 작성 중인 정규식 매칭 검사 |
| GET | `/api/v1/admin/dashboard` | 운영 현황 대시보드 집계 조회 |
| GET | `/api/v1/audit?size=20&cursor=` | 마스킹된 감사 로그 조회 (커서 페이징) |
| PATCH | `/api/v1/audit/{auditId}/reviewed` | 감사 로그 검토 완료 처리 |
| GET | `/api/v1/history?size=20&cursor=` | 요청 이력 조회 (커서 페이징) |
| GET | `/api/v1/admin/refinement-quality` | 정제 품질 집계 조회 |

감사 로그에 전달된 원본·정제 로그는 저장 전에 민감정보를 마스킹합니다. 사용량·이력 API에는 원문 로그나 LLM 응답 본문을 저장하지 않습니다.

`GET /api/v1/history`와 `GET /api/v1/audit`는 커서로 페이징합니다. 응답은
`{items, nextCursor, hasNext}` 형태이고,
다음 페이지는 직전 응답의 `nextCursor`를 그대로 `cursor` 파라미터에 넣어 요청합니다. `hasNext=false`면 `nextCursor`는 `null`입니다.
`size`는 1 이상 100 이하이며 기본값은 20입니다. 전체 개수는 반환하지 않습니다. 이유와 측정 근거는 [docs/PERFORMANCE.md](docs/PERFORMANCE.md)에 있습니다.

오류 응답은 모든 API에서 `timestamp`, `status`, `code`, `message`, `fieldErrors` 필드로 일관되게 반환됩니다.

`POST /api/v1/prompt/prepare`가 `analysisReady=false`를 반환하면 클라이언트 현지화를 위한 안정적인 `guidanceCode`와 기존 호환용 `guidance` 문자열을 함께 제공합니다. 현재 코드는 `BUILD_WRAPPER_ONLY`와 `NO_ACTIONABLE_LOG`이며, 구버전 서버처럼 코드가 없거나 미래의 알 수 없는 코드가 오면 클라이언트는 `guidance`를 그대로 표시해야 합니다.

`rawLog`와 `selectedText`는 각각 최대 1,000,000자까지 허용합니다. 허용된 로그는 민감정보 마스킹과 반복 구간 압축을 거친 뒤 오류 앵커 중심으로 최대 12,000자까지 줄여 LLM 프롬프트를 준비합니다. 별도의 `POST /api/v1/audit` 요청 크기 제한은 이 프롬프트 준비 제한과 다릅니다.
