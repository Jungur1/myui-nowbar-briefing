#!/usr/bin/env bash
# 투두브리핑 전용 투두 서버 첫 배포 (wrangler 로그인된 기기에서 1회 실행: 뮤이 VM 등)
# 하는 일: D1 만들기 → wrangler.toml에 database_id 기록 → 테이블 만들기 → 토큰 3개 생성·비밀값 등록 → 배포
# 토큰은 화면에 한 번만 출력한다. 각자 안전한 곳(뮤이 env, 요이 금고, 앱 설정)에 넣고 이 출력은 남기지 말 것.
set -euo pipefail
cd "$(dirname "$0")"
npm install --silent

if grep -q '00000000-0000-0000-0000-000000000000' wrangler.toml; then
  out=$(npx wrangler d1 create todo-mcp 2>&1) || { echo "$out"; exit 1; }
  id=$(printf '%s' "$out" | grep -oE '[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}' | head -1)
  [ -n "$id" ] || { echo "database_id를 못 찾음:"; echo "$out"; exit 1; }
  sed -i "s/00000000-0000-0000-0000-000000000000/$id/" wrangler.toml
  echo "D1 생성: $id (wrangler.toml 갱신 — 커밋해 두면 다음부터 npm run deploy만 하면 됨)"
fi

npx wrangler d1 migrations apply todo-mcp --remote

if [ "${SKIP_TOKENS:-0}" != "1" ]; then
  gen() { node -e 'console.log(require("crypto").randomBytes(24).toString("base64url"))'; }
  T_MYUI=$(gen); T_YOI=$(gen); T_APP=$(gen)
  printf '{"%s":"뮤이","%s":"요이","%s":"앱"}' "$T_MYUI" "$T_YOI" "$T_APP" | npx wrangler secret put TOKENS
fi

npx wrangler deploy

if [ "${SKIP_TOKENS:-0}" != "1" ]; then
  echo
  echo "=== 토큰 (한 번만 표시) ==="
  echo "뮤이: $T_MYUI"
  echo "요이: $T_YOI"
  echo "앱  : $T_APP"
fi
