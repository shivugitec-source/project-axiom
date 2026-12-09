const OWNER = "shivugitec-source";
const REPO = "project-axiom";
const API = `https://api.github.com/repos/${OWNER}/${REPO}`;
const $ = (id) => document.getElementById(id);
const esc = (value) => String(value ?? "").replace(/[&<>"']/g, c => ({"&":"&amp;","<":"&lt;",">":"&gt;",'"':"&quot;","'":"&#39;"}[c]));
const date = value => value ? new Date(value).toLocaleString(undefined,{dateStyle:"medium",timeStyle:"short"}) : "—";
const shortSha = value => value ? value.slice(0,7) : "—";
async function github(path){
  const response = await fetch(`${API}/${path}`,{headers:{Accept:"application/vnd.github+json"}});
  if(!response.ok) {
    let detail = "";
    try {
      const body = await response.json();
      if (typeof body?.message === "string") detail = body.message.slice(0, 240);
    } catch {}
    throw new Error(`GitHub API ${response.status} for ${path}${detail ? `: ${detail}` : ""}`);
  }
  return response.json();
}
const features = [
 ["Tenant and organization foundation","Implemented","Organization and tenant domain/API foundations are present.","backend/axiom-parent/axiom-api/src/main/java/io/projectaxiom/organization"],
 ["Party domain","Implemented","Party and contact-point controllers and domain components are present.","backend/axiom-parent/axiom-api/src/main/java/io/projectaxiom/party"],
 ["Identity and access security","Implemented","OIDC JWT conversion, tenant context and permission authorization code plus tests.","backend/axiom-parent/axiom-bootstrap/src/main/java/io/projectaxiom/bootstrap/security"],
 ["Database isolation and migration controls","Implemented","Dedicated migrator and migration/role validation are part of the backend foundation.","backend"],
 ["Sugarcane weighment calculation","Implemented","Exact-precision gross, tare and net weighment value object with boundary tests.","backend/axiom-parent/axiom-business"],
 ["Tenant-scoped weighbridge master","Partial","Weighbridge records are persisted with same-tenant mill ownership and forced RLS. Hardware integration and calibration are not delivered.","backend/axiom-parent/axiom-business/src/main/java/io/projectaxiom/sugar"],
 ["Supplier-linked cane delivery record","Partial","Delivery weighments persist with same-tenant supplier and same-mill weighbridge constraints. Local-profile APIs include bounded, mill-scoped history pages (default 50, maximum 100); OIDC permission checks are tested and production profile exposure remains deferred.","backend/axiom-parent/axiom-business/src/main/java/io/projectaxiom/sugar"],
 ["Sugar mill operating lifecycle","Planned","Ticket numbering, duplicate prevention, delivery status, acceptance, quality, recovery and settlement require validated mill rules.","Roadmap"],
 ["Operations UI and mobile app","Planned","No production operator frontend or Android client is currently delivered.","Roadmap"],
 ["Production deployment and tenant onboarding","Planned","Production identity-provider setup, tenant provisioning and production runtime deployment remain future work.","Roadmap"]
];
const capabilities = [
 ["Multi-tenant foundation","Organization and tenant boundary code"],
 ["Party management","Party and contact-point API foundations"],
 ["Identity & access","OIDC/JWT and tenant permission checks"],
 ["Database safeguards","Tenant isolation and restricted migration/runtime roles"],
 ["Schema evolution","Dedicated Flyway migration artifact"],
 ["Sugar domain starter","Exact-precision weighment, tenant-scoped weighbridge, persisted cane delivery and bounded history API"]
];
const modules = [
 ["COMMON","axiom-common","Shared primitives and cross-cutting types."],
 ["CORE","axiom-core","Platform domain foundation and reusable core models."],
 ["BUSINESS","axiom-business","Reusable business capabilities and domain modules."],
 ["API","axiom-api","HTTP/API adapters and resource controllers."],
 ["BOOTSTRAP","axiom-bootstrap","Application assembly, runtime security and startup."],
 ["MIGRATOR","axiom-migrator","Isolated schema migration execution."]
];
const roadmap = [
 ["01 · COMPLETE","Platform foundation","Modular backend, tenant/RLS and OIDC foundations, migration controls and repeatable Backend CI checks."],
 ["02 · COMPLETE","Cane delivery persistence","Weighbridge master, exact-precision persisted weighments, same-tenant/same-mill references, forced RLS and bounded delivery-history pagination; PRs #75 and #148 merged."],
 ["03 · COMPLETE","OIDC permission validation","Read/manage permissions and tenant-context denial paths covered by PostgreSQL-backed HTTP integration tests; PR #76 merged. Controllers remain local-profile-only."],
 ["04 · NEXT","Mill delivery lifecycle requirements","Define ticket identity, duplicate handling, delivery states, audit events and acceptance boundaries with mill operators before adding business rules."],
 ["05 · LATER","Production APIs and operator experience","Enable production profile only after tenant administration, identity-provider onboarding, authorization and operator UI are validated."]
];
function renderStatic(){
  $("capability-list").innerHTML = capabilities.map(([name,detail])=>`<div class="capability"><b>${esc(name)}</b><small>${esc(detail)}</small></div>`).join("");
  $("module-grid").innerHTML = modules.map(([code,name,detail])=>`<article class="module-card"><span class="module-code">${esc(code)}</span><h3>${esc(name)}</h3><p>${esc(detail)}</p></article>`).join("");
  $("feature-table").innerHTML = '<div class="feature-row header"><div>CAPABILITY</div><div>STATUS</div><div>EVIDENCE / SCOPE</div></div>' + features.map(([name,status,detail,evidence])=>`<div class="feature-row"><div class="feature-name">${esc(name)}</div><div><span class="pill ${status==="Implemented"?"green":status==="Partial"?"amber":"gray"}">${esc(status)}</span></div><div class="feature-evidence">${esc(detail)} ${evidence.startsWith("backend/")?`<a class="text-link" href="https://github.com/${OWNER}/${REPO}/tree/main/${evidence}" target="_blank" rel="noreferrer">Evidence ↗</a>`:""}</div></div>`).join("");
  $("roadmap-list").innerHTML = roadmap.map(([phase,title,detail])=>`<article class="roadmap-item"><div class="roadmap-phase">${esc(phase)}</div><div><h3>${esc(title)}</h3><p>${esc(detail)}</p></div></article>`).join("");
}
function statusClass(run){if(run.conclusion==="success")return "success";if(run.conclusion==="failure"||run.conclusion==="cancelled")return "failure";return "pending";}
function runLabel(run){return run.conclusion || run.status || "unknown";}
function latestBackendRun(runs){
  return runs.find(run => run.name === "Backend CI") || null;
}
function isCurrentMainBackendRun(run, mainSha) {
  return typeof mainSha === "string" && /^[0-9a-f]{40}$/i.test(mainSha)
    && isWorkflowRunRecord(run) && run.head_branch === "main" && run.head_sha === mainSha;
}
function isRecord(value) {
  return value !== null && typeof value === "object" && !Array.isArray(value);
}
function isGitHubHtmlUrl(value) {
  return typeof value === "string" && value.startsWith("https://github.com/")
    && !/[\s\\\\]/.test(value);
}
function isCommitRecord(value) {
  return isRecord(value) && typeof value.sha === "string"
    && isRecord(value.commit) && isGitHubHtmlUrl(value.html_url);
}
function isWorkflowRunRecord(value) {
  return isRecord(value) && typeof value.name === "string"
    && typeof value.status === "string" && typeof value.head_branch === "string"
    && typeof value.head_sha === "string" && Number.isInteger(value.run_number)
    && isGitHubHtmlUrl(value.html_url);
}
function isPullRequestRecord(value) {
  return isRecord(value) && Number.isInteger(value.number)
    && typeof value.title === "string" && isGitHubHtmlUrl(value.html_url);
}
function renderRulesetInventory(result) {
  const status = $("ruleset-status");
  const list = $("ruleset-list");
  if (result.status !== "fulfilled") {
    status.textContent = "Unavailable";
    list.textContent = result.reason?.message || "GitHub ruleset inventory could not be loaded.";
    return;
  }
  if (!Array.isArray(result.value)) {
    status.textContent = "Unavailable";
    list.textContent = "GitHub returned an unexpected ruleset response.";
    return;
  }
  const rulesets = result.value;
  const validRulesets = rulesets.every(rule =>
    rule !== null && typeof rule === "object" && !Array.isArray(rule)
    && ["name", "target", "enforcement"].every(field =>
      rule[field] == null || typeof rule[field] === "string")
    && (rule.rules == null || Array.isArray(rule.rules)));
  if (!validRulesets) {
    status.textContent = "Unavailable";
    list.textContent = "GitHub returned an unexpected ruleset response.";
    return;
  }
  status.textContent = `${rulesets.length} visible ruleset(s)`;
  list.innerHTML = rulesets.length
    ? rulesets.map(rule => `<div class="activity-item"><b>${esc(rule.name || "Unnamed ruleset")}</b><div class="activity-meta"><span>Target: ${esc(rule.target || "unspecified")}</span><span>Enforcement: ${esc(rule.enforcement || "unspecified")}</span><span>${esc(rule.rules?.length ?? 0)} rule(s)</span></div></div>`).join("")
    : '<p class="section-copy">The public API returned no repository rulesets.</p>';
}
let refreshInFlight = false;
async function refresh(){
  if (refreshInFlight) return;
  refreshInFlight = true;
  $("refresh").disabled=true;$("refresh").textContent="↻ Loading…";
  try {
    const results = await Promise.allSettled([
    github("commits?per_page=5"),
    github("actions/runs?per_page=8"),
    github("actions/workflows/backend-ci.yml/runs?branch=main&per_page=1"),
    github("pulls?state=open&per_page=10"),
    github(""),
    github("branches/main"),
    github("rulesets?per_page=100&includes_parents=true")
  ]);
  const [commits,runs,backendRuns,pulls,repo,mainBranch,rulesets] = results;
  const repositoryMetadataValid = repo.status==="fulfilled"
    && repo.value !== null && typeof repo.value === "object" && !Array.isArray(repo.value)
    && (repo.value.default_branch == null || typeof repo.value.default_branch === "string");
  let currentMainSha = null;
  if(repositoryMetadataValid){
    const branch=repo.value.default_branch||"main";
    const latestMainCommit=commits.status==="fulfilled" && Array.isArray(commits.value)
      && commits.value.every(isCommitRecord)
      ? commits.value[0]
      : null;
    currentMainSha = latestMainCommit?.sha || null;
    $("main-sha").textContent=shortSha(latestMainCommit?.sha);
    const mainCommitDate=latestMainCommit?.commit?.committer?.date||latestMainCommit?.commit?.author?.date;
    $("main-updated").textContent=`Default branch: ${branch} · ${mainCommitDate?date(mainCommitDate):"commit date unavailable"}`;
  } else {
    $("main-sha").textContent="Unavailable";
    $("main-updated").textContent=repo.status==="rejected"
      ? repo.reason.message
      : "GitHub returned an unexpected repository response.";
  }
  const branchProtection = mainBranch.status === "fulfilled"
    && mainBranch.value !== null && typeof mainBranch.value === "object" && !Array.isArray(mainBranch.value)
    ? mainBranch.value.protection
    : null;
  const requiredChecks = branchProtection?.required_status_checks;
  const requiredContextsValid = requiredChecks == null
    || (requiredChecks !== null && typeof requiredChecks === "object" && !Array.isArray(requiredChecks)
      && (requiredChecks.contexts == null || Array.isArray(requiredChecks.contexts))
      && (requiredChecks.checks == null || (Array.isArray(requiredChecks.checks)
        && requiredChecks.checks.every(check => check !== null && typeof check === "object"
          && !Array.isArray(check) && (check.context == null || typeof check.context === "string")))));
  const branchMetadataValid = mainBranch.status==="fulfilled"
    && mainBranch.value !== null && typeof mainBranch.value === "object" && !Array.isArray(mainBranch.value)
    && typeof mainBranch.value.protected === "boolean"
    && (branchProtection == null
      || (typeof branchProtection === "object" && !Array.isArray(branchProtection)))
    && requiredContextsValid;
  if(branchMetadataValid) {
    const branch = mainBranch.value;
    const required = branch.protection?.required_status_checks;
    const contexts = required?.contexts ?? required?.checks?.map(check => check.context) ?? [];
    $("branch-protection-status").textContent = branch.protected ? "Classic protection enabled" : "Classic protection disabled";
    $("branch-protection-detail").textContent = branch.protected
      ? (contexts.length
          ? `Required checks: ${contexts.join(", ")}`
          : "Classic branch protection is enabled; required status checks were not reported. Ruleset inventory is shown separately.")
      : "GitHub confirms classic protection is disabled for main. Visible rulesets are listed separately; this dashboard does not infer effective enforcement from inventory visibility.";
    $("branch-protection-status").className = branch.protected ? "protection-state good" : "protection-state warning";
  } else {
    $("branch-protection-status").textContent = "Unavailable";
    $("branch-protection-detail").textContent = mainBranch.status==="rejected"
      ? mainBranch.reason.message
      : "GitHub returned an unexpected branch-protection response.";
    $("branch-protection-status").className = "protection-state";
  }
  renderRulesetInventory(rulesets);
  const workflowRuns = result => {
    if (result.status !== "fulfilled" || !Array.isArray(result.value?.workflow_runs)) return null;
    return result.value.workflow_runs.every(isWorkflowRunRecord) ? result.value.workflow_runs : null;
  };
  const list = workflowRuns(runs);
  const backendList = workflowRuns(backendRuns);
  const latest = backendList ? latestBackendRun(backendList) : null;
  const latestMatchesMain = latest && isCurrentMainBackendRun(latest, currentMainSha);
  $("ci-status").textContent = backendList
    ? (latest ? (latestMatchesMain ? runLabel(latest) : "Stale CI") : "No Backend CI runs")
    : "Unavailable";
  $("ci-detail").textContent = backendList
    ? (latest
        ? (latestMatchesMain
            ? `${latest.name} · #${latest.run_number} · ${latest.head_branch} · ${shortSha(latest.head_sha)} · ${date(latest.updated_at)}`
            : `${latest.name} #${latest.run_number} is for ${shortSha(latest.head_sha)}; current main is ${shortSha(currentMainSha)}. Status is not current-main evidence.`)
        : "No Backend CI runs found")
    : (backendRuns.status === "rejected"
        ? backendRuns.reason.message
        : "GitHub returned an unexpected workflow response.");
  if (list) {
    $("workflow-list").innerHTML = list.length ? list.map(run=>`<div class="activity-item"><a href="${esc(run.html_url)}" target="_blank" rel="noreferrer">${esc(run.name)} · #${esc(run.run_number)} ↗</a><div class="activity-meta"><span><i class="status-dot ${statusClass(run)}"></i>${esc(runLabel(run))}</span><span>${esc(run.head_branch)}</span><span>${esc(shortSha(run.head_sha))}</span><span>${esc(date(run.updated_at))}</span></div></div>`).join(""):'<p class="section-copy">No workflow runs available.</p>';
  } else {
    $("workflow-list").textContent = runs.status === "rejected"
      ? "Could not load workflow data."
      : "GitHub returned an unexpected workflow response.";
  }
  if(pulls.status==="fulfilled" && Array.isArray(pulls.value) && pulls.value.every(isPullRequestRecord)){
    const list=pulls.value;$("open-pr-count").textContent=list.length;
    $("pr-list").innerHTML=list.length?list.map(pr=>`<div class="activity-item"><a href="${esc(pr.html_url)}" target="_blank" rel="noreferrer">#${esc(pr.number)} · ${esc(pr.title)} ↗</a><div class="activity-meta"><span>${esc(pr.user?.login||"unknown")}</span><span>Updated ${esc(date(pr.updated_at))}</span></div></div>`).join(""):'<p class="section-copy">No open pull requests.</p>';
    // Control Center prefixes take precedence for cross-domain branches such as feature/control-center-sugar-delivery-status.
    const classify = branch => branch.startsWith("engineering/ci-") || branch.includes("ci-event") ? "CI reliability" : branch.includes("control-center") ? "Control Center" : branch.includes("sugar") ? "Sugar industry" : "Platform foundation";
    const grouped = new Map();
    for (const pr of list) {
      const lane = classify(pr.head?.ref || "");
      if (!grouped.has(lane)) grouped.set(lane, []);
      grouped.get(lane).push(pr);
    }
    $("workstream-list").innerHTML = grouped.size ? [...grouped.entries()].map(([lane,items])=>`<div class="activity-item"><b>${esc(lane)}</b><div class="activity-meta">${items.map(pr=>`<a href="${esc(pr.html_url)}" target="_blank" rel="noreferrer">PR #${esc(pr.number)} · ${esc(pr.title)} ↗</a>`).join(" · ")}</div></div>`).join("") : '<p class="section-copy">No open workstream PRs. Independent branches are not counted as active review work until a PR is opened.</p>';
  }else{
    $("open-pr-count").textContent="Unavailable";
    const message=pulls.status==="rejected" ? "Could not load pull requests." : "GitHub returned an unexpected pull request response.";
    $("pr-list").textContent=message;
    $("workstream-list").textContent=message;
  }
  if(commits.status==="fulfilled" && Array.isArray(commits.value) && commits.value.every(isCommitRecord)){
    const list=commits.value;
    $("commit-list").innerHTML=list.map(commit=>`<div class="activity-item"><a href="${esc(commit.html_url)}" target="_blank" rel="noreferrer">${esc(commit.commit?.message?.split("\n")[0]||"Commit")} ↗</a><div class="activity-meta"><span>${esc(shortSha(commit.sha))}</span><span>${esc(date(commit.commit?.author?.date))}</span></div></div>`).join("");
    if(list[0]) $("main-sha").textContent=shortSha(list[0].sha);
  }else{
    $("main-sha").textContent="Unavailable";
    $("commit-list").textContent=commits.status==="rejected"
      ? "Could not load commits."
      : "GitHub returned an unexpected commit response.";
  }
  const now=new Date().toLocaleString();$("last-refresh").textContent=`Updated ${now}`;$("footer-time").textContent=now;
  } finally {
    refreshInFlight = false;
    $("refresh").disabled=false;
    $("refresh").innerHTML="↻ <span>Refresh data</span>";
  }
}
document.querySelectorAll(".nav-link").forEach(link=>link.addEventListener("click",event=>{
  event.preventDefault();const view=link.dataset.view;
  document.querySelectorAll(".nav-link").forEach(item=>item.classList.toggle("active",item===link));
  document.querySelectorAll(".view").forEach(section=>section.classList.toggle("active",section.id===`view-${view}`));
  const titles={overview:"Project overview",architecture:"Architecture explorer",features:"Feature tracker",delivery:"Engineering delivery",roadmap:"Project roadmap"};
  $("page-title").textContent=titles[view]||"Project overview";history.replaceState(null,"",`#${view}`);
}));
$("refresh").addEventListener("click",refresh);
renderStatic();refresh();

// Seven public API reads per refresh; 15 minutes keeps automatic polling at 28 requests/hour.
setInterval(refresh, 900000);
