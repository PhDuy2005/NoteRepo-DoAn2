import { mount } from "@vue/test-utils";
import { describe, expect, it } from "vitest";
import TaskForm from "./TaskForm.vue";
import { draftFromTask, validateTask } from "./taskForm";
import type { Task } from "@/services/tasksApi";

const courses = [{ id: 3, name: "Toán", color: "#ffffff", code: null, instructor: null, archivedAt: null }];
const draft = { ...draftFromTask(), title: " Ôn tập ", type: "EXAM_PREP", courseId: "3",
  deadlineAt: "2030-01-01T07:00", estimatedHours: "1,05", importance: "4,7" };
const now = Date.parse("2030-01-01T00:00:00Z");

describe("TaskForm", () => {
  it("validates the exact instant and local date", () => {
    expect(validateTask(draft, courses, now).errors.deadlineAt).toBeTruthy();
    expect(validateTask({ ...draft, deadlineAt: "2030-02-30T11:12" }, courses, now).input).toBeUndefined();
    expect(validateTask(draft, courses, now - 1).input).toEqual({
      title: "Ôn tập", courseId: 3, type: "EXAM_PREP", deadlineAt: "2030-01-01T07:00:00+07:00",
      estimatedMinutes: 63, importance: 4.7,
    });
  });
  it.each(["0", "-1", "0.01", "1:60", "1.00000000000001", "35791394:08"])("rejects duration %s", estimatedHours => {
    expect(validateTask({ ...draft, estimatedHours }, courses, 0).errors.estimatedHours).toBeTruthy();
  });
  it.each(["0.9", "1.01", "5.1", "2e0"])("rejects importance %s", importance => {
    expect(validateTask({ ...draft, importance }, courses, 0).errors.importance).toBeTruthy();
  });
  it("preserves overdue instants and whole minutes on reassignment", () => {
    const task = { ...validateTask(draft, courses, 0).input, courseId: 9, estimatedMinutes: 61,
      deadlineAt: "2025-01-01T18:12:23Z" } as Task;
    const edit = draftFromTask(task);
    expect(edit.deadlineAt).toBe("2025-01-02T01:12");
    expect(validateTask(edit, courses, now).errors.courseId).toBeTruthy();
    edit.courseId = "3";
    expect(validateTask(edit, courses, now).input).toMatchObject({ courseId: 3, estimatedMinutes: 61, deadlineAt: task.deadlineAt });
    edit.deadlineAt = "2025-01-02T01:13";
    expect(validateTask(edit, courses, now).errors.deadlineAt).toBeTruthy();
  });
  it("shows field errors, emits new drafts and prevents busy submits", async () => {
    const wrapper = mount(TaskForm, { props: {
      courses, modelValue: draftFromTask(), editing: false, busy: false, estimateLocked: false,
    } });
    await wrapper.get("form").trigger("submit");
    expect(wrapper.findAll('[role="alert"]')).toHaveLength(6);
    await wrapper.get("input").setValue("Bài tập");
    expect(wrapper.emitted("update:modelValue")?.[0][0]).toMatchObject({ title: "Bài tập" });
    await wrapper.setProps({ modelValue: { ...draft, deadlineAt: "2099-01-01T00:00" }, busy: true });
    await wrapper.get("form").trigger("submit");
    expect(wrapper.emitted("submit")).toBeUndefined();
    await wrapper.setProps({ busy: false });
    await wrapper.get("form").trigger("submit");
    expect(wrapper.emitted("submit")?.[0][0]).toMatchObject({ estimatedMinutes: 63 });
    await wrapper.get('.actions button[type="button"]').trigger("click");
    expect(wrapper.emitted("cancel")).toHaveLength(1);
  });
});
