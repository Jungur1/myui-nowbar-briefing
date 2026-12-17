const date = s => typeof s === "string" && /^\d{4}-\d\d-\d\d$/.test(s) &&
  Number.isFinite(Date.parse(s)) && new Date(s).toISOString().slice(0,10) === s;

export function validRule(r) {
  if (r === null) return true;
  if (!r || Object.keys(r).length !== 5 || !date(r.start) || !date(r.end) || r.end < r.start ||
    Date.parse(r.end)-Date.parse(r.start)>3660*86400000 ||
    !Number.isInteger(r.interval) || r.interval < 1 || r.interval > 3660 ||
    !Array.isArray(r.days) || r.days.length>31 ||
    !["INTERVAL","WEEKLY","BIWEEKLY","MONTHLY","YEARLY"].includes(r.kind)) return false;
  const max = r.kind === "MONTHLY" ? 31 : r.kind.endsWith("WEEKLY") ? 7 : 0;
  return (max ? r.days.length>0 : !r.days.length) &&
    r.days.every(d=>Number.isInteger(d) && d>=1 && d<=max);
}

// Only trusted SQL expressions supplied by the two query builders below.
export function occurs(col, d) {
  const get = key => `json_extract(${col}, '$.${key}')`;
  const start = get("rule.start");
  const weekday = `((cast(strftime('%w',${d}) as integer)+6)%7)+1`;
  const dom = `cast(strftime('%d',${d}) as integer)`;
  const span = `cast(julianday(${d})-julianday(${start}) as integer)`;
  return `coalesce(${get("skip")},'')<>${d}
    AND NOT EXISTS(SELECT 1 FROM json_each(${col},'$.skippedDates') WHERE value=${d})
    AND CASE WHEN ${get("rule.kind")} IS NULL THEN
      (coalesce(json_array_length(${col},'$.weekdays'),0)=0 OR
       EXISTS(SELECT 1 FROM json_each(${col},'$.weekdays') WHERE value=${weekday}))
      AND coalesce(${get("monthDay")},0) IN (0,${dom})
    ELSE ${d} BETWEEN ${start} AND ${get("rule.end")} AND CASE ${get("rule.kind")}
      WHEN 'INTERVAL' THEN ${span}%${get("rule.interval")}=0
      WHEN 'YEARLY' THEN substr(${d},6)=substr(${start},6)
      WHEN 'MONTHLY' THEN EXISTS(SELECT 1 FROM json_each(${col},'$.rule.days') WHERE value=${dom})
      ELSE EXISTS(SELECT 1 FROM json_each(${col},'$.rule.days') WHERE value=${weekday})
        AND (${get("rule.kind")}='WEEKLY' OR
          ((${span}+((cast(strftime('%w',${start}) as integer)+6)%7))/7)%2=0)
    END END`;
}
