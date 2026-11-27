package com.lela.deckenrollment;

import com.lela.common.exception.NotFoundExeception;
import com.lela.deck.domain.Deck;
import com.lela.deckenrollment.domain.DeckEnrollment;
import com.lela.deckenrollment.domain.DeckEnrollmentStatus;
import com.lela.deckenrollment.dto.DeckEnrollmentRequest;
import com.lela.deckenrollment.dto.DeckEnrollmentResponse;
import com.lela.users.UsersRepository;
import com.lela.users.domain.Users;
import jakarta.persistence.EntityManager;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.scheduling.annotation.Async;
import com.lela.cardprogress.event.CardProgressEvent;

import java.time.LocalDateTime;

@Service
@RequiredArgsConstructor
public class DeckEnrollmentServiceImpl implements DeckEnrollmentService {

    private final DeckEnrollmentRepository repository;
    private final UsersRepository usersRepository; // Inject để tự lấy ID từ Username
    private final EntityManager entityManager;
    private final com.lela.flashcard.DeckValidCardService deckValidCardService;


    private Long getCurrentUserId() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !auth.isAuthenticated() || "anonymousUser".equals(auth.getPrincipal())) {
            throw new RuntimeException("Bạn cần đăng nhập để thực hiện hành động này.");
        }

        // Nhóm lưu username trong token, ta dùng username để tìm ID trong DB
        String username = auth.getName();
        return usersRepository.findByUsername(username)
                .orElseThrow(() -> new RuntimeException("Không tìm thấy người dùng: " + username))
                .getId();
    }

    @Override
    @Transactional
    public DeckEnrollmentResponse enrollDeck(DeckEnrollmentRequest request) {
        Long userId = getCurrentUserId();

        // 1. Kiểm tra tồn tại
        DeckEnrollment enrollment = repository.findByUserIdAndDeckId(userId, request.getDeckId())
                .orElse(null);

        // 2. Nếu mới thì tạo, nếu cũ mà bị DROPPED/PAUSED thì kích hoạt lại
        if (enrollment == null) {
            enrollment = new DeckEnrollment();
            enrollment.setUser(entityManager.getReference(Users.class, userId));
            enrollment.setDeck(entityManager.getReference(Deck.class, request.getDeckId()));
            enrollment.setEnrolledAt(LocalDateTime.now());
            enrollment.setStatus(DeckEnrollmentStatus.ACTIVE);

            // Tăng số lượng người học (enrollmentCount)
            entityManager.createQuery("UPDATE Deck d SET d.enrollmentCount = d.enrollmentCount + 1 WHERE d.id = :deckId")
                    .setParameter("deckId", request.getDeckId())
                    .executeUpdate();

            // Khởi tạo tiến độ cho lần học đầu tiên
            initializeCardProgressForEnrolledDeck(userId, request.getDeckId());
        } else if (!DeckEnrollmentStatus.ACTIVE.equals(enrollment.getStatus())) {
            enrollment.setStatus(DeckEnrollmentStatus.ACTIVE);
        }

        return toEnrollmentResponse(repository.save(enrollment));
    }

    @Override
    @Transactional
    public DeckEnrollmentResponse updateStatus(DeckEnrollmentRequest request) {
        Long userId = getCurrentUserId();

        DeckEnrollment enrollment = repository.findByUserIdAndDeckId(userId, request.getDeckId())
                .orElseThrow(() -> new NotFoundExeception("Không tìm thấy thông tin đăng ký bộ thẻ học này."));

        if (request.getStatus() != null) {
            enrollment.setStatus(request.getStatus());
            switch (request.getStatus()) {
                case PAUSED -> enrollment.setPausedAt(LocalDateTime.now());
                case COMPLETED -> enrollment.setCompletedAt(LocalDateTime.now());
                case DROPPED -> enrollment.setDroppedAt(LocalDateTime.now());
                case ACTIVE -> {}
            }
        }
        return toEnrollmentResponse(repository.save(enrollment));
    }

    @Override
    @Transactional(readOnly = true)
    public Page<DeckEnrollmentResponse> getUserEnrollList(Pageable pageable) {
        Long userId = getCurrentUserId();
        return mapEnrollmentPage(userId, repository.findByUserId(userId, pageable));
    }

    @Override
    @Transactional(readOnly = true)
    public Page<DeckEnrollmentResponse> getReviewToday(Pageable pageable) {
        Long userId = getCurrentUserId();
        return mapEnrollmentPage(userId, repository.findByUserIdAndNextReviewAtLessThanEqual(userId, LocalDateTime.now(), pageable));
    }

    private void initializeCardProgressForEnrolledDeck(Long userId, Long deckId) {
        java.util.Set<Long> validCardIds = deckValidCardService.getValidCardIds(deckId);
        if (validCardIds.isEmpty()) {
            return;
        }
        String sql = "INSERT INTO card_progress (user_id, card_id, state, ease_factor, interval_days, repetitions, total_reviews, created_at, updated_at) " +
                "SELECT :userId, f.id, 'NEW', 2.50, 0, 0, 0, NOW(), NOW() " +
                "FROM flashcards f WHERE f.deck_id = :deckId AND f.id IN (:validCardIds) " +
                "ON DUPLICATE KEY UPDATE updated_at = NOW()";

        entityManager.createNativeQuery(sql)
                .setParameter("userId", userId)
                .setParameter("deckId", deckId)
                .setParameter("validCardIds", validCardIds)
                .executeUpdate();
    }

    private DeckEnrollmentResponse toEnrollmentResponse(DeckEnrollment enrollment) {
        if (enrollment == null || enrollment.getDeck() == null || enrollment.getDeck().getId() == null) {
            return mapToResponse(enrollment, java.util.Collections.emptyMap(), java.util.Collections.emptyMap());
        }
        Long deckId = enrollment.getDeck().getId();
        Long userId = enrollment.getUser() != null ? enrollment.getUser().getId() : null;
        java.util.Map<Long, java.util.List<com.lela.flashcard.domain.Flashcard>> validByDeck =
                deckValidCardService.getValidCardsByDeckIds(java.util.List.of(deckId));
        java.util.Map<Long, Integer> masteredByDeck =
                deckValidCardService.getValidMasteredCountsByDeckIds(userId, validByDeck);
        return mapToResponse(enrollment, validByDeck, masteredByDeck);
    }

    private Page<DeckEnrollmentResponse> mapEnrollmentPage(Long userId, Page<DeckEnrollment> page) {
        java.util.List<Long> deckIds = page.getContent().stream()
                .map(DeckEnrollment::getDeck)
                .filter(java.util.Objects::nonNull)
                .map(Deck::getId)
                .filter(java.util.Objects::nonNull)
                .distinct()
                .toList();
        java.util.Map<Long, java.util.List<com.lela.flashcard.domain.Flashcard>> validByDeck =
                deckValidCardService.getValidCardsByDeckIds(deckIds);
        java.util.Map<Long, Integer> masteredByDeck =
                deckValidCardService.getValidMasteredCountsByDeckIds(userId, validByDeck);
        return page.map(entity -> mapToResponse(entity, validByDeck, masteredByDeck));
    }

    private DeckEnrollmentResponse mapToResponse(
            DeckEnrollment entity,
            java.util.Map<Long, java.util.List<com.lela.flashcard.domain.Flashcard>> validByDeck,
            java.util.Map<Long, Integer> masteredByDeck
    ) {
        DeckEnrollmentResponse response = new DeckEnrollmentResponse();
        response.setId(entity.getId());
        response.setStatus(entity.getStatus());
        response.setEnrolledAt(entity.getEnrolledAt());
        response.setPausedAt(entity.getPausedAt());
        response.setCompletedAt(entity.getCompletedAt());
        response.setDroppedAt(entity.getDroppedAt());
        response.setLastStudiedAt(entity.getLastStudiedAt());
        response.setNextReviewAt(entity.getNextReviewAt());
        response.setNote(entity.getNote());
        response.setCreatedAt(entity.getCreatedAt());
        response.setUpdatedAt(entity.getUpdatedAt());

        if (entity.getUser() != null) {
            response.setUserId(entity.getUser().getId());
        }
        if (entity.getDeck() != null) {
            Long deckId = entity.getDeck().getId();
            int validTotal = validByDeck.getOrDefault(deckId, java.util.Collections.emptyList()).size();
            int validMastered = masteredByDeck.getOrDefault(deckId, 0);
            response.setDeckId(deckId);
            response.setDeckTitle(entity.getDeck().getTitle());
            response.setDeckSlug(entity.getDeck().getSlug());
            response.setDeckCoverImageUrl(entity.getDeck().getCoverImageUrl());
            response.setDeckTotalCards(validTotal);
            response.setMasteredCards(Math.min(validTotal, validMastered));
            response.setDeckDifficulty(entity.getDeck().getDifficulty());
            if (entity.getDeck().getLevel() != null) {
                response.setDeckLevelName(entity.getDeck().getLevel().getName());
                response.setDeckLevelCode(entity.getDeck().getLevel().getCode());
            }
        } else {
            response.setMasteredCards(0);
        }
        return response;
    }

    @Async
    @org.springframework.transaction.event.TransactionalEventListener(
            phase = org.springframework.transaction.event.TransactionPhase.AFTER_COMMIT,
            fallbackExecution = true
    )
    @Transactional(propagation = org.springframework.transaction.annotation.Propagation.REQUIRES_NEW)
    public void handleCardProgressEvent(CardProgressEvent event) {
        repository.findByUserIdAndDeckId(event.getUserId(), event.getDeckId()).ifPresent(enrollment -> {
            java.util.Map<Long, java.util.List<com.lela.flashcard.domain.Flashcard>> validByDeck =
                    deckValidCardService.getValidCardsByDeckIds(java.util.List.of(event.getDeckId()));
            int validMastered = deckValidCardService.getValidMasteredCountsByDeckIds(event.getUserId(), validByDeck)
                    .getOrDefault(event.getDeckId(), 0);
            enrollment.setMasteredCards(validMastered);
            repository.save(enrollment);
        });
    }
}