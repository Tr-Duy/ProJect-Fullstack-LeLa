ALTER TABLE quizzes
    ADD COLUMN deactivated_reason VARCHAR(40) NULL,
    ADD COLUMN deactivated_at DATETIME(6) NULL;

-- Persist the reason for ordinary quizzes hidden due to missing fixed questions.
-- Generated formats and deck test templates are deliberately excluded.
UPDATE quizzes q
LEFT JOIN (
    SELECT quiz_id, COUNT(*) AS active_questions FROM quiz_questions WHERE is_active=1 GROUP BY quiz_id
) qq ON qq.quiz_id=q.id
SET q.deactivated_reason='NO_QUESTIONS',
    q.deactivated_at=COALESCE(q.updated_at, q.created_at)
WHERE q.is_active=0 AND q.format='STANDARD' AND q.quiz_category<>'DECK_TEST'
  AND q.quiz_type NOT IN ('MULTIPLE_CHOICE_MEANING','MATCHING_PAIRS')
  AND COALESCE(qq.active_questions,0)=0 AND q.deactivated_reason IS NULL;
