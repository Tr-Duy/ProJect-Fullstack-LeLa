package com.lela.ai.prompt;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.lela.Quiz.domain.QuizCategory;
import com.lela.QuizAttempt.QuizAttemptRepository;
import com.lela.QuizAttempt.domain.QuizAttempt;
import com.lela.ai.dto.AiContextDto;
import com.lela.dailylearningactivity.DailyLearningActivityRepository;
import com.lela.dailylearningactivity.domain.DailyLearningActivity;
import com.lela.deck.DeckRepository;
import com.lela.deck.domain.Deck;
import com.lela.deckenrollment.DeckEnrollmentRepository;
import com.lela.deckenrollment.domain.DeckEnrollment;
import com.lela.users.domain.Users;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

import com.lela.dailylearningactivity.DailyLearningActivityService;
import com.lela.dailylearningactivity.dto.DailyLearningActivityResponse;

@Slf4j
@Component
@RequiredArgsConstructor
public class LearningContextBuilder {

    private final ObjectMapper objectMapper;
    private final DailyLearningActivityRepository dailyActivityRepository;
    private final DailyLearningActivityService dailyActivityService;
    private final DeckRepository deckRepository;
    private final DeckEnrollmentRepository deckEnrollmentRepository;
    private final QuizAttemptRepository quizAttemptRepository;
    private final com.lela.flashcard.DeckValidCardService deckValidCardService;

    @Transactional(readOnly = true)
    public AiContextDto buildContextObjectForUser(Users user) {
        if (user == null) {
            return new AiContextDto();
        }

        try {
            // 1. User Info
            AiContextDto.UserInfo userInfo = AiContextDto.UserInfo.builder()
                    .username(user.getUsername())
                    .fullName(user.getFullName())
                    .totalXp(user.getXpTotal() != null ? user.getXpTotal().intValue() : 0)
                    .streakDays(user.getStreakCurrent() != null ? user.getStreakCurrent() : 0)
                    .build();

            // 2. Level Info
            String levelName = "Chưa xác định";
            String scoreRange = "TOEIC";
            Long currentLevelId = null;
            if (user.getCurrentLevel() != null) {
                levelName = user.getCurrentLevel().getName();
                currentLevelId = user.getCurrentLevel().getId();
                if (user.getCurrentLevel().getMinScore() != null) {
                    scoreRange = user.getCurrentLevel().getMinScore() + " - " + user.getCurrentLevel().getMaxScore();
                }
            }

            AiContextDto.LevelInfo levelInfo = AiContextDto.LevelInfo.builder()
                    .name(levelName)
                    .scoreRange(scoreRange)
                    .build();

            // 3. Today Stats
            int xpEarned = 0;
            int cardsLearned = 0;
            int quizCount = 0;
            int minutesSpent = 0;
            int reviewCount = 0;

            try {
                DailyLearningActivityResponse todayAct = dailyActivityService.getTodayActivity();
                if (todayAct != null) {
                    xpEarned = todayAct.getXpEarned() != null ? todayAct.getXpEarned() : 0;
                    cardsLearned = todayAct.getCardsLearned() != null ? todayAct.getCardsLearned() : 0;
                    quizCount = todayAct.getQuizCount() != null ? todayAct.getQuizCount() : 0;
                    minutesSpent = todayAct.getMinutesSpent() != null ? todayAct.getMinutesSpent() : 0;
                    reviewCount = todayAct.getReviewCount() != null ? todayAct.getReviewCount() : 0;
                    if (todayAct.getCurrentStreak()!=null) userInfo.setStreakDays(todayAct.getCurrentStreak());
                }
            } catch (Exception e) {
                log.warn("Failed to fetch today activity from service", e);
                Optional<DailyLearningActivity> todayActOpt = dailyActivityRepository.findByUserIdAndActivityDate(user.getId(), LocalDate.now());
                if (todayActOpt.isPresent()) {
                    DailyLearningActivity act = todayActOpt.get();
                    xpEarned = act.getXpEarned() != null ? act.getXpEarned() : 0;
                    cardsLearned = act.getCardsLearned() != null ? act.getCardsLearned() : 0;
                    quizCount = act.getQuizCount() != null ? act.getQuizCount() : 0;
                    minutesSpent = act.getMinutesSpent() != null ? act.getMinutesSpent() : 0;
                    reviewCount = act.getReviewCount() != null ? act.getReviewCount() : 0;
                }
            }

            AiContextDto.TodayStats todayStats = AiContextDto.TodayStats.builder()
                    .reviewCount(reviewCount).cardsStudied(cardsLearned + reviewCount)
                    .dailyGoalCards(user.getDailyGoalCards() == null ? 20 : user.getDailyGoalCards())
                    .xpEarned(xpEarned)
                    .cardsLearned(cardsLearned)
                    .quizCount(quizCount)
                    .minutesSpent(minutesSpent)
                    .build();

            // 4. Learning & Deck Progress
            int completedDecksCount = 0;
            int totalDecksInLevel = 0;
            int masteredCardsCount = 0;
            List<DeckEnrollment> userEnrollments = deckEnrollmentRepository.findByUserId(user.getId(), Pageable.unpaged()).getContent();
            final Long targetLevelId = currentLevelId;
            List<Deck> activeDecks = targetLevelId == null ? java.util.Collections.emptyList()
                    : deckRepository.findAll().stream()
                            .filter(d -> d.isActive && d.getLevel() != null && Objects.equals(d.getLevel().getId(), targetLevelId))
                            .toList();

            java.util.Set<Long> deckIdsForStats = new java.util.LinkedHashSet<>();
            userEnrollments.stream().map(DeckEnrollment::getDeck).filter(Objects::nonNull).map(Deck::getId).forEach(deckIdsForStats::add);
            activeDecks.stream().map(Deck::getId).forEach(deckIdsForStats::add);
            java.util.Map<Long, java.util.List<com.lela.flashcard.domain.Flashcard>> validCardsByDeck =
                    deckValidCardService.getValidCardsByDeckIds(deckIdsForStats);
            java.util.Map<Long, Integer> validMasteredByDeck =
                    deckValidCardService.getValidMasteredCountsByDeckIds(user.getId(), validCardsByDeck);

            List<AiContextDto.DeckProgress> enrolledDecks = userEnrollments.stream()
                    .filter(e -> e.getDeck() != null)
                    .map(e -> {
                        Long deckId = e.getDeck().getId();
                        int validTotal = validCardsByDeck.getOrDefault(deckId, java.util.Collections.emptyList()).size();
                        int validMastered = Math.min(validTotal, validMasteredByDeck.getOrDefault(deckId, 0));
                        return new AiContextDto.DeckProgress(e.getDeck().getTitle(), validMastered, validTotal);
                    }).toList();
            String enrolledActiveDeck = userEnrollments.stream().filter(e -> e.getDeck() != null && e.getCompletedAt() == null)
                    .map(e -> e.getDeck().getTitle()).findFirst().orElse("Chưa có");

            if (currentLevelId != null) {
                totalDecksInLevel = activeDecks.size();

                for (Deck d : activeDecks) {
                    Optional<DeckEnrollment> enOpt = userEnrollments.stream()
                            .filter(e -> e.getDeck() != null && Objects.equals(e.getDeck().getId(), d.getId()))
                            .findFirst();

                    int validTotal = validCardsByDeck.getOrDefault(d.getId(), java.util.Collections.emptyList()).size();
                    int mastered = 0;
                    boolean isComp = false;
                    if (enOpt.isPresent()) {
                        DeckEnrollment en = enOpt.get();
                        mastered = Math.min(validTotal, validMasteredByDeck.getOrDefault(d.getId(), 0));
                        if (en.getCompletedAt() != null || (validTotal > 0 && mastered >= validTotal)) {
                            isComp = true;
                        }
                    }
                    masteredCardsCount += mastered;
                    if (isComp) {
                        completedDecksCount++;
                    }
                }
            }

            AiContextDto.LearningProgress learningProgress = AiContextDto.LearningProgress.builder()
                    .completedDecks(completedDecksCount)
                    .totalDecksInLevel(totalDecksInLevel)
                    .masteredCards(masteredCardsCount)
                    .currentActiveDeck(enrolledActiveDeck)
                    .enrolledDecks(enrolledDecks)
                    .build();

            // 5. Exam Status
            int requiredDecks = Math.min(15, totalDecksInLevel > 0 ? totalDecksInLevel : 15);
            boolean isEligible = completedDecksCount >= requiredDecks;

            Integer recentScore = null;
            String recentResult = "NOT_TAKEN";

            if (currentLevelId != null) {
                List<QuizAttempt> attempts = quizAttemptRepository.findByUserIdAndQuizQuizCategoryAndQuizLevelIdOrderByStartedAtDesc(
                        user.getId(), QuizCategory.FINAL_LEVEL, currentLevelId);
                if (!attempts.isEmpty()) {
                    QuizAttempt latest = attempts.get(0);
                    if (latest.getScorePercent() != null) {
                        recentScore = (int) Math.round(latest.getScorePercent().doubleValue());
                    }
                    recentResult = Boolean.TRUE.equals(latest.getPassed()) ? "PASSED" : "FAILED";
                }
            }

            AiContextDto.ExamStatus examStatus = AiContextDto.ExamStatus.builder()
                    .isEligibleForExam(isEligible)
                    .requiredDecks(requiredDecks)
                    .recentScorePercent(recentScore)
                    .recentExamResult(recentResult)
                    .build();
            var latestAttempts = quizAttemptRepository.findByUserId(user.getId(),
                    org.springframework.data.domain.PageRequest.of(0, 1, org.springframework.data.domain.Sort.by("createdAt").descending()));
            if (!latestAttempts.isEmpty()) {
                QuizAttempt latest = latestAttempts.getContent().get(0);
                examStatus.setLatestCorrectAnswers(latest.getCorrectAnswers());
                examStatus.setLatestTotalQuestions(latest.getTotalQuestions());
            }

            return AiContextDto.builder()
                    .user(userInfo)
                    .level(levelInfo)
                    .today(todayStats)
                    .learning(learningProgress)
                    .exam(examStatus)
                    .build();

        } catch (Exception e) {
            log.error("Error building context for user: {}", user.getUsername(), e);
            return new AiContextDto();
        }
    }

    public String buildContextForUser(Users user) {
        try {
            AiContextDto contextObj = buildContextObjectForUser(user);
            return objectMapper.writeValueAsString(contextObj);
        } catch (Exception e) {
            log.error("Error serializing context JSON", e);
            return "{}";
        }
    }
}
