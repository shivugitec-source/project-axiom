#!/usr/bin/env python3
"""Safely classify failed GitHub Actions logs without executing untrusted code."""
import argparse
import json
import re
from pathlib import Path

RULES = (
    ("Dependency resolution", (r"could not resolve dependencies", r"could not transfer artifact")),
    ("Java compilation", (r"compilation failure", r"cannot find symbol", r"package .* does not exist")),
    ("Automated tests", (r"there are test failures", r"assertionfailederror", r"tests run:.*failures:")),
    ("Database / migration", (r"psqlexception", r"password authentication failed", r"connection refused", r"flyway")),
    ("JavaScript / frontend", (r"syntaxerror", r"err_assertion", r"node --check")),
    ("Runner / infrastructure", (r"no space left on device", r"runner.*timed out", r"service container.*unhealthy")),
)


def safe(value):
    value = re.sub(r"[\r\n\t]+", " ", str(value if value is not None else "unknown"))
    return value.replace("|", "\\|").replace("`", "'").replace("<", "&lt;").replace(">", "&gt;")[:240]


def extract_failed_steps(metadata):
    jobs = metadata.get("jobs", [])
    if isinstance(jobs, dict):
        jobs = jobs.get("nodes", [])
    result = []
    for job in jobs if isinstance(jobs, list) else []:
        if not isinstance(job, dict):
            continue
        for step in job.get("steps", []):
            if isinstance(step, dict) and str(step.get("conclusion", "")).lower() == "failure":
                result.append((safe(job.get("name")), safe(step.get("name"))))
    return result


def classify(log_text, failed):
    lowered = log_text.lower()
    matches = [label for label, patterns in RULES
               if any(re.search(pattern, lowered, re.I) for pattern in patterns)]
    if not matches and failed:
        names = " ".join(" ".join(pair) for pair in failed).lower()
        if any(word in names for word in ("maven", "java", "compile", "build")):
            matches.append("Build / compilation (failed-step name only)")
        elif any(word in names for word in ("test", "verify", "assert")):
            matches.append("Automated tests (failed-step name only)")
    return matches or ["Unclassified — human log inspection required"]


def report(metadata, log_text):
    failed = extract_failed_steps(metadata)
    lines = [
        "## Axiom CI failure triage (GitHub-hosted runner)",
        "",
        f"- **Workflow:** {safe(metadata.get('workflowName'))}",
        f"- **Run:** {safe(metadata.get('url'))}",
        f"- **Branch:** {safe(metadata.get('headBranch'))}",
        f"- **Head SHA:** {safe(metadata.get('headSha'))}",
        f"- **Conclusion:** {safe(metadata.get('conclusion'))}",
        "",
        "### Failed steps",
    ]
    lines.extend([f"- **{job}** — {step}" for job, step in failed] or ["- No failed step was exposed in run metadata."])
    lines += ["", "### Likely category (heuristic)"]
    lines.extend(f"- {item}" for item in classify(log_text, failed))
    lines += [
        "", "### Safety",
        "- Logs were scanned as untrusted text; no log content or matched excerpts are printed.",
        "- No failed-branch source, scripts, artifacts, or commands were executed.",
        "- This is deterministic triage, not AI root-cause analysis or code repair.",
        "- Human review remains required before changing code or merging.",
        "",
    ]
    return "\n".join(lines)


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--metadata", required=True, type=Path)
    parser.add_argument("--logs", required=True, type=Path)
    parser.add_argument("--output", required=True, type=Path)
    args = parser.parse_args()
    metadata = json.loads(args.metadata.read_text(encoding="utf-8"))
    logs = args.logs.read_text(encoding="utf-8", errors="replace")
    args.output.write_text(report(metadata, logs), encoding="utf-8")


if __name__ == "__main__":
    main()
