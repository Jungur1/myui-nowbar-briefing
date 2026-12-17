import { validRule } from "./schedule.js";
const MAX_BYTES = 16 * 1024 * 1024;
const encoder = new TextEncoder();
const size = text => encoder.encode(text).byteLength;
const format = "todo-briefing/v1";

class InvalidBackup extends Error {}
function check(condition, status = 400) {
  if (!condition) throw new InvalidBackup(String(status));
}

const integer = n => Number.isSafeInteger(n) && n >= 0;
const flag = n => n === 0 || n === 1;
const text = v => typeof v === "string";
const optional = test => v => v === null || test(v);
const array = test => v => Array.isArray(v) && v.every(test);
const short = limit => v => text(v) && v.length <= limit && !!v.trim();
const date = v => {
  if (!text(v) || !/^\d{4}-\d\d-\d\d$/.test(v)) return false;
  const d = new Date(v + "T00:00:00Z");
  return Number.isFinite(+d) && d.toISOString().slice(0, 10) === v;
};
function fields(obj, schema, partial = false) {
  return !!obj && typeof obj === "object" && !Array.isArray(obj) &&
    (partial || Object.keys(obj).length === Object.keys(schema).length) &&
    Object.keys(obj).every(k => Object.hasOwn(schema, k) && schema[k](obj[k]));
}

const details = {
  rule: validRule,
  weekdays: array(n => integer(n) && n >= 1 && n <= 7),
  monthDay: n => integer(n) && n <= 31,
  steps: array(s => fields(s, {label: text, checked: b => typeof b === "boolean"}, true) && text(s.label)),
  status: text, elapsed: integer, started: integer, emoji: text, skip: text,
  completedDates: array(date), skippedDates: array(date),
};

// Only business data. Never dump env, settings, sqlite metadata, actor names or arbitrary columns.
const schemas = {
  todos: {
    id: v => text(v) && /^[A-Za-z0-9_.:-]{1,80}$/.test(v),
    title: short(200), done: flag, priority: flag, date: v => v === "" || date(v),
    due: optional(short(40)), routine: flag, list: optional(short(40)),
    memo: optional(v => text(v) && v.length <= 2000),
    completed_on: optional(date), created_at: Number.isSafeInteger,
    reminder: optional(v => Array.isArray(v) && v.length <= 32 && v.every(t =>
      text(t) && date(t.slice(0, 10)) && /^.{10}[ T]([01]\d|2[0-3]):[0-5]\d$/.test(t))),
    details: optional(v => fields(v, details, true)),
  },
  list_colors: {name: short(40), color: v => integer(v) && v < 8},
  journals: {day: date, note: text, revision: v => integer(v) && v > 0},
};
const tables = Object.keys(schemas);
const key = table => Object.keys(schemas[table])[0];

function validate(data, env) {
  check(fields(data, {format: v => v === format, createdAt: integer,
    todos: Array.isArray, list_colors: Array.isArray, journals: Array.isArray}));
  const secrets = [...Object.keys(JSON.parse(env.TOKENS || "{}")), env.APP_TOKEN?.trim()]
    .filter(t => t && t.length >= 16);
  function safe(value) {
    if (text(value)) {
      check(!secrets.some(t => value.includes(t)) &&
        !/(?:\bBearer\s+\S{8,}|[?&](?:key|token|access_token)=\S+|\b(?:password|secret|(?:api[_-]?)?token|api[_-]?key)["']?\s*[:=]\s*\S+|-----BEGIN [\w ]*PRIVATE KEY-----|\b(?:gh[pousr]_|github_pat_|sk-)[\w-]{12,})/i.test(value), 422);
    } else if (value && typeof value === "object") {
      for (const child of Object.values(value)) safe(child);
    }
  }
  for (const table of tables) {
    const ids = new Set();
    for (const row of data[table]) {
      check(fields(row, schemas[table]));
      safe(row);
      const id = row[key(table)];
      check(!ids.has(id));
      ids.add(id);
    }
  }
}

async function digest(data) {
  const hash = await crypto.subtle.digest("SHA-256", encoder.encode(JSON.stringify(data)));
  return Array.from(new Uint8Array(hash), b => b.toString(16).padStart(2, "0")).join("");
}

// list_colors is lazy on older deployments. Support both sides of the details migration.
async function capabilities(db) {
  const [columns, names] = await db.batch([
    db.prepare("PRAGMA table_info(todos)"),
    db.prepare("SELECT name FROM sqlite_master WHERE type='table' AND name IN ('journals','list_colors')"),
  ]);
  return new Set(["todos", ...columns.results.filter(r => r.name === "details").map(r => r.name),
    ...names.results.map(r => r.name)]);
}

async function snapshot(env) {
  const db = env.DB;
  const enabled = await capabilities(db);
  const active = tables.filter(t => enabled.has(t));
  const results = await db.batch(active.map(t => {
    const columns = Object.keys(schemas[t]).map(c => c === "details" && !enabled.has(c) ? "NULL AS details" : c);
    return db.prepare("SELECT " + columns.join(",") + " FROM " + t +
      (t === "todos" ? " WHERE deleted=0" : "") + " ORDER BY " + key(t));
  }));
  const data = {format, createdAt: Date.now(), todos: [], list_colors: [], journals: []};
  active.forEach((t, i) => { data[t] = results[i].results; });
  for (const row of data.todos) {
    row.reminder = JSON.parse(row.reminder);
    row.details = JSON.parse(row.details);
  }
  validate(data, env);
  const body = JSON.stringify({data, sha256: await digest(data)});
  check(size(body) <= MAX_BYTES, 413);
  return body;
}

export async function scheduledBackup(env, time) {
  const day = new Date(time + 9 * 3600000).toISOString().slice(0, 10);
  const policy = await env.DB.prepare("SELECT cadence, retention FROM app_preferences WHERE slot=1").first();
  if (policy && policy.cadence > 1) {
    for (let i=1; i<policy.cadence; i++) {
      const prior = new Date(time + 9 * 3600000 - i*86400000).toISOString().slice(0,10);
      if (await env.TODO_BACKUPS.get("daily/" + prior + ".json")) return;
    }
  }
  await env.TODO_BACKUPS.put("daily/" + day + ".json", await snapshot(env), {expirationTtl: (policy?.retention ?? 30) * 86400});
}

// Limit each bound JSON value, keeping one atomic D1 batch even for thousands of todos.
function* chunks(rows) {
  let part = [], bytes = 2;
  for (const row of rows) {
    const s = JSON.stringify(row);
    const n = size(s) + 1;
    check(n <= 900000, 413);
    if (bytes + n > 900000) {
      yield "[" + part.join(",") + "]";
      part = [];
      bytes = 2;
    }
    part.push(s);
    bytes += n;
  }
  if (part.length) yield "[" + part.join(",") + "]";
}

async function restore(env, body, apply) {
  const {data, sha256} = body;
  check(fields(body, {data: Boolean, sha256: text}));
  validate(data, env);
  check(await digest(data) === sha256);
  const db = env.DB;
  const enabled = await capabilities(db);
  check(enabled.has("journals") || !data.journals.length, 409);
  check(enabled.has("details") || data.todos.every(t => t.details === null), 409);
  const statements = [], owners = [];
  if (apply && data.list_colors.length && !enabled.has("list_colors")) {
    statements.push(db.prepare("CREATE TABLE IF NOT EXISTS list_colors(name TEXT PRIMARY KEY,color INTEGER NOT NULL)"));
    owners.push(null);
  }
  const counts = {todos: 0, list_colors: 0, journals: 0};
  const now = Date.now();
  for (const table of tables) {
    const cols = Object.keys(schemas[table]).filter(c => c !== "details" || enabled.has(c));
    const values = cols.map(c => "json_extract(j.value,'$." + c + "')");
    if (table === "todos") {
      cols.push("updated_at", "updated_by");
      values.push(String(now), "'backup'");
    }
    const pk = key(table);
    for (const part of chunks(data[table])) {
      if (!apply && !enabled.has(table)) {
        counts[table] += JSON.parse(part).length;
        continue;
      }
      const sql = apply
        ? "INSERT INTO " + table + "(" + cols.join(",") + ") SELECT " + values.join(",") +
          " FROM json_each(?) j WHERE 1 ON CONFLICT(" + pk + ") DO NOTHING"
        : "SELECT count(*) AS n FROM json_each(?) j WHERE NOT EXISTS (SELECT 1 FROM " +
          table + " t WHERE t." + pk + "=" + values[0] + ")";
      statements.push(db.prepare(sql).bind(part));
      owners.push(table);
    }
  }
  if (statements.length) {
    const results = await db.batch(statements);
    results.forEach((r, i) => {
      if (owners[i]) counts[owners[i]] += apply ? r.meta.changes : r.results[0].n;
    });
  }
  const total = tables.reduce((n, t) => n + data[t].length, 0);
  return {applied: apply, ...counts, skipped: total - Object.values(counts).reduce((a,b) => a+b, 0)};
}

async function readBody(request) {
  check(Number(request.headers.get("content-length") || 0) <= MAX_BYTES, 413);
  const reader = request.body?.getReader();
  check(reader);
  const decoder = new TextDecoder("utf-8", {fatal: true});
  let content = "", bytes = 0;
  try {
    while (true) {
      const {value, done} = await reader.read();
      if (done) break;
      bytes += value.length;
      check(bytes <= MAX_BYTES, 413);
      content += decoder.decode(value, {stream: true});
    }
    return JSON.parse(content + decoder.decode());
  } catch (e) {
    if (e instanceof InvalidBackup) throw e;
    throw new InvalidBackup("400");
  }
}

export async function backupRequest(request, env) {
  const headers = {"content-type": "application/json; charset=utf-8", "cache-control": "no-store"};
  const params = new URL(request.url).searchParams;
  try {
    if (request.method === "GET") {
      const day = params.get("day");
      check(day === null || date(day));
      const body = day === null ? await snapshot(env) : await env.TODO_BACKUPS.get("daily/" + day + ".json");
      check(body, 404);
      if (day !== null) {
        const {data, sha256} = JSON.parse(body);
        validate(data, env);
        check(await digest(data) === sha256);
      }
      return new Response(body, {headers});
    }
    check(request.method === "POST", 405);
    const mode = params.get("mode");
    check(mode === "preview" || mode === "import");
    const result = await restore(env, await readBody(request), mode === "import");
    return new Response(JSON.stringify(result), {headers});
  } catch (err) {
    const status = err instanceof InvalidBackup ? Number(err.message) : 500;
    return new Response(JSON.stringify({error: "Backup unavailable or invalid"}), {status, headers});
  }
}
