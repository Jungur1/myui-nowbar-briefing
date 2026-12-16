-- 투두브리핑 전용 투두 저장소
CREATE TABLE IF NOT EXISTS todos (
  id           TEXT PRIMARY KEY,
  title        TEXT NOT NULL,
  done         INTEGER NOT NULL DEFAULT 0,
  priority     INTEGER NOT NULL DEFAULT 0,
  date         TEXT NOT NULL,            -- 할 일을 하는 날 (YYYY-MM-DD)
  due          TEXT,                     -- 마감 (YYYY-MM-DD 또는 YYYY-MM-DDTHH:MM)
  routine      INTEGER NOT NULL DEFAULT 0,
  list         TEXT,                     -- 분류(선택)
  memo         TEXT,
  completed_on TEXT,                     -- 완료 체크한 날 (YYYY-MM-DD)
  created_at   INTEGER NOT NULL,
  updated_at   INTEGER NOT NULL,
  updated_by   TEXT,
  deleted      INTEGER NOT NULL DEFAULT 0
);
CREATE INDEX IF NOT EXISTS idx_todos_date ON todos(date);
CREATE INDEX IF NOT EXISTS idx_todos_updated ON todos(updated_at);
