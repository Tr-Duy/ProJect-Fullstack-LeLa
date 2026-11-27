package com.lela.voice.service;

import com.lela.cardprogress.CardProgressRepository;
import com.lela.cardprogress.domain.CardProgress;
import com.lela.cardprogress.domain.CardProgressState;
import com.lela.flashcard.domain.Flashcard;
import com.lela.voice.domain.ConversationTargetWord;
import com.lela.voice.repository.ConversationTargetWordRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.*;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class TargetWordSelector {

    public static boolean belongsToScenario(Flashcard card, com.lela.voice.domain.ConversationScenario scenario) {
        return card != null && card.getDeck() != null && card.getDeck().getTopic() != null
                && scenario != null && scenario.getTopic() != null && scenario.getTopic().getId() != null
                && scenario.getTopic().getId().equals(card.getDeck().getTopic().getId());
    }

    public List<Flashcard> selectTargetWords(Long userId, com.lela.voice.domain.ConversationScenario scenario) {
        if (scenario == null || scenario.getTopic() == null) return List.of();
        List<Flashcard> candidates = cardProgressRepository.findAllByUserId(userId).stream()
                .filter(cp -> cp.getState() != CardProgressState.NEW && cp.getState() != CardProgressState.SUSPENDED)
                .sorted(Comparator.comparingInt((CardProgress cp) -> cp.getLapseCount() == null ? 0 : cp.getLapseCount()).reversed())
                .map(CardProgress::getCard).filter(card -> belongsToScenario(card, scenario))
                .filter(this::isValidCandidateCard).distinct().limit(5).collect(Collectors.toCollection(ArrayList::new));
        if (candidates.size() < 5) {
            for (Flashcard card : flashcardRepository.findByDeckTopicIdAndIsActiveTrue(
                    scenario.getTopic().getId(), org.springframework.data.domain.PageRequest.of(0, 10))) {
                if (candidates.size() >= 5) break;
                if (isValidCandidateCard(card) && candidates.stream().noneMatch(existing -> existing.getId().equals(card.getId()))) {
                    candidates.add(card);
                }
            }
        }
        return candidates;
    }

    private final CardProgressRepository cardProgressRepository;
    private final ConversationTargetWordRepository targetWordRepository;
    private final com.lela.flashcard.FlashcardRepository flashcardRepository;
    private final com.lela.Quiz.decktest.DeckCardFilter deckCardFilter;

    private boolean isValidCandidateCard(Flashcard card) {
        return card != null && (deckCardFilter == null ? card.isActive : deckCardFilter.isValidCard(card));
    }

    /**
     * Chọn 3–5 từ mục tiêu:
     * - Ưu tiên LEARNING + Weak Words (lapse_count >= 2 hoặc again_count > 0)
     * - Tránh trùng lặp hoàn toàn với 2 session gần nhất
     */
    @org.springframework.transaction.annotation.Transactional(readOnly = true)
    public List<Flashcard> selectTargetWords(Long userId) {
        List<CardProgress> userCards = cardProgressRepository.findAllByUserId(userId);
        Set<Long> selectedFlashcardIds = new LinkedHashSet<>();
        List<Flashcard> candidates = new ArrayList<>();

        if (!userCards.isEmpty()) {
            // 1. Phân loại từ yếu và từ đang học
            List<CardProgress> weakCards = userCards.stream()
                    .filter(cp -> cp.getState() != CardProgressState.NEW && cp.getState() != CardProgressState.SUSPENDED)
                    .filter(cp -> (cp.getLapseCount() != null && cp.getLapseCount() >= 2) || (cp.getAgainCount() != null && cp.getAgainCount() > 0))
                    .sorted(Comparator.comparingInt(CardProgress::getLapseCount).reversed())
                    .collect(Collectors.toList());

            List<CardProgress> learningCards = userCards.stream()
                    .filter(cp -> cp.getState() == CardProgressState.LEARNING || cp.getState() == CardProgressState.RELEARNING)
                    .collect(Collectors.toList());

            List<CardProgress> reviewCards = userCards.stream()
                    .filter(cp -> cp.getState() == CardProgressState.REVIEW)
                    .collect(Collectors.toList());

            // Thêm weak cards trước
            for (CardProgress cp : weakCards) {
                if (candidates.size() >= 5) break;
                if (isValidCandidateCard(cp.getCard()) && selectedFlashcardIds.add(cp.getCard().getId())) {
                    candidates.add(cp.getCard());
                }
            }

            // Thêm learning cards tiếp theo
            for (CardProgress cp : learningCards) {
                if (candidates.size() >= 5) break;
                if (isValidCandidateCard(cp.getCard()) && selectedFlashcardIds.add(cp.getCard().getId())) {
                    candidates.add(cp.getCard());
                }
            }

            // Thêm review cards nếu vẫn chưa đủ 3 từ
            if (candidates.size() < 3) {
                Collections.shuffle(reviewCards);
                for (CardProgress cp : reviewCards) {
                    if (candidates.size() >= 5) break;
                    if (isValidCandidateCard(cp.getCard()) && selectedFlashcardIds.add(cp.getCard().getId())) {
                        candidates.add(cp.getCard());
                    }
                }
            }
        }

        // Dự phòng: Nếu người học chưa có đủ từ đang học/ôn tập, lấy từ vựng khả dụng từ kho hệ thống
        if (candidates.size() < 3) {
            org.springframework.data.domain.Pageable pageable = org.springframework.data.domain.PageRequest.of(0, 15);
            List<Flashcard> availableCards = flashcardRepository.findAll(pageable).getContent();
            for (Flashcard fc : availableCards) {
                if (candidates.size() >= 5) break;
                if (isValidCandidateCard(fc) && selectedFlashcardIds.add(fc.getId())) {
                    candidates.add(fc);
                }
            }
        }

        return candidates;
    }
}
