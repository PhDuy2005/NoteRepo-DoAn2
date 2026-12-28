const MINUTES_PER_HOUR = 60;
const MINUTES_PER_DAY = 24 * MINUTES_PER_HOUR;

export function formatDuration(minutes: number): string {
  if (minutes <= 120) return `${minutes} phút`;

  const days = minutes > MINUTES_PER_DAY ? Math.floor(minutes / MINUTES_PER_DAY) : 0;
  const minutesAfterDays = minutes - days * MINUTES_PER_DAY;
  const hours = Math.floor(minutesAfterDays / MINUTES_PER_HOUR);
  const remainingMinutes = minutesAfterDays % MINUTES_PER_HOUR;
  const parts: string[] = [];
  if (days) parts.push(`${days} ngày`);
  if (hours) parts.push(`${hours} giờ`);
  if (remainingMinutes) parts.push(`${remainingMinutes} phút`);
  return parts.join(' ');
}

export function formatDurationsInText(text: string): string {
  return text.replace(/(?<![\p{L}\d-]|\d[.,])(\d+)\s+phút(?!\p{L})/gu, (match, value: string) => {
    const minutes = Number(value);
    return minutes > 120 && Number.isSafeInteger(minutes) ? formatDuration(minutes) : match;
  });
}
