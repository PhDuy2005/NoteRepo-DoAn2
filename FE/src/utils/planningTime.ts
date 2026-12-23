export function formatPlanningInstant(value: string, timeZone: string) {
  const instant = new Date(value);
  if (!Number.isFinite(instant.getTime())) throw new RangeError('Invalid planning instant');
  const parts = new Intl.DateTimeFormat('en-CA', {
    timeZone, year: 'numeric', month: '2-digit', day: '2-digit',
    hour: '2-digit', minute: '2-digit', hourCycle: 'h23',
  }).formatToParts(instant);
  const get = (type: Intl.DateTimeFormatPartTypes) => parts.find(part => part.type === type)?.value ?? '';
  const date = `${get('year')}-${get('month')}-${get('day')}`;
  const time = `${get('hour')}:${get('minute')}`;
  const weekday = new Date(`${date}T12:00:00Z`).getUTCDay();
  return { date, time, dayOfWeek: ((weekday + 6) % 7 + 1) as 1|2|3|4|5|6|7 };
}

export function currentDateInTimeZone(timeZone: string, now = new Date()) {
  const parts = new Intl.DateTimeFormat('en-CA', { timeZone, year:'numeric', month:'2-digit', day:'2-digit' }).formatToParts(now);
  const get = (type: Intl.DateTimeFormatPartTypes) => parts.find(part => part.type === type)?.value ?? '';
  return `${get('year')}-${get('month')}-${get('day')}`;
}

export function localPlanningInstant(date: string, time: string, timeZone: string) {
  const normalized = time === '24:00' ? '00:00' : time;
  const original = Date.parse(`${date}T${normalized}:00Z`);
  if (!Number.isFinite(original)) throw new RangeError('Invalid local time');
  const local = original + (time === '24:00' ? 86400000 : 0);
  const candidates = new Set<number>();
  for (const shift of [-86400000, 0, 86400000]) {
    const sample = local + shift;
    const projected = formatPlanningInstant(new Date(sample).toISOString(), timeZone);
    const offset = Date.parse(`${projected.date}T${projected.time}:00Z`) - sample;
    const candidate = local - offset;
    const result = formatPlanningInstant(new Date(candidate).toISOString(), timeZone);
    if (`${result.date}T${result.time}` === new Date(local).toISOString().slice(0, 16)) {
      candidates.add(candidate);
    }
  }
  if (candidates.size !== 1) throw new RangeError('Ambiguous local time');
  return new Date([...candidates][0]!).toISOString();
}
