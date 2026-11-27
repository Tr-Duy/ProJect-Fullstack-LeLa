package com.lela.cardprogress;

import com.lela.auth.JwtService;
import com.lela.cardprogress.domain.CardProgress;
import com.lela.cardprogress.domain.CardProgressState;
import com.lela.cardprogress.domain.ReviewableCardState;
import com.lela.cardprogress.dto.CardProgressResponse;
import com.lela.cardprogress.dto.CardProgressSummaryRepponse;
import com.lela.common.exception.NotFoundExeception;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.modelmapper.ModelMapper;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.time.LocalDateTime;

@Service
@RequiredArgsConstructor
public class CardProgressServiceImpl implements CardProgressService {

    private final CardProgressRepository repository;
    private final ModelMapper modelMapper;
    private final JwtService jwtService;
    private final HttpServletRequest request;
    private final com.lela.flashcard.DeckValidCardService deckValidCardService;

    private Long getCurrentUserId() {
        String authHeader = request.getHeader("Authorization");
        if (authHeader != null && authHeader.startsWith("Bearer ")) {
            String token = authHeader.substring(7);
            return jwtService.parseClaims(token).get("userId", Long.class);
        }
        throw new IllegalStateException("Không tìm thấy thông tin xác thực");
    }

    @Override
    @Transactional(readOnly = true)
    public Page<CardProgressSummaryRepponse> getProgressByDeck(Long deckId, Pageable pageable) {
        deckValidCardService.assertCanAccessDeck(deckId);
        return filterAndPaginateByDeck(
                deckId,
                repository.findByUserIdAndDeckId(getCurrentUserId(), deckId, Pageable.unpaged()).getContent(),
                pageable
        );
    }

    @Override
    @Transactional(readOnly = true)
    public Page<CardProgressSummaryRepponse> getReviewCards(Long deckId, Pageable pageable) {
        deckValidCardService.assertCanAccessDeck(deckId);
        return filterAndPaginateByDeck(
                deckId,
                repository.findReviewCards(getCurrentUserId(), deckId, LocalDateTime.now(), Pageable.unpaged()).getContent(),
                pageable
        );
    }

    @Override
    @Transactional(readOnly = true)
    public Page<CardProgressSummaryRepponse> getNewCards(Long deckId, Pageable pageable) {
        deckValidCardService.assertCanAccessDeck(deckId);
        return filterAndPaginateByDeck(
                deckId,
                repository.findNewCards(getCurrentUserId(), deckId, CardProgressState.NEW, Pageable.unpaged()).getContent(),
                pageable
        );
    }

    private Page<CardProgressSummaryRepponse> filterAndPaginateByDeck(
            Long deckId,
            java.util.List<CardProgress> items,
            Pageable pageable
    ) {
        if (items == null || items.isEmpty()) {
            return new org.springframework.data.domain.PageImpl<>(
                    java.util.Collections.emptyList(),
                    pageable != null ? pageable : Pageable.unpaged(),
                    0
            );
        }
        java.util.Set<Long> validCardIds = deckValidCardService.getValidCardIds(deckId);
        java.util.List<CardProgressSummaryRepponse> filtered = items.stream()
                .filter(cp -> cp.getCard() != null && validCardIds.contains(cp.getCard().getId()))
                .map(this::mapToSummary)
                .toList();
        if (pageable == null || pageable.isUnpaged()) {
            return new org.springframework.data.domain.PageImpl<>(filtered);
        }
        int total = filtered.size();
        int start = (int) Math.min(pageable.getOffset(), total);
        int end = Math.min(start + pageable.getPageSize(), total);
        return new org.springframework.data.domain.PageImpl<>(filtered.subList(start, end), pageable, total);
    }

    @Override
    @Transactional(readOnly = true)
    public CardProgressResponse getProgressDetail(Long cardId) {
        CardProgress progress = getProgressOrThrow(cardId);
        return mapToResponse(progress);
    }

    @Override
    @Transactional
    public void suspendCard(Long cardId) {
        CardProgress progress = getProgressOrThrow(cardId);
        try {
            progress.setSuspendedFromState(ReviewableCardState.valueOf(progress.getState().name()));
        } catch (IllegalArgumentException e) {
            progress.setSuspendedFromState(ReviewableCardState.REVIEW);
        }
        progress.setState(CardProgressState.SUSPENDED);
        progress.setIntervalDays(CardProgressConstants.SUSPENDED_INTERVAL_DAYS);
        repository.save(progress);
    }

    @Override
    @Transactional
    public void resetProgress(Long cardId) {
        CardProgress progress = getProgressOrThrow(cardId);
        progress.setState(CardProgressState.NEW);
        progress.setEaseFactor(CardProgressConstants.DEFAULT_EASE_FACTOR);
        progress.setIntervalDays(0);
        progress.setRepetitions(0);
        progress.setLapseCount(0);
        progress.setLearningStep(0);
        progress.setScheduledDays(0);
        progress.setElapsedDays(0);
        progress.setDueAt(null);
        progress.setLastReviewedAt(null);
        progress.setLastRating(null);
        progress.setTotalReviews(0);
        progress.setCorrectCount(0);
        progress.setAgainCount(0);
        progress.setHardCount(0);
        progress.setGoodCount(0);
        progress.setEasyCount(0);
        progress.setAlgorithmVersion(CardProgressConstants.DEFAULT_ALGORITHM_VERSION);
        repository.save(progress);
    }

    private CardProgress getProgressOrThrow(Long cardId) {
        return repository.findByUserIdAndCardId(getCurrentUserId(), cardId)
                .orElseThrow(() -> new NotFoundExeception("Không tìm thấy dữ liệu tiến độ thẻ bài."));
    }

    private CardProgressSummaryRepponse mapToSummary(CardProgress entity) {
        return new CardProgressSummaryRepponse(
                entity.getId(),
                entity.getCard() != null ? entity.getCard().getId() : null,
                entity.getState(),
                entity.getDueAt(),
                entity.getUpdatedAt()
        );
    }

    private CardProgressResponse mapToResponse(CardProgress entity) {
        CardProgressResponse response = modelMapper.map(entity, CardProgressResponse.class);
        if (entity.getUser() != null) response.setUserId(entity.getUser().getId());
        if (entity.getCard() != null) response.setCardId(entity.getCard().getId());
        return response;
    }
}