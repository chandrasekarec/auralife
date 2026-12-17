# Before & After Comparison

The comparison module is read-only. It derives its output from the current,
versioned assessment records and does not create, copy, or update assessments.

## API

For each role (`admin`, `lead`, `healer`, or `customer`):

- `GET /api/v1/{role}/comparisons/cases` lists episodes visible to that role.
- `GET /api/v1/{role}/comparisons/cases/{caseId}` returns the assessment choices,
  selected before/after records, metric comparisons, and session trend.
- `GET /api/v1/{role}/comparisons/cases/{caseId}/report?language=EN|TA`
  downloads a PDF for the selected records. `beforeId` and `afterId` may be
  supplied to both detail and report requests.
- `POST /api/v1/lead/comparisons/cases/{caseId}/approve-final-report` records
  Lead Practitioner approval for the selected baseline and completed final
  review. The JSON body requires `beforeId` and `afterId`; the selected after
  record must be a completed final review. Approval is associated with those
  assessment IDs in the audit trail and does not create or modify assessments.
  Detail responses include approval status for the selected final review, and
  generated reports include approval details when approval exists.

The default before record is the episode's Day 1 `BASELINE`. The default after
record is its latest available progress assessment or completed final review.
Authorized users can select any other available assessment for that episode.

## Record sources and visibility

- Baseline narrative: current `INITIAL_ASSESSMENT` in
  `clinical_documentation_records`.
- Baseline scores and progress assessments: current `BASELINE` and submitted
  `SESSION_UPDATE` entries in `case_notes`.
- Final assessment: a `FINAL_REVIEW` checkpoint with `COMPLETED` status and
  recorded feedback, observations, or summary. A checkpoint is never created by
  this module.
- Session feedback and observations are attached only to their matching
  session assessment.

Admin and lead access follows their authenticated workspace roles. Healers can
only access currently assigned episodes. Customers can access only their own
episodes and only assessments marked both `APPROVED` and
`shared_with_customer`; private practitioner observations and initial clinical
documentation are excluded from customer responses and PDFs.

## Metric interpretation

Metrics match by key and require finite numeric scores, numeric `min`/`max`
scale bounds, matching scale metadata, matching direction, and values within
those bounds. Incomplete or incompatible values are marked `INSUFFICIENT_DATA`
and are not subtracted. Otherwise, the score difference is `after - before`;
improvement direction follows the metric's saved `LOWER_IS_BETTER` or
`HIGHER_IS_BETTER` direction.

Improvement percentages are calculated per metric only when the baseline is
nonzero. No overall improvement percentage is calculated. Reports state that
the scores are self-reported wellness information, not proof of medical
recovery or treatment effectiveness.

PDF generation is recorded in the existing audit trail. Report timestamps use
the Asia/Kolkata timezone. Tamil reports use the bundled Noto Sans Tamil font.
