UPDATE quizzes q
JOIN flyway_schema_history h ON h.version = '59' AND h.success = 1
SET q.deactivated_at = h.installed_on
WHERE q.deactivated_reason = 'NO_QUESTIONS'
  AND q.format = 'STANDARD'
  AND q.quiz_category <> 'DECK_TEST'
  AND q.quiz_type NOT IN ('MULTIPLE_CHOICE_MEANING','MATCHING_PAIRS');
