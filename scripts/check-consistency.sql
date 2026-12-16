-- Read-only consistency checks for the LeLa MySQL/TiDB schema.
-- Every query should return zero rows. Run against the same database used by the
-- backend. The metric checks below follow the write paths: active/non-deleted
-- flashcards for total_cards and all historical enrollment rows for enrollment_count.

-- Deck counter drift.
SELECT d.id, d.title, d.total_cards, COUNT(f.id) AS real_cards
FROM decks d
LEFT JOIN flashcards f ON f.deck_id = d.id AND f.deleted_at IS NULL
GROUP BY d.id, d.title, d.total_cards
HAVING d.total_cards <> COUNT(f.id);

SELECT d.id, d.title, d.enrollment_count, COUNT(e.id) AS real_enrollments
FROM decks d
LEFT JOIN deck_enrollments e ON e.deck_id = d.id
GROUP BY d.id, d.title, d.enrollment_count
HAVING d.enrollment_count <> COUNT(e.id);

-- Quizzes and questions must point to existing parent records.
SELECT q.id, q.title, q.deck_id
FROM quizzes q
LEFT JOIN decks d ON d.id = q.deck_id
WHERE q.deck_id IS NOT NULL AND d.id IS NULL;

SELECT qq.id, qq.quiz_id
FROM quiz_questions qq
LEFT JOIN quizzes q ON q.id = qq.quiz_id
WHERE q.id IS NULL;

SELECT qqo.id, qqo.question_id
FROM quiz_question_options qqo
LEFT JOIN quiz_questions qq ON qq.id = qqo.question_id
WHERE qq.id IS NULL;

-- Scenario topic links, subscriptions, and AI usage ledger links.
SELECT s.id, s.title, s.topic_id
FROM conversation_scenarios s
LEFT JOIN topics t ON t.id = s.topic_id
WHERE s.topic_id IS NOT NULL AND t.id IS NULL;

SELECT us.id, us.user_id, us.plan_id
FROM user_subscriptions us
LEFT JOIN subscription_plans sp ON sp.id = us.plan_id
WHERE sp.id IS NULL;

SELECT l.id, l.user_id, l.session_id
FROM so_ghi_han_muc l
LEFT JOIN conversation_sessions cs ON cs.id = l.session_id
WHERE l.session_id IS NOT NULL AND cs.id IS NULL;

SELECT cs.id, cs.user_id, cs.scenario_id
FROM conversation_sessions cs
LEFT JOIN conversation_scenarios s ON s.id = cs.scenario_id
WHERE s.id IS NULL;

-- Session target words and turns must not be orphaned.
SELECT ct.id, ct.session_id
FROM conversation_turns ct
LEFT JOIN conversation_sessions cs ON cs.id = ct.session_id
WHERE cs.id IS NULL;

SELECT ctw.id, ctw.session_id, ctw.flashcard_id
FROM conversation_target_words ctw
LEFT JOIN conversation_sessions cs ON cs.id = ctw.session_id
LEFT JOIN flashcards f ON f.id = ctw.flashcard_id
WHERE cs.id IS NULL OR f.id IS NULL;
