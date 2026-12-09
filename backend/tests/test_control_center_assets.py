from html.parser import HTMLParser
from pathlib import Path
import re
import unittest


ROOT = Path(__file__).resolve().parents[2]
SITE = ROOT / "control-center"
INDEX = SITE / "index.html"
SCRIPT = SITE / "app.js"
STYLES = SITE / "styles.css"
WORKFLOW = ROOT / ".github" / "workflows" / "backend-ci.yml"


class DashboardMarkupParser(HTMLParser):
    def __init__(self):
        super().__init__()
        self.ids = set()
        self.views = set()
        self.sections = set()
        self.assets = set()
        self.external_blank_links = []

    def handle_starttag(self, tag, attrs):
        values = dict(attrs)
        element_id = values.get("id")
        if element_id:
            self.ids.add(element_id)
            if tag == "section" and element_id.startswith("view-"):
                self.sections.add(element_id.removeprefix("view-"))
        if "data-view" in values:
            self.views.add(values["data-view"])
        if tag == "link" and values.get("rel") == "stylesheet":
            self.assets.add(values.get("href"))
        if tag == "script" and values.get("src"):
            self.assets.add(values["src"])
        href = values.get("href", "")
        if href.startswith("https://") and values.get("target") == "_blank":
            self.external_blank_links.append(values)


class ControlCenterAssetTests(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.html = INDEX.read_text(encoding="utf-8")
        cls.javascript = SCRIPT.read_text(encoding="utf-8")
        cls.css = STYLES.read_text(encoding="utf-8")
        cls.parser = DashboardMarkupParser()
        cls.parser.feed(cls.html)

    def test_html_references_existing_local_assets(self):
        self.assertIn("./app.js", self.parser.assets)
        self.assertIn("./styles.css", self.parser.assets)
        self.assertTrue(SCRIPT.is_file())
        self.assertTrue(STYLES.is_file())

    def test_navigation_targets_existing_views(self):
        self.assertEqual(self.parser.views, self.parser.sections)

    def test_literal_javascript_dom_targets_exist_in_html(self):
        targets = set(re.findall(r'\$\("([^"]+)"\)', self.javascript))
        self.assertTrue(targets)
        self.assertFalse(targets - self.parser.ids, targets - self.parser.ids)

    def test_control_center_prefix_precedes_sugar_domain_classifier(self):
        classifier = self.javascript.split("const classify =", 1)[1].split(";", 1)[0]
        self.assertLess(
            classifier.index('branch.includes("control-center")'),
            classifier.index('branch.includes("sugar")'),
        )
        self.assertIn("feature/control-center-sugar-delivery-status", self.javascript)

    def test_latest_ci_metric_queries_backend_workflow_independently(self):
        self.assertIn('github("actions/workflows/backend-ci.yml/runs?branch=main&per_page=1")', self.javascript)
        self.assertIn('if (result.status !== "fulfilled" || !Array.isArray(result.value?.workflow_runs)) return null;', self.javascript)
        self.assertIn("Array.isArray(result.value?.workflow_runs)", self.javascript)
        self.assertIn("const backendList = workflowRuns(backendRuns)", self.javascript)
        self.assertIn("const list = workflowRuns(runs)", self.javascript)
        self.assertIn('backendRuns.status === "rejected"', self.javascript)
        self.assertIn('GitHub returned an unexpected workflow response.', self.javascript)
        self.assertIn("const latest = backendList ? latestBackendRun(backendList) : null;", self.javascript)
        self.assertIn('github("actions/runs?per_page=8")', self.javascript)
        self.assertIn("LATEST MAIN BACKEND CI", self.html)
        self.assertIn("shortSha(latest.head_sha)", self.javascript)

    def test_latest_ci_metric_is_scoped_to_main_not_pull_request_branches(self):
        self.assertIn("actions/workflows/backend-ci.yml/runs?branch=main&per_page=1", self.javascript)
        self.assertNotIn("actions/workflows/backend-ci.yml/runs?per_page=1", self.javascript)

    def test_delivery_view_exposes_live_main_branch_protection_state(self):
        self.assertIn('github("branches/main")', self.javascript)
        self.assertIn('id="branch-protection-status"', self.html)
        self.assertIn('id="branch-protection-detail"', self.html)
        self.assertIn('branch.protected ? "Classic protection enabled" : "Classic protection disabled"', self.javascript)
        self.assertIn("GitHub confirms classic protection is disabled for main.", self.javascript)
        self.assertIn("this dashboard does not infer effective enforcement", self.javascript)
        self.assertIn("GitHub confirms classic protection is disabled for main.", self.javascript)
        self.assertIn("this dashboard does not infer effective enforcement from inventory visibility.", self.javascript)
        self.assertIn("Ruleset inventory is shown separately.", self.javascript)
        self.assertIn("branch.protection?.required_status_checks", self.javascript)
        self.assertIn("required?.contexts ?? required?.checks?.map(check => check.context) ?? []", self.javascript)
        self.assertIn("const branchMetadataValid = mainBranch.status===\"fulfilled\"", self.javascript)
        self.assertIn("typeof mainBranch.value.protected === \"boolean\"", self.javascript)
        self.assertIn("const requiredChecks = branchProtection?.required_status_checks;", self.javascript)
        self.assertIn("requiredChecks.contexts == null || Array.isArray(requiredChecks.contexts)", self.javascript)
        self.assertIn("requiredChecks.checks.every(check =>", self.javascript)
        self.assertIn("&& requiredContextsValid;", self.javascript)
        self.assertIn("if(branchMetadataValid) {", self.javascript)
        self.assertIn(".protection-state.warning", self.css)

    def test_repository_collections_validate_each_member_before_rendering(self):
        self.assertIn("function isRecord(value)", self.javascript)
        self.assertIn("function isGitHubHtmlUrl(value)", self.javascript)
        self.assertIn("function isCommitRecord(value)", self.javascript)
        self.assertIn("typeof value.sha === \"string\"", self.javascript)
        self.assertIn("isGitHubHtmlUrl(value.html_url)", self.javascript)
        self.assertIn("function isWorkflowRunRecord(value)", self.javascript)
        self.assertIn("typeof value.head_sha === \"string\"", self.javascript)
        self.assertIn("function isPullRequestRecord(value)", self.javascript)
        self.assertIn("pulls.value.every(isPullRequestRecord)", self.javascript)
        self.assertIn("commits.value.every(isCommitRecord)", self.javascript)
        self.assertIn("result.value.workflow_runs.every(isWorkflowRunRecord)", self.javascript)

    def test_ruleset_renderer_runtime_tests_are_part_of_backend_ci(self):
        workflow = WORKFLOW.read_text(encoding="utf-8")
        self.assertIn("node --test control-center/tests/*.test.cjs", workflow)

    def test_ruleset_inventory_is_separate_from_branch_protection(self):
        self.assertIn('github("rulesets?per_page=100&includes_parents=true")', self.javascript)
        self.assertIn('id="ruleset-status"', self.html)
        self.assertIn('id="ruleset-list"', self.html)
        self.assertIn("function renderRulesetInventory(result)", self.javascript)
        self.assertIn('status.textContent = "Unavailable";', self.javascript)
        self.assertIn("Array.isArray(result.value)", self.javascript)
        self.assertIn("esc(rule.name ||", self.javascript)
        self.assertIn("esc(rule.target ||", self.javascript)
        self.assertIn("esc(rule.enforcement ||", self.javascript)
        self.assertIn("not proof of main-branch applicability", self.html)
        self.assertIn("This inventory does not evaluate which rulesets apply to main.", self.html)

    def test_ruleset_inventory_rejects_malformed_entries(self):
        self.assertIn("rulesets.every(rule =>", self.javascript)
        self.assertIn('rule !== null && typeof rule === "object" && !Array.isArray(rule)', self.javascript)
        self.assertIn('["name", "target", "enforcement"].every(field =>', self.javascript)
        self.assertIn("rule[field] == null || typeof rule[field] === \"string\"", self.javascript)
        self.assertIn("(rule.rules == null || Array.isArray(rule.rules))", self.javascript)
        self.assertIn('list.textContent = "GitHub returned an unexpected ruleset response.";', self.javascript)

    def test_external_links_open_safely(self):
        for link in self.parser.external_blank_links:
            rel = set(link.get("rel", "").split())
            self.assertIn("noreferrer", rel)
        self.assertIn('target="_blank" rel="noreferrer"', self.javascript)

    def test_github_data_is_escaped_before_html_interpolation(self):
        self.assertIn("const esc =", self.javascript)
        for field in (
            "run.html_url", "run.name", "run.head_branch",
            "pr.html_url", "pr.title", "commit.html_url",
        ):
            self.assertIn(f"esc({field})", self.javascript)
        self.assertIn('esc(rule.name || "Unnamed ruleset")', self.javascript)
        self.assertIn('esc(rule.target || "unspecified")', self.javascript)
        self.assertIn('esc(rule.enforcement || "unspecified")', self.javascript)
        # The dashboard intentionally displays a shortened commit SHA, but
        # still HTML-escapes that derived value before interpolation.
        self.assertIn("esc(shortSha(run.head_sha))", self.javascript)

    def test_dashboard_is_public_read_only_and_has_no_embedded_credentials(self):
        # The public endpoint is composed from fixed repository constants;
        # do not require a duplicated literal URL or add browser credentials.
        self.assertIn('const OWNER = "shivugitec-source";', self.javascript)
        self.assertIn('const REPO = "project-axiom";', self.javascript)
        self.assertIn(
            "const API = `https://api.github.com/repos/${OWNER}/${REPO}`;",
            self.javascript,
        )
        self.assertIn('fetch(`${API}/${path}`', self.javascript)
        self.assertNotRegex(self.javascript, r'\bAuthorization\s*:')
        self.assertNotRegex(self.javascript, r'gh[pousr]_[A-Za-z0-9]{20,}')
        self.assertNotRegex(self.javascript, r'\b(?:eval|Function)\s*\(')
        self.assertNotIn("document.write", self.javascript)

    def test_refresh_prevents_overlapping_github_api_requests(self):
        self.assertIn("let refreshInFlight = false;", self.javascript)
        self.assertIn("if (refreshInFlight) return;", self.javascript)
        self.assertIn("refreshInFlight = true;", self.javascript)
        self.assertIn("} finally {", self.javascript)
        self.assertIn("refreshInFlight = false;", self.javascript)

    def test_dashboard_polling_stays_within_public_unauthenticated_rate_budget(self):
        interval = re.search(r"setInterval\(refresh, (\d+)\);", self.javascript)
        self.assertIsNotNone(interval)
        calls_per_refresh = len(re.findall(r'\bgithub\("', self.javascript))
        self.assertEqual(7, calls_per_refresh)
        polls_per_hour = 3_600_000 // int(interval.group(1))
        self.assertLessEqual(calls_per_refresh * polls_per_hour, 60)

    def test_dashboard_refresh_timer_is_valid_source(self):
        self.assertIn("setInterval(refresh, 900000);", self.javascript)
        self.assertNotIn(r"\\nsetInterval", self.javascript)

    def test_stylesheet_has_mobile_layout_rules(self):
        self.assertIn("@media(max-width:720px)", self.css)


    def test_branch_protection_api_failure_is_reported_as_unavailable(self):
        # A failed GitHub branch API request must never be rendered as an
        # affirmative "Not protected" result; that state requires a response.
        self.assertIn("const branchMetadataValid = mainBranch.status===\"fulfilled\"", self.javascript)
        self.assertIn("if(branchMetadataValid) {", self.javascript)
        self.assertIn('$("branch-protection-status").textContent = "Unavailable";', self.javascript)
        self.assertIn("GitHub returned an unexpected branch-protection response.", self.javascript)
        self.assertIn("mainBranch.status===\"rejected\"", self.javascript)
        self.assertIn('branch.protected ? "Classic protection enabled" : "Classic protection disabled"', self.javascript)


if __name__ == "__main__":
    unittest.main()
