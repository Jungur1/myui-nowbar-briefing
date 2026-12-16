// 로컬 wrangler dev(포트 8799)에 붙어 REST·MCP·앱 동기화를 끝까지 확인한다.
// 사용: npm run migrate:local && (wrangler dev 실행) && node test/e2e.mjs
const BASE = process.env.TODO_BASE || "http://127.0.0.1:8799";
const MYUI = process.env.TODO_TOKEN || "test-token-myui-0123456789";
const APP = process.env.TODO_APP_TOKEN || "test-token-app-0123456789";

let failures = 0;
function check(cond, label, extra) {
  if (cond) console.log(`  ok  ${label}`);
  else {
    failures++;
    console.log(`  FAIL ${label}`, extra ?? "");
  }
}

async function call(path, { method = "GET", token = MYUI, body, query = "" } = {}) {
  const res = await fetch(`${BASE}${path}${query}`, {
    method,
    headers: {
      ...(token ? { authorization: `Bearer ${token}` } : {}),
      ...(body !== undefined ? { "content-type": "application/json" } : {}),
    },
    body: body !== undefined ? JSON.stringify(body) : undefined,
  });
  const text = await res.text();
  let data = null;
  try {
    data = text ? JSON.parse(text) : null;
  } catch {
    data = text;
  }
  return { status: res.status, data };
}

let rpcId = 1;
async function rpc(method, params, token = MYUI) {
  const r = await call("/mcp", { method: "POST", token, body: { jsonrpc: "2.0", id: rpcId++, method, params } });
  return r;
}
async function tool(name, args, token) {
  const r = await rpc("tools/call", { name, arguments: args }, token);
  return r.data.result;
}

const today = new Intl.DateTimeFormat("en-CA", { timeZone: "Asia/Seoul" }).format(new Date());
const d = (offset) => {
  const t = new Date(`${today}T00:00:00Z`);
  t.setUTCDate(t.getUTCDate() + offset);
  return t.toISOString().slice(0, 10);
};
const tag = `e2e-${Date.now()}`;

console.log("인증");
check((await call("/health", { token: null })).status === 200, "health는 인증 없이 열림");
check((await call("/api/todos", { token: null })).status === 401, "토큰 없으면 401");
check((await call("/api/todos", { token: "wrong-token-xxxxxxxxxxxx" })).status === 401, "틀린 토큰 401");
check((await call("/api/todos", { token: null, query: `?key=${MYUI}` })).status === 200, "?key= 쿼리 토큰 허용");

console.log("MCP 기본");
const init = await rpc("initialize", { protocolVersion: "2025-06-18", capabilities: {}, clientInfo: { name: "e2e", version: "0" } });
check(init.data.result?.serverInfo?.name === "todo-briefing", "initialize", init.data);
const notif = await call("/mcp", { method: "POST", body: { jsonrpc: "2.0", method: "notifications/initialized" } });
check(notif.status === 202, "알림은 202");
const tl = await rpc("tools/list", {});
const names = tl.data.result?.tools?.map(t => t.name) ?? [];
check(["list_todos","add_todo","update_todo","complete_todo","delete_todo","get_journal","set_journal"]
  .every(name => names.includes(name)), "할 일·일기 도구 7개", names);
check((await call("/mcp", { method: "GET" })).status === 405, "GET /mcp 는 405");

console.log("MCP 쓰기·읽기");
const a1 = (await tool("add_todo", { title: `${tag} 오늘 할 일`, priority: true, list: "수업" })).structuredContent.added;
check(a1.date === today && a1.priority === true && a1.list === "수업", "add_todo 기본 날짜=오늘");
const a2 = (await tool("add_todo", { title: `${tag} 내일 할 일`, date: d(1), due: `${d(2)}T18:00` })).structuredContent.added;
check(a2.date === d(1) && a2.due === `${d(2)} 18:00`, "add_todo 날짜·마감");
const a3 = (await tool("add_todo", { title: `${tag} 어제 못 한 일`, date: d(-1) })).structuredContent.added;
const bad = await tool("add_todo", { title: "x", date: "2026-13-40" });
check((await tool("add_todo", { title: "x", due: "2026-02-30" })).isError === true, "없는 마감 날짜는 isError");
check(bad.isError === true, "잘못된 날짜는 isError");
const updatedBy = a1.updatedBy;
check(updatedBy === "뮤이", "updatedBy에 토큰 이름 기록", updatedBy);

const day = (await tool("list_todos", { query: tag })).structuredContent;
const ids = day.todos.map((t) => t.id);
check(ids.includes(a1.id) && !ids.includes(a3.id) && !ids.includes(a2.id), "day: 오늘만 표시", ids);
const previous = (await tool("list_todos", { date: d(-1), query: tag })).structuredContent;
check(previous.todos.some(t => t.id === a3.id && !t.done), "지난 미완료는 원래 날짜에 표시");
const up = (await tool("list_todos", { scope: "upcoming", query: tag })).structuredContent;
check(up.todos.length === 1 && up.todos[0].id === a2.id, "upcoming: 내일 할 일");

const c1 = (await tool("complete_todo", { id: a3.id })).structuredContent.updated;
check(c1.done === true && c1.completedOn === today, "complete_todo");
const u1 = (await tool("update_todo", { id: a1.id, title: `${tag} 이름 바꿈`, memo: "메모", due: null })).structuredContent.updated;
check(u1.title.endsWith("이름 바꿈") && u1.memo === "메모" && u1.due === null, "update_todo");
check((await tool("update_todo", { id: "nope-id" })).isError === true, "없는 id는 isError");

console.log("앱 동기화");
const appNew = { id: `app-${tag}`, title: `${tag} 앱에서 추가`, done: false, priority: false, routine: false, createdAt: Date.now() };
const appRoutine = { id: `app-r-${tag}`, title: `${tag} 매일 물 마시기`, done: true, priority: false, routine: true };
const s1 = await call("/api/sync", {
  method: "POST",
  token: APP,
  body: { today, upserts: [appNew, appRoutine, { id: a1.id, title: u1.title, done: true, priority: true, routine: false }], deletes: [] },
});
check(s1.status === 200 && s1.data.applied.upserted === 3 && s1.data.applied.errors.length === 0, "sync 업서트 3건", s1.data?.applied);
const snapIds = s1.data.todos.map((t) => t.id);
check(snapIds.includes(appNew.id) && snapIds.includes(a1.id) && snapIds.includes(a3.id), "스냅샷: 오늘 완료·오늘 완료한 지난 일 포함");
check(!snapIds.includes(a2.id), "스냅샷: 내일 할 일은 빠짐");
const r = s1.data.todos.find((t) => t.id === appRoutine.id);
check(r && r.routine && r.done === true, "반복 할 일 오늘 완료", r);
const rTomorrow = (await tool("list_todos", { date: d(1), query: tag })).structuredContent.todos.find((t) => t.id === appRoutine.id);
check(rTomorrow && rTomorrow.done === false, "반복 할 일은 다음 날 다시 미완료로 보임", rTomorrow);
const memoKept = s1.data.todos.find((t) => t.id === a1.id);
check(memoKept.memo === "메모" && memoKept.done === true, "앱 업서트가 memo를 지우지 않음");

const s2 = await call("/api/sync", { method: "POST", token: APP, body: { today, upserts: [], deletes: [appNew.id] } });
check(!s2.data.todos.some((t) => t.id === appNew.id), "sync 삭제 반영");
const viaMcp = (await tool("list_todos", { query: tag })).structuredContent.todos.map((t) => t.id);
check(!viaMcp.includes(appNew.id), "MCP에서도 삭제가 보임");

console.log("REST");
const p = await call("/api/todos", { method: "POST", body: { title: `${tag} REST 추가` } });
check(p.status === 201, "POST /api/todos");
const g = await call(`/api/todos/${p.data.added.id}`);
check(g.status === 200 && g.data.title.endsWith("REST 추가"), "GET /api/todos/:id");
const pa = await call(`/api/todos/${p.data.added.id}`, { method: "PATCH", body: { done: true } });
check(pa.data.updated.done === true, "PATCH done");
const del = await call(`/api/todos/${p.data.added.id}`, { method: "DELETE" });
check(del.status === 200, "DELETE");
check((await call(`/api/todos/${p.data.added.id}`)).status === 404, "지운 뒤 404");

const reminder = [d(2) + " 08:00"];
await call("/api/todos/" + a2.id, { method: "PATCH", body: { reminder } });
const moved = await call("/api/sync", { method: "POST", token: APP, body: {
  today, calendar: true, upserts: [
    { id: a2.id, date: d(3), list: tag, listColor: 4 },
    { id: a3.id, list: tag },
  ],
} });
const future = moved.data.todos.find(t => t.id === a2.id);
check(future?.date === d(3) && future.reminder?.[0] === reminder[0], "날짜 이동 후 알림 보존");
check(moved.data.todos.filter(t => t.list === tag && t.listColor === 4).length === 2, "같은 목록 색상 공유");

// 정리: 이번 테스트로 만든 항목 지우기
for (const id of [a1.id, a2.id, a3.id, appRoutine.id]) await tool("delete_todo", { id });

console.log(failures === 0 ? "\n모두 통과" : `\n실패 ${failures}건`);
process.exit(failures === 0 ? 0 : 1);
