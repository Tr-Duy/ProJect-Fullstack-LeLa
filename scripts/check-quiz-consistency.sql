-- Expected result: every query returns zero rows.
SELECT q.id, q.quiz_code, 'INVALID_OR_MISSING_DECK' AS issue
FROM quizzes q LEFT JOIN decks d ON d.id = q.deck_id
WHERE q.quiz_category IN ('NORMAL','DECK_TEST') AND (q.deck_id IS NULL OR d.id IS NULL);

SELECT q.id, q.quiz_code, 'DECK_LEVEL_MISMATCH' AS issue
FROM quizzes q JOIN decks d ON d.id = q.deck_id
WHERE q.quiz_category IN ('NORMAL','DECK_TEST') AND d.level_id IS NOT NULL
  AND (q.level_id IS NULL OR q.level_id <> d.level_id);

SELECT q.id, q.quiz_code, 'MISSING_LEVEL' AS issue FROM quizzes q
WHERE q.quiz_category IN ('PLACEMENT','LEVEL_UP','FINAL','FINAL_LEVEL') AND q.level_id IS NULL;

SELECT q.id, q.quiz_code, 'EMPTY_ACTIVE_STANDARD_QUIZ' AS issue FROM quizzes q
LEFT JOIN quiz_questions qq ON qq.quiz_id=q.id AND qq.is_active=1
WHERE q.is_active=1 AND q.quiz_category <> 'DECK_TEST' AND q.format='STANDARD'
GROUP BY q.id HAVING COUNT(qq.id)=0;

SELECT q.id, q.quiz_code, 'INVALID_QUIZ_TYPE' AS issue FROM quizzes q
WHERE q.quiz_type NOT IN ('MULTIPLE_CHOICE','TRUE_FALSE','FILL_BLANK','MIXED','MULTIPLE_CHOICE_MEANING','MATCHING_PAIRS');

SELECT q.id, q.quiz_code, 'INVALID_PASS_SCORE_OR_TIME' AS issue FROM quizzes q
WHERE q.pass_score IS NULL OR q.pass_score < 0 OR q.pass_score > 100
   OR q.time_limit_seconds IS NULL OR q.time_limit_seconds <= 0;

SELECT q.id, q.quiz_code, 'TOTAL_QUESTION_COUNT_MISMATCH' AS issue FROM quizzes q
LEFT JOIN quiz_questions qq ON qq.quiz_id=q.id AND qq.is_active=1
WHERE q.quiz_category <> 'DECK_TEST'
GROUP BY q.id HAVING q.total_questions <> COUNT(qq.id);

SELECT qq.id, qq.quiz_id, 'MULTIPLE_CORRECT_OPTION_COUNT' AS issue FROM quiz_questions qq
JOIN quiz_question_options qo ON qo.question_id=qq.id
WHERE qq.is_active=1 AND qq.question_type='MULTIPLE_CHOICE'
GROUP BY qq.id HAVING SUM(qo.is_correct) <> 1;

SELECT qa.id, qa.quiz_id, 'ATTEMPT_REFERENCES_DELETED_QUIZ' AS issue
FROM quiz_attempts qa JOIN quizzes q ON q.id=qa.quiz_id WHERE q.deleted_at IS NOT NULL;
