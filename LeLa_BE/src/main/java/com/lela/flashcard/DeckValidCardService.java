package com.lela.flashcard;

import com.lela.Quiz.decktest.DeckCardFilter;
import com.lela.cardprogress.CardProgressRepository;
import com.lela.cardprogress.domain.CardProgress;
import com.lela.cardprogress.domain.CardProgressState;
import com.lela.deck.DeckRepository;
import com.lela.deck.domain.Deck;
import com.lela.deck.domain.DeckStatus;
import com.lela.deck.domain.DeckVisibility;
import com.lela.flashcard.domain.Flashcard;
import com.lela.users.UsersRepository;
import com.lela.users.domain.Users;
import lombok.RequiredArgsConstructor;
import org.hibernate.Hibernate;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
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
 * Nguồn dùng chung để lọc thẻ hợp lệ qua {@link DeckCardFilter} cho bộ thẻ hệ thống
 * và tính tiến độ/thống kê nhất quán cho người học mà không gây N+1 query.
 * Bộ thẻ do người học tự tạo (owner không phải admin/hệ thống) hoặc do chính chủ sở hữu xem
 * được miễn lọc để giữ nguyên thẻ tự tạo.
 */
@Service
@RequiredArgsConstructor
public class DeckValidCardService {

    private static final Comparator<Flashcard> CANONICAL_CARD_ORDER =
            Comparator.comparing(Flashcard::getId, Comparator.nullsLast(Long::compareTo));

    private static final Set<String> STAFF_ROLES = Set.of(
            "ROLE_ADMIN", "ADMIN",
            "ROLE_CONTENT_CREATOR", "CONTENT_CREATOR",
            "ROLE_MODERATOR", "MODERATOR"
    );

    private final FlashcardRepository flashcardRepository;
    private final CardProgressRepository cardProgressRepository;
    private final DeckCardFilter deckCardFilter;
    private final DeckRepository deckRepository;
    private final UsersRepository usersRepository;

    public record ValidProgressStats(long totalCards, long masteredCards, long learningCards, long relearningCards) {
    }

    /**
     * Admin / Content Creator / Moderator được xem toàn bộ thẻ thô (kể cả placeholder) tại màn quản trị.
     */
    public boolean isAdminView() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !auth.isAuthenticated()) {
            return false;
        }
        for (GrantedAuthority authority : auth.getAuthorities()) {
            String role = authority.getAuthority();
            if (role != null && STAFF_ROLES.contains(role.toUpperCase())) {
                return true;
            }
        }
        return false;
    }

    /**
     * Lấy user đang đăng nhập; ném AccessDeniedException (HTTP 403) nếu chưa xác thực.
     */
    public Users requireAuthenticatedUser() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !auth.isAuthenticated() || "anonymousUser".equals(auth.getPrincipal())) {
            throw new org.springframework.security.access.AccessDeniedException("Bạn cần đăng nhập để thực hiện thao tác này.");
        }
        return usersRepository.findByUsername(auth.getName())
                .orElseThrow(() -> new org.springframework.security.access.AccessDeniedException("Không tìm thấy tài khoản đang đăng nhập."));
    }

    /**
     * Chỉ chủ sở hữu bộ thẻ hoặc Admin/Staff mới được tạo, sửa, xóa hoặc sắp xếp lại bộ/thẻ.
     */
    public void assertCanManageDeck(Deck deck) {
        Users currentUser = requireAuthenticatedUser();
        if (isAdminView() || (currentUser.getRoleCodes() != null && currentUser.getRoleCodes().contains("ADMIN"))) {
            return;
        }
        if (deck != null && deck.getOwner() != null && currentUser.getId() != null
                && currentUser.getId().equals(deck.getOwner().getId())) {
            return;
        }
        throw new org.springframework.security.access.AccessDeniedException("Bạn không có quyền chỉnh sửa bộ thẻ này.");
    }

    public Users getOptionalCurrentUser() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !auth.isAuthenticated() || "anonymousUser".equals(auth.getPrincipal())) {
            return null;
        }
        return usersRepository.findByUsername(auth.getName()).orElse(null);
    }

    private boolean isStaffUser(Users user) {
        if (isAdminView()) {
            return true;
        }
        if (user == null || user.getRoleCodes() == null) {
            return false;
        }
        for (String role : user.getRoleCodes()) {
            if (role != null && STAFF_ROLES.contains(role.toUpperCase())) {
                return true;
            }
        }
        return false;
    }

    /**
     * Kiểm tra quyền xem/học một bộ thẻ:
     * - Bộ không PUBLISHED hoặc không PUBLIC chỉ chủ bộ hoặc staff mới xem được.
     * - Bộ không gắn examType/level thì Guest và mọi user xem được.
     * - Bộ TOEIC theo cấp độ yêu cầu user đã đăng nhập, có trình độ >= cấp độ bộ thẻ (trừ staff/chủ bộ).
     */
    public boolean canUserAccessDeck(Users user, Deck deck) {
        if (deck == null) {
            return false;
        }
        if (isStaffUser(user)) {
            return true;
        }
        if (user != null && deck.getOwner() != null && user.getId() != null
                && user.getId().equals(deck.getOwner().getId())) {
            return true;
        }
        if (deck.getStatus() != DeckStatus.PUBLISHED || deck.getVisibility() != DeckVisibility.PUBLIC) {
            return false;
        }
        if (deck.getExamType() == null && deck.getLevel() == null) {
            return true;
        }
        if (user == null) {
            return false;
        }
        if (user.getCurrentLevel() == null || deck.getLevel() == null) {
            return false;
        }
        Integer userOrder = user.getCurrentLevel().getDisplayOrder();
        Integer deckOrder = deck.getLevel().getDisplayOrder();
        if (userOrder == null || deckOrder == null) {
            return deck.getLevel().getId().equals(user.getCurrentLevel().getId());
        }
        return deckOrder <= userOrder;
    }

    public void assertCanAccessDeck(Deck deck) {
        if (deck == null) {
            return;
        }
        Users currentUser = getOptionalCurrentUser();
        if (canUserAccessDeck(currentUser, deck)) {
            return;
        }
        if (deck.getStatus() != DeckStatus.PUBLISHED || deck.getVisibility() != DeckVisibility.PUBLIC) {
            throw new org.springframework.security.access.AccessDeniedException(
                    "Bạn không có quyền truy cập bộ thẻ riêng tư hoặc chưa xuất bản này."
            );
        }
        if (currentUser == null) {
            throw new org.springframework.security.access.AccessDeniedException(
                    "Đăng nhập để học TOEIC theo đúng trình độ của bạn"
            );
        }
        if (currentUser.getCurrentLevel() == null) {
            throw new org.springframework.security.access.AccessDeniedException(
                    "Bạn chưa chọn trình độ TOEIC. Vui lòng chọn trình độ tại trang Onboarding."
            );
        }
        throw new org.springframework.security.access.AccessDeniedException(
                "Bạn không có quyền truy cập bộ thẻ TOEIC này. Vui lòng học các bộ thẻ đúng trình độ hiện tại của bạn."
        );
    }

    public void assertCanAccessDeck(Long deckId) {
        if (deckId == null) {
            return;
        }
        deckRepository.findById(deckId).ifPresent(this::assertCanAccessDeck);
    }

    public List<Flashcard> filterAccessibleAndVisibleMixedCards(List<Flashcard> rawCards) {
        if (rawCards == null || rawCards.isEmpty()) {
            return Collections.emptyList();
        }
        if (isAdminView()) {
            return sortCanonical(rawCards);
        }
        Users currentUser = getOptionalCurrentUser();
        Map<Long, Deck> resolvedDecks = resolveDeckMapForCards(rawCards);
        List<Flashcard> accessible = new ArrayList<>();
        for (Flashcard card : sortCanonical(rawCards)) {
            if (card == null || card.getDeck() == null || card.getDeck().getId() == null) {
                continue;
            }
            Deck deck = resolvedDecks.getOrDefault(card.getDeck().getId(), card.getDeck());
            if (deck != null && deck.isActive && canUserAccessDeck(currentUser, deck)) {
                accessible.add(card);
            }
        }
        return filterVisibleMixedCards(accessible);
    }

    private Map<Long, Deck> resolveDeckMapForCards(List<Flashcard> rawCards) {
        Map<Long, Deck> deckById = new LinkedHashMap<>();
        Set<Long> uninitializedDeckIds = new HashSet<>();
        for (Flashcard card : rawCards) {
            if (card != null && card.getDeck() != null && card.getDeck().getId() != null) {
                Deck d = card.getDeck();
                deckById.putIfAbsent(d.getId(), d);
                if (!Hibernate.isInitialized(d)) {
                    uninitializedDeckIds.add(d.getId());
                }
            }
        }
        if (!uninitializedDeckIds.isEmpty()) {
            List<Deck> loaded = deckRepository.findAllById(uninitializedDeckIds);
            if (loaded != null) {
                for (Deck d : loaded) {
                    if (d != null && d.getId() != null) {
                        deckById.put(d.getId(), d);
                    }
                }
            }
        }
        return deckById;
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
        List<Flashcard> sorted = sortCanonical(rawCards);
        return deckCardFilter.filterValidCards(sorted);
    }

    /**
     * Lọc thẻ theo ngữ cảnh người xem hiện tại cho 1 deck.
     * - Admin/Staff hoặc chủ bộ hoặc bộ do người học tự tạo: giữ đủ thẻ active.
     * - Bộ hệ thống (owner là admin hoặc chưa gắn owner): lọc qua {@link DeckCardFilter}.
     */
    public List<Flashcard> getValidCards(Deck deck) {
        if (deck == null || deck.getId() == null) {
            return Collections.emptyList();
        }
        List<Flashcard> raw = flashcardRepository.findAllByDeckIdAndIsActiveTrue(deck.getId());
        if (shouldFilterDeckForCurrentViewer(deck)) {
            return filterValidCards(raw);
        }
        return sortCanonical(raw);
    }

    public List<Flashcard> getValidCards(Long deckId) {
        if (deckId == null) {
            return Collections.emptyList();
        }
        Deck deck = deckRepository.findById(deckId).orElse(null);
        List<Flashcard> raw = flashcardRepository.findAllByDeckIdAndIsActiveTrue(deckId);
        if (shouldFilterDeckForCurrentViewer(deck)) {
            return filterValidCards(raw);
        }
        return sortCanonical(raw);
    }

    public Set<Long> getValidCardIds(Long deckId) {
        return extractCardIds(getValidCards(deckId));
    }

    public Map<Long, List<Flashcard>> getValidCardsByDecks(Collection<Deck> decks) {
        if (decks == null || decks.isEmpty()) {
            return Collections.emptyMap();
        }
        Map<Long, Deck> deckById = new LinkedHashMap<>();
        for (Deck d : decks) {
            if (d != null && d.getId() != null) {
                deckById.putIfAbsent(d.getId(), d);
            }
        }
        if (deckById.isEmpty()) {
            return Collections.emptyMap();
        }
        return resolveVisibleCardsByDeckMap(deckById, true);
    }

    public Map<Long, List<Flashcard>> getValidCardsByDeckIds(Collection<Long> deckIds) {
        if (deckIds == null || deckIds.isEmpty()) {
            return Collections.emptyMap();
        }
        List<Long> uniqueIds = deckIds.stream().filter(Objects::nonNull).distinct().toList();
        if (uniqueIds.isEmpty()) {
            return Collections.emptyMap();
        }
        Map<Long, Deck> deckById = new LinkedHashMap<>();
        List<Deck> loaded = deckRepository.findAllById(uniqueIds);
        if (loaded != null) {
            for (Deck d : loaded) {
                if (d != null && d.getId() != null) {
                    deckById.put(d.getId(), d);
                }
            }
        }
        for (Long id : uniqueIds) {
            deckById.putIfAbsent(id, null);
        }
        return resolveVisibleCardsByDeckMap(deckById, true);
    }

    public Map<Long, Integer> getValidCardCountsByDecks(Collection<Deck> decks) {
        Map<Long, List<Flashcard>> validByDeck = getValidCardsByDecks(decks);
        Map<Long, Integer> counts = new LinkedHashMap<>();
        validByDeck.forEach((deckId, cards) -> counts.put(deckId, cards.size()));
        return counts;
    }

    public Map<Long, Integer> getValidCardCountsByDeckIds(Collection<Long> deckIds) {
        Map<Long, List<Flashcard>> validByDeck = getValidCardsByDeckIds(deckIds);
        Map<Long, Integer> counts = new LinkedHashMap<>();
        validByDeck.forEach((deckId, cards) -> counts.put(deckId, cards.size()));
        return counts;
    }

    /**
     * Lọc danh sách thẻ trộn từ nhiều deck (ví dụ truy vấn theo tag): chỉ lọc những thẻ thuộc bộ hệ thống.
     */
    public List<Flashcard> filterVisibleMixedCards(List<Flashcard> rawCards) {
        if (rawCards == null || rawCards.isEmpty()) {
            return Collections.emptyList();
        }
        if (isAdminView()) {
            return sortCanonical(rawCards);
        }
        Map<Long, Deck> deckById = new LinkedHashMap<>();
        Set<Long> uninitializedDeckIds = new HashSet<>();
        for (Flashcard card : rawCards) {
            if (card != null && card.getDeck() != null && card.getDeck().getId() != null) {
                Deck d = card.getDeck();
                deckById.putIfAbsent(d.getId(), d);
                if (!Hibernate.isInitialized(d)) {
                    uninitializedDeckIds.add(d.getId());
                }
            }
        }
        if (!uninitializedDeckIds.isEmpty()) {
            List<Deck> loaded = deckRepository.findAllById(uninitializedDeckIds);
            if (loaded != null) {
                for (Deck d : loaded) {
                    if (d != null && d.getId() != null) {
                        deckById.put(d.getId(), d);
                    }
                }
            }
        }
        Set<Long> decksToFilter = findDeckIdsRequiringFilter(deckById, true);
        List<Flashcard> toFilter = new ArrayList<>();
        List<Flashcard> result = new ArrayList<>();
        for (Flashcard card : sortCanonical(rawCards)) {
            if (card == null) {
                continue;
            }
            Long deckId = card.getDeck() != null ? card.getDeck().getId() : null;
            if (deckId == null || decksToFilter.contains(deckId)) {
                toFilter.add(card);
            } else {
                result.add(card);
            }
        }
        if (!toFilter.isEmpty()) {
            result.addAll(deckCardFilter.filterValidCards(toFilter));
        }
        return sortCanonical(result);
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

        Map<Long, Deck> decksById = new LinkedHashMap<>();
        for (CardProgress cp : allProgress) {
            if (cp != null && cp.getCard() != null && cp.getCard().getDeck() != null && cp.getCard().getDeck().getId() != null) {
                decksById.putIfAbsent(cp.getCard().getDeck().getId(), cp.getCard().getDeck());
            }
        }

        Map<Long, Set<Long>> validIdsByDeck = new HashMap<>();
        if (!decksById.isEmpty()) {
            // Với stats cá nhân: luôn lọc bộ hệ thống kể cả khi tài khoản đang xem là admin; miễn lọc cho bộ do user tự tạo
            resolveVisibleCardsByDeckMap(decksById, false)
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

    private Map<Long, List<Flashcard>> resolveVisibleCardsByDeckMap(Map<Long, Deck> deckById, boolean respectViewerAdminRole) {
        Set<Long> decksToFilter = findDeckIdsRequiringFilter(deckById, respectViewerAdminRole);
        List<Flashcard> rawCards = flashcardRepository.findAllByDeckIdInAndIsActiveTrue(deckById.keySet());

        Map<Long, List<Flashcard>> rawByDeck = new HashMap<>();
        if (rawCards != null) {
            for (Flashcard card : rawCards) {
                if (card != null && card.getDeck() != null && card.getDeck().getId() != null) {
                    rawByDeck.computeIfAbsent(card.getDeck().getId(), ignored -> new ArrayList<>())
                            .add(card);
                }
            }
        }

        Map<Long, List<Flashcard>> result = new LinkedHashMap<>();
        for (Long deckId : deckById.keySet()) {
            List<Flashcard> cards = rawByDeck.getOrDefault(deckId, Collections.emptyList());
            if (decksToFilter.contains(deckId)) {
                result.put(deckId, filterValidCards(cards));
            } else {
                result.put(deckId, sortCanonical(cards));
            }
        }
        return result;
    }

    private boolean shouldFilterDeckForCurrentViewer(Deck deck) {
        if (isAdminView()) {
            return false;
        }
        if (deck == null || deck.getOwner() == null) {
            return true;
        }
        Users owner = resolveOwnerWithRolesIfNeeded(deck.getOwner());
        if (isCurrentAuthenticatedUser(owner)) {
            return false;
        }
        return isAdminSystemOwner(owner);
    }

    private Set<Long> findDeckIdsRequiringFilter(Map<Long, Deck> deckById, boolean respectViewerAdminRole) {
        if (respectViewerAdminRole && isAdminView()) {
            return Collections.emptySet();
        }

        Set<Long> ownerIdsToFetch = new HashSet<>();
        for (Deck deck : deckById.values()) {
            if (deck == null || deck.getOwner() == null) {
                continue;
            }
            Users owner = deck.getOwner();
            if (!isOwnerLoadedInMemory(owner) && owner.getId() != null) {
                ownerIdsToFetch.add(owner.getId());
            }
        }

        Map<Long, Users> loadedOwners = new HashMap<>();
        if (!ownerIdsToFetch.isEmpty()) {
            List<Users> fetched = usersRepository.findAllByIdInWithRoles(ownerIdsToFetch);
            if (fetched != null) {
                for (Users u : fetched) {
                    if (u != null && u.getId() != null) {
                        loadedOwners.put(u.getId(), u);
                    }
                }
            }
        }

        Set<Long> filterSet = new HashSet<>();
        for (Map.Entry<Long, Deck> entry : deckById.entrySet()) {
            Deck deck = entry.getValue();
            if (deck == null || deck.getOwner() == null) {
                filterSet.add(entry.getKey());
                continue;
            }
            Users owner = deck.getOwner();
            if (!isOwnerLoadedInMemory(owner) && owner.getId() != null) {
                owner = loadedOwners.getOrDefault(owner.getId(), owner);
            }
            if (respectViewerAdminRole && isCurrentAuthenticatedUser(owner)) {
                continue;
            }
            if (isAdminSystemOwner(owner)) {
                filterSet.add(entry.getKey());
            }
        }
        return filterSet;
    }

    private Users resolveOwnerWithRolesIfNeeded(Users owner) {
        if (owner == null || isOwnerLoadedInMemory(owner) || owner.getId() == null) {
            return owner;
        }
        List<Users> fetched = usersRepository.findAllByIdInWithRoles(List.of(owner.getId()));
        return (fetched != null && !fetched.isEmpty()) ? fetched.get(0) : owner;
    }

    private boolean isOwnerLoadedInMemory(Users owner) {
        if (owner == null || !Hibernate.isInitialized(owner)) {
            return false;
        }
        return owner.getRoleAssignments() == null || Hibernate.isInitialized(owner.getRoleAssignments());
    }

    private boolean isCurrentAuthenticatedUser(Users owner) {
        if (owner == null) {
            return false;
        }
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !auth.isAuthenticated() || "anonymousUser".equals(auth.getPrincipal())) {
            return false;
        }
        String currentUsername = auth.getName();
        return currentUsername != null
                && owner.getUsername() != null
                && currentUsername.equalsIgnoreCase(owner.getUsername());
    }

    private boolean isAdminSystemOwner(Users owner) {
        if (owner == null) {
            return true;
        }
        if ("admin".equalsIgnoreCase(owner.getUsername())) {
            return true;
        }
        if (owner.getRoleAssignments() != null && Hibernate.isInitialized(owner.getRoleAssignments()) && !owner.getRoleAssignments().isEmpty()) {
            return owner.getRoleCodes().contains("ADMIN");
        }
        return false;
    }

    private List<Flashcard> sortCanonical(List<Flashcard> cards) {
        return cards.stream()
                .filter(Objects::nonNull)
                .sorted(CANONICAL_CARD_ORDER)
                .toList();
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
