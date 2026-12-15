// Requires an isolated local API, API-mode Vite, Playwright and an ephemeral fixture password.
// The proxy only forwards real requests. No responses are mocked.
const { test } = require("node:test");
const assert = require("node:assert/strict");
const { randomUUID } = require("node:crypto");
const { chromium } = require("playwright-core");
const path = require("node:path");
const os = require("node:os");
const fs = require("node:fs/promises");
const api = process.env.W4_TEST_API;
const ui = process.env.W4_TEST_UI || "http://127.0.0.1:15174";
const password = process.env.W4_TEST_PASSWORD;
const run = randomUUID().slice(0, 8);
const out = path.join(os.tmpdir(), "w4-live-" + run);
const { readEnvelope } = require("./rest-envelope.cjs");
async function request(path, body, token, status = 200) {
  const res = await fetch(api + path, {
    method: body ? "POST" : "GET",
    headers: {
      ...(body
        ? {
            "Content-Type": "application/json",
            "Idempotency-Key": randomUUID(),
          }
        : {}),
      ...(token ? { Authorization: "Bearer " + token } : {}),
    },
    body: body ? JSON.stringify(body) : undefined,
    redirect: "error",
  });
  assert.equal(res.status, status, path + " returned " + res.status);
  return (await readEnvelope(res)).data;
}
async function account(suffix) {
  const username = "w4_" + run + "_" + suffix;
  await request(
    "/auth/register",
    { username, password, confirmPassword: password },
    null,
    201,
  );
  const { accessToken: token } = await request("/auth/login", {
    username,
    password,
  });
  await request(
    "/profile",
    { fullName: "Minh An (mô phỏng " + suffix + ")" },
    token,
    201,
  );
  return { username, token };
}
async function course(user, name) {
  return request(
    "/courses",
    { name, code: null, instructor: null, color: "#4765BC" },
    user.token,
    201,
  );
}
const button = (scope, name) =>
  scope.getByRole("button", { name, exact: true });
async function login(page, user) {
  await page.locator(".sf-auth-form input").first().fill(user.username);
  await page.locator(".sf-auth-form input").last().fill(password);
  await page.locator(".sf-auth-form button[type=submit]").click();
  await page.locator(".tasks-page").waitFor();
}
async function create(page, courseId, title) {
  await button(page, "Tạo công việc").click();
  const form = page.locator(".task-form");
  await form.getByLabel(/Tên công việc/).fill(title);
  await form.locator("select").first().selectOption(String(courseId));
  await form.locator("select").last().selectOption("PROJECT");
  const deadlineInput = form.locator(".sf-field").filter({ hasText: /H\u1ea1n ch\u00f3t/ }).locator("input");
  await deadlineInput.fill("03/02/2099 09:30");
  await deadlineInput.blur();
  // Blur does not commit this picker; select the date and time in its UI.
  await deadlineInput.click();
  await page.locator("[data-test-id=year-toggle-overlay-0]:visible").click();
  const year = page.getByRole("option", { name: "2099", exact: true });
  await year.scrollIntoViewIfNeeded();
  await year.locator(".dp--overlay-cell").click();
  await year.waitFor({ state: "hidden" });
  await page.locator("[data-test-id=month-toggle-overlay-0]:visible").click();
  await form.getByLabel(/Thời gian ước lượng/).fill("1,5");
  await form.getByLabel(/Mức độ quan trọng/).fill("4,7");
  const createdResponse = page.waitForResponse((response) =>
    new URL(response.url()).pathname === "/api/v1/tasks" && response.request().method() === "POST",
  );
  await form.locator("button[type=submit]").click();
  const response = await createdResponse;
  assert.equal(response.status(), 201);
  const created = await readEnvelope(response);
  assert.equal(new Date(created.data.deadlineAt).toISOString(), "2099-02-03T02:30:00.000Z");
  await page.getByRole("heading", { name: title, exact: true }).waitFor();
}
test("W4 real tasks and course impact, stale tabs, isolation on late delivery", async (t) => {
  assert.match(api || "", /^http:\/\/(127\.0\.0\.1|localhost):\d+\/api\/v1$/);
  assert.match(ui, /^http:\/\/(127\.0\.0\.1|localhost):\d+$/);
  assert.ok(password, "Set W4_TEST_PASSWORD for isolated fixtures");
  await fs.mkdir(out);
  const report = {
    run,
    api,
    ui,
    node: process.version,
    started: new Date().toISOString(),
    command: "node --test scripts/w4-tasks-live.test.cjs",
    scenarios: [
      {
        name: "Create, reload, two-tab stale edit, reassignment and completion",
        viewport: [1366, 900],
        routes: ["/tasks"],
        images: ["stale.png"],
      },
      {
        name: "Direct archive, course cancellation, mixed cascade and history",
        viewport: [375, 812],
        routes: ["/tasks", "/courses"],
        images: ["mobile.png", "course-impact.png"],
      },
      {
        name: "Account A response delivered after B signs in",
        viewport: [375, 812],
        routes: ["/tasks", "/login"],
        images: ["second-account.png"],
      },
    ].map((s) => ({ ...s, status: "NOT RUN" })),
    http: [],
  };
  let current = 0;
  t.after(async () => {
    if (current < report.scenarios.length)
      report.scenarios[current].status = "FAIL";
    report.finished = new Date().toISOString();
    await fs.writeFile(
      path.join(out, "report.json"),
      JSON.stringify(report, null, 2),
    );
  });
  console.log("Run", run, out);
  const a = await account("a"),
    b = await account("b");
  const c1 = await course(a, "Đại số mô phỏng"),
    c2 = await course(a, "Giải tích mô phỏng");
  const browser = await chromium.launch({
    executablePath: process.env.W2_TEST_CHROME,
  });
  t.after(() => browser.close());
  report.browser = browser.version();
  const context = await browser.newContext({
    viewport: { width: 1366, height: 900 },
  });
  context.setDefaultTimeout(10000);
  let hold = false,
    notify,
    release;
  const held = new Promise((r) => (notify = r)),
    gate = new Promise((r) => (release = r));
  t.after(() => release());
  await context.route("**/api/v1/**", async (route) => {
    const req = route.request(),
      url = new URL(req.url());
    const target = url.pathname.slice("/api/v1".length) + url.search;
    const headers = Object.fromEntries(
      Object.entries(req.headers()).filter(([k]) =>
        [
          "origin",
          "access-control-request-method",
          "access-control-request-headers",
          "authorization",
          "if-match",
          "content-type",
          "idempotency-key",
        ].includes(k),
      ),
    );
    const res = await fetch(api + target, {
      method: req.method(),
      headers,
      body: req.postDataBuffer() ?? undefined,
      redirect: "error",
    });
    const body = Buffer.from(await res.arrayBuffer());
    report.http.push({
      method: req.method(),
      path: url.pathname,
      status: res.status,
    });
    if (hold && req.method() === "GET" && target.startsWith("/tasks?")) {
      hold = false;
      assert.ok(body.toString().includes("Đã hoàn tất mô phỏng"));
      notify();
      await gate;
    }
    if (!res.ok) {
      console.log("HTTP", req.method(), url.pathname, res.status);
      if (res.status !== 409 || req.method() !== "PATCH")
        errors.push(req.method() + " " + url.pathname + " " + res.status);
    }
    await route.fulfill({
      status: res.status,
      body,
      headers: Object.fromEntries(
        [...res.headers].filter(([k]) =>
          ["content-type", "x-input-version", "etag", "access-control-allow-origin", "access-control-allow-credentials", "access-control-allow-methods", "access-control-allow-headers", "access-control-expose-headers", "vary"].includes(k),
        ),
      ),
    });
  });
  const page = await context.newPage();
  const errors = [];
  page.on("pageerror", (e) => errors.push(e.message));
  const shot = (name) =>
    page.screenshot({ path: path.join(out, name + ".png"), fullPage: true });
  const row = (title) => page.locator("article").filter({ hasText: title });
  const detail = (title) => button(row(title), "Chi tiết").click();
  const detailDialog = page.getByRole("dialog", { name: /^Chi ti\u1ebft c\u00f4ng vi\u1ec7c:/ });
  const confirmationDialog = page.getByRole("dialog", { name: /^(Ho\u00e0n th\u00e0nh c\u00f4ng vi\u1ec7c\?|L\u01b0u tr\u1eef c\u00f4ng vi\u1ec7c\?|X\u00e1c nh\u1eadn l\u01b0u tr\u1eef m\u00f4n h\u1ecdc)$/ });
  const confirm = async (name) => {
    await button(detailDialog, name).click();
    await confirmationDialog.waitFor();
    await page.keyboard.press("Escape");
    await confirmationDialog.waitFor({ state: "hidden" });
    await button(detailDialog, name).click();
    await button(confirmationDialog, name).click();
    await confirmationDialog.waitFor({ state: "hidden" });
    await page.locator(".filters").waitFor();
  };
  await page.goto(ui + "/tasks");
  await login(page, a);
  await page.getByText("Chưa có công việc", { exact: true }).waitFor();
  await create(page, c1.id, "Bài đầu mô phỏng");
  await page.reload();
  await detail("Bài đầu mô phỏng");
  await button(page, "Sửa").click();
  const form = page.locator(".task-form");
  await form.getByLabel(/Tên công việc/).fill("Đã hoàn tất mô phỏng");
  await form.locator("select").first().selectOption(String(c2.id));
  const second = await context.newPage();
  await second.goto(ui + "/tasks");
  await create(second, c2.id, "Sẽ lưu trữ cùng môn");
  await button(page, "Lưu thay đổi").click();
  await button(page, "Tải lại").waitFor();
  await shot("stale");
  await button(page, "Tải lại").click();
  await button(page, "Lưu thay đổi").click();
  await detail("Đã hoàn tất mô phỏng");
  await confirm("Hoàn thành");
  assert.ok(report.http.some((r) => r.method === "PATCH" && r.status === 409));
  assert.deepEqual(errors, []);
  report.scenarios[current++].status = "PASS";
  console.log(
    "PASS create, reload, competing tab, stale edit, reassignment, complete",
  );
  await page.setViewportSize({ width: 375, height: 812 });
  await create(page, c2.id, "Lưu trữ riêng");
  await detail("Lưu trữ riêng");
  await confirm("Lưu trữ");
  await shot("mobile");
  const archived = await request("/tasks?archived=true", null, a.token);
  assert.equal(archived.items.length, 1);
  assert.equal(archived.items[0].remainingMinutes, 90);
  await page.goto(ui + "/courses");
  const archive = button(
    page.locator(".course-card").filter({ hasText: c2.name }),
    "Lưu trữ",
  );
  await archive.click();
  const preview = confirmationDialog.locator(".linked-tasks");
  await preview.waitFor();
  assert.equal(await preview.locator("li").count(), 3);
  assert.match(await preview.innerText(), /Đã hoàn thành/);
  assert.match(await preview.innerText(), /sẽ lưu trữ cùng môn học/);
  await shot("course-impact");
  await page.keyboard.press("Escape");
  await archive.click();
  await button(dialog, "Lưu trữ").click();
  await archive.waitFor({ state: "hidden" });
  const active = await request("/tasks?archived=false", null, a.token);
  assert.deepEqual(
    active.items.map((t) => [t.title, t.status, t.courseId]),
    [["Đã hoàn tất mô phỏng", "COMPLETED", c2.id]],
  );
  const history = await request("/tasks?archived=true", null, a.token);
  assert.equal(history.items.length, 2);
  assert.ok(history.items.every((t) => t.remainingMinutes === 90));
  assert.deepEqual(errors, []);
  report.scenarios[current++].status = "PASS";
  console.log("PASS direct archive, course cancel, mixed archive and history");
  await page.goto(ui + "/tasks");
  await row("Đã hoàn tất mô phỏng").waitFor();
  hold = true;
  await button(page, "Lọc").click();
  await Promise.race([
    held,
    new Promise((_, reject) =>
      setTimeout(() => reject(new Error("response not held")), 8000).unref(),
    ),
  ]);
  await second.evaluate(() => localStorage.removeItem("edumate_access_token"));
  await login(page, b);
  await page.getByText("Thêm môn học", { exact: true }).waitFor();
  const delivered = page.waitForResponse((res) =>
    res.url().includes("/tasks?"),
  );
  release();
  const response = await delivered;
  assert.equal(await response.finished(), null);
  assert.ok(
    (await readEnvelope(response)).data.items.some(
      (t) => t.title === "Đã hoàn tất mô phỏng",
    ),
  );
  await page.evaluate(
    () =>
      new Promise((r) => requestAnimationFrame(() => requestAnimationFrame(r))),
  );
  assert.equal(await page.locator("article").count(), 0);
  assert.equal(
    await page.getByText("Thêm môn học", { exact: true }).count(),
    1,
  );
  assert.deepEqual(errors, []);
  await shot("second-account");
  report.scenarios[current++].status = "PASS";
  console.log("PASS delivered account A response after switching to B");
});
