# 투두브리핑 전용 투두 서버 (todo-mcp)

투두브리핑 앱의 할 일을 담는 개인 서버. 뮤이·요이 같은 AI는 **MCP**로, 앱은 **REST 동기화**로 같은 데이터를 읽고 쓴다.
Cloudflare Worker + D1(SQLite). 커뮤니티 기능 없음. 투두메이트 데이터 이전은 아직 안 함.

## 구성
| 경로 | 쓰는 쪽 | 설명 |
|---|---|---|
| `POST /mcp` | 뮤이·요이·Claude 등 MCP 클라이언트 | Streamable HTTP(JSON 응답, 상태 없음). 도구 5개 |
| `POST /api/sync` | 투두브리핑 앱 | 바뀐 항목 올리기 + 오늘 목록 받기 |
| `GET/POST /api/todos`, `GET/PATCH/DELETE /api/todos/:id` | 스크립트·HTTP만 되는 AI | REST |
| `GET /health` | 누구나 | 생존 확인(인증 없음) |

인증: `Authorization: Bearer <토큰>` 또는 주소 끝 `?key=<토큰>`(헤더를 못 넣는 MCP 클라이언트용).
토큰→이름 표는 비밀값 `TOKENS`(`{"<토큰>":"뮤이", ...}`)에만 있고, 누가 고쳤는지 `updatedBy`에 남는다.

## MCP 도구
| 도구 | 하는 일 |
|---|---|
| `list_todos` | 기본은 오늘 할 일 + 지난 기한 미완료(`overdue`) + 매일 반복. `scope`: `day`·`open`·`upcoming`·`range`(from~to)·`all`, `query` 검색, `list` 분류 |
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

## 로컬 시험
```bash
npm install
npm run migrate:local
printf 'TOKENS={"test-token-myui-0123456789":"뮤이","test-token-app-0123456789":"앱"}\n' > .dev.vars
npm run dev            # 다른 창에서:
npm test               # REST·MCP·앱 동기화 e2e (32개 확인)
```
