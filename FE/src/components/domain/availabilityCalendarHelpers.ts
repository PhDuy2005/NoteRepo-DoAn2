import type { BusyBlock } from '@/services/availabilityApi';

export type PositionedBlock = BusyBlock & { lane: number; lanes: number; overlaps: boolean };

export function blocksForDate(blocks: BusyBlock[], date: string, weekdayIndex: number): BusyBlock[] {
  return blocks.filter((block) =>
    block.kind === 'WEEKLY' ? block.weekday === weekdayIndex + 1 : block.localDate === date,
  );
}

/** Assigns compact side-by-side lanes to simultaneously active blocks. */
export function positionOverlappingBlocks(blocks: BusyBlock[]): PositionedBlock[] {
  const sorted = [...blocks].sort((a, b) => a.startMinute - b.startMinute || b.endMinute - a.endMinute);
  const groups: BusyBlock[][] = [];
  for (const block of sorted) {
    let group = groups[groups.length - 1];
    if (!group || Math.max(...group.map((item) => item.endMinute)) <= block.startMinute) {
      group = [];
      groups.push(group);
    }
    group.push(block);
  }
  return groups.flatMap((group) => {
    const laneEnds: number[] = [];
    const placed = group.map((block) => {
      const lane = laneEnds.findIndex((end) => end <= block.startMinute);
      const index = lane < 0 ? laneEnds.length : lane;
      laneEnds[index] = block.endMinute;
      return { block, lane: index };
    });
    const hasOverlap = group.length > 1;
    return placed.map(({ block, lane }) => ({ ...block, lane, lanes: laneEnds.length, overlaps: hasOverlap }));
  });
}

export function minuteLabel(minute: number): string {
  return minute === 1440
    ? '24:00'
    : `${String(Math.floor(minute / 60)).padStart(2, '0')}:${String(minute % 60).padStart(2, '0')}`;
}

export function dateLabel(date: string): string {
  const [, month, day] = date.split('-');
  return `${day}/${month}`;
}

export function dateWeekdayIndex(date: string): number {
  return (new Date(`${date}T12:00:00Z`).getUTCDay() + 6) % 7;
}
