const assert = require("node:assert/strict");
const fs = require("node:fs");
const path = require("node:path");
const vm = require("node:vm");
const { test } = require("node:test");

const appSource = fs.readFileSync(path.join(__dirname, "..", "app.js"), "utf8");

function createDashboardHarness(fetchImpl = () => new Promise(() => {})) {
  const elements = new Map();
  const document = {
    getElementById(id) {
      if (!elements.has(id)) {
        elements.set(id, {
          id,
          innerHTML: "",
          textContent: "",
          className: "",
          disabled: false,
          addEventListener() {},
        });
      }
      return elements.get(id);
    },
    querySelectorAll() {
      return [];
    },
  };
  const context = vm.createContext({
    document,
    fetch: fetchImpl,
    history: { replaceState() {} },
    setInterval() {},
  });
  vm.runInContext(appSource, context, { filename: "control-center/app.js" });
  return { context, elements };
}

test("renders API-derived ruleset fields as escaped text", () => {
  const { context, elements } = createDashboardHarness();
  const hostileName = '<img src=x onerror="alert(1)">';
  context.renderRulesetInventory({
    status: "fulfilled",
    value: [{
      name: hostileName,
      target: "branch",
      enforcement: "active",
      rules: [{ type: "required_status_checks" }],
    }],
  });

  assert.equal(elements.get("ruleset-status").textContent, "1 visible ruleset(s)");
  const html = elements.get("ruleset-list").innerHTML;
  assert.match(html, /&lt;img src=x onerror=&quot;alert\(1\)&quot;&gt;/);
  assert.doesNotMatch(html, /<img/);
  assert.match(html, /1 rule\(s\)/);
});

test("reports null and non-object ruleset entries as unavailable", () => {
  for (const value of [[null], ["not-an-object"], [[]]]) {
    const { context, elements } = createDashboardHarness();
    context.renderRulesetInventory({ status: "fulfilled", value });
    assert.equal(elements.get("ruleset-status").textContent, "Unavailable");
    assert.equal(
      elements.get("ruleset-list").textContent,
      "GitHub returned an unexpected ruleset response.",
    );
  }
});

test("reports malformed ruleset fields and rule collections as unavailable", () => {
  const malformed = [
    [{ name: {}, target: "branch", enforcement: "active", rules: [] }],
    [{ name: "main", target: 42, enforcement: "active", rules: [] }],
    [{ name: "main", target: "branch", enforcement: "active", rules: { length: 1 } }],
  ];
  for (const value of malformed) {
    const { context, elements } = createDashboardHarness();
    context.renderRulesetInventory({ status: "fulfilled", value });
    assert.equal(elements.get("ruleset-status").textContent, "Unavailable");
  }
});

test("reports non-array and rejected API responses as unavailable", () => {
  const nonArray = createDashboardHarness();
  nonArray.context.renderRulesetInventory({ status: "fulfilled", value: {} });
  assert.equal(nonArray.elements.get("ruleset-status").textContent, "Unavailable");

  const rejected = createDashboardHarness();
  rejected.context.renderRulesetInventory({
    status: "rejected",
    reason: new Error("GitHub API 403"),
  });
  assert.equal(rejected.elements.get("ruleset-status").textContent, "Unavailable");
  assert.equal(rejected.elements.get("ruleset-list").textContent, "GitHub API 403");
});

test("renders an empty successful ruleset inventory distinctly from unavailable", () => {
  const { context, elements } = createDashboardHarness();
  context.renderRulesetInventory({ status: "fulfilled", value: [] });
  assert.equal(elements.get("ruleset-status").textContent, "0 visible ruleset(s)");
  assert.match(elements.get("ruleset-list").innerHTML, /no repository rulesets/i);
});


test("coalesces overlapping dashboard refreshes into one GitHub request batch", async () => {
  let calls = 0;
  let released = false;
  const pending = [];
  const payloads = {
    "commits?per_page=5": [],
    "actions/runs?per_page=8": { workflow_runs: [] },
    "actions/workflows/backend-ci.yml/runs?branch=main&per_page=1": { workflow_runs: [] },
    "pulls?state=open&per_page=10": [],
    "": { default_branch: "main" },
    "branches/main": { protected: false },
    "rulesets?per_page=100&includes_parents=true": [],
  };
  const fetchImpl = (url) => {
    calls += 1;
    const requestPath = url.replace("https://api.github.com/repos/shivugitec-source/project-axiom/", "");
    assert.ok(Object.prototype.hasOwnProperty.call(payloads, requestPath), `unexpected GitHub request: ${url}`);
    const response = { ok: true, json: async () => payloads[requestPath] };
    if (released) return Promise.resolve(response);
    return new Promise(resolve => pending.push(() => resolve(response)));
  };
  const { context, elements } = createDashboardHarness(fetchImpl);

  // app.js starts one refresh during initialization; coalesce explicit calls with it.
  await context.refresh();
  await context.refresh();
  assert.equal(calls, 7, "overlapping refreshes must share the startup seven-request batch");
  assert.equal(elements.get("refresh").disabled, true, "the refresh control stays disabled while requests are pending");

  released = true;
  pending.forEach(resolve => resolve());
  // The startup refresh is intentionally not exposed by the harness. Let its
  // Promise.allSettled continuation and finally block complete before asserting.
  await new Promise(resolve => setImmediate(resolve));
  assert.equal(elements.get("refresh").disabled, false, "the refresh control is restored after completion");

  await context.refresh();
  assert.equal(calls, 14, "a later refresh should run after the first batch completes");
});


test("preserves bounded GitHub API error messages for operational diagnosis", async () => {
  const { context } = createDashboardHarness(async () => ({
    ok: false,
    status: 403,
    json: async () => ({ message: "API rate limit exceeded for installation" }),
  }));

  await assert.rejects(
    context.github("actions/runs?per_page=8"),
    error => error.message === "GitHub API 403 for actions/runs?per_page=8: API rate limit exceeded for installation",
  );
});


test("falls back to status and request path when GitHub error JSON is unavailable", async () => {
  const { context } = createDashboardHarness(async () => ({
    ok: false,
    status: 502,
    json: async () => { throw new Error("invalid JSON"); },
  }));

  await assert.rejects(
    context.github("rulesets?per_page=100&includes_parents=true"),
    error => error.message === "GitHub API 502 for rulesets?per_page=100&includes_parents=true",
  );
});


test("bounds GitHub API error detail before exposing it to the dashboard", async () => {
  const { context } = createDashboardHarness(async () => ({
    ok: false,
    status: 403,
    json: async () => ({ message: "x".repeat(300) }),
  }));

  await assert.rejects(
    context.github("rulesets?per_page=100&includes_parents=true"),
    error => error.message === `GitHub API 403 for rulesets?per_page=100&includes_parents=true: ${"x".repeat(240)}`,
  );
});


test("surfaces GitHub HTTP failures with status and request path", async () => {
  const { context } = createDashboardHarness(async () => ({
    ok: false,
    status: 403,
    json: async () => ({ message: "rate limit exceeded" }),
  }));

  await assert.rejects(
    context.github("rulesets?per_page=100&includes_parents=true"),
    /GitHub API 403 for rulesets\?per_page=100/,
  );
});


test("reports malformed workflow-run payloads as unavailable instead of empty", async () => {
  const payloads = {
    "commits?per_page=5": [],
    "actions/runs?per_page=8": { workflow_runs: {} },
    "actions/workflows/backend-ci.yml/runs?branch=main&per_page=1": { workflow_runs: {} },
    "pulls?state=open&per_page=10": [],
    "": { default_branch: "main" },
    "branches/main": { protected: false },
    "rulesets?per_page=100&includes_parents=true": [],
  };
  const fetchImpl = async url => {
    const requestPath = url.replace("https://api.github.com/repos/shivugitec-source/project-axiom/", "");
    assert.ok(Object.prototype.hasOwnProperty.call(payloads, requestPath), `unexpected GitHub request: ${url}`);
    return { ok: true, json: async () => payloads[requestPath] };
  };
  const { context, elements } = createDashboardHarness(fetchImpl);
  await new Promise(resolve => setImmediate(resolve));
  await new Promise(resolve => setImmediate(resolve));

  assert.equal(elements.get("ci-status").textContent, "Unavailable");
  assert.equal(
    elements.get("ci-detail").textContent,
    "GitHub returned an unexpected workflow response.",
  );
  assert.equal(
    elements.get("workflow-list").textContent,
    "GitHub returned an unexpected workflow response.",
  );
});


test("preserves legitimate empty workflow-run arrays as empty results", async () => {
  const payloads = {
    "commits?per_page=5": [],
    "actions/runs?per_page=8": { workflow_runs: [] },
    "actions/workflows/backend-ci.yml/runs?branch=main&per_page=1": { workflow_runs: [] },
    "pulls?state=open&per_page=10": [],
    "": { default_branch: "main" },
    "branches/main": { protected: false },
    "rulesets?per_page=100&includes_parents=true": [],
  };
  const fetchImpl = async url => {
    const requestPath = url.replace("https://api.github.com/repos/shivugitec-source/project-axiom/", "");
    assert.ok(Object.prototype.hasOwnProperty.call(payloads, requestPath), `unexpected GitHub request: ${url}`);
    return { ok: true, json: async () => payloads[requestPath] };
  };
  const { elements } = createDashboardHarness(fetchImpl);
  await new Promise(resolve => setImmediate(resolve));
  await new Promise(resolve => setImmediate(resolve));

  assert.equal(elements.get("ci-status").textContent, "No Backend CI runs");
  assert.equal(elements.get("ci-detail").textContent, "No Backend CI runs found");
  assert.equal(elements.get("workflow-list").innerHTML, '<p class="section-copy">No workflow runs available.</p>');
});


test("accepts only canonical HTTPS GitHub HTML URLs for rendered links", () => {
  const { context } = createDashboardHarness();
  assert.equal(context.isGitHubHtmlUrl("https://github.com/owner/repo/pull/1"), true);
  for (const value of [
    "javascript:alert(1)",
    "http://github.com/owner/repo",
    "https://github.com.evil.test/owner/repo",
    "https://github.com@evil.test/owner/repo",
    "https://github.com\\\\@evil.test/owner/repo",
    "//github.com/owner/repo",
    { toString: () => "https://github.com/owner/repo" },
  ]) {
    assert.equal(context.isGitHubHtmlUrl(value), false, String(value));
  }
  assert.equal(context.isCommitRecord({ sha: "abc1234", commit: {}, html_url: "javascript:alert(1)" }), false);
  assert.equal(context.isWorkflowRunRecord({
    name: "Backend CI", status: "completed", head_branch: "main", head_sha: "abc1234",
    run_number: 1, html_url: "https://github.com.evil.test/run",
  }), false);
  assert.equal(context.isPullRequestRecord({
    number: 1, title: "PR", html_url: "http://github.com/owner/repo/pull/1",
  }), false);
});

test("reports null and malformed members inside repository collections as unavailable", async () => {
  const basePayloads = {
    "commits?per_page=5": [],
    "actions/runs?per_page=8": { workflow_runs: [] },
    "actions/workflows/backend-ci.yml/runs?branch=main&per_page=1": { workflow_runs: [] },
    "pulls?state=open&per_page=10": [],
    "": { default_branch: "main" },
    "branches/main": { protected: false },
    "rulesets?per_page=100&includes_parents=true": [],
  };
  const cases = [
    ["commits?per_page=5", [null]],
    ["commits?per_page=5", [{ sha: 42, commit: {} }]],
    ["actions/runs?per_page=8", { workflow_runs: [null] }],
    ["actions/workflows/backend-ci.yml/runs?branch=main&per_page=1", { workflow_runs: [{}] }],
    ["pulls?state=open&per_page=10", [null]],
    ["pulls?state=open&per_page=10", [{ number: "1", title: "PR", html_url: "https://example.test" }]],
  ];
  for (const [requestPath, malformed] of cases) {
    const payloads = { ...basePayloads, [requestPath]: malformed };
    const fetchImpl = async url => {
      const path = url.replace("https://api.github.com/repos/shivugitec-source/project-axiom/", "");
      assert.ok(Object.prototype.hasOwnProperty.call(payloads, path), `unexpected GitHub request: ${url}`);
      return { ok: true, json: async () => payloads[path] };
    };
    const { elements } = createDashboardHarness(fetchImpl);
    await new Promise(resolve => setImmediate(resolve));
    await new Promise(resolve => setImmediate(resolve));
    if (requestPath.startsWith("commits?")) {
      assert.equal(elements.get("main-sha").textContent, "Unavailable");
      assert.equal(elements.get("commit-list").textContent, "GitHub returned an unexpected commit response.");
    } else if (requestPath.startsWith("actions/")) {
      assert.equal(
        elements.get(requestPath.includes("backend-ci.yml") ? "ci-status" : "workflow-list").textContent,
        requestPath.includes("backend-ci.yml") ? "Unavailable" : "GitHub returned an unexpected workflow response.",
      );
      if (requestPath.includes("backend-ci.yml")) {
        assert.equal(elements.get("ci-detail").textContent, "GitHub returned an unexpected workflow response.");
      } else {
        assert.equal(elements.get("ci-status").textContent, "No Backend CI runs");
        assert.equal(elements.get("workflow-list").textContent, "GitHub returned an unexpected workflow response.");
      }
    } else {
      assert.equal(elements.get("open-pr-count").textContent, "Unavailable");
      assert.equal(elements.get("pr-list").textContent, "GitHub returned an unexpected pull request response.");
    }
  }
});


test("rejects null and malformed members inside repository collections", async () => {
  const basePayloads = {
    "commits?per_page=5": [],
    "actions/runs?per_page=8": { workflow_runs: [] },
    "actions/workflows/backend-ci.yml/runs?branch=main&per_page=1": { workflow_runs: [] },
    "pulls?state=open&per_page=10": [],
    "": { default_branch: "main" },
    "branches/main": { protected: false },
    "rulesets?per_page=100&includes_parents=true": [],
  };
  const cases = [
    ["commits?per_page=5", [null]],
    ["commits?per_page=5", [{ sha: 42, commit: {}, html_url: "https://github.com/o/r/commit/x" }]],
    ["actions/runs?per_page=8", { workflow_runs: [null] }],
    ["actions/workflows/backend-ci.yml/runs?branch=main&per_page=1", { workflow_runs: [{}] }],
    ["pulls?state=open&per_page=10", [null]],
    ["pulls?state=open&per_page=10", [{ number: "1", title: "PR", html_url: "https://github.com/o/r/pull/1" }]],
  ];
  for (const [requestPath, malformed] of cases) {
    const payloads = { ...basePayloads, [requestPath]: malformed };
    const fetchImpl = async url => {
      const path = url.replace("https://api.github.com/repos/shivugitec-source/project-axiom/", "");
      assert.ok(Object.prototype.hasOwnProperty.call(payloads, path), `unexpected GitHub request: ${url}`);
      return { ok: true, json: async () => payloads[path] };
    };
    const { elements } = createDashboardHarness(fetchImpl);
    await new Promise(resolve => setImmediate(resolve));
    await new Promise(resolve => setImmediate(resolve));
    if (requestPath.startsWith("commits?")) {
      assert.equal(elements.get("main-sha").textContent, "Unavailable");
      assert.equal(elements.get("commit-list").textContent, "GitHub returned an unexpected commit response.");
    } else if (requestPath.startsWith("actions/")) {
      assert.equal(
        elements.get(requestPath.includes("backend-ci.yml") ? "ci-status" : "workflow-list").textContent,
        requestPath.includes("backend-ci.yml") ? "Unavailable" : "GitHub returned an unexpected workflow response.",
      );
      if (requestPath.includes("backend-ci.yml")) {
        assert.equal(elements.get("ci-detail").textContent, "GitHub returned an unexpected workflow response.");
      } else {
        assert.equal(elements.get("ci-status").textContent, "No Backend CI runs");
        assert.equal(elements.get("workflow-list").textContent, "GitHub returned an unexpected workflow response.");
      }
    } else {
      assert.equal(elements.get("open-pr-count").textContent, "Unavailable");
      assert.equal(elements.get("pr-list").textContent, "GitHub returned an unexpected pull request response.");
    }
  }
});

test("reports malformed commit and pull-request collections as unavailable", async () => {
  const basePayloads = {
    "commits?per_page=5": [],
    "actions/runs?per_page=8": { workflow_runs: [] },
    "actions/workflows/backend-ci.yml/runs?branch=main&per_page=1": { workflow_runs: [] },
    "pulls?state=open&per_page=10": [],
    "": { default_branch: "main" },
    "branches/main": { protected: false },
    "rulesets?per_page=100&includes_parents=true": [],
  };
  for (const [requestPath, malformed] of [
    ["commits?per_page=5", { commits: {} }],
    ["pulls?state=open&per_page=10", { pulls: {} }],
  ]) {
    const payloads = { ...basePayloads, [requestPath]: malformed };
    const fetchImpl = async url => {
      const requestPath = url.replace("https://api.github.com/repos/shivugitec-source/project-axiom/", "");
      assert.ok(Object.prototype.hasOwnProperty.call(payloads, requestPath), `unexpected GitHub request: ${url}`);
      return { ok: true, json: async () => payloads[requestPath] };
    };
    const { elements } = createDashboardHarness(fetchImpl);
    await new Promise(resolve => setImmediate(resolve));
    await new Promise(resolve => setImmediate(resolve));
    if (requestPath.startsWith("commits?")) {
      assert.equal(elements.get("main-sha").textContent, "Unavailable");
      assert.equal(elements.get("commit-list").textContent, "GitHub returned an unexpected commit response.");
    } else {
      assert.equal(elements.get("open-pr-count").textContent, "Unavailable");
      assert.equal(elements.get("pr-list").textContent, "GitHub returned an unexpected pull request response.");
      assert.equal(elements.get("workstream-list").textContent, "GitHub returned an unexpected pull request response.");
    }
  }
});


test("reports malformed repository and main-branch metadata as unavailable", async () => {
  const basePayloads = {
    "commits?per_page=5": [],
    "actions/runs?per_page=8": { workflow_runs: [] },
    "actions/workflows/backend-ci.yml/runs?branch=main&per_page=1": { workflow_runs: [] },
    "pulls?state=open&per_page=10": [],
    "": { default_branch: "main" },
    "branches/main": { protected: false },
    "rulesets?per_page=100&includes_parents=true": [],
  };
  for (const [requestPath, malformed] of [
    ["", null],
    ["", []],
    ["commits?per_page=5", null],
    ["commits?per_page=5", {}],
    ["branches/main", null],
    ["branches/main", { protected: "false" }],
    ["branches/main", { protected: false, protection: [] }],
  ]) {
    const payloads = { ...basePayloads, [requestPath]: malformed };
    const fetchImpl = async url => {
      const path = url.replace("https://api.github.com/repos/shivugitec-source/project-axiom/", "");
      assert.ok(Object.prototype.hasOwnProperty.call(payloads, path), `unexpected GitHub request: ${url}`);
      return { ok: true, json: async () => payloads[path] };
    };
    const { elements } = createDashboardHarness(fetchImpl);
    await new Promise(resolve => setImmediate(resolve));
    await new Promise(resolve => setImmediate(resolve));
    if (requestPath === "") {
      assert.equal(elements.get("main-sha").textContent, "Unavailable");
      assert.equal(elements.get("main-updated").textContent, "GitHub returned an unexpected repository response.");
    } else if (requestPath.startsWith("commits?")) {
      assert.equal(elements.get("main-sha").textContent, "Unavailable");
      assert.equal(elements.get("commit-list").textContent, "GitHub returned an unexpected commit response.");
    } else {
      assert.equal(elements.get("branch-protection-status").textContent, "Unavailable");
      assert.equal(elements.get("branch-protection-detail").textContent, "GitHub returned an unexpected branch-protection response.");
      assert.equal(elements.get("branch-protection-status").className, "protection-state");
    }
  }
});


test("reports malformed nested required status-check metadata as unavailable", async () => {
  const basePayloads = {
    "commits?per_page=5": [],
    "actions/runs?per_page=8": { workflow_runs: [] },
    "actions/workflows/backend-ci.yml/runs?branch=main&per_page=1": { workflow_runs: [] },
    "pulls?state=open&per_page=10": [],
    "": { default_branch: "main" },
    "branches/main": { protected: true, protection: { required_status_checks: { contexts: [] } } },
    "rulesets?per_page=100&includes_parents=true": [],
  };
  const malformed = [
    { required_status_checks: [] },
    { required_status_checks: { contexts: {} } },
    { required_status_checks: { checks: {} } },
    { required_status_checks: { checks: [null] } },
    { required_status_checks: { checks: [{ context: 42 }] } },
  ];
  for (const protection of malformed) {
    const payloads = {
      ...basePayloads,
      "branches/main": { protected: true, protection },
    };
    const fetchImpl = async url => {
      const requestPath = url.replace("https://api.github.com/repos/shivugitec-source/project-axiom/", "");
      assert.ok(Object.prototype.hasOwnProperty.call(payloads, requestPath), `unexpected GitHub request: ${url}`);
      return { ok: true, json: async () => payloads[requestPath] };
    };
    const { elements } = createDashboardHarness(fetchImpl);
    await new Promise(resolve => setImmediate(resolve));
    await new Promise(resolve => setImmediate(resolve));
    assert.equal(elements.get("branch-protection-status").textContent, "Unavailable");
    assert.equal(elements.get("branch-protection-detail").textContent, "GitHub returned an unexpected branch-protection response.");
  }
});

test("renders valid required status-check contexts and checks", async () => {
  for (const required_status_checks of [
    { contexts: ["Backend CI"] },
    { checks: [{ context: "Backend CI" }] },
  ]) {
    const payloads = {
      "commits?per_page=5": [],
      "actions/runs?per_page=8": { workflow_runs: [] },
      "actions/workflows/backend-ci.yml/runs?branch=main&per_page=1": { workflow_runs: [] },
      "pulls?state=open&per_page=10": [],
      "": { default_branch: "main" },
      "branches/main": { protected: true, protection: { required_status_checks } },
      "rulesets?per_page=100&includes_parents=true": [],
    };
    const fetchImpl = async url => {
      const requestPath = url.replace("https://api.github.com/repos/shivugitec-source/project-axiom/", "");
      assert.ok(Object.prototype.hasOwnProperty.call(payloads, requestPath), `unexpected GitHub request: ${url}`);
      return { ok: true, json: async () => payloads[requestPath] };
    };
    const { elements } = createDashboardHarness(fetchImpl);
    await new Promise(resolve => setImmediate(resolve));
    await new Promise(resolve => setImmediate(resolve));
    assert.equal(elements.get("branch-protection-status").textContent, "Classic protection enabled");
    assert.equal(elements.get("branch-protection-detail").textContent, "Required checks: Backend CI");
  }
});


test("accepts Backend CI as current-main evidence only when its exact head SHA matches main", () => {
  const { context } = createDashboardHarness();
  const currentSha = "524d0a54ab0249d38d3f964b7ded4a9769031beb";
  const validRun = {
    name: "Backend CI",
    status: "completed",
    head_branch: "main",
    head_sha: currentSha,
    run_number: 921,
    html_url: "https://github.com/shivugitec-source/project-axiom/actions/runs/47420716195",
  };

  assert.equal(context.isCurrentMainBackendRun(validRun, currentSha), true);
  assert.equal(context.isCurrentMainBackendRun({ ...validRun, head_sha: "05a3da910ec834fb0c52d6433dc0f0a8096cf5af" }, currentSha), false);
  assert.equal(context.isCurrentMainBackendRun({ ...validRun, head_branch: "feature/test" }, currentSha), false);
  assert.equal(context.isCurrentMainBackendRun(validRun, null), false);
  assert.equal(context.isCurrentMainBackendRun({ ...validRun, head_sha: "not-a-sha" }, currentSha), false);
});


test("feature inventory identifies the bounded sugar delivery history capability", () => {
  const { elements } = createDashboardHarness();
  const inventory = elements.get("feature-table").innerHTML;
  assert.match(inventory, /bounded, mill-scoped history pages/);
  assert.match(inventory, /default 50, maximum 100/);
  assert.match(elements.get("roadmap-list").innerHTML, /bounded delivery-history pagination/);
});

test("requests inherited repository rulesets so visible inventory includes parent rulesets", () => {
  const source = appSource;
  assert.match(source, /rulesets\?per_page=100&includes_parents=true/);
});


test("reports classic protection as disabled without inferring effective ruleset enforcement", async () => {
  const payloads = {
    "commits?per_page=5": [],
    "actions/runs?per_page=8": { workflow_runs: [] },
    "actions/workflows/backend-ci.yml/runs?branch=main&per_page=1": { workflow_runs: [] },
    "pulls?state=open&per_page=10": [],
    "": { default_branch: "main" },
    "branches/main": {
      protected: false,
      protection: { enabled: false, required_status_checks: { enforcement_level: "off", contexts: [], checks: [] } },
    },
    "rulesets?per_page=100&includes_parents=true": [{
      name: "Example visible ruleset",
      target: "branch",
      enforcement: "active",
      rules: [{ type: "required_status_checks" }],
    }],
  };
  const fetchImpl = async url => {
    const requestPath = url.replace("https://api.github.com/repos/shivugitec-source/project-axiom/", "");
    assert.ok(Object.prototype.hasOwnProperty.call(payloads, requestPath), `unexpected GitHub request: ${url}`);
    return { ok: true, json: async () => payloads[requestPath] };
  };
  const { elements } = createDashboardHarness(fetchImpl);
  await new Promise(resolve => setImmediate(resolve));
  await new Promise(resolve => setImmediate(resolve));

  assert.equal(elements.get("branch-protection-status").textContent, "Classic protection disabled");
  assert.equal(elements.get("branch-protection-status").className, "protection-state warning");
  assert.match(elements.get("branch-protection-detail").textContent, /classic protection is disabled for main/i);
  assert.match(elements.get("branch-protection-detail").textContent, /does not infer effective enforcement/i);
  assert.equal(elements.get("ruleset-status").textContent, "1 visible ruleset(s)");
  assert.match(elements.get("ruleset-list").innerHTML, /Example visible ruleset/);
});
