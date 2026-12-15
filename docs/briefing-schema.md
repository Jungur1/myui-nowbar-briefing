# 투두브리핑 `briefing.json` 스키마 (v1.0.0)

투두브리핑 앱(`com.jungur1.todobriefing`)이 Google Drive / 로컬 파일(SAF) 또는 HTTPS API에서 읽어들이는 투두 중심 브리핑 JSON 규격입니다.

## 설계 원칙

1. **투두 중심 구조**: 메타 정보, 상태바 칩, 핵심 3줄 요약, 할 일 목록(`todos`), 오늘 일정(`events`)으로 구성합니다.
2. **진행률은 앱에서 자동 계산**: JSON에 별도 `progress` 필드를 두지 않습니다. 앱이 `todos`의 완료 비율(`완료 건수 / 전체 건수 × 100`, 반올림)로 Now Bar 진행률과 마일스톤을 실시간 계산합니다.
3. **완료 상태 보존 병합**: 외부 `briefing.json`을 다시 불러와도 사용자가 앱에서 이미 완료 체크한 할 일(`isDone = true`)은 유지됩니다.
4. **하위·별칭 호환**: 구형 `myui-briefing/v1` 키(`summaryLines`, `todos[].title`, `generatedAt`)와 래핑 구조(`{ "briefing": { ... } }`)도 함께 해석합니다.

---

## 최상위 필드

| 필드 | 타입 | 필수 여부 | 설명 | 호환 별칭 |
| :--- | :--- | :--- | :--- | :--- |
| `schemaVersion` | string \| number | 선택 | 스키마 버전 (`"1.0.0"` 권장) | — |
| `date` | string | 권장 | 기준 날짜 (`YYYY-MM-DD`, 비어 있으면 기기 오늘 날짜 사용) | — |
| `updated` | string | 선택 | 마지막 갱신 시각 (`YYYY-MM-DD HH:mm` 또는 ISO-8601) | `generatedAt`, `updatedAt` |
| `source` | string | 선택 | 브리핑 출처 라벨 (예: `"뮤이 아침 브리핑"`) | `sourceLabel` |
| `title` | string | 선택 | 브리핑 카드 및 알림 기본 제목 (예: `"오늘 투두브리핑"`) | — |
| `chip` | string | 선택 | 상태바 Now Bar 칩 제안 문구 (7자 이내 권장, 초과 시 자동 축약). 할 일이 비어 있을 때 폴백으로 사용되며, 할 일이 있으면 완료 체크에 맞춰 앱이 동적으로 갱신합니다. | `chipText` |
| `lines` | string[] | 선택* | 핵심 요약 문장 목록 (최대 3줄, 초과 항목 무시) | `summaryLines`, `keyLines`, `highlights` |
| `todos` | TodoItem[] \| string[] | 선택* | 오늘 할 일 목록 | `tasks`, `waiting` |
| `events` | EventItem[] \| string[] | 선택* | 오늘 일정 목록 (없으면 생략하거나 `[]`) | `schedule`, `calendar` |

> *최소 조건: `lines`, `todos`, `events` 중 **하나 이상**에 유효한 항목이 있어야 정상 파싱됩니다.

---

## `todos[]` 항목 스키마

| 필드 | 타입 | 필수 여부 | 설명 | 호환 별칭 |
| :--- | :--- | :--- | :--- | :--- |
| `id` | string | 선택 | 재동기화 시 중복 방지 및 상태 유지용 고유 ID | — |
| `text` | string | **필수** | 할 일 내용 (Markdown 링크/볼드 문법은 자동 정리) | `title`, `name` |
| `done` | boolean | 선택 | 완료 여부 (기본값 `false`). 앱에서 이미 완료한 항목은 재동기화 시 미완료로 되돌리지 않습니다. | `isDone`, `completed` |
| `due` | string \| null | 선택 | 마감 시각 또는 기한 표기 (예: `"16:00"`, `"오늘 18:00"`, `"12/16 20:00"`) | `deadline`, `dueTime`, `dueAt` |
| `priority` | `"high"` \| `"normal"` \| `"low"` \| boolean | 선택 | 우선순위. `"high"`, `"urgent"`, `"핵심"`, `"높음"` 또는 `true`이면 앱의 핵심(별표) 할 일로 표시됩니다. | `isPriority` |

---

## `events[]` 항목 스키마

| 필드 | 타입 | 필수 여부 | 설명 | 호환 별칭 |
| :--- | :--- | :--- | :--- | :--- |
| `title` | string | **필수** | 일정 제목 | `text` |
| `startTime` | string | 선택 | 시작 시각 (`"HH:mm"` 또는 ISO-8601) | `start`, `time`, `startMillis` |
| `endTime` | string | 선택 | 종료 시각 (`"HH:mm"` 또는 ISO-8601, 생략 시 시작 시각 + 1시간) | `end`, `endMillis` |
| `allDay` | boolean | 선택 | 종일 일정 여부 (기본값 `false`) | `isAllDay` |
| `location` | string \| null | 선택 | 장소 (예: `"공학관 301호"`, `"온라인"`) | — |

> 문자열 배열 형태(예: `"14:00~15:30 스터디 모임"`, `"종일 프로젝트 마감"`)도 자동 파싱됩니다.

---

## 날씨 (`weather`, 선택)

없으면 앱이 설정한 지역의 Open-Meteo 예보로 채운다. **비·눈 예보가 있으면 메인 브리핑에 우산 안내 한 줄이 붙는다**(날씨 카드를 숨겨도 표시).

| 필드 | 타입 | 설명 | 호환 별칭 |
| :--- | :--- | :--- | :--- |
| `location` | string | 지역 이름 | `city`, `region` |
| `condition` | string | 날씨 문구 (예: `"흐리고 오후 비"`) — 비·소나기·눈·뇌우 등이 들어 있으면 비 예보로 본다 | `summary`, `text`, `sky` |
| `tempC` / `minTempC` / `maxTempC` | number | 현재·최저·최고 기온 | `temp`, `low`, `high` |
| `detail` | string | 보조 문구 | `advice`, `note`, `message` |
| `precipitationProbability` | number \| string | 오늘 최대 강수 확률(%, `"70%"`도 허용). 50% 이상이면 우산 안내 | `pop`, `precipProb`, `rainChance`, `rainProbability` |
| `rainExpected` | boolean | 비 예보 여부를 직접 지정 | `rain`, `umbrella` |

---

## 예시 파일

전체 예시 JSON은 [`docs/briefing-schema.example.json`](briefing-schema.example.json)을 참고하세요.
