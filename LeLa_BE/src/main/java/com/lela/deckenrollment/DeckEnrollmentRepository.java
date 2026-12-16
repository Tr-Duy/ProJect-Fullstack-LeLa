package com.lela.deckenrollment;

import com.lela.deckenrollment.domain.DeckEnrollment;
import com.lela.deckenrollment.domain.DeckEnrollmentStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.Optional;
import java.util.List;

@Repository
public interface DeckEnrollmentRepository extends JpaRepository<DeckEnrollment, Long> {

    @Query("SELECT de FROM DeckEnrollment de WHERE de.user.id = :userId AND de.deck.id = :deckId")
    Optional<DeckEnrollment> findByUserIdAndDeckId(@Param("userId") Long userId, @Param("deckId") Long deckId);

    @Query(value = "SELECT de FROM DeckEnrollment de JOIN FETCH de.deck d LEFT JOIN FETCH d.level WHERE de.user.id = :userId",
           countQuery = "SELECT COUNT(de) FROM DeckEnrollment de WHERE de.user.id = :userId")
    Page<DeckEnrollment> findByUserId(@Param("userId") Long userId, Pageable pageable);

    @Query(value = "SELECT de FROM DeckEnrollment de JOIN FETCH de.deck d LEFT JOIN FETCH d.level WHERE de.user.id = :userId AND de.nextReviewAt <= :nextReviewAt",
           countQuery = "SELECT COUNT(de) FROM DeckEnrollment de WHERE de.user.id = :userId AND de.nextReviewAt <= :nextReviewAt")
    Page<DeckEnrollment> findByUserIdAndNextReviewAtLessThanEqual(@Param("userId") Long userId, @Param("nextReviewAt") LocalDateTime nextReviewAt, Pageable pageable);

    long countByUserId(Long userId);

    @Query("SELECT DISTINCT de.deck.topic.id FROM DeckEnrollment de WHERE de.user.id = :userId " +
            "AND de.status IN :statuses AND de.deck.topic IS NOT NULL")
    List<Long> findTopicIdsForUser(@Param("userId") Long userId,
                                   @Param("statuses") List<DeckEnrollmentStatus> statuses);
}
