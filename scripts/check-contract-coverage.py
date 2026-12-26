#!/usr/bin/env python3
"""Verify that every SPEC.md section 5.4 endpoint/status row has a named test.

Each matrix cell maps to test methods in TaskControllerTest that must remain
present and annotated. CI runs this checklist and `./mvnw test` in the same job,
so each cell is both present and passing.

Usage:
    python3 scripts/check-contract-coverage.py [--root PATH]

Exit codes: 0 every cell covered, 1 a required test is missing/unannotated,
2 the controller test file is missing.
"""

import argparse
import re
import sys
from pathlib import Path

CONTROLLER_TEST = "src/test/java/com/example/tasks/task/TaskControllerTest.java"

MATRIX = {
    "POST /tasks 201": (
        "createTask_returns201WithLocationAndOpenTask",
        "createTask_trimsTitleBeforeDelegating",
        "createTask_accepts255CharactersAfterTrimming",
        "createTask_allowsDuplicateTitles",
    ),
    "POST /tasks 400": ("createTask_rejectsInvalidBody",),
    "POST /tasks 405": ("putTasks_returnsMethodNotAllowedProblem",),
    "POST /tasks 415": (
        "postTask_rejectsNonJsonContentType",
        "postTask_rejectsMissingContentType",
    ),
    "POST /tasks 500": ("postTask_returnsGenericProblemOnUnexpectedFailure",),
    "GET /tasks 200": (
        "listTasks_usesDefaultPagination",
        "listTasks_usesExplicitPageAndSize",
        "listTasks_usesDefaultsForEmptyParameters",
        "listTasks_acceptsMaximumSize",
        "listTasks_returnsEmptyPageWithRealTotalPastTheEnd",
        "listTasks_includesCompletedTasks",
        "listTasks_ignoresUnknownQueryParameters",
    ),
    "GET /tasks 400": (
        "listTasks_rejectsNegativePage",
        "listTasks_rejectsSizeBelowOne",
        "listTasks_rejectsSizeAbove100",
        "listTasks_rejectsBothInvalidParameters",
        "listTasks_rejectsNonIntegerParameter",
    ),
    "GET /tasks 405": ("putTasks_returnsMethodNotAllowedProblem",),
    "GET /tasks 500": ("listTasks_returnsGenericProblemOnUnexpectedFailure",),
    "GET /tasks/{id} 200": (
        "getTask_returnsOpenTask",
        "getTask_rendersCompletedAtAsUtcInstant",
    ),
    "GET /tasks/{id} 400": ("getTask_rejectsMalformedId",),
    "GET /tasks/{id} 404": ("getTask_returnsNotFoundProblemWhenMissing",),
    "GET /tasks/{id} 405": ("putTask_returnsMethodNotAllowedProblem",),
    "GET /tasks/{id} 500": ("getTask_returnsGenericProblemOnUnexpectedFailure",),
    "PATCH /tasks/{id} 200": (
        "patchTask_completedTrueDelegatesAndReturnsUpdatedTask",
        "patchTask_completedFalseDelegatesAndReturnsOpenTask",
        "patchTask_titleOnlyTrimsTitleBeforeDelegating",
        "patchTask_titleAndCompletedTogether",
        "patchTask_repeatedRequestReturnsSameRepresentation",
    ),
    "PATCH /tasks/{id} 400": (
        "patchTask_rejectsInvalidBodyBeforeCallingService",
        "patchTask_rejectsUnparseableBodyBeforeCallingService",
        "patchTask_rejectsMalformedId",
        "patchTask_invalidBodyForMissingTaskReturns400",
    ),
    "PATCH /tasks/{id} 404": ("patchTask_returnsNotFoundProblemWhenMissing",),
    "PATCH /tasks/{id} 405": ("putTask_returnsMethodNotAllowedProblem",),
    "PATCH /tasks/{id} 415": (
        "patchTask_rejectsNonJsonContentType",
        "patchTask_rejectsMissingContentType",
    ),
    "PATCH /tasks/{id} 500": ("patchTask_returnsGenericProblemOnUnexpectedFailure",),
    "DELETE /tasks/{id} 204": ("deleteTask_returns204WithEmptyBody",),
    "DELETE /tasks/{id} 400": ("deleteTask_rejectsMalformedId",),
    "DELETE /tasks/{id} 404": (
        "deleteTask_returnsNotFoundProblemWhenMissing",
        "deleteTask_repeatedDeleteReturns404",
    ),
    "DELETE /tasks/{id} 405": ("putTask_returnsMethodNotAllowedProblem",),
    "DELETE /tasks/{id} 500": ("deleteTask_returnsGenericProblemOnUnexpectedFailure",),
    "Unmatched path 404": (
        "unmatchedPath_returnsNotFoundProblem",
        "nestedUnmatchedPath_returnsNotFoundProblemWithoutQueryString",
    ),
}


def annotated_test_methods(source):
    """Return test method names with a @Test or @ParameterizedTest annotation."""
    lines = source.splitlines()
    methods = set()
    for index, line in enumerate(lines):
        match = re.search(r"\bvoid\s+([A-Za-z_][A-Za-z0-9_]*)\s*\(", line)
        if not match:
            continue
        annotations = []
        cursor = index - 1
        while cursor >= 0:
            stripped = lines[cursor].strip()
            if stripped.startswith("@"):
                annotations.append(stripped)
                cursor -= 1
            elif not stripped:
                cursor -= 1
            else:
                break
        if any(
            annotation.startswith(("@Test", "@ParameterizedTest"))
            for annotation in annotations
        ):
            methods.add(match.group(1))
    return methods


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument(
        "--root", default=".", help="repository root (default: current directory)"
    )
    args = parser.parse_args()

    test_file = Path(args.root).resolve() / CONTROLLER_TEST
    if not test_file.is_file():
        print(f"contract-coverage: missing {CONTROLLER_TEST}", file=sys.stderr)
        return 2

    methods = annotated_test_methods(test_file.read_text(encoding="utf-8"))
    missing = []
    for cell, required in MATRIX.items():
        for method in required:
            if method not in methods:
                missing.append(f"{cell}: {method}")

    if missing:
        print("contract-coverage: missing required tests:", file=sys.stderr)
        for entry in missing:
            print(f"  {entry}", file=sys.stderr)
        return 1

    distinct = {method for required in MATRIX.values() for method in required}
    print(
        f"contract-coverage: {len(MATRIX)} SPEC section 5.4 rows covered by "
        f"{len(distinct)} required tests; PASS"
    )
    return 0


if __name__ == "__main__":
    sys.exit(main())
