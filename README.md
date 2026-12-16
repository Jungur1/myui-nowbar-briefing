# 투두브리핑 (Now Bar 데일리 브리핑 앱)

> **타깃 한 문장**: 일정·할 일이 많은 사용자가 잠금화면 Now Bar에서 오늘 남은 일을 보고 바로 체크해 하루를 끝내는 데일리 브리핑 앱

Galaxy S25(One UI 8 / Android 16 이상)의 **Now Bar**와 **상태바 실시간 알림 칩(Live Update)**을 중심으로, 오늘의 핵심 3줄·일정·할 일을 한눈에 보고 체크하면 할 일 완료율에 따라 Now Bar 진행률이 자동으로 올라가는 데일리 브리핑 앱입니다.

- **앱 이름**: 투두브리핑
- **패키지명**: `com.jungur1.todobriefing` (v1.0.0 신규 패키지 — 구버전 `com.jungur1.myuibriefing`과 별개 앱으로 새로 설치)
- **최신 버전**: `v1.0.26` (`versionCode = 27`)
- **요구 환경**: Android 15 이상 (`minSdk 35`, `targetSdk 36`, `compileSdk 37`), Now Bar 승격 기능은 Android 16 / One UI 8 이상
- **UI 스택**: Jetpack Compose + Material 3 (리퀴드 글래스 + 시간대별 6종 팔레트 + 절전/고대비 자동 폴백)

---

## 설치 안내

### 1. APK 다운로드 및 설치
1. 이 저장소의 [**Releases 페이지**](https://github.com/Jungur1/myui-nowbar-briefing/releases/latest)에서 최신 `todo-briefing-v*.apk` 파일을 갤럭시 기기에 내려받습니다.
2. 내려받은 APK 파일을 열어 설치합니다.
3. 설치 중 **"출처를 알 수 없는 앱 설치"** 안내가 나오면 브라우저 또는 내 파일 앱의 설치 권한을 허용한 뒤 계속 진행합니다.
4. 이전에 `뮤이 브리핑`(`com.jungur1.myuibriefing`, v0.3.x)을 설치해 사용했다면 패키지명이 바뀌어 덮어쓰기 업데이트가 되지 않습니다. **`투두브리핑` v1.0.0을 새로 설치**한 뒤 기존 앱은 필요에 따라 제거하세요.

### 2. 앱 내 자동 업데이트
- 설치 후 메인 화면 오른쪽 위 **`⋮` 메뉴 → `설정` → `앱 업데이트`** 카드에서 **`업데이트 확인`**을 누르면 최신 릴리스를 자동으로 확인합니다.
- 새 버전이 있으면 앱 안에서 APK 다운로드(SHA-256 무결성 검증 포함) 및 설치 화면 실행까지 한 번에 진행되며, 교체 완료 후 `MY_PACKAGE_REPLACED` 리시버가 Now Bar와 자동 갱신 스케줄러를 자동으로 복구합니다.

---

## Galaxy S25 (One UI 8) 개발자 옵션 및 Now Bar 승격 설정

Google Play 스토어 외 경로로 직접 설치(사이드로드)한 앱이 Galaxy S25(One UI 8)의 **Now Bar / 상태바 Live Update 칩**으로 승격되려면 아래 설정이 필요합니다.

1. **개발자 옵션 활성화**
   - `설정` → `휴대전화 정보` → `소프트웨어 정보` → **`빌드번호`를 7회 연속 탭**합니다.
   - 기기 잠금 PIN/패턴을 입력하면 `설정` 맨 아래에 **`개발자 옵션`** 메뉴가 나타납니다.
2. **모든 앱의 실시간 알림(Live Notifications) 허용**
   - `설정` → `개발자 옵션`으로 이동합니다.
   - **`Live notifications for all apps`**(한국어 UI: **모든 앱에 실시간 알림 허용** 또는 유사 명칭) 옵션을 **켬(ON)**으로 설정합니다.
3. **앱 권한 및 승격 허용**
   - 앱 실행 후 알림 권한(`POST_NOTIFICATIONS`)을 허용합니다.
   - 앱 오른쪽 위 `⋮` 메뉴 → `진단`에서 **`승격 설정 열기`**를 눌러 실시간 알림 승격을 허용합니다.
   - 백그라운드 15분 자동 갱신이 끊기지 않도록 **`배터리 최적화 설정`**에서 앱을 제한 없음(제외)으로 두는 것을 권장합니다.
4. **진단 화면으로 정상 작동 확인**
   - `⋮` 메뉴 → **`진단`**에서 아래 항목이 모두 초록색(정상)인지 확인합니다.
     - `알림 권한 / 앱 알림`: 허용 · true
     - `알림 채널 중요도`: DEFAULT 이상
     - `canPostPromotedNotifications()`: `true`
     - `hasPromotableCharacteristics()`: `true`
     - `실제 승격(FLAG_PROMOTED_ONGOING)`: **`승격됨 (true)`**

---

## 뮤이 아침 브리핑 연동 가이드

앱은 기본으로 **기기 내 전용**(기기 캘린더 + 로컬 할 일)으로 동작하며, 원할 경우 `⋮` 메뉴 → `설정`의 **`뮤이 아침 브리핑 연동`** 카드에서 아래 두 가지 안전한 방식 중 하나를 선택해 핵심 3줄·할 일·일정을 받아올 수 있습니다.

### 방법 A. HTTPS API 연동 (권장 자동 동기화 · `myui-status` 등)
- 개인 Cloudflare Worker(`myui-status` 등)가 표준 브리핑 JSON을 내려주는 HTTPS 엔드포인트를 연결합니다.
- `설정` → `뮤이 아침 브리핑 연동` → **`HTTPS API`** 선택 → URL(`https://...` 전용) 입력.
- 보호된 엔드포인트라면 인증 방식을 선택해 토큰을 입력합니다.
  - **`Bearer 토큰`**: `Authorization: Bearer <token>` 헤더 전송
  - **`CF Access 토큰`**: `CF-Access-Client-Id` / `CF-Access-Client-Secret` 헤더 전송 (Cloudflare Access Service Token)
- **`저장 및 지금 동기화`**를 누르면 즉시 반영되며, `15분 주기 자동 브리핑 동기화`가 켜져 있으면 백그라운드에서 자동 갱신됩니다.

### 방법 B. Google Drive / 로컬 파일 연동 (Android SAF · 토큰 불필요)
- API 서버나 토큰 없이 Google Drive 볼트 또는 기기에 저장된 브리핑 파일(`.json` 또는 `.md`)을 직접 불러옵니다.
- `설정` → `뮤이 아침 브리핑 연동` → **`Drive · 파일`** 선택 → **`Drive / 파일 선택`** 버튼으로 Android 파일 선택기에서 Google Drive 내 브리핑 파일을 지정합니다.
- 선택한 파일 URI 권한이 기기에 유지되므로, 이후에도 **`지금 다시 불러오기`** 또는 15분 주기 동기화로 최신 내용을 반영할 수 있습니다.

### 브리핑 데이터 형식
- **JSON (`briefing.json` v1.0.0 투두 중심 스키마)**: 상세 규격은 [`docs/briefing-schema.md`](docs/briefing-schema.md), 전체 예시는 [`docs/briefing-schema.example.json`](docs/briefing-schema.example.json)을 참고하세요.
  - 메타(`schemaVersion`, `date`, `updated`, `source`, `title`), 칩(`chip`), 핵심 3줄(`lines`), 할 일(`todos`: `text`/`done`/`due`/`priority`), 일정(`events`)을 지원하며, 진행률은 `todos` 완료율로 앱이 자동 계산합니다.
  - 구형 `myui-briefing/v1` 키(`summaryLines`, `todos[].title`, `generatedAt`) 및 `{ "briefing": { ... } }` 래핑 응답도 자동 호환됩니다.
- **Markdown (`.md`)**: `## 핵심 3줄`, `## 오늘 일정`, `## 할 일` 섹션 아래의 목록(`- `, `- [ ] `, `14:00~15:00 일정명`, `종일 일정명`)을 자동 파싱합니다.
- **병합 원칙**: 외부 브리핑을 다시 받아와도 사용자가 앱에서 이미 완료 체크한 할 일(`isDone = true`)은 유지되며, 기기 캘린더 일정과 브리핑 일정은 중복을 제거해 함께 표시됩니다.

### 전용 투두 서버 (뮤이·요이가 MCP로 같이 쓰는 할 일)
- 앱 할 일을 개인 투두 서버([`todo-server/`](todo-server/README.md), Cloudflare Worker + D1)와 양방향으로 맞춥니다. 뮤이·요이는 같은 서버에 **MCP**(`/mcp`, 도구 `list_todos`·`add_todo`·`update_todo`·`complete_todo`·`delete_todo`)로 붙어 할 일을 읽고 씁니다.
- 설정: `⋮ → 설정 → 전용 투두 서버`에 서버 주소와 앱 토큰을 넣고 **`연결하고 동기화`**.
- 맞추는 때: 앱을 열 때, 할 일을 추가·체크·편집·삭제할 때, 15분 주기 갱신 때. 바뀐 항목만 올리고 서버의 "오늘 목록"(오늘 할 일 + 지난 기한 미완료 + 오늘 완료 + 매일 반복)을 받아옵니다.
- 앱에서 지운 할 일은 서버에서도 지워지고, 하루가 넘어가며 목록에서 빠진 완료 항목은 서버에 완료로만 알립니다. 응답을 기다리는 사이 바꾼 항목은 앱 쪽이 이기고 다음 동기화 때 다시 올라갑니다.
- 연동을 끄면 앱 할 일은 그대로 남고 서버와 맞춘 기록만 지웁니다. 커뮤니티 기능은 없고, 투두메이트 데이터 이전은 아직 하지 않았습니다.

### 보안 및 개인정보 원칙
- 공개 저장소 소스코드와 빌드 설정에는 개인 URL, API 토큰, 캘린더·브리핑 원문이 **일절 포함되지 않습니다**.
- 사용자가 앱에 입력한 피드 URL과 인증 토큰은 Android 앱 전용 비공개 저장소(`MODE_PRIVATE`, `android:allowBackup="false"`)에만 보관되며, 전송은 `https://`만 허용합니다.

---

## 주요 기능 요약

1. **메인 데일리 브리핑 화면 (브리핑만)**: 시간대별 인사 문구(마감 재촉 문구 없음), 비 예보 시 우산 안내, 할 일 완료율 기반 자동 진행률(시간 기준 아님), 기기 캘린더 + 브리핑 일정 통합 표시, 원탭 체크(햅틱·취소선), 핵심 별표, 단건·일괄 붙여넣기 추가, 자정 날짜 롤오버.
2. **알림 인라인 액션**: 잠금화면/알림에서 `"다음 할 일 완료"` 버튼을 눌러 앱을 열지 않고도 진행률과 칩 문구를 즉시 갱신.
3. **오른쪽 위 `⋮` 메뉴로 화면 분리**: `배치 커스터마이징`(날씨·오늘/내일 일정 카드 표시 토글, 카드 순서, 날씨 지역), `설정`(아침 알람, 브리핑 연동, 업데이트 등), `진단`(Live Update 승격 점검). 설정 항목: 자동 칩 형식(`남은 할 일` / `완료율` / `다음 일정` / `수동 입력`, 7자 자동 축약), 잠금화면 개인정보 요약(`setPublicVersion`), 표시 시간대 정책(`항상` / `07:00~23:00`).
4. **자동 갱신 & 재부팅 복구**: `WorkManager` 15분 주기 동기화 + `AlarmManager.setWindow` 다음 일정/자정 롤오버 예약 + `BOOT_COMPLETED` / `MY_PACKAGE_REPLACED` 자동 복구.
5. **리퀴드 글래스 & 시간대별 팔레트**: 새벽·오전·점심·오후·저녁·밤 6종 색감 동기화 및 절전 모드/투명도 줄이기 고대비 자동 폴백.

---

## 직접 빌드 및 테스트

```powershell
.\gradlew.bat testDebugUnitTest assembleDebug
```

생성된 APK 경로: `app/build/outputs/apk/debug/app-debug.apk`
