<script setup lang="ts">
import { isMockMode } from "@/config/runtimeMode";
import CoursesApiView from "./CoursesApiView.vue";
import MockCoursesView from "./MockCoursesView.vue";
</script>
<template>
  <MockCoursesView v-if="isMockMode" />
  <CoursesApiView v-else />
</template>
