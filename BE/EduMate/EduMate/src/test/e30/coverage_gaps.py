"""Known E30 coverage gaps that cannot be inferred from case counts.

The locked corpus declares reads, not the complete set of W10 test-plan
requirements.  Keep these gaps explicit until a dedicated, independently
verified capture demonstrates the complete slice described here.  The
presence of a similarly named test or a partial case is not such evidence.

Source: document/agent-report/dev-plan/W10-explanation/test-plan-report.md,
T01--T10, mandatory regressions F07/F08/F10 and the M01--M10 table.
"""

# Values identify affected metrics and describe evidence still needed.  These
# are deliberately not satisfiable by a caller-provided boolean or an artifact
# filename: a future adapter must validate the underlying observations.
REQUIRED_GAPS = {
    "F08_DST_WRITERS_AND_HISTORY": {
        "metrics": ("M01", "M02", "M03", "M04", "M05", "M06", "M10"),
        "evidence": "Both DST overlap offsets, each writer mode and copies after deadline/zone changes, with independent instant oracle.",
    },
    "T03_MANUAL_SOURCE_AND_OVERRIDE_HISTORY": {
        "metrics": ("M01", "M02", "M03", "M04", "M05", "M06"),
        "evidence": "Manual edits and pin/override history for AI, RULE_BASED and MANUAL sources across the required T03 variants.",
    },
    "T04_LEGACY_AND_PROTECTED_HISTORY": {
        "metrics": ("M01", "M02", "M03", "M04", "M05", "M06", "M10"),
        "evidence": "Mixed legacy variants including malformed facts, protected/editable rows, audit and archive across required history transformations.",
    },
    "T09_SUMMARY_BOUNDARIES_AND_STABILITY": {
        "metrics": ("M05", "M06"),
        "evidence": "Independent D6 summary oracle across boundary, empty, missing-evidence and same-revision stability cases.",
    },
    "T02_NATIVE_FALLBACK_AND_RESCUE": {
        "metrics": ("M01", "M02", "M03", "M04", "M05", "M06"),
        "evidence": "Real worker fallback and valid PARTIAL rescue, persisted and read, with receipt/provenance and independent oracle.",
    },
    "T06_COMPLETE_NEGATIVE_REQUEST_MATRIX": {
        "metrics": ("M07", "M08", "M09"),
        "evidence": "Complete required T06 principal, binding, error and endpoint request matrix with per-request observations.",
    },
}


def gaps_for(metric):
    """Return known unresolved gaps for a metric, in stable report order."""
    return [key for key, gap in REQUIRED_GAPS.items() if metric in gap["metrics"]]
