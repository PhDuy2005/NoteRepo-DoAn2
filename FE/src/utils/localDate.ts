const ISO_WEEK_PATTERN = /^(\d{4})-W(\d{2})$/;

function toUTCDate(date: string | Date): Date {
  if (date instanceof Date) {
    return new Date(Date.UTC(date.getFullYear(), date.getMonth(), date.getDate()));
  }
  const match = /^(\d{4})-(\d{2})-(\d{2})$/.exec(date);
  if (!match) throw new RangeError(`Invalid local calendar date: ${date}`);
  const parsed = new Date(Date.UTC(Number(match[1]), Number(match[2]) - 1, Number(match[3])));
  if (parsed.toISOString().slice(0, 10) !== date) throw new RangeError(`Invalid local calendar date: ${date}`);
  return parsed;
}

/** Returns the ISO week key for a local calendar date without converting it through UTC. */
export function getISOWeekKey(date: string | Date): string {
  const utcDate = toUTCDate(date);
  const day = utcDate.getUTCDay() || 7;
  utcDate.setUTCDate(utcDate.getUTCDate() + 4 - day);
  const year = utcDate.getUTCFullYear();
  const yearStart = new Date(Date.UTC(year, 0, 1));
  const week = Math.ceil(((utcDate.getTime() - yearStart.getTime()) / 86_400_000 + 1) / 7);
  return `${year}-W${String(week).padStart(2, '0')}`;
}

/** Returns Monday of an ISO week as a local YYYY-MM-DD calendar date. */
export function getISOWeekStartDate(weekKey: string): string {
  const match = ISO_WEEK_PATTERN.exec(weekKey);
  if (!match) throw new RangeError(`Invalid ISO week: ${weekKey}`);
  const year = Number(match[1]);
  const week = Number(match[2]);
  if (week < 1 || week > 53) throw new RangeError(`Invalid ISO week: ${weekKey}`);
  const jan4 = new Date(Date.UTC(year, 0, 4));
  const weekday = jan4.getUTCDay() || 7;
  jan4.setUTCDate(jan4.getUTCDate() - weekday + 1 + (week - 1) * 7);
  const start = jan4.toISOString().slice(0, 10);
  if (getISOWeekKey(start) !== weekKey) throw new RangeError(`Invalid ISO week: ${weekKey}`);
  return start;
}

export function addCalendarDays(date: string, days: number): string {
  if (!Number.isInteger(days)) throw new RangeError('Calendar day offset must be an integer');
  const result = toUTCDate(date);
  result.setUTCDate(result.getUTCDate() + days);
  return result.toISOString().slice(0, 10);
}

/** Formats a local YYYY-MM-DD calendar value without timezone conversion. */
export function formatLocalDate(date: string): string {
  toUTCDate(date);
  const [year, month, day] = date.split('-');
  return `${day}/${month}/${year}`;
}

export function formatISOWeekLabel(weekKey: string): string {
  const monday = getISOWeekStartDate(weekKey);
  const sunday = addCalendarDays(monday, 6);
  const format = (value: string) => {
    const [, month, day] = value.split('-');
    return `${day}/${month}`;
  };
  const year = sunday.slice(0, 4);
  const end = sunday.slice(0, 4) === monday.slice(0, 4) ? `${format(sunday)}/${year}` : format(sunday);
  return `Tuần ${format(monday)} – ${end}`;
}

export function getAdjacentISOWeekOptions(fromWeek = getISOWeekKey(new Date())): Array<{ value: string; label: string }> {
  const start = getISOWeekStartDate(fromWeek);
  return [0, 1].map((offset) => {
    const monday = addCalendarDays(start, offset * 7);
    const value = getISOWeekKey(monday);
    return { value, label: formatISOWeekLabel(value) };
  });
}
