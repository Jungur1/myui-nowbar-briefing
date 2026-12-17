import { validRule, occurs } from "./schedule.js";
// 투두브리핑 전용 투두 서버 (Cloudflare Worker + D1)
// - /mcp      : MCP(Streamable HTTP, JSON 응답 전용) — 뮤이·요이 등 AI가 할 일을 읽고 쓴다
// - /api/...  : 앱·스크립트용 REST
// 인증: Authorization: Bearer <토큰> 또는 ?key=<토큰>. 토큰→이름 표는 비밀값 TOKENS(JSON).

import { backupRequest, scheduledBackup } from "./backup.js";

const SERVER_INFO = { name: "todo-briefing", version: "1.2.0" };
const SUPPORTED_PROTOCOLS = ["2025-06-18", "2025-03-26", "2024-11-05"];
const MAX_TITLE = 200;
const MAX_MEMO = 2000;
const MAX_LIST = 40;
const MAX_SYNC_ITEMS = 500;

// ---------- 공통 도우미 ----------

class HttpError extends Error {
  constructor(status, message) {
    super(message);
    this.status = status;
  }
}

function json(data, status = 200, extraHeaders = {}) {
  return new Response(JSON.stringify(data), {
    status,
    headers: { "content-type": "application/json; charset=utf-8", "cache-control": "no-store", ...extraHeaders },
  });
}

export function todayIn(timeZone, now = Date.now()) {
  return new Intl.DateTimeFormat("en-CA", { timeZone, year: "numeric", month: "2-digit", day: "2-digit" }).format(
    new Date(now),
  );
}

const DATE_RE = /^\d{4}-\d{2}-\d{2}$/;
const DUE_RE = /^\d{4}-\d{2}-\d{2}([T ]\d{2}:\d{2})?$/;

function isValidDate(s) {
  if (typeof s !== "string" || !DATE_RE.test(s)) return false;
  const d = new Date(`${s}T00:00:00Z`);
  return !Number.isNaN(d.getTime()) && d.toISOString().slice(0, 10) === s;
}

function cleanDate(v, field) {
  if (v === null) return ""; // D1 date is NOT NULL
  if (v === undefined) return undefined;
  if (typeof v !== "string" || !isValidDate(v.trim())) throw new HttpError(400, `${field}는 YYYY-MM-DD 형식이어야 해요.`);
  return v.trim();
}

function cleanReminder(value) {
  if (value == null) return value;
  const times = Array.isArray(value) ? value : [value];
  if (times.length > 32 || times.some(t => typeof t !== "string" ||
      !/^\d{4}-\d{2}-\d{2}[ T]([01]\d|2[0-3]):[0-5]\d$/.test(t) || !isValidDate(t.slice(0, 10)))) {
    throw new HttpError(400, "reminder: 서울 YYYY-MM-DD HH:MM, 최대 32개");
  }
  return times.length ? JSON.stringify([...new Set(times.map(t => t.replace("T", " ")))].sort()) : null;
}

function cleanDue(v) {
  if (v === undefined) return undefined;
  if (v === null || (typeof v === "string" && v.trim() === "")) return null;
  if (typeof v !== "string") throw new HttpError(400, "due는 문자열이어야 해요.");
  const t = v.trim();
  if (DUE_RE.test(t)) {
    if (!isValidDate(t.slice(0, 10))) throw new HttpError(400, "due 날짜가 올바르지 않아요.");
    return t.replace("T", " "); // 앱 표시와 맞춰 "YYYY-MM-DD HH:MM"으로 저장
  }
  // 앱에서 직접 쓴 마감("18:00", "오후 6시")도 그대로 받는다.
  if (t.length > 40) throw new HttpError(400, "due는 40자 이하로 써 주세요.");
  return t;
}

function cleanText(v, field, max, { required = false, nullable = true } = {}) {
  if (v === undefined) {
    if (required) throw new HttpError(400, `${field} 값이 필요해요.`);
    return undefined;
  }
  if (v === null) {
    if (required || !nullable) throw new HttpError(400, `${field} 값이 필요해요.`);
    return null;
  }
  if (typeof v !== "string") throw new HttpError(400, `${field}는 문자열이어야 해요.`);
  const t = v.replace(/\s+/g, " ").trim();
  if (!t) {
    if (required) throw new HttpError(400, `${field} 값이 비어 있어요.`);
    return null;
  }
  if (t.length > max) throw new HttpError(400, `${field}는 ${max}자 이하로 써 주세요.`);
  return t;
}

function cleanMemo(v) {
  if (v === undefined) return undefined;
  if (v === null) return null;
  if (typeof v !== "string") throw new HttpError(400, "memo는 문자열이어야 해요.");
  const t = v.trim();
  if (t.length > MAX_MEMO) throw new HttpError(400, `memo는 ${MAX_MEMO}자 이하로 써 주세요.`);
  return t || null;
}

function cleanBool(v, field) {
  if (v === undefined) return undefined;
  if (typeof v !== "boolean") throw new HttpError(400, `${field}는 true/false여야 해요.`);
  return v;
}

function cleanId(v) {
  if (typeof v !== "string" || !/^[A-Za-z0-9_.:-]{1,80}$/.test(v)) throw new HttpError(400, "id 형식이 올바르지 않아요.");
  return v;
}

const detailsSchema = { type:"object", additionalProperties:false, properties:{
  rule:{type:["object","null"], additionalProperties:false, required:["kind","start","end","interval","days"],
    properties:{kind:{enum:["INTERVAL","WEEKLY","BIWEEKLY","MONTHLY","YEARLY"]},
      start:{type:"string"},end:{type:"string"},interval:{type:"integer"},days:{type:"array",items:{type:"integer"}}}},
  weekdays:{type:"array",items:{type:"integer",minimum:1,maximum:7}},
  monthDay:{type:"integer",minimum:0,maximum:31},
  steps:{type:"array",items:{type:"object",required:["label"],properties:{label:{type:"string"},checked:{type:"boolean"}}}},
  status:{type:"string"}, elapsed:{type:"integer",description:"누적 밀리초"},
  started:{type:"integer",description:"시작 epoch ms, 정지 시 0"}, emoji:{type:"string"},
  skip:{type:"string"}, completedDates:{type:"array",items:{type:"string"}},
  skippedDates:{type:"array",items:{type:"string"}}
}};
function detailsJson(d) {
  const invalid = () => { throw new HttpError(400,"잘못된 details"); };
  if (!d || typeof d !== "object" || Array.isArray(d)) invalid();
  for (const [k,v] of Object.entries(d)) {
    if (!Object.hasOwn(detailsSchema.properties,k)) invalid();
    switch(k) {
      case "rule": if (!validRule(v)) invalid(); break;
      case "weekdays": if (!Array.isArray(v)||!v.every(n=>Number.isInteger(n)&&n>=1&&n<=7)) invalid(); break;
      case "steps": if (!Array.isArray(v)||!v.every(s=>typeof s?.label==="string" && (s.checked===undefined||typeof s.checked==="boolean"))) invalid(); break;
      case "completedDates": case "skippedDates": if (!Array.isArray(v)||!v.every(isValidDate)) invalid(); break;
      case "elapsed": case "started": case "monthDay":
        if (!Number.isSafeInteger(v)||v<0||(k==="monthDay"&&v>31)) invalid(); break;
      default: if (typeof v!=="string") invalid();
    }
  }
  return JSON.stringify(d);
}

function rowToTodo(row, viewDate) {
  const routine = row.routine === 1;
  // 매일 반복 할 일은 "그날 체크했는지"로 완료를 본다.
  const done = routine && viewDate ? row.completed_on === viewDate : row.done === 1;
  const todo = {
    id: row.id,
    title: row.title,
    done,
    priority: row.priority === 1,
    date: row.date || null,
    reminder: row.reminder ? JSON.parse(row.reminder) : null,
    due: row.due ?? null,
    routine,
    list: row.list ?? null,
    details: JSON.parse(row.details || "{}"),
    memo: row.memo ?? null,
    completedOn: row.completed_on ?? null,
    createdAt: row.created_at,
    updatedAt: row.updated_at,
    updatedBy: row.updated_by ?? null,
  };

  return todo;
}

function sortTodos(todos) {
  return todos.sort(
    (a, b) =>
      Number(a.done) - Number(b.done) ||
      Number(b.priority) - Number(a.priority) ||
      (a.date < b.date ? -1 : a.date > b.date ? 1 : 0) ||
      a.createdAt - b.createdAt,
  );
}

// ---------- 인증 ----------

function parseTokens(env) {
  try {
    const parsed = JSON.parse(env.TOKENS || "{}");
    return parsed && typeof parsed === "object" ? parsed : {};
  } catch {
    return {};
  }
}

function safeEqual(a, b) {
  const enc = new TextEncoder();
  const x = enc.encode(a);
  const y = enc.encode(b);
  if (x.length !== y.length) return false;
  let diff = 0;
  for (let i = 0; i < x.length; i++) diff |= x[i] ^ y[i];
  return diff === 0;
}

export function authenticate(request, env) {
  const url = new URL(request.url);
  const header = request.headers.get("authorization") || "";
  const m = header.match(/^Bearer\s+(.+)$/i);
  const presented = (m ? m[1] : url.searchParams.get("key") || "").trim();
  if (!presented) return null;
  let actor = null;
  for (const [token, name] of Object.entries(parseTokens(env))) {
    if (token.length >= 16 && safeEqual(presented, token)) actor = String(name);
  }
  // 앱 토큰만 따로 교체할 수 있게 별도 비밀값 APP_TOKEN도 "앱"으로 인정한다.
  const appToken = typeof env.APP_TOKEN === "string" ? env.APP_TOKEN.trim() : "";
  if (appToken.length >= 16 && safeEqual(presented, appToken)) actor = "앱";
  return actor;
}

// ---------- 저장소 ----------

export class TodoRepo {
  constructor(db, timeZone) {
    this.db = db;
    this.timeZone = timeZone || "Asia/Seoul";
  }

  today() {
    return todayIn(this.timeZone);
  }

  async get(id, viewDate) {
    const row = await this.db.prepare("SELECT * FROM todos WHERE id = ? AND deleted = 0").bind(id).first();
    return row ? rowToTodo(row, viewDate) : null;
  }

  async list({ scope = "day", date, from, to, includeDone = true, list, query, limit = 200 } = {}) {
    const today = this.today();
    const day = date ? cleanDate(date, "date") : today;
    const where = ["deleted = 0"];
    const binds = [];
    let viewDate = null;
    switch (scope) {
      case "past_count": {
        const { pastIncomplete } = await this.db.prepare(
          "SELECT COUNT(*) AS pastIncomplete FROM todos WHERE deleted=0 AND routine=0 AND done=0 AND date<>'' AND date<?"
        ).bind(today).first();
        return { today, pastIncomplete };
      }
      case "backlog":
        where.push("date = ''");
        break;
      case "day":
        where.push("date <> ''");
        viewDate = day;
        // 그날 할 일 + 매일 반복
        where.push(`((routine=0 AND date=?) OR (routine=1 AND date<=? AND ${occurs("todos.details","(SELECT day FROM target_day)")}))`);
        binds.push(day, day);
        break;
      case "open":
        where.push("done = 0 AND routine = 0");
        break;
      case "upcoming":
        where.push("date > ? AND done = 0");
        binds.push(today);
        break;
      case "range": {
        const f = cleanDate(from ?? day, "from");
        const t = cleanDate(to ?? f, "to");
        where.push("date BETWEEN ? AND ?");
        binds.push(f, t);
        break;
      }
      case "all":
        break;
      default:
        throw new HttpError(400, "scope는 backlog·day·past_count·open·upcoming·range·all 중 하나예요.");
    }
    if (list) {
      where.push("list = ?");
      binds.push(String(list));
    }
    if (query) {
      where.push("(title LIKE ? OR memo LIKE ?)");
      const q = `%${String(query).replace(/[%_]/g, "")}%`;
      binds.push(q, q);
    }
    const cap = Math.min(Math.max(Number(limit) || 200, 1), 500);
    const dayCte = scope === "day" ? "WITH target_day(day) AS (SELECT ?) " : "";
    if (dayCte) binds.unshift(day);
    const { results } = await this.db
      .prepare(`${dayCte}SELECT * FROM todos WHERE ${where.join(" AND ")} ORDER BY date ASC, created_at ASC LIMIT ${cap}`)
      .bind(...binds)
      .all();
    let todos = results.map((r) => rowToTodo(r, viewDate));
    if (!includeDone) todos = todos.filter((t) => !t.done);
    return { date: viewDate, today, todos: sortTodos(todos) };
  }

  async add(input, actor) {
    const now = Date.now();
    const today = this.today();
    const id = input.id !== undefined ? cleanId(input.id) : crypto.randomUUID();
    const title = cleanText(input.title, "title", MAX_TITLE, { required: true });
    const date = cleanDate(input.date, "date") ?? today;
    const due = cleanDue(input.due) ?? null;
    const priority = cleanBool(input.priority, "priority") ?? false;
    const routine = cleanBool(input.routine, "routine") ?? false;
    const done = cleanBool(input.done, "done") ?? false;
    const list = cleanText(input.list, "list", MAX_LIST) ?? null;
    const memo = cleanMemo(input.memo) ?? null;
    const createdAt = Number.isFinite(input.createdAt) ? Math.trunc(input.createdAt) : now;
    const existing = await this.db.prepare("SELECT id, deleted FROM todos WHERE id = ?").bind(id).first();
    if (existing && existing.deleted === 0) throw new HttpError(409, "같은 id의 할 일이 이미 있어요.");
    if (existing) await this.db.prepare("DELETE FROM todos WHERE id = ?").bind(id).run();
    await this.db
      .prepare(
        `INSERT INTO todos (id, title, done, priority, date, due, reminder, routine, list, memo, details, completed_on, created_at, updated_at, updated_by, deleted)
         VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 0)`,
      )
      .bind(id, title, done && !routine ? 1 : 0, priority ? 1 : 0, date, due, cleanReminder(input.reminder) ?? null, routine ? 1 : 0, list, memo, detailsJson(input.details ?? {}), done ? (isValidDate(input.doneOn) ? input.doneOn : today) : null, createdAt, now, actor)
      .run();
    return this.get(id, today);
  }

  async update(id, patch, actor) {
    cleanId(id);
    const row = await this.db.prepare("SELECT * FROM todos WHERE id = ? AND deleted = 0").bind(id).first();
    if (!row) throw new HttpError(404, "그 id의 할 일이 없어요.");
    const today = this.today();
    const sets = [];
    const binds = [];
    const put = (col, val) => {
      sets.push(`${col} = ?`);
      binds.push(val);
    };
    const title = cleanText(patch.title, "title", MAX_TITLE, { nullable: false });
    if (title !== undefined) {
      if (!title) throw new HttpError(400, "title 값이 비어 있어요.");
      put("title", title);
    }
    const date = cleanDate(patch.date, "date");
    if (date !== undefined) put("date", date);
    if (patch.reminder !== undefined) put("reminder", cleanReminder(patch.reminder));
    const due = cleanDue(patch.due);
    if (due !== undefined) put("due", due);
    const priority = cleanBool(patch.priority, "priority");
    if (priority !== undefined) put("priority", priority ? 1 : 0);
    const routine = cleanBool(patch.routine, "routine");
    if (routine !== undefined) put("routine", routine ? 1 : 0);
    const list = cleanText(patch.list, "list", MAX_LIST);
    if (list !== undefined) put("list", list);
    if (patch.details !== undefined) {
      detailsJson(patch.details);
      put("details", detailsJson({...JSON.parse(row.details || "{}"), ...patch.details}));
    }
    const memo = cleanMemo(patch.memo);
    if (memo !== undefined) put("memo", memo);
    const done = cleanBool(patch.done, "done");
    if (done !== undefined) {
      const doneDay = patch.doneOn && isValidDate(patch.doneOn) ? patch.doneOn : today;
      const isRoutine = routine ?? row.routine === 1;
      if (isRoutine) {
        // 반복 할 일: 완료는 "그날 체크"로만 기록하고 항목 자체는 계속 살아 있다.
        put("done", 0);
        put("completed_on", done ? doneDay : null);
      } else {
        put("done", done ? 1 : 0);
        if (done && row.done !== 1) put("completed_on", doneDay);
        if (!done) put("completed_on", null);
      }
    }
    if (sets.length === 0) return rowToTodo(row, today);
    put("updated_at", Date.now());
    put("updated_by", actor);
    await this.db
      .prepare(`UPDATE todos SET ${sets.join(", ")} WHERE id = ?`)
      .bind(...binds, id)
      .run();
    return this.get(id, today);
  }

  async remove(id, actor) {
    cleanId(id);
    const res = await this.db
      .prepare("UPDATE todos SET deleted = 1, updated_at = ?, updated_by = ? WHERE id = ? AND deleted = 0")
      .bind(Date.now(), actor, id)
      .run();
    if (!res.meta || res.meta.changes === 0) throw new HttpError(404, "그 id의 할 일이 없어요.");
    return { id, deleted: true };
  }

  /**
   * 앱 동기화: 앱에서 바뀐 항목(upserts)과 지운 항목(deletes)을 반영하고,
   * 앱이 오늘 보여 줄 목록(오늘 날짜 + 지난 미완료 + 오늘 완료 + 반복)을 돌려준다.
   */
  async monthCounts(month) {
    const { results } = await this.db.prepare(`
      WITH RECURSIVE dates(d) AS (SELECT ? UNION ALL SELECT date(d,'+1 day') FROM dates
        WHERE date(d,'+1 day') < date(?,'+1 month'))
      SELECT d, coalesce(t.list, CASE WHEN t.routine THEN '매일' WHEN t.priority THEN '중요' ELSE '할 일' END) AS category,
        count(*) AS total, max(c.color) AS color, sum(CASE WHEN t.routine THEN (t.completed_on IS d OR EXISTS(SELECT 1 FROM json_each(t.details,'$.completedDates') WHERE value=d)) ELSE t.done END) AS completed
      FROM dates JOIN todos t ON t.deleted=0 AND t.date<>'' AND
        ((t.routine=0 AND t.date=d) OR (t.routine=1 AND t.date<=d
          AND ${occurs("t.details","d")} ))
      LEFT JOIN list_colors c ON c.name=t.list GROUP BY d, category ORDER BY d, category`).bind(month+"-01", month+"-01").all();
    const days = {};
    for (const r of results) {
      const entry = days[r.d] ??= { total: 0, completed: 0, remaining: 0, categories: Object.create(null) };
      entry.total += r.total;
      entry.completed += r.completed;
      entry.remaining += r.total - r.completed;
      entry.categories[r.category] = { total: r.total, remaining: r.total - r.completed, color: r.color };
    }
    return days;
  }

  async journal({date, note, revision}) {
    if (!isValidDate(date)) throw new HttpError(400,"날짜 오류");
    if (note !== undefined) {
      if (typeof note !== "string" || !Number.isSafeInteger(revision) || revision < 0)
        throw new HttpError(400,"note와 revision 필요");
      const result = revision === 0
        ? await this.db.prepare("INSERT OR IGNORE INTO journals VALUES(?,?,1)").bind(date,note).run()
        : await this.db.prepare("UPDATE journals SET note=?, revision=revision+1 WHERE day=? AND revision=?").bind(note,date,revision).run();
      if (!result.meta.changes) throw new HttpError(409,"일기 변경됨. 다시 조회하세요.");
      return {date,note,revision:revision+1};
    }
    return await this.db.prepare("SELECT day AS date,note,revision FROM journals WHERE day=?").bind(date).first()
      ?? {date,note:"",revision:0};
  }

  async syncFromApp({ today, scoped, since, refreshWindow, selected, month, calendar = false, planner = false, includeReminders = false, upserts = [], deletes = [] }, actor) {
    const day = today && isValidDate(today) ? today : this.today();
    if (!Array.isArray(upserts) || !Array.isArray(deletes)) throw new HttpError(400, "upserts·deletes는 배열이어야 해요.");
    if (upserts.length + deletes.length > MAX_SYNC_ITEMS) throw new HttpError(413, "한 번에 보낼 수 있는 항목 수를 넘었어요.");
    const cursor = Date.now();
    if (scoped && ((selected != null && !isValidDate(selected)) ||
        (month != null && !isValidDate(month + "-01")) ||
        (since != null && (!Number.isSafeInteger(since) || since < 0))))
      throw new HttpError(400, "Invalid calendar query");
    const applied = { upserted: 0, deleted: 0, errors: [] };
    if (calendar === true) {
      await this.db.prepare("CREATE TABLE IF NOT EXISTS list_colors (name TEXT PRIMARY KEY, color INTEGER NOT NULL)").run();
    }
    for (const item of upserts) {
      try {
        const id = cleanId(item?.id);
        const exists = await this.db.prepare("SELECT id FROM todos WHERE id = ? AND deleted = 0").bind(id).first();
        const fields = {
          date: calendar === true || planner ? item.date : undefined,
          list: calendar === true ? item.list : undefined,
          title: item.title,
          memo: item.memo, details: item.details,
          priority: item.priority,
          routine: item.routine,
          reminder: item.reminder,
          due: item.due === undefined ? undefined : item.due,
          done: item.done,
          doneOn: day,
        };
        if (exists) {
          await this.update(id, fields, actor);
        } else {
          await this.add({ ...fields, id, date: (calendar || planner) && item.date === null ? null : item.date ?? day, createdAt: item.createdAt }, actor);
        }
        if (calendar === true && item.list?.trim() && Number.isInteger(item.listColor) && item.listColor >= 0 && item.listColor < 8) {
          await this.db.prepare("INSERT OR REPLACE INTO list_colors(name,color) VALUES (?,?)").bind(item.list.trim(), item.listColor).run();
        }
        applied.upserted++;
      } catch (e) {
        applied.errors.push({ id: item?.id ?? null, error: e.message });
      }
    }
    for (const rawId of deletes) {
      try {
        const id = cleanId(rawId);
        await this.db
          .prepare("UPDATE todos SET deleted = 1, updated_at = ?, updated_by = ? WHERE id = ? AND deleted = 0")
          .bind(Date.now(), actor, id)
          .run();
        applied.deleted++;
      } catch (e) {
        applied.errors.push({ id: rawId ?? null, error: e.message });
      }
    }
    if (calendar === true && scoped === true) {
      // Inclusive watermark taken before writes covers same-ms updates.
      const [where, ...args] = selected ? ["t.deleted=0 AND (t.date=? OR (t.routine=1 AND t.date<>'' AND t.date<=?))", selected, selected]
        : since != null && !refreshWindow ? ["t.updated_at>=?", since]
        : [`(t.deleted=1 AND t.updated_at>=?) OR t.updated_at>=? OR (t.deleted=0 AND t.date<>'' AND (t.date BETWEEN date(?,'-7 days') AND date(?,'+7 days')
            OR (t.date<? AND (t.done=0 OR t.routine=1))))`, since ?? 0, since ?? Number.MAX_SAFE_INTEGER, day, day, day];
      const { results } = await this.db.prepare(
        `SELECT t.*, c.color FROM todos t LEFT JOIN list_colors c ON t.list=c.name WHERE ${where} ORDER BY t.created_at`
      ).bind(...args).all();
      const response = { calendar: true, today: day, applied,
        todos: results.filter(r => !r.deleted).map(r => ({ ...rowToTodo(r, day), listColor: r.color })),
        tombstones: results.filter(r => r.deleted).map(r => ({ id: r.id, deleted_at: r.updated_at })) };
      if (!selected) response.cursor = cursor;
      if (month) response.days = await this.monthCounts(month);
      return response;
    }
    if (calendar === true) {
      const { results } = await this.db.prepare(
        "SELECT t.*, c.color FROM todos t LEFT JOIN list_colors c ON t.list=c.name WHERE t.deleted=0 ORDER BY t.created_at"
      ).all();
      return { calendar: true, today: day, serverTime: Date.now(), applied,
        todos: results.map(r => ({ ...rowToTodo(r, day), listColor: r.color })) };
    }
    const { results } = await this.db
      .prepare(
        `SELECT * FROM todos WHERE deleted = 0 AND (
           (? = 1 AND (date = '' OR date > ?)) OR (date <> '' AND ((? = 1 AND reminder IS NOT NULL AND done = 0) OR (date <= ? AND done = 0) OR date = ? OR completed_on = ? OR (routine = 1 AND date <= ?)))
         ) ORDER BY created_at ASC LIMIT 500`,
      )
      .bind(planner === true ? 1 : 0, day, includeReminders === true ? 1 : 0, day, day, day, day)
      .all();
    return { today: day, serverTime: Date.now(), applied, todos: results.map((r) => rowToTodo(r, day)) };
  }
}

// ---------- MCP ----------

const TOOLS = [
  { name:"get_journal", description:"날짜별 일기 조회", inputSchema:{type:"object",required:["date"],properties:{date:{type:"string"}}}},
  { name:"set_journal", description:"일기 저장. 조회한 revision 사용, 신규 0", inputSchema:{type:"object",required:["date","note","revision"],properties:{date:{type:"string"},note:{type:"string"},revision:{type:"integer"}}}},
  {
    name: "list_todos",
    description:
      "준혁의 투두브리핑 할 일을 읽는다. 기본(scope=day)은 그날 할 일 + 매일 반복. past_count는 오늘 이전 일반 미완료 총수만 반환. " +
      "open=날짜 상관없이 미완료 전부, upcoming=내일 이후 미완료, range=from~to 날짜, all=전부. 날짜는 한국 시간 기준.",
    inputSchema: {
      type: "object",
      properties: {
        scope: { type: "string", enum: ["backlog", "day", "past_count", "open", "upcoming", "range", "all"], default: "day" },
        date: { type: "string", description: "scope=day일 때 날짜 YYYY-MM-DD (기본 오늘)" },
        from: { type: "string", description: "scope=range 시작 YYYY-MM-DD" },
        to: { type: "string", description: "scope=range 끝 YYYY-MM-DD" },
        include_done: { type: "boolean", default: true },
        list: { type: "string", description: "분류 이름으로 거르기" },
        query: { type: "string", description: "제목·메모 검색어" },
      },
      additionalProperties: false,
    },
    annotations: { readOnlyHint: true },
  },
  {
    name: "add_todo",
    description: "할 일을 추가한다. date는 할 일을 하는 날(기본 오늘), due는 마감(선택). 추가된 할 일(id 포함)을 돌려준다.",
    inputSchema: {
      type: "object",
      properties: {
        title: { type: "string", description: "할 일 제목 (200자 이하)" },
        date: { type: ["string","null"], description: "null은 백로그. 하는 날 YYYY-MM-DD (기본 오늘)" },
        reminder: { type: ["array", "string", "null"], items: { type: "string" }, description: "서울 YYYY-MM-DD HH:MM 한 개 또는 배열, null 해제" },
        due: { type: "string", description: "마감 YYYY-MM-DD 또는 YYYY-MM-DD HH:MM" },
        priority: { type: "boolean", description: "중요(별표)" },
        routine: { type: "boolean", description: "매일 반복" },
        list: { type: "string", description: "분류(선택, 예: 수업·학생회)" },
        details: detailsSchema,
        memo: { type: "string" },
      },
      required: ["title"],
      additionalProperties: false,
    },
  },
  {
    name: "update_todo",
    description: "할 일의 제목·날짜·마감·중요·반복·분류·메모·완료를 바꾼다. 준 필드만 바뀐다. due나 memo를 지우려면 null.",
    inputSchema: {
      type: "object",
      properties: {
        id: { type: "string" },
        title: { type: "string" },
        date: { type: ["string","null"] },
        reminder: { type: ["array", "string", "null"], items: { type: "string" }, description: "서울 YYYY-MM-DD HH:MM 한 개 또는 배열, null 해제" },
        due: { type: ["string", "null"] },
        priority: { type: "boolean" },
        routine: { type: "boolean" },
        list: { type: ["string", "null"] },
        details: detailsSchema,
        memo: { type: ["string", "null"] },
        done: { type: "boolean" },
      },
      required: ["id"],
      additionalProperties: false,
    },
  },
  {
    name: "complete_todo",
    description: "할 일을 완료(done=true, 기본) 또는 미완료(done=false)로 체크한다.",
    inputSchema: {
      type: "object",
      properties: { id: { type: "string" }, done: { type: "boolean", default: true } },
      required: ["id"],
      additionalProperties: false,
    },
  },
  {
    name: "delete_todo",
    description: "할 일을 지운다(앱 목록에서 사라짐). 되돌릴 수 없으니 준혁이 지우라고 했을 때만 쓴다.",
    inputSchema: {
      type: "object",
      properties: { id: { type: "string" } },
      required: ["id"],
      additionalProperties: false,
    },
    annotations: { destructiveHint: true },
  },
];

const INSTRUCTIONS =
  "준혁의 투두브리핑 앱 전용 할 일 저장소. 앱과 같은 데이터라 여기 쓰면 폰 앱에 바로(앱 갱신 때) 보인다. " +
  "날짜는 한국 시간. 할 일을 고치거나 지우기 전에 list_todos로 id를 확인한다. 지우기는 준혁이 시켰을 때만.";

function summarize(todos) {
  const done = todos.filter((t) => t.done).length;
  return `할 일 ${todos.length}건 (완료 ${done}, 남음 ${todos.length - done})`;
}

async function callTool(repo, name, args, actor) {
  const a = args || {};
  switch (name) {
    case "get_journal": return repo.journal({date:a.date});
    case "set_journal": return repo.journal(a);
    case "list_todos": {
      const res = await repo.list({
        scope: a.scope,
        date: a.date,
        from: a.from,
        to: a.to,
        includeDone: a.include_done !== false,
        list: a.list,
        query: a.query,
      });
      if (a.scope === "past_count") return res;
      return { summary: summarize(res.todos), ...res };
    }
    case "add_todo":
      return { added: await repo.add(a, actor) };
    case "update_todo": {
      const { id, ...patch } = a;
      return { updated: await repo.update(id, patch, actor) };
    }
    case "complete_todo":
      return { updated: await repo.update(a.id, { done: a.done !== false }, actor) };
    case "delete_todo":
      return await repo.remove(a.id, actor);
    default:
      throw new HttpError(404, `알 수 없는 도구: ${name}`);
  }
}

async function handleRpc(msg, repo, actor) {
  const isNotification = msg === null || typeof msg !== "object" || msg.id === undefined || msg.id === null;
  const reply = (result) => ({ jsonrpc: "2.0", id: msg.id, result });
  const fail = (code, message) => ({ jsonrpc: "2.0", id: msg?.id ?? null, error: { code, message } });
  if (!msg || msg.jsonrpc !== "2.0" || typeof msg.method !== "string") {
    return isNotification ? null : fail(-32600, "Invalid Request");
  }
  if (isNotification) return null;
  switch (msg.method) {
    case "initialize": {
      const requested = msg.params?.protocolVersion;
      const protocolVersion = SUPPORTED_PROTOCOLS.includes(requested) ? requested : SUPPORTED_PROTOCOLS[0];
      return reply({
        protocolVersion,
        capabilities: { tools: { listChanged: false } },
        serverInfo: SERVER_INFO,
        instructions: INSTRUCTIONS,
      });
    }
    case "ping":
      return reply({});
    case "tools/list":
      return reply({ tools: TOOLS });
    case "tools/call": {
      const name = msg.params?.name;
      if (!TOOLS.some((t) => t.name === name)) return fail(-32602, `알 수 없는 도구: ${name}`);
      try {
        const data = await callTool(repo, name, msg.params?.arguments, actor);
        return reply({ content: [{ type: "text", text: JSON.stringify(data) }], structuredContent: data, isError: false });
      } catch (e) {
        const message = e instanceof HttpError ? e.message : `서버 오류: ${e.message}`;
        return reply({ content: [{ type: "text", text: message }], isError: true });
      }
    }
    case "resources/list":
      return reply({ resources: [] });
    case "prompts/list":
      return reply({ prompts: [] });
    default:
      return fail(-32601, `Method not found: ${msg.method}`);
  }
}

async function handleMcp(request, repo, actor) {
  if (request.method !== "POST") {
    return new Response("SSE 스트림은 지원하지 않아요. POST로 JSON-RPC를 보내 주세요.", {
      status: 405,
      headers: { allow: "POST" },
    });
  }
  let body;
  try {
    body = await request.json();
  } catch {
    return json({ jsonrpc: "2.0", id: null, error: { code: -32700, message: "Parse error" } }, 400);
  }
  if (Array.isArray(body)) {
    const out = (await Promise.all(body.map((m) => handleRpc(m, repo, actor)))).filter(Boolean);
    return out.length ? json(out) : new Response(null, { status: 202 });
  }
  const res = await handleRpc(body, repo, actor);
  return res ? json(res) : new Response(null, { status: 202 });
}

// ---------- REST ----------

async function readJson(request) {
  try {
    return await request.json();
  } catch {
    throw new HttpError(400, "JSON 본문이 올바르지 않아요.");
  }
}

async function handleApi(request, url, repo, actor) {
  const parts = url.pathname.replace(/\/+$/, "").split("/").filter(Boolean); // ["api", "todos", id?]
  const method = request.method;
  if (parts[1] === "journals" && parts.length === 2 && method === "POST") {
    const {since=0,changes=[]} = await readJson(request);
    if (!Array.isArray(changes)||changes.length>50) throw new HttpError(400,"일기 최대 50건");
    const saved=[];
    for (const change of changes) {
      try { saved.push(await repo.journal(change)); }
      catch(e) { if(e.status!==409) throw e; }
    }
    const {results} = await repo.db.prepare("SELECT day AS date,note,revision FROM journals WHERE day>? ORDER BY day LIMIT 50").bind(String(since)).all();
    return json({saved,entries:results});
  }
  if (parts[1] === "sync" && parts.length === 2 && method === "POST") {
    return json(await repo.syncFromApp(await readJson(request), actor));
  }
  if (parts[1] === "todos" && parts.length === 2) {
    if (method === "GET") {
      const p = url.searchParams;
      return json(
        await repo.list({
          scope: p.get("scope") || "day",
          date: p.get("date") || undefined,
          from: p.get("from") || undefined,
          to: p.get("to") || undefined,
          includeDone: p.get("include_done") !== "false",
          list: p.get("list") || undefined,
          query: p.get("q") || undefined,
        }),
      );
    }
    if (method === "POST") return json({ added: await repo.add(await readJson(request), actor) }, 201);
  }
  if (parts[1] === "todos" && parts.length === 3) {
    const id = decodeURIComponent(parts[2]);
    if (method === "GET") {
      const t = await repo.get(cleanId(id), repo.today());
      return t ? json(t) : json({ error: "그 id의 할 일이 없어요." }, 404);
    }
    if (method === "PATCH") return json({ updated: await repo.update(id, await readJson(request), actor) });
    if (method === "DELETE") return json(await repo.remove(id, actor));
  }
  throw new HttpError(404, "없는 경로예요.");
}

// ---------- 진입점 ----------

export default {
  async scheduled(event, env) {
    await scheduledBackup(env, event.scheduledTime);
  },

  async fetch(request, env) {
    const url = new URL(request.url);
    try {
      if (url.pathname === "/" || url.pathname === "/health") {
        return json({ ok: true, service: SERVER_INFO.name, version: SERVER_INFO.version });
      }
      const isMcp = url.pathname === "/mcp" || url.pathname === "/mcp/";
      const isApi = url.pathname.startsWith("/api/");
      if (!isMcp && !isApi) return json({ error: "없는 경로예요." }, 404);
      const actor = authenticate(request, env);
      if (!actor) {
        return json({ error: "인증이 필요해요." }, 401, { "www-authenticate": 'Bearer realm="todo-briefing"' });
      }
      if (url.pathname === "/api/preferences") {
        if (actor !== "앱" || !/^Bearer\s+/i.test(request.headers.get("authorization") || ""))
          return json({error:"앱 인증 필요"},403);
        const get = async () => {
          const row = await env.DB.prepare("SELECT * FROM app_preferences WHERE slot=1").first();
          return row ? {revision:row.revision,profile:JSON.parse(row.payload),cadence:row.cadence,retention:row.retention}
            : {revision:0,profile:null,cadence:1,retention:30};
        };
        if (request.method === "GET") return json(await get());
        if (request.method !== "POST") return json({error:"method"},405);
        const {revision,profile,cadence,retention} = await readJson(request);
        const allowed = new Set(["theme","mode","compact","bottomTabs","weather","scene","reports","accent","scale","radius","gap","shadow","alpha","motion","week","monday","limit","steps"]);
        if (!Number.isSafeInteger(revision) || revision<0 || ![1,3,7].includes(cadence) || ![7,14,30,60].includes(retention)
            || !profile || typeof profile!=="object" || Array.isArray(profile) || !Object.keys(profile).length
            || Object.entries(profile).some(([key,v])=>!allowed.has(key) || !(typeof v==="boolean" ||
              (Number.isInteger(v) && v>=-1 && v<=200) || (typeof v==="string" && /^[a-zA-Z0-9_]{0,16}$/.test(v)))))
          return json({error:"설정 형식 오류"},400);
        const data=JSON.stringify(profile);
        const result = revision === 0
          ? await env.DB.prepare("INSERT OR IGNORE INTO app_preferences VALUES (1,1,?,?,?)").bind(data,cadence,retention).run()
          : await env.DB.prepare("UPDATE app_preferences SET revision=revision+1,payload=?,cadence=?,retention=? WHERE slot=1 AND revision=?").bind(data,cadence,retention,revision).run();
        return result.meta.changes ? json({revision:revision+1}) : json(await get(),409);
      }
      if (url.pathname === "/api/backup") {
        if (!/^Bearer\s+/i.test(request.headers.get("authorization") || "") ||
            !["앱", "뮤이"].includes(actor)) return json({ error: "백업 권한이 필요해요." }, 403);
        return await backupRequest(request, env);
      }
      const repo = new TodoRepo(env.DB, env.TIME_ZONE);
      return isMcp ? await handleMcp(request, repo, actor) : await handleApi(request, url, repo, actor);
    } catch (e) {
      if (e instanceof HttpError) return json({ error: e.message }, e.status);
      return json({ error: "서버 오류", detail: String(e?.message || e) }, 500);
    }
  },
};
