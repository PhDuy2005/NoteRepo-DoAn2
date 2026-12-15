<script setup lang="ts">
import { isMockMode } from "@/config/runtimeMode";
import MockTasksView from "./MockTasksView.vue";
import TasksApiView from "./TasksApiView.vue";
</script>
<template>
  <MockTasksView v-if="isMockMode" />
  <TasksApiView v-else />
</template>
