const assert = require("node:assert/strict");
const fs = require("node:fs");
const path = require("node:path");
const vm = require("node:vm");
const { test } = require("node:test");

const appSource = fs.readFileSync(path.join(__dirname, "..", "app.js"), "utf8");

function createDashboardHarness() {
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
    fetch: () => new Promise(() => {}),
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
