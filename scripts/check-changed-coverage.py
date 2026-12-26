#!/usr/bin/env python3
"""Enforce coverage of changed lines using the JaCoCo report and git diff.

Run after `./mvnw test` (which produces target/site/jacoco/jacoco.xml).
Reads the existing report; does not run the test suite again.

Usage:
    python3 scripts/check-changed-coverage.py [--base main] [--threshold 80]

Exit codes: 0 pass, 1 coverage below threshold, 2 checker could not run.
"""

import argparse
import re
import subprocess
import sys
import xml.etree.ElementTree as ET
from pathlib import Path

SOURCE_ROOT = "src/main/java"


def run_git(*args):
    return subprocess.run(
        ["git", *args], check=True, capture_output=True, text=True
    ).stdout


def changed_lines(repo, base):
    """Map repo-relative source path -> set of added/changed line numbers."""
    merge_base = run_git("merge-base", base, "HEAD").strip()
    if not merge_base:
        raise RuntimeError(f"no merge base against {base}")

    diff = run_git(
        "diff", "--unified=0", "--no-color", merge_base, "--", SOURCE_ROOT
    )
    changed = {}
    current_file = None
    for line in diff.splitlines():
        if line.startswith("+++ "):
            path = line[4:].strip()
            current_file = None if path == "/dev/null" else path.removeprefix("b/")
        elif line.startswith("@@ ") and current_file:
            match = re.match(r"^@@ -\d+(?:,\d+)? \+(\d+)(?:,(\d+))? @@", line)
            if not match:
                continue
            start = int(match.group(1))
            count = int(match.group(2)) if match.group(2) is not None else 1
            changed.setdefault(current_file, set()).update(
                range(start, start + count)
            )

    untracked = run_git(
        "ls-files", "--others", "--exclude-standard", "--", SOURCE_ROOT
    )
    for path in filter(None, (p.strip() for p in untracked.splitlines())):
        source = repo / path
        if not source.is_file():
            continue
        line_count = len(source.read_text(encoding="utf-8").splitlines())
        changed.setdefault(path, set()).update(range(1, line_count + 1))

    return changed


def jacoco_lines(report_path):
    """Map repo-relative source path -> {line number: covered bool}."""
    tree = ET.parse(report_path)
    lines = {}
    for package in tree.getroot().findall("package"):
        package_dir = package.get("name", "")
        for sourcefile in package.findall("sourcefile"):
            path = f"{SOURCE_ROOT}/{package_dir}/{sourcefile.get('name')}"
            for line in sourcefile.findall("line"):
                nr = int(line.get("nr"))
                lines.setdefault(path, {})[nr] = int(line.get("ci", "0")) > 0
    return lines


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--base", default="main", help="base ref (default: main)")
    parser.add_argument(
        "--threshold",
        type=float,
        default=80.0,
        help="minimum percent coverage of changed lines (default: 80)",
    )
    args = parser.parse_args()

    try:
        repo = Path(run_git("rev-parse", "--show-toplevel").strip())
        report = repo / "target/site/jacoco/jacoco.xml"
        if not report.is_file():
            print(
                f"changed-coverage: report not found at {report}; run ./mvnw test first",
                file=sys.stderr,
            )
            return 2
        changed = changed_lines(repo, args.base)
        coverage = jacoco_lines(report)
    except Exception as exc:  # noqa: BLE001 - checker must not read as a pass
        print(f"changed-coverage: could not run: {exc}", file=sys.stderr)
        return 2

    total = covered = 0
    for path in sorted(changed):
        executable = coverage.get(path, {})
        hit = sum(1 for nr in changed[path] if executable.get(nr) is True)
        missed = sum(1 for nr in changed[path] if executable.get(nr) is False)
        file_total = hit + missed
        if file_total == 0:
            continue
        total += file_total
        covered += hit
        print(f"  {path}: {hit}/{file_total} changed lines covered")

    if total == 0:
        print("changed-coverage: no executable changed lines; PASS")
        return 0

    percent = covered * 100.0 / total
    verdict = "PASS" if percent >= args.threshold else "FAIL"
    print(
        f"changed-coverage: {covered}/{total} changed lines covered "
        f"({percent:.1f}%), threshold {args.threshold:g}% -> {verdict}"
    )
    return 0 if verdict == "PASS" else 1


if __name__ == "__main__":
    sys.exit(main())
