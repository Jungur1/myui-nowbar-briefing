# 투두브리핑 전용 투두 서버 (todo-mcp)

투두브리핑 앱의 할 일을 담는 개인 서버. 뮤이·요이 같은 AI는 **MCP**로, 앱은 **REST 동기화**로 같은 데이터를 읽고 쓴다.
Cloudflare Worker + D1(SQLite). 커뮤니티 기능 없음. 알림은 D1 0002 마이그레이션 적용 후 배포한다.

REST·MCP reminder는 서울 YYYY-MM-DD HH:MM 문자열 또는 최대 32개 배열로 입력한다. 응답은 배열 또는 null이며 null로 해제한다. 반복 항목도 지정한 날짜에만 울린다.
앱은 includeReminders=true로 미래 알림을 받아 예약한다. 일반 항목 수정 시 서버 알림은 보존한다.
node backfill-reminders.mjs <표파일> <예상건수> 명령은 날짜·제목이 전부 하나씩 일치할 때만 기존 알림에 병합하는 SQL을 출력한다. 출력에는 개인 일정이 포함되므로 저장소 밖에서 관리한다.

## 구성
| 경로 | 쓰는 쪽 | 설명 |
|---|---|---|
| `POST /mcp` | 뮤이·요이·Claude 등 MCP 클라이언트 | Streamable HTTP(JSON 응답, 상태 없음). 할 일·일기 도구 7개 |
| `GET/POST /api/backup` | 앱·뮤이 | Bearer 헤더 전용. 전체 내보내기와 누락분 복구 |
| `POST /api/sync` | 투두브리핑 앱 | 바뀐 항목 올리기 + 오늘 목록 받기 |
| `GET/POST /api/todos`, `GET/PATCH/DELETE /api/todos/:id` | 스크립트·HTTP만 되는 AI | REST |
| `GET /health` | 누구나 | 생존 확인(인증 없음) |

인증: `Authorization: Bearer <토큰>` 또는 주소 끝 `?key=<토큰>`(헤더를 못 넣는 MCP 클라이언트용).
토큰→이름 표는 비밀값 `TOKENS`(`{"<토큰>":"뮤이", ...}`)에만 있고, 누가 고쳤는지 `updatedBy`에 남는다.

## MCP 도구
| 도구 | 하는 일 |
|---|---|
| `list_todos` | 기본은 오늘 할 일 + 매일 반복. `scope=past_count`는 오늘 이전 일반 미완료 총수 `pastIncomplete`만 조회 (`GET /api/todos?scope=past_count`). `scope`: `day`·`open`·`upcoming`·`range`(from~to)·`all`, `query` 검색, `list` 분류 |
| `add_todo` | `title` 필수. `date`(하는 날, 기본 오늘)·`due`(마감 `YYYY-MM-DD` 또는 `YYYY-MM-DD HH:MM`)·`priority`·`routine`·`list`·`memo` |
| `update_todo` | 준 필드만 바꿈. `due`·`memo`·`list`는 `null`로 지움 |
| `complete_todo` | 완료/미완료 체크 (`done` 기본 true) |
| `delete_todo` | 지우기(앱에서도 사라짐). 준혁이 시켰을 때만 |

날짜는 모두 한국 시간(`TIME_ZONE=Asia/Seoul`). 매일 반복 할 일은 "그날 체크했는지"로 완료를 보여 주고, 다음 날엔 다시 미완료로 보인다.

## 첫 배포 (wrangler 로그인된 기기에서 1회)
```bash
cd todo-server
./deploy.sh          # D1 생성 → 테이블 → 토큰 3개(뮤이·요이·앱) 생성·등록 → 배포
```
- 끝에 토큰 3개가 한 번만 출력된다. 뮤이 토큰은 뮤이 env, 요이 토큰은 요이 쪽 비밀 저장소, 앱 토큰은 앱 설정에 넣는다.
- `wrangler.toml`의 `database_id`가 바뀌므로 커밋해 둔다. 그다음 코드만 바뀌면 `npm run deploy`.
- 토큰을 다시 만들려면 `deploy.sh`를 다시 돌리면 된다(이미 D1이 있으면 만들기는 건너뜀). 토큰을 그대로 두고 코드만 올리려면 `SKIP_TOKENS=1 ./deploy.sh`.

## 연결
- **앱**: `⋮ → 설정 → 전용 투두 서버`에 주소(`https://todo-mcp.<계정>.workers.dev`)와 앱 토큰 → `연결하고 동기화`.
- **Claude Code(뮤이 VM 등)**:
  `claude mcp add --transport http todo-briefing https://todo-mcp.<계정>.workers.dev/mcp --header "Authorization: Bearer <뮤이 토큰>"`
- **헤더를 못 넣는 MCP 클라이언트**: `https://todo-mcp.<계정>.workers.dev/mcp?key=<토큰>` 주소 하나로 등록.
- **MCP가 안 되는 AI(현재 피클/요이)**: REST로 쓰거나, 피클이 사용자 MCP 주소를 지원하면 위 `?key=` 주소로 등록.
  - 읽기: `GET /api/todos?scope=day` (오늘), `?scope=open`, `?q=검색어`
  - 추가: `POST /api/todos` `{"title":"교수님 메일","date":"2026-12-17"}`
  - 완료: `PATCH /api/todos/<id>` `{"done":true}`

## 서버 백업과 복구

앱 설정 → 전용 투두 서버 → 서버 백업에서 **JSON 내보내기**를 누르면 내장 저장공간의 `Download/투두브리핑 백업/`에 바로 저장된다. 화면에서 실제 파일명(`todo-날짜-시각-밀리초.json`)을 확인한다. 같은 이름이 있어도 새 파일을 만들며, 기기에 저장하지 못한 경우에만 **다른 위치에 저장**을 선택할 수 있다. 동기화되지 않은 기기 데이터는 포함되지 않는다. JSON은 평문이므로 비공개로 보관하고 저장소·로그·채팅에 올리지 않는다.

복원하려면 **가져오기**에서 파일을 선택하거나 **날짜별 자동 백업에서 복원**에서 날짜를 선택한다. 미리보기에서 건수를 확인하고 추가하기를 누르면 실행된다.

- 매일 03:15 KST에 D1에서 활성 할 일 전체(마감·알림·반복·하위 작업·타이머 등 포함), 목록 색상, 일기를 읽어 별도 Workers KV `TODO_BACKUPS`에 30일간 보관한다. 삭제 항목, 수정자, 설정, 인증 정보는 제외한다. 등록 토큰이나 일반적인 자격 증명 패턴이 내용에 있으면 전체 작업을 막는다. 임의의 자유 입력문에 적은 비밀은 모두 식별할 수 없으므로 기록하지 않는다.
- `GET /api/backup`은 현재 시점, `?day=YYYY-MM-DD`는 서울 날짜의 자동 백업을 내보낸다. 형식은 `todo-briefing/v1`이며 최대 16 MiB다. SHA-256은 손상 확인용이므로 신뢰하는 원본만 사용한다. 파일을 다시 포맷하지 않는다.
- 원본 파일 그대로 `POST /api/backup?mode=preview`로 검사한 후 `mode=import`로 보낸다. 할 일 ID(삭제 이력 포함), 목록명, 일기 날짜가 이미 있으면 건너뛴다. 복원한 할 일에는 동기화를 위해 새 수정 시각을 부여한다. 전체 복구 시험은 마이그레이션이 적용된 빈 격리 DB에서 한다. 운영 DB 초기화나 덮어쓰기는 필요 없다.

### 배포와 점검

1. 인증된 환경에서 최신 main의 todo-server로 이동해 `npm ci`, `npm run test:backup`, `npm run migrate:remote`(0004 포함)를 실행한다. 운영 D1과 기존 TOKENS·APP_TOKEN을 유지한다.
2. `npm run deploy`로 배포한다. 최초 KV 바인딩은 [Wrangler 자동 생성](https://developers.cloudflare.com/workers/wrangler/configuration/#automatic-provisioning)을 사용한다. 생성된 TODO_BACKUPS의 id를 wrangler.toml에 유지하고 다음 배포에서도 같은 공간인지 확인한다. Cron은 UTC 18:15다.
3. 비밀 저장소에서 환경 변수 TODO_BASE(HTTPS 원점), TODO_APP_TOKEN 또는 TODO_TOKEN(뮤이)을 제공하고 `npm run verify:backup`을 실행한다. 무인증 401, 인증 내보내기, 체크섬, 기존 항목 전부 제외를 검증한다. 운영 DB에 쓰지 않는다. 첫 실행 뒤 `npm run verify:backup -- YYYY-MM-DD`로 KV 결과도 확인한다. 오류 시 Worker 실행 상태와 파일 크기·민감정보 포함 여부를 점검한다.

## 로컬 시험
```bash
npm install
npm run migrate:local
printf 'TOKENS={"test-token-myui-0123456789":"뮤이","test-token-app-0123456789":"앱"}\n' > .dev.vars
npm run dev            # 다른 창에서:
npm test               # REST·MCP·앱 동기화 e2e (32개 확인)
```
