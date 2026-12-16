package com.lela.QuizAttempt;

import com.lela.QuizAttempt.domain.QuizAttempt;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import com.lela.Quiz.domain.QuizCategory;
import com.lela.QuizAttemptQuestion.domain.QuizAttemptStatus;
import java.util.List;

import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface QuizAttemptRepository extends JpaRepository<QuizAttempt, Long> {
    Page<QuizAttempt> findByUserId(Long userId, Pageable pageable);
    
    java.util.Optional<QuizAttempt> findByPublicId(String publicId);

    java.util.Optional<QuizAttempt> findByPublicIdAndUserId(String publicId, Long userId);

    @Query(value = "SELECT a FROM QuizAttempt a JOIN FETCH a.quiz q WHERE a.user.id=:userId " +
            "AND (:category IS NULL OR q.quizCategory=:category) AND (:quizType IS NULL OR q.quizType=:quizType) " +
            "AND (:format IS NULL OR q.format=:format) AND (:deckId IS NULL OR q.deck.id=:deckId) " +
            "AND (:result IS NULL OR (:result='PASSED' AND a.passed=true) OR (:result='FAILED' AND a.passed=false) " +
            "OR (:result='IN_PROGRESS' AND a.status='IN_PROGRESS')) " +
            "AND (:fromDate IS NULL OR a.startedAt>=:fromDate) AND (:toDate IS NULL OR a.startedAt<:toDate)",
            countQuery = "SELECT COUNT(a) FROM QuizAttempt a JOIN a.quiz q WHERE a.user.id=:userId " +
            "AND (:category IS NULL OR q.quizCategory=:category) AND (:quizType IS NULL OR q.quizType=:quizType) " +
            "AND (:format IS NULL OR q.format=:format) AND (:deckId IS NULL OR q.deck.id=:deckId) " +
            "AND (:result IS NULL OR (:result='PASSED' AND a.passed=true) OR (:result='FAILED' AND a.passed=false) " +
            "OR (:result='IN_PROGRESS' AND a.status='IN_PROGRESS')) " +
            "AND (:fromDate IS NULL OR a.startedAt>=:fromDate) AND (:toDate IS NULL OR a.startedAt<:toDate)")
    Page<QuizAttempt> searchMyAttempts(@Param("userId") Long userId, @Param("category") QuizCategory category,
            @Param("quizType") com.lela.Quiz.domain.QuizType quizType,
            @Param("format") com.lela.Quiz.domain.QuizFormat format, @Param("deckId") Long deckId,
            @Param("result") String result, @Param("fromDate") java.time.LocalDateTime fromDate,
            @Param("toDate") java.time.LocalDateTime toDate, Pageable pageable);

    @Query("SELECT COALESCE(MAX(a.attemptNumber), 0) FROM QuizAttempt a WHERE a.user.id = :userId AND a.quiz.id = :quizId")
    Integer findMaxAttemptNumber(@Param("userId") Long userId, @Param("quizId") Long quizId);

    boolean existsByUserIdAndQuizQuizCategoryAndStatusIn(Long userId, QuizCategory category, List<QuizAttemptStatus> statuses);

    boolean existsByUserIdAndQuizIdAndStatusIn(Long userId, Long quizId, List<QuizAttemptStatus> statuses);

    @Query("SELECT a FROM QuizAttempt a WHERE a.user.id = :userId AND a.quiz.quizCategory = 'FINAL' AND a.status IN ('SUBMITTED')")
    List<QuizAttempt> findFinalAttemptsByUserId(@Param("userId") Long userId);

    List<QuizAttempt> findByUserIdAndQuizQuizCategoryAndQuizLevelIdOrderByStartedAtDesc(Long userId, QuizCategory category, Long levelId);

    List<QuizAttempt> findByUserIdAndQuizIdOrderByStartedAtDesc(Long userId, Long quizId);

    List<QuizAttempt> findByUserIdAndQuizIdInOrderByStartedAtDesc(Long userId, List<Long> quizIds);

    @Query("SELECT a FROM QuizAttempt a JOIN FETCH a.quiz WHERE a.user.id = :userId")
    List<QuizAttempt> findAllByUserIdWithQuiz(@Param("userId") Long userId);

    long countByUserId(Long userId);

    long countByUserIdAndPassedTrue(Long userId);

    @Query("SELECT COUNT(a) FROM QuizAttempt a WHERE a.user.id = :userId AND a.quiz.deck.id = :deckId " +
           "AND a.submittedAt >= :start AND a.submittedAt < :end AND a.id != :currentAttemptId")
    long countSubmittedDeckAttemptsOnDate(
            @Param("userId") Long userId,
            @Param("deckId") Long deckId,
            @Param("start") java.time.LocalDateTime start,
            @Param("end") java.time.LocalDateTime end,
            @Param("currentAttemptId") Long currentAttemptId);

    @Query("SELECT COUNT(a) FROM QuizAttempt a WHERE a.user.id = :userId AND a.quiz.deck.id = :deckId " +
           "AND a.passed = true AND a.submittedAt < :start")
    long countPassedDeckAttemptsBefore(
            @Param("userId") Long userId,
            @Param("deckId") Long deckId,
            @Param("start") java.time.LocalDateTime start);
}
