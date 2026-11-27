package com.lela.flashcard;

import com.lela.Quiz.decktest.DeckCardFilter;
import com.lela.cardprogress.CardProgressRepository;
import com.lela.cardprogress.domain.CardProgress;
import com.lela.cardprogress.domain.CardProgressState;
import com.lela.flashcard.domain.Flashcard;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;

import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Nguồn dùng chung để lọc thẻ hợp lệ qua {@link DeckCardFilter} và tính tiến độ/thống kê
 * nhất quán cho người học mà không gây N+1 query.
 */
@Service
@RequiredArgsConstructor
public class DeckValidCardService {

    private static final Comparator<Flashcard> CANONICAL_CARD_ORDER =
            Comparator.comparing(Flashcard::getId, Comparator.nullsLast(Long::compareTo));

    private final FlashcardRepository flashcardRepository;
    private final CardProgressRepository cardProgressRepository;
    private final DeckCardFilter deckCardFilter;

    public record ValidProgressStats(long totalCards, long masteredCards, long learningCards, long relearningCards) {
    }

    /**
     * Chỉ admin mới được xem toàn bộ thẻ thô (kể cả placeholder) tại màn quản trị.
     */
    public boolean isAdminView() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !auth.isAuthenticated()) {
            return false;
        }
        for (GrantedAuthority authority : auth.getAuthorities()) {
            String role = authority.getAuthority();
            if ("ROLE_ADMIN".equals(role) || "ADMIN".equals(role)) {
                return true;
            }
        }
        return false;
    }

    public boolean isValidCard(Flashcard card) {
        return deckCardFilter.isValidCard(card);
    }

    /**
     * Sắp xếp theo id tăng dần trước khi khử trùng để luôn chọn cùng 1 thẻ đại diện với DeckTest.
     */
    public List<Flashcard> filterValidCards(List<Flashcard> rawCards) {
        if (rawCards == null || rawCards.isEmpty()) {
            return Collections.emptyList();
        }
        List<Flashcard> sorted = rawCards.stream()
                .filter(Objects::nonNull)
                .sorted(CANONICAL_CARD_ORDER)
                .toList();
        return deckCardFilter.filterValidCards(sorted);
    }

    public List<Flashcard> getValidCards(Long deckId) {
        if (deckId == null) {
            return Collections.emptyList();
        }
        return filterValidCards(flashcardRepository.findAllByDeckIdAndIsActiveTrue(deckId));
    }

    public Set<Long> getValidCardIds(Long deckId) {
        return extractCardIds(getValidCards(deckId));
    }

    public Map<Long, List<Flashcard>> getValidCardsByDeckIds(Collection<Long> deckIds) {
        if (deckIds == null || deckIds.isEmpty()) {
            return Collections.emptyMap();
        }
        List<Long> uniqueIds = deckIds.stream().filter(Objects::nonNull).distinct().toList();
        if (uniqueIds.isEmpty()) {
            return Collections.emptyMap();
        }

        List<Flashcard> rawCards = flashcardRepository.findAllByDeckIdInAndIsActiveTrue(uniqueIds);
        Map<Long, List<Flashcard>> rawByDeck = new HashMap<>();
        if (rawCards != null) {
            for (Flashcard card : rawCards) {
                if (card != null && card.getDeck() != null && card.getDeck().getId() != null) {
                    rawByDeck.computeIfAbsent(card.getDeck().getId(), ignored -> new java.util.ArrayList<>())
                            .add(card);
                }
            }
        }

        Map<Long, List<Flashcard>> validByDeck = new LinkedHashMap<>();
        for (Long deckId : uniqueIds) {
            validByDeck.put(deckId, filterValidCards(rawByDeck.getOrDefault(deckId, Collections.emptyList())));
        }
        return validByDeck;
    }

    public Map<Long, Integer> getValidCardCountsByDeckIds(Collection<Long> deckIds) {
        Map<Long, List<Flashcard>> validByDeck = getValidCardsByDeckIds(deckIds);
        Map<Long, Integer> counts = new LinkedHashMap<>();
        validByDeck.forEach((deckId, cards) -> counts.put(deckId, cards.size()));
        return counts;
    }

    public Map<Long, Integer> getValidMasteredCountsByDeckIds(
            Long userId,
            Map<Long, List<Flashcard>> validCardsByDeckId
    ) {
        if (userId == null || validCardsByDeckId == null || validCardsByDeckId.isEmpty()) {
            return Collections.emptyMap();
        }

        Map<Long, Set<Long>> validIdsByDeck = new HashMap<>();
        validCardsByDeckId.forEach((deckId, cards) -> validIdsByDeck.put(deckId, extractCardIds(cards)));

        List<CardProgress> progresses = cardProgressRepository.findAllByUserIdAndCardDeckIdInWithCard(
                userId,
                validCardsByDeckId.keySet()
        );
        Map<Long, Set<Long>> masteredCardIdsByDeck = new HashMap<>();
        if (progresses != null) {
            for (CardProgress cp : progresses) {
                if (cp == null || cp.getState() != CardProgressState.REVIEW || cp.getCard() == null) {
                    continue;
                }
                Flashcard card = cp.getCard();
                if (card.getId() == null || card.getDeck() == null || card.getDeck().getId() == null) {
                    continue;
                }
                Long deckId = card.getDeck().getId();
                Set<Long> validIds = validIdsByDeck.get(deckId);
                if (validIds != null && validIds.contains(card.getId())) {
                    masteredCardIdsByDeck.computeIfAbsent(deckId, ignored -> new HashSet<>())
                            .add(card.getId());
                }
            }
        }

        Map<Long, Integer> counts = new LinkedHashMap<>();
        for (Long deckId : validCardsByDeckId.keySet()) {
            counts.put(deckId, masteredCardIdsByDeck.getOrDefault(deckId, Collections.emptySet()).size());
        }
        return counts;
    }

    public ValidProgressStats getValidUserProgressStats(Long userId) {
        if (userId == null) {
            return new ValidProgressStats(0L, 0L, 0L, 0L);
        }
        List<CardProgress> allProgress = cardProgressRepository.findAllByUserIdWithCardAndDeck(userId);
        if (allProgress == null || allProgress.isEmpty()) {
            return new ValidProgressStats(0L, 0L, 0L, 0L);
        }

        Set<Long> deckIds = allProgress.stream()
                .map(CardProgress::getCard)
                .filter(Objects::nonNull)
                .map(Flashcard::getDeck)
                .filter(Objects::nonNull)
                .map(deck -> deck.getId())
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());

        Map<Long, Set<Long>> validIdsByDeck = new HashMap<>();
        if (!deckIds.isEmpty()) {
            getValidCardsByDeckIds(deckIds)
                    .forEach((deckId, cards) -> validIdsByDeck.put(deckId, extractCardIds(cards)));
        }

        Set<Long> seenCardIds = new HashSet<>();
        long total = 0L;
        long mastered = 0L;
        long learning = 0L;
        long relearning = 0L;

        for (CardProgress cp : allProgress) {
            if (cp == null || cp.getCard() == null) {
                continue;
            }
            Flashcard card = cp.getCard();
            if (!isCardIncludedInProgress(card, validIdsByDeck)) {
                continue;
            }
            if (card.getId() != null && !seenCardIds.add(card.getId())) {
                continue;
            }
            total++;
            if (cp.getState() == CardProgressState.REVIEW) {
                mastered++;
            } else if (cp.getState() == CardProgressState.LEARNING) {
                learning++;
            } else if (cp.getState() == CardProgressState.RELEARNING) {
                relearning++;
            }
        }
        return new ValidProgressStats(total, mastered, learning, relearning);
    }

    private boolean isCardIncludedInProgress(Flashcard card, Map<Long, Set<Long>> validIdsByDeck) {
        if (card.getDeck() != null && card.getDeck().getId() != null) {
            return card.getId() != null
                    && validIdsByDeck.getOrDefault(card.getDeck().getId(), Collections.emptySet()).contains(card.getId());
        }
        return deckCardFilter.isValidCard(card);
    }

    private Set<Long> extractCardIds(List<Flashcard> cards) {
        if (cards == null || cards.isEmpty()) {
            return Collections.emptySet();
        }
        return cards.stream()
                .map(Flashcard::getId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
    }
}
