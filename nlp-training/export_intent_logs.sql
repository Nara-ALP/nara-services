-- Export candidate chat messages from ASSISTANT_INTENT_LOGS for manual NLU labelling (read-only).
--
-- Privacy rules (see docs/NLU_ASSISTANT.md, "Data dari log"):
--   * No user_id or session_id in the output.
--   * Messages written before the user cleared their AI memory (USER_PRIVACY_CONSENTS.memory_cleared_at)
--     are excluded.
--   * message_redacted is masked by PiiRedactionLoggingFilter (PIN, account/NIK/phone numbers). Rows logged
--     before that fix may still hold raw numbers; import_labeled_logs.py masks and rejects them again.
--
-- Bind variables: :from_date and :to_date (TIMESTAMP WITH TIME ZONE), e.g. the last 30 days.
-- Save the result as CSV with a header (SQL Developer: Export > csv; sqlcl: SET SQLFORMAT csv), then add
-- a "label" column by hand and run:  uv run import_labeled_logs.py <file.csv>
--
-- Candidates (outcome_code = the response intentType): messages the assistant did not understand
-- (GENERAL_HELP help text, OUT_OF_SCOPE) or had to ask about (CLARIFICATION, NOT_FOUND, DISAMBIGUATION,
-- RECIPIENT_SUGGESTION), and messages the ONNX model
-- routed (TIER_1_SLM). Those are where new training examples help most.

SELECT DISTINCT
       l.message_redacted AS text,
       l.detected_action  AS suggested_action,
       l.outcome_code,
       l.routing_tier,
       TRUNC(l.created_at) AS log_date
FROM ASSISTANT_INTENT_LOGS l
LEFT JOIN USER_PRIVACY_CONSENTS c ON c.user_id = l.user_id
WHERE l.created_at >= :from_date
  AND l.created_at <  :to_date
  AND l.message_redacted IS NOT NULL
  AND l.parent_intent_id IS NULL            -- follow-up replies ("ya", "300k aja") are not standalone intents
  AND (c.memory_cleared_at IS NULL OR l.created_at > c.memory_cleared_at)
  AND (
        l.detected_action = 'UNKNOWN'
     OR l.outcome_code IN ('OUT_OF_SCOPE', 'GENERAL_HELP', 'CLARIFICATION', 'NOT_FOUND', 'DISAMBIGUATION', 'RECIPIENT_SUGGESTION')
     OR l.routing_tier = 'TIER_1_SLM'
  )
ORDER BY log_date DESC;
