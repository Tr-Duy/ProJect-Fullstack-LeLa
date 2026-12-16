ALTER TABLE quizzes
    ADD COLUMN format VARCHAR(30) NOT NULL DEFAULT 'STANDARD',
    ADD COLUMN is_system_generated BOOLEAN NOT NULL DEFAULT FALSE,
    ADD CONSTRAINT chk_quizzes_format CHECK (format IN ('STANDARD', 'VOCAB_CHOICE', 'VOCAB_MATCH'));

-- DECK_TEST rows are templates for server-generated questions and intentionally have no quiz_questions.
UPDATE quizzes q
LEFT JOIN (
    SELECT quiz_id, COUNT(*) AS active_questions FROM quiz_questions WHERE is_active = 1 GROUP BY quiz_id
) qq ON qq.quiz_id = q.id
SET q.is_active = 0
WHERE q.deleted_at IS NULL AND q.quiz_category <> 'DECK_TEST'
  AND COALESCE(qq.active_questions, 0) = 0 AND q.is_active = 1;

UPDATE quizzes SET pass_score = 70 WHERE pass_score IS NULL;
UPDATE quizzes SET time_limit_seconds = 1800 WHERE time_limit_seconds IS NULL OR time_limit_seconds <= 0;
UPDATE quizzes q JOIN decks d ON d.id = q.deck_id
SET q.level_id = d.level_id
WHERE q.quiz_category IN ('NORMAL','DECK_TEST') AND d.level_id IS NOT NULL
  AND (q.level_id IS NULL OR q.level_id <> d.level_id);
UPDATE quizzes SET level_id = (SELECT id FROM proficiency_levels ORDER BY display_order LIMIT 1)
WHERE quiz_category IN ('PLACEMENT','LEVEL_UP','FINAL','FINAL_LEVEL') AND level_id IS NULL;
UPDATE quizzes SET quiz_category = 'NORMAL' WHERE quiz_category IS NULL
   OR quiz_category NOT IN ('NORMAL','PLACEMENT','FINAL','LEVEL_UP','FINAL_LEVEL','DECK_TEST');
UPDATE quizzes q SET q.total_questions = (
    SELECT COUNT(*) FROM quiz_questions qq WHERE qq.quiz_id = q.id AND qq.is_active = 1
) WHERE q.quiz_category <> 'DECK_TEST';
