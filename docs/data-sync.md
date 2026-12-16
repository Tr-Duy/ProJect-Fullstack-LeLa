# Data relationships and synchronization

This document reflects the schema in the Flyway migrations and the write paths
in the current backend. Keep schema changes in a new Flyway migration.

```mermaid
erDiagram
  TOPICS ||--o{ DECKS : groups
  TOPICS ||--o{ CONVERSATION_SCENARIOS : contextualizes
  DECKS ||--o{ FLASHCARDS : contains
  DECKS ||--o{ DECK_ENROLLMENTS : enrolled
  USERS ||--o{ DECK_ENROLLMENTS : enrolls
  USERS ||--o{ CARD_PROGRESS : studies
  FLASHCARDS ||--o{ CARD_PROGRESS : progress
  DECKS ||--o{ QUIZZES : assesses
  QUIZZES ||--o{ QUIZ_QUESTIONS : contains
  QUIZ_QUESTIONS ||--o{ QUIZ_QUESTION_OPTIONS : offers
  USERS ||--o{ USER_SUBSCRIPTIONS : subscribes
  SUBSCRIPTION_PLANS ||--o{ USER_SUBSCRIPTIONS : grants
  USERS ||--o{ CONVERSATION_SESSIONS : practices
  CONVERSATION_SCENARIOS ||--o{ CONVERSATION_SESSIONS : used_by
  CONVERSATION_SESSIONS ||--o{ CONVERSATION_TURNS : records
  CONVERSATION_SESSIONS ||--o{ CONVERSATION_TARGET_WORDS : tracks
  CONVERSATION_SESSIONS ||--o{ SO_GHI_HAN_MUC : consumes
```

## Current consistency rules

- `decks.total_cards` counts non-deleted flashcards. Create/delete updates the
  counter with the flashcard mutation; deck API list views also derive valid
  card counts through `DeckValidCardService`.
- `decks.enrollment_count` counts enrollment rows, including retained historical
  rows. The first enrollment increments it in the same transaction. Reactivating
  a retained enrollment does not create a second row.
- Quiz question deletion cascades from `quizzes`; deleting a source flashcard
  sets `quiz_questions.source_card_id` to null. Quiz decks are non-null and
  protected from deletion by the foreign key.
- Scenario topic references are nullable and use `ON DELETE SET NULL`.
- Subscription plan references are required and protected by a foreign key.
- Conversation turns and target words cascade with their session. Usage ledger
  entries set `session_id` to null if a session is deleted.
- `scripts/check-consistency.sql` contains read-only counter and orphan checks.
  Run it after migrations and after bulk imports; each result set should be empty.

## Frontend cache policy

TanStack Query is installed and should own shared server data. Define query keys
once per domain and invalidate all dependent lists after mutations. Deck changes
affect the admin deck list, quiz deck choices, quiz lists, admin summaries and
learner discovery lists. Quiz changes affect quiz lists and the selected deck's
quiz summaries. Subscription entitlement changes affect learner quota/status
queries. Configure window-focus refetch for admin reference lists that are
frequently edited in a second tab.
