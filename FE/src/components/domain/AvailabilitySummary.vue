<script setup lang="ts">
const props = defineProps<{ freeMinutes: number; sleepRange: string; busyMinutes: number }>();
function duration(minutes: number) {
  const hours = Math.floor(minutes / 60),
    remainder = minutes % 60;
  return remainder ? `${hours} giờ ${remainder} phút` : `${hours} giờ`;
}
</script>

<template>
  <section class="availability-summary" aria-label="Tóm tắt thời gian trong tuần">
    <article>
      <span>Thời gian rảnh</span><strong>{{ duration(props.freeMinutes) }}</strong>
    </article>
    <article>
      <span>Giờ ngủ mỗi ngày</span><strong>{{ props.sleepRange }}</strong>
    </article>
    <article>
      <span>Thời gian bận</span><strong>{{ duration(props.busyMinutes) }}</strong
      ><small>Đã gộp các khoảng trùng</small>
    </article>
  </section>
</template>

<style scoped>
.availability-summary {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  overflow: hidden;
  border: 1px solid var(--border-subtle);
  border-radius: var(--radius-lg);
  background: var(--bg-surface);
}
article {
  display: flex;
  flex-direction: column;
  gap: 6px;
  padding: 18px 20px;
}
article + article {
  border-left: 1px solid var(--border-subtle);
}
span,
small {
  color: var(--text-secondary);
  font-size: var(--text-caption);
}
strong {
  font-size: clamp(20px, 2.4vw, 28px);
  font-variant-numeric: tabular-nums;
}
@media (max-width: 650px) {
  .availability-summary {
    grid-template-columns: 1fr;
  }
  article {
    padding: 10px 14px;
  }
  article:nth-child(n + 2) {
    display: none;
  }
  article + article {
    border-left: 0;
    border-top: 1px solid var(--border-subtle);
  }
}
</style>
