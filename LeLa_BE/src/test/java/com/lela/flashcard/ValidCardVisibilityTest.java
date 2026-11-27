package com.lela.flashcard;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.lela.Quiz.QuizRepository;
import com.lela.Quiz.decktest.DeckCardFilter;
import com.lela.Quiz.domain.Quiz;
import com.lela.Quiz.domain.QuizCategory;
import com.lela.Quiz.timed.TimedQuizEngine;
import com.lela.Quiz.timed.VocabularyQuizRewards;
import com.lela.Quiz.decktest.DeckTestService;
import com.lela.QuizAnswer.QuizAnswerRepository;
import com.lela.QuizAttempt.QuizAttemptRepository;
import com.lela.QuizAttempt.QuizAttemptServiceImpl;
import com.lela.QuizAttemptOption.QuizAttemptOptionRepository;
import com.lela.QuizAttemptQuestion.QuizAttemptQuestionRepository;
import com.lela.QuizQuestionOption.QuizQuestionOptionRepository;
import com.lela.achievement.AchievementService;
import com.lela.ai.dto.AiContextDto;
import com.lela.ai.prompt.LearningContextBuilder;
import com.lela.auth.JwtService;
import com.lela.cardprogress.CardProgressRepository;
import com.lela.cardprogress.CardProgressServiceImpl;
import com.lela.cardprogress.domain.CardProgress;
import com.lela.cardprogress.domain.CardProgressState;
import com.lela.cardprogress.dto.CardProgressSummaryRepponse;
import com.lela.common.ProficiencyLevelRepository;
import com.lela.common.domain.ProficiencyLevel;
import com.lela.common.exception.BadRequestException;
import com.lela.dailylearningactivity.DailyLearningActivityRepository;
import com.lela.dailylearningactivity.DailyLearningActivityService;
import com.lela.dailylearningactivity.dto.DailyLearningActivityResponse;
import com.lela.deck.DeckRepository;
import com.lela.deck.DeckServiceImpl;
import com.lela.deck.TopicRepository;
import com.lela.deck.domain.Deck;
import com.lela.deck.dto.DeckResponse;
import com.lela.deckenrollment.DeckEnrollmentRepository;
import com.lela.deckenrollment.DeckEnrollmentServiceImpl;
import com.lela.deckenrollment.domain.DeckEnrollment;
import com.lela.deckenrollment.domain.DeckEnrollmentStatus;
import com.lela.deckenrollment.dto.DeckEnrollmentResponse;
import com.lela.finallevelassessment.dto.FinalLevelAssessmentResponse;
import com.lela.finallevelassessment.service.FinalLevelAssessmentServiceImpl;
import com.lela.flashcard.domain.Flashcard;
import com.lela.flashcard.dto.FlashcardResponse;
import com.lela.reviewsession.ReviewSessionRepository;
import com.lela.srsreview.SrsAlgorithmStrategy;
import com.lela.srsreview.SrsReviewRepository;
import com.lela.srsreview.SrsReviewServiceImpl;
import com.lela.srsreview.dto.ReviewStatsResponse;
import com.lela.study.StudyServiceImpl;
import com.lela.typinggame.TypingGameAntiCheatValidator;
import com.lela.typinggame.TypingGameDeckConfigRepository;
import com.lela.typinggame.TypingGameHighScoreRepository;
import com.lela.typinggame.TypingGameRunRepository;
import com.lela.typinggame.TypingGameRunWordRepository;
import com.lela.typinggame.TypingGameServiceImpl;
import com.lela.typinggame.domain.TypingGameMode;
import com.lela.typinggame.domain.TypingGameRun;
import com.lela.typinggame.domain.TypingGameRunWord;
import com.lela.typinggame.dto.StartTypingRunRequest;
import com.lela.typinggame.dto.TypingGameDeckDto;
import com.lela.users.UsersRepository;
import com.lela.users.domain.Users;
import com.lela.usersubscription.UserSubscriptionRepository;
import com.lela.voice.config.VoiceConfigurationProperties;
import com.lela.voice.domain.UserConversationLevel;
import com.lela.voice.repository.ConversationLevelHistoryRepository;
import com.lela.voice.repository.ConversationSessionRepository;
import com.lela.voice.repository.ConversationTargetWordRepository;
import com.lela.voice.repository.UserConversationLevelRepository;
import com.lela.voice.service.ConversationLevelService;
import com.lela.voice.service.ConversationQuotaService;
import com.lela.voice.service.TargetWordSelector;
import io.jsonwebtoken.Claims;
import jakarta.persistence.EntityManager;
import jakarta.servlet.http.HttpServletRequest;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.modelmapper.ModelMapper;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class ValidCardVisibilityTest {

    private DeckCardFilter deckCardFilter;
    private FlashcardRepository flashcardRepository;
    private CardProgressRepository cardProgressRepository;
    private DeckValidCardService deckValidCardService;

    private DeckRepository deckRepository;
    private UsersRepository usersRepository;
    private FlashcardTagRepository flashcardTagRepository;

    private StudyServiceImpl studyService;
    private DeckServiceImpl deckService;
    private FlashcardServiceImpl flashcardService;
    private DeckEnrollmentServiceImpl deckEnrollmentService;
    private SrsReviewServiceImpl srsReviewService;
    private CardProgressServiceImpl cardProgressService;
    private TypingGameServiceImpl typingGameService;
    private TypingGameRunWordRepository typingRunWordRepository;
    private TypingGameRunRepository typingRunRepository;

    private Users learner;
    private Users admin;

    @BeforeEach
    void setUp() {
        deckCardFilter = new DeckCardFilter();
        flashcardRepository = mock(FlashcardRepository.class);
        cardProgressRepository = mock(CardProgressRepository.class);
        deckRepository = mock(DeckRepository.class);
        usersRepository = mock(UsersRepository.class);
        deckValidCardService = new DeckValidCardService(
                flashcardRepository,
                cardProgressRepository,
                deckCardFilter,
                deckRepository,
                usersRepository
        );
        flashcardTagRepository = mock(FlashcardTagRepository.class);

        when(flashcardTagRepository.findByFlashcardIdIn(anyList())).thenReturn(List.of());

        studyService = new StudyServiceImpl(
                deckRepository,
                flashcardRepository,
                flashcardTagRepository,
                cardProgressRepository,
                usersRepository,
                deckValidCardService
        );
        deckService = new DeckServiceImpl(
                deckRepository,
                mock(TopicRepository.class),
                mock(EntityManager.class),
                usersRepository,
                deckValidCardService
        );
        flashcardService = new FlashcardServiceImpl(
                flashcardRepository,
                flashcardTagRepository,
                deckRepository,
                mock(EntityManager.class),
                deckValidCardService
        );
        deckEnrollmentService = new DeckEnrollmentServiceImpl(
                mock(DeckEnrollmentRepository.class),
                usersRepository,
                mock(EntityManager.class),
                deckValidCardService
        );
        srsReviewService = new SrsReviewServiceImpl(
                mock(SrsReviewRepository.class),
                mock(ReviewSessionRepository.class),
                usersRepository,
                flashcardRepository,
                cardProgressRepository,
                new ModelMapper(),
                mock(DailyLearningActivityService.class),
                mock(SrsAlgorithmStrategy.class),
                mock(ApplicationEventPublisher.class),
                mock(AchievementService.class),
                deckValidCardService
        );

        HttpServletRequest request = mock(HttpServletRequest.class);
        JwtService jwtService = mock(JwtService.class);
        Claims claims = mock(Claims.class);
        when(request.getHeader("Authorization")).thenReturn("Bearer test-token");
        when(jwtService.parseClaims("test-token")).thenReturn(claims);
        when(claims.get("userId", Long.class)).thenReturn(491L);

        cardProgressService = new CardProgressServiceImpl(
                cardProgressRepository,
                new ModelMapper(),
                jwtService,
                request,
                deckValidCardService
        );

        typingRunRepository = mock(TypingGameRunRepository.class);
        typingRunWordRepository = mock(TypingGameRunWordRepository.class);
        typingGameService = new TypingGameServiceImpl(
                typingRunRepository,
                typingRunWordRepository,
                mock(TypingGameHighScoreRepository.class),
                mock(TypingGameDeckConfigRepository.class),
                deckRepository,
                flashcardRepository,
                usersRepository,
                cardProgressRepository,
                mock(UserSubscriptionRepository.class),
                mock(DailyLearningActivityRepository.class),
                new TypingGameAntiCheatValidator(),
                deckValidCardService
        );

        learner = new Users();
        learner.setId(491L);
        learner.setUsername("test_batch1_user");

        admin = new Users();
        admin.setId(1L);
        admin.setUsername("admin");

        when(usersRepository.findByUsername("test_batch1_user")).thenReturn(Optional.of(learner));
        when(usersRepository.findByUsername("admin")).thenReturn(Optional.of(admin));
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    private void authenticate(String username, String... roles) {
        List<SimpleGrantedAuthority> authorities = java.util.Arrays.stream(roles)
                .map(SimpleGrantedAuthority::new)
                .toList();
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(username, "pw", authorities)
        );
    }

    private Deck buildDeck(Long id, String title, int rawTotalCards) {
        Deck deck = new Deck();
        deck.setId(id);
        deck.setTitle(title);
        deck.setTotalCards(rawTotalCards);
        deck.setStatus(com.lela.deck.domain.DeckStatus.PUBLISHED);
        deck.setVisibility(com.lela.deck.domain.DeckVisibility.PUBLIC);
        deck.isActive = true;
        return deck;
    }

    private Flashcard validCard(Long id, Deck deck, String front, String back) {
        Flashcard f = new Flashcard();
        f.setId(id);
        f.setDeck(deck);
        f.setFrontText(front);
        f.setBackText(back);
        f.setCardOrder(id.intValue());
        f.isActive = true;
        return f;
    }

    private Flashcard placeholderCard(Long id, Deck deck, String front) {
        Flashcard f = new Flashcard();
        f.setId(id);
        f.setDeck(deck);
        f.setFrontText(front);
        f.setBackText("Từ vựng thuộc nhóm Contract (đang cập nhật)");
        f.setCardOrder(id.intValue());
        f.isActive = true;
        return f;
    }

    private List<Flashcard> build8ValidPlus12Placeholder(Deck deck, long validStartId, long placeholderStartId) {
        List<String> validWords = List.of("contract", "agreement", "clause", "invoice", "budget", "profit", "merger", "audit");
        List<String> meanings = List.of("Hợp đồng", "Thỏa thuận", "Điều khoản", "Hóa đơn", "Ngân sách", "Lợi nhuận", "Sáp nhập", "Kiểm toán");
        List<String> dummyWords = List.of("alpha", "bravo", "charlie", "delta", "echo", "foxtrot", "golf", "hotel", "india", "juliet", "kilo", "lima");

        List<Flashcard> all = new ArrayList<>();
        for (int i = 0; i < validWords.size(); i++) {
            all.add(validCard(validStartId + i, deck, validWords.get(i), meanings.get(i)));
        }
        for (int i = 0; i < dummyWords.size(); i++) {
            all.add(placeholderCard(placeholderStartId + i, deck, dummyWords.get(i)));
        }
        return all;
    }

    private void stubBatchLookup(Map<Long, List<Flashcard>> byDeck) {
        when(flashcardRepository.findAllByDeckIdInAndIsActiveTrue(anyCollection())).thenAnswer(inv -> {
            Collection<Long> ids = inv.getArgument(0);
            return ids.stream()
                    .flatMap(id -> byDeck.getOrDefault(id, List.of()).stream())
                    .toList();
        });
    }

    @Test
    @DisplayName("1. Deck 8 thẻ hợp lệ + 12 placeholder: learner study=8, Word Rain=8, totalCards=8, Admin=20")
    void deckWith8ValidAnd12Placeholder_filtersForLearnerAndKeepsAllForAdmin() {
        Deck deck1004 = buildDeck(1004L, "Contracts", 20);
        Deck deck1006 = buildDeck(1006L, "Finance", 12);
        List<Flashcard> cards1004 = build8ValidPlus12Placeholder(deck1004, 100L, 10001L);
        List<Flashcard> cards1006 = build8ValidPlus12Placeholder(deck1006, 200L, 10101L).subList(0, 12); // 8 valid + 4 placeholder

        when(deckRepository.findById(1004L)).thenReturn(Optional.of(deck1004));
        when(deckRepository.findByIsActiveTrueAndExamTypeIsNullAndLevelIsNull(any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(deck1004, deck1006)));
        when(deckRepository.findAll(any(org.springframework.data.jpa.domain.Specification.class), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(deck1004, deck1006)));
        when(flashcardRepository.findAllByDeckIdAndIsActiveTrue(1004L)).thenReturn(cards1004);
        when(flashcardRepository.findByDeckIdAndIsActiveTrue(eq(1004L), any(Pageable.class)))
                .thenReturn(new PageImpl<>(cards1004));
        stubBatchLookup(Map.of(1004L, cards1004, 1006L, cards1006));

        // Learner (guest / ROLE_LEARNER)
        authenticate("test_batch1_user", "ROLE_LEARNER");
        when(cardProgressRepository.findAllByUserIdAndDeckId(491L, 1004L)).thenReturn(List.of());

        List<FlashcardResponse> studySrs = studyService.getStudyCards(1004L, "srs");
        List<FlashcardResponse> studyCram = studyService.getStudyCards(1004L, "cram");
        assertEquals(8, studySrs.size());
        assertEquals(8, studyCram.size());
        assertTrue(studySrs.stream().allMatch(c -> c.getId() < 10000L));

        DeckResponse learnerDeck = deckService.getDeckById(1004L);
        assertEquals(8, learnerDeck.getTotalCards());

        Page<DeckResponse> learnerDeckList = deckService.getAllDecks(null, null, null, null, null, null, null, null, PageRequest.of(0, 20));
        assertEquals(8, learnerDeckList.getContent().get(0).getTotalCards());
        assertEquals(8, learnerDeckList.getContent().get(1).getTotalCards());
        // Phải gọi batch query 1 lần, không N+1 theo từng deck trong getAllDecks
        verify(flashcardRepository, times(1)).findAllByDeckIdInAndIsActiveTrue(anyCollection());

        Page<FlashcardResponse> learnerCards = flashcardService.getFlashcardsByDeck(1004L, PageRequest.of(0, 50));
        assertEquals(8, learnerCards.getTotalElements());
        assertTrue(learnerCards.getContent().stream().allMatch(c -> c.getId() < 10000L));

        // Admin và Content Creator thấy đủ 20 thẻ (gồm 12 placeholder)
        authenticate("admin", "ROLE_ADMIN");
        assertEquals(20, deckService.getDeckById(1004L).getTotalCards());
        assertEquals(20, deckService.getAllDecks(null, null, null, null, null, null, null, null, PageRequest.of(0, 20))
                .getContent().get(0).getTotalCards());
        Page<FlashcardResponse> adminCards = flashcardService.getFlashcardsByDeck(1004L, PageRequest.of(0, 50));
        assertEquals(20, adminCards.getTotalElements());

        authenticate("creator", "ROLE_CONTENT_CREATOR");
        assertEquals(20, flashcardService.getFlashcardsByDeck(1004L, PageRequest.of(0, 50)).getTotalElements());
    }

    @Test
    @DisplayName("2. Deck có 2 thẻ trùng front_text (khác từ loại) -> học, list, totalCards và Word Rain chỉ thấy 1 (khớp DeckTest)")
    void duplicateFrontTextCards_filteredConsistentlyWithDeckTest() {
        Deck deck = buildDeck(50L, "Duplicates", 3);
        Flashcard bookNoun = validCard(10L, deck, "Book", "Cuốn sách");
        bookNoun.setPartOfSpeech("Noun");
        Flashcard bookVerb = validCard(11L, deck, " book ", "Đặt chỗ");
        bookVerb.setPartOfSpeech("Verb");
        Flashcard pen = validCard(12L, deck, "Pen", "Cây bút");

        List<Flashcard> rawCards = List.of(bookVerb, bookNoun, pen);
        List<Flashcard> deckTestCanonical = deckCardFilter.filterValidCards(
                rawCards.stream().sorted(java.util.Comparator.comparing(Flashcard::getId)).toList()
        );
        assertEquals(List.of(10L, 12L), deckTestCanonical.stream().map(Flashcard::getId).toList());

        when(deckRepository.findById(50L)).thenReturn(Optional.of(deck));
        when(flashcardRepository.findAllByDeckIdAndIsActiveTrue(50L)).thenReturn(rawCards);

        authenticate("test_batch1_user", "ROLE_LEARNER");
        when(cardProgressRepository.findAllByUserIdAndDeckId(491L, 50L)).thenReturn(List.of());

        List<FlashcardResponse> studyCards = studyService.getStudyCards(50L, "cram");
        assertEquals(Set.of(10L, 12L), studyCards.stream().map(FlashcardResponse::getId).collect(Collectors.toSet()));
        assertEquals(2, deckService.getDeckById(50L).getTotalCards());
        assertEquals(2, flashcardService.getFlashcardsByDeck(50L, PageRequest.of(0, 20)).getTotalElements());
    }

    @Test
    @DisplayName("3. Word Rain dùng 8 thẻ hợp lệ của deck và lọc placeholder khi expandedChallenge=true")
    void wordRain_usesOnly8ValidCards_andFiltersExpandedChallenge() {
        Deck deck1004 = buildDeck(1004L, "Contracts", 20);
        Deck deck1006 = buildDeck(1006L, "Finance", 6);
        List<Flashcard> cards1004 = build8ValidPlus12Placeholder(deck1004, 100L, 10001L);
        List<Flashcard> cards1006 = List.of(
                validCard(200L, deck1006, "revenue", "Doanh thu"),
                validCard(201L, deck1006, "asset", "Tài sản"),
                placeholderCard(10200L, deck1006, "dummy1"),
                placeholderCard(10201L, deck1006, "dummy2")
        );

        when(deckRepository.findAll()).thenReturn(List.of(deck1004, deck1006));
        when(deckRepository.findById(1004L)).thenReturn(Optional.of(deck1004));
        when(flashcardRepository.findAllByDeckIdAndIsActiveTrue(1004L)).thenReturn(cards1004);
        stubBatchLookup(Map.of(1004L, cards1004, 1006L, cards1006));

        authenticate("test_batch1_user", "ROLE_LEARNER");
        when(cardProgressRepository.findAllByUserId(491L)).thenReturn(List.of());
        when(typingRunRepository.findByUserIdAndStatus(eq(491L), any())).thenReturn(List.of());
        when(typingRunRepository.save(any(TypingGameRun.class))).thenAnswer(inv -> {
            TypingGameRun r = inv.getArgument(0);
            r.setId(99L);
            return r;
        });

        List<TypingGameRunWord> capturedRunWords = new ArrayList<>();
        when(typingRunWordRepository.saveAll(anyList())).thenAnswer(inv -> {
            capturedRunWords.clear();
            capturedRunWords.addAll(inv.getArgument(0));
            return capturedRunWords;
        });
        when(typingRunWordRepository.findByRunIdAndStageNoWithFlashcard(eq(99L), eq(1)))
                .thenAnswer(inv -> capturedRunWords.stream().filter(w -> w.getStageNo() == 1).toList());

        List<TypingGameDeckDto> gameDecks = typingGameService.getDecks();
        assertEquals(2, gameDecks.size());
        assertEquals(8, gameDecks.get(0).getTotalCards());
        assertEquals(2, gameDecks.get(1).getTotalCards());
        verify(flashcardRepository, times(1)).findAllByDeckIdInAndIsActiveTrue(anyCollection());

        typingGameService.startRun(StartTypingRunRequest.builder()
                .deckId(1004L)
                .mode(TypingGameMode.EASY)
                .expandedChallenge(true)
                .build());

        assertEquals(10, capturedRunWords.size());
        assertTrue(capturedRunWords.stream().allMatch(rw -> rw.getFlashcard().getId() < 10000L));
    }

    @Test
    @DisplayName("4. Bộ có 0 thẻ hợp lệ -> study trả rỗng, Word Rain ẩn khỏi danh sách và ném lỗi 'Bộ thẻ chưa có thẻ hợp lệ'")
    void zeroValidCardsDeck_studyReturnsEmpty_wordRainThrowsVietnameseError() {
        Deck placeholderOnlyDeck = buildDeck(11L, "Weather", 12);
        List<Flashcard> twelvePlaceholders = build8ValidPlus12Placeholder(placeholderOnlyDeck, 1L, 20001L).subList(8, 20);
        Deck emptyDeck = buildDeck(12L, "Body", 0);

        when(deckRepository.findById(11L)).thenReturn(Optional.of(placeholderOnlyDeck));
        when(deckRepository.findById(12L)).thenReturn(Optional.of(emptyDeck));
        when(deckRepository.findAll()).thenReturn(List.of(placeholderOnlyDeck, emptyDeck));
        when(flashcardRepository.findAllByDeckIdAndIsActiveTrue(11L)).thenReturn(twelvePlaceholders);
        when(flashcardRepository.findAllByDeckIdAndIsActiveTrue(12L)).thenReturn(List.of());
        stubBatchLookup(Map.of(11L, twelvePlaceholders, 12L, List.of()));

        authenticate("test_batch1_user", "ROLE_LEARNER");

        assertTrue(studyService.getStudyCards(11L, "srs").isEmpty());
        assertTrue(studyService.getStudyCards(12L, "cram").isEmpty());
        assertTrue(typingGameService.getDecks().isEmpty());

        BadRequestException ex1 = assertThrows(BadRequestException.class, () ->
                typingGameService.startRun(StartTypingRunRequest.builder().deckId(11L).mode(TypingGameMode.EASY).build())
        );
        assertEquals("Bộ thẻ chưa có thẻ hợp lệ", ex1.getMessage());

        BadRequestException ex2 = assertThrows(BadRequestException.class, () ->
                typingGameService.startRun(StartTypingRunRequest.builder().deckId(12L).mode(TypingGameMode.HARD).build())
        );
        assertEquals("Bộ thẻ chưa có thẻ hợp lệ", ex2.getMessage());
    }

    @Test
    @DisplayName("5. CardProgress trên thẻ ẩn (kịch bản user 491) bị loại khỏi tiến độ, SRS stats, AI, Final Level, Voice và không vượt 100%")
    void hiddenCardProgress_excludedEverywhereAndMasteryNeverExceeds100Percent() {
        ProficiencyLevel level = new ProficiencyLevel();
        level.setId(1L);
        level.setName("Cơ bản");
        learner.setCurrentLevel(level);

        Deck deck8 = buildDeck(8L, "Business", 20);
        deck8.setLevel(level);
        List<Flashcard> allCards = build8ValidPlus12Placeholder(deck8, 100L, 10001L);
        List<Flashcard> validCards = allCards.subList(0, 8);
        List<Flashcard> placeholders = allCards.subList(8, 20);
        // Đặt id 10007, 10008 đúng như kịch bản thật
        placeholders.get(6).setId(10007L);
        placeholders.get(7).setId(10008L);

        // 8 thẻ hợp lệ: tất cả đã REVIEW (8/8) + thêm các card_progress ẩn (2 LEARNING ở 10007/10008 + 3 REVIEW ở placeholder + 7 NEW)
        List<CardProgress> progressRows = new ArrayList<>();
        long cpId = 1L;
        for (Flashcard vc : validCards) {
            CardProgress cp = new CardProgress();
            cp.setId(cpId++);
            cp.setUser(learner);
            cp.setCard(vc);
            cp.setState(CardProgressState.REVIEW);
            progressRows.add(cp);
        }
        for (int i = 0; i < placeholders.size(); i++) {
            CardProgress cp = new CardProgress();
            cp.setId(cpId++);
            cp.setUser(learner);
            cp.setCard(placeholders.get(i));
            if (i == 6 || i == 7) {
                cp.setState(CardProgressState.LEARNING);
                cp.setLapseCount(5); // High lapseCount không được lọt vào Voice TargetWordSelector
            } else if (i < 3) {
                cp.setState(CardProgressState.REVIEW); // Dữ liệu thừa có thể đẩy vượt 100% nếu không lọc
            } else {
                cp.setState(CardProgressState.NEW);
            }
            progressRows.add(cp);
        }

        DeckEnrollment enrollment = new DeckEnrollment();
        enrollment.setId(1L);
        enrollment.setUser(learner);
        enrollment.setDeck(deck8);
        enrollment.setStatus(DeckEnrollmentStatus.ACTIVE);
        enrollment.setMasteredCards(11); // Giá trị lệch trong DB gồm 3 REVIEW ẩn

        when(deckRepository.findById(8L)).thenReturn(Optional.of(deck8));
        stubBatchLookup(Map.of(8L, allCards));
        when(flashcardRepository.findAllByDeckIdAndIsActiveTrue(8L)).thenReturn(allCards);
        when(cardProgressRepository.findAllByUserIdAndCardDeckIdInWithCard(eq(491L), anyCollection())).thenReturn(progressRows);
        when(cardProgressRepository.findAllByUserIdWithCardAndDeck(491L)).thenReturn(progressRows);
        when(cardProgressRepository.findByUserIdAndDeckId(eq(491L), eq(8L), eq(Pageable.unpaged())))
                .thenReturn(new PageImpl<>(progressRows));
        when(cardProgressRepository.findAllByUserId(491L)).thenReturn(progressRows);

        DeckEnrollmentRepository enrollmentRepo = mock(DeckEnrollmentRepository.class);
        when(enrollmentRepo.findByUserId(eq(491L), any(Pageable.class))).thenReturn(new PageImpl<>(List.of(enrollment)));
        deckEnrollmentService = new DeckEnrollmentServiceImpl(enrollmentRepo, usersRepository, mock(EntityManager.class), deckValidCardService);

        authenticate("test_batch1_user", "ROLE_LEARNER");

        // 5a. DeckEnrollmentResponse: 8/8 = 100% (không phải 11/8 hay 11/20)
        Page<DeckEnrollmentResponse> enrollPage = deckEnrollmentService.getUserEnrollList(PageRequest.of(0, 10));
        DeckEnrollmentResponse enrollRes = enrollPage.getContent().get(0);
        assertEquals(8, enrollRes.getDeckTotalCards());
        assertEquals(8, enrollRes.getMasteredCards());
        assertTrue(enrollRes.getMasteredCards() <= enrollRes.getDeckTotalCards());

        // Kiểm tra thêm trường hợp chỉ 4/8 hợp lệ REVIEW + 3 placeholder REVIEW -> tử số = 4 (không phải 7)
        for (int i = 4; i < 8; i++) {
            progressRows.get(i).setState(CardProgressState.LEARNING);
        }
        DeckEnrollmentResponse partialRes = deckEnrollmentService.getUserEnrollList(PageRequest.of(0, 10)).getContent().get(0);
        assertEquals(8, partialRes.getDeckTotalCards());
        assertEquals(4, partialRes.getMasteredCards());

        // 5b. SRS stats: chỉ đếm 8 thẻ hợp lệ (4 mastered -> 50%), bỏ qua toàn bộ 12 dòng placeholder
        ReviewStatsResponse srsStats = srsReviewService.getReviewStatistics(491L);
        assertEquals(8L, srsStats.getTotalCardsLearned());
        assertEquals(4L, srsStats.getMasteredCards());
        assertEquals(50, srsStats.getMasteryPercentage());

        // 5c. CardProgress deck queue: không trả về thẻ 10007, 10008
        Page<CardProgressSummaryRepponse> progressPage = cardProgressService.getProgressByDeck(8L, PageRequest.of(0, 50));
        assertEquals(8, progressPage.getTotalElements());
        assertTrue(progressPage.getContent().stream().noneMatch(p -> p.getCardId() >= 10000L));

        // 5d. LearningContextBuilder (AI) dùng 4 / 8 hợp lệ
        DailyLearningActivityService dailyService = mock(DailyLearningActivityService.class);
        DailyLearningActivityResponse today = new DailyLearningActivityResponse();
        today.setCardsLearned(1);
        today.setReviewCount(1);
        when(dailyService.getTodayActivity()).thenReturn(today);
        when(deckRepository.findAll()).thenReturn(List.of(deck8));
        QuizAttemptRepository quizAttemptRepo = mock(QuizAttemptRepository.class);
        when(quizAttemptRepo.findByUserId(eq(491L), any(Pageable.class))).thenReturn(Page.empty());
        when(quizAttemptRepo.findByUserIdAndQuizQuizCategoryAndQuizLevelIdOrderByStartedAtDesc(anyLong(), any(), anyLong()))
                .thenReturn(List.of());

        LearningContextBuilder contextBuilder = new LearningContextBuilder(
                new ObjectMapper(),
                mock(DailyLearningActivityRepository.class),
                dailyService,
                deckRepository,
                enrollmentRepo,
                quizAttemptRepo,
                deckValidCardService
        );
        AiContextDto ctx = contextBuilder.buildContextObjectForUser(learner);
        assertEquals(4, ctx.getLearning().getEnrolledDecks().get(0).masteredCards());
        assertEquals(8, ctx.getLearning().getEnrolledDecks().get(0).totalCards());
        assertEquals(0, ctx.getLearning().getCompletedDecks());

        // 5e. FinalLevelAssessmentServiceImpl & QuizAttemptServiceImpl: không tính placeholder vào hoàn thành deck
        FinalLevelAssessmentServiceImpl assessmentService = new FinalLevelAssessmentServiceImpl();
        ReflectionTestUtils.setField(assessmentService, "usersRepository", usersRepository);
        ReflectionTestUtils.setField(assessmentService, "deckRepository", deckRepository);
        ReflectionTestUtils.setField(assessmentService, "deckEnrollmentRepository", enrollmentRepo);
        QuizRepository quizRepo = mock(QuizRepository.class);
        when(quizRepo.findByQuizCategoryAndLevelIdAndIsActiveTrue(QuizCategory.FINAL_LEVEL, 1L)).thenReturn(List.of());
        ReflectionTestUtils.setField(assessmentService, "quizRepository", quizRepo);
        ReflectionTestUtils.setField(assessmentService, "quizAttemptRepository", quizAttemptRepo);
        ReflectionTestUtils.setField(assessmentService, "deckValidCardService", deckValidCardService);

        FinalLevelAssessmentResponse assessment = assessmentService.getAssessmentOverview();
        assertFalse(assessment.isEligible());
        assertEquals(8, assessment.getDecks().get(0).getTotalCards());
        assertEquals(4, assessment.getDecks().get(0).getMasteredCards());
        assertFalse(assessment.getDecks().get(0).isCompleted());

        // 4/8 hợp lệ -> FINAL_LEVEL quiz vẫn khóa ngay cả khi có 3 placeholder ở trạng thái REVIEW
        Quiz finalQuiz = new Quiz();
        finalQuiz.setId(900L);
        finalQuiz.setQuizCategory(QuizCategory.FINAL_LEVEL);
        finalQuiz.setLevel(level);
        when(quizRepo.findById(900L)).thenReturn(Optional.of(finalQuiz));
        QuizAttemptServiceImpl quizAttemptService = new QuizAttemptServiceImpl(
                quizAttemptRepo,
                quizRepo,
                usersRepository,
                mock(ProficiencyLevelRepository.class),
                mock(QuizAttemptQuestionRepository.class),
                mock(QuizAttemptOptionRepository.class),
                mock(QuizQuestionOptionRepository.class),
                mock(QuizAnswerRepository.class),
                mock(AchievementService.class),
                deckRepository,
                enrollmentRepo,
                deckValidCardService,
                new ModelMapper(),
                mock(TimedQuizEngine.class),
                mock(VocabularyQuizRewards.class),
                mock(DeckTestService.class)
        );
        assertThrows(IllegalStateException.class, () -> quizAttemptService.startAttempt(900L));

        // 5f. Voice Quota / Level / TargetWordSelector loại bỏ thẻ placeholder
        ConversationLevelService convLevelService = new ConversationLevelService(
                mock(UserConversationLevelRepository.class),
                mock(ConversationLevelHistoryRepository.class),
                cardProgressRepository,
                usersRepository,
                deckValidCardService
        );
        ConversationQuotaService quotaService = new ConversationQuotaService(
                mock(ConversationSessionRepository.class),
                mock(UserConversationLevelRepository.class),
                convLevelService,
                cardProgressRepository,
                usersRepository,
                new VoiceConfigurationProperties(),
                deckValidCardService
        );
        // Chỉ tính 8 thẻ hợp lệ (4 REVIEW + 4 LEARNING = 8, loại 12 placeholder)
        assertEquals(8L, quotaService.getLearnedCardsCount(491L));
        UserConversationLevel userLevel = UserConversationLevel.builder()
                .userId(491L).user(learner).currentLevel(100).initialBandMin(100).highestLevel(100)
                .totalSessions(0).consecutiveHardCount(0).build();
        convLevelService.applySessionLevelAdjustment(userLevel, "EASY", 40, 1L);
        assertEquals(100, userLevel.getCurrentLevel());

        TargetWordSelector targetWordSelector = new TargetWordSelector(
                cardProgressRepository,
                mock(ConversationTargetWordRepository.class),
                flashcardRepository,
                deckCardFilter
        );
        List<Flashcard> selectedTargets = targetWordSelector.selectTargetWords(491L);
        assertEquals(4, selectedTargets.size());
        assertTrue(selectedTargets.stream().allMatch(fc -> fc.getId() < 10000L));
    }

    @Test
    @DisplayName("6. Bộ tự tạo của learner giữ đủ thẻ >4 từ, trùng front_text và back chứa front; bộ public hệ thống vẫn bị lọc")
    void learnerOwnedDeck_keepsAllUserCards_whilePublicSystemDeckRemainsFiltered() {
        com.lela.role.domain.Role learnerRole = new com.lela.role.domain.Role();
        learnerRole.setId(2L);
        learnerRole.setRoleCode("LEARNER");
        learnerRole.setIsActive(true);
        com.lela.userroleassignment.domain.UserRoleAssignment learnerAssign = new com.lela.userroleassignment.domain.UserRoleAssignment();
        learnerAssign.setRole(learnerRole);
        learner.setRoleAssignments(Set.of(learnerAssign));

        com.lela.role.domain.Role adminRole = new com.lela.role.domain.Role();
        adminRole.setId(1L);
        adminRole.setRoleCode("ADMIN");
        adminRole.setIsActive(true);
        com.lela.userroleassignment.domain.UserRoleAssignment adminAssign = new com.lela.userroleassignment.domain.UserRoleAssignment();
        adminAssign.setRole(adminRole);
        admin.setRoleAssignments(Set.of(adminAssign));

        Users otherLearner = new Users();
        otherLearner.setId(492L);
        otherLearner.setUsername("other_learner");
        otherLearner.setRoleAssignments(Set.of(learnerAssign));
        when(usersRepository.findByUsername("other_learner")).thenReturn(Optional.of(otherLearner));

        Deck learnerDeck = buildDeck(700L, "My Custom Phrases", 4);
        learnerDeck.setOwner(learner);
        learnerDeck.setVisibility(com.lela.deck.domain.DeckVisibility.PUBLIC);

        Flashcard longFront = validCard(7001L, learnerDeck, "how are you today my friend", "Hôm nay bạn khỏe không bạn của tôi");
        Flashcard dupRunNoun = validCard(7002L, learnerDeck, "run", "Chuyến chạy bộ");
        dupRunNoun.setPartOfSpeech("Noun");
        Flashcard dupRunVerb = validCard(7003L, learnerDeck, "run", "Chạy");
        dupRunVerb.setPartOfSpeech("Verb");
        Flashcard backContainsFront = validCard(7004L, learnerDeck, "email", "Gửi email, thư điện tử");
        List<Flashcard> learnerCards = List.of(longFront, dupRunNoun, dupRunVerb, backContainsFront);

        Deck systemDeck = buildDeck(1004L, "System Oxford", 20);
        systemDeck.setOwner(admin);
        systemDeck.setVisibility(com.lela.deck.domain.DeckVisibility.PUBLIC);
        List<Flashcard> systemCards = build8ValidPlus12Placeholder(systemDeck, 100L, 10001L);

        when(deckRepository.findById(700L)).thenReturn(Optional.of(learnerDeck));
        when(deckRepository.findById(1004L)).thenReturn(Optional.of(systemDeck));
        when(deckRepository.findAllById(anyCollection())).thenReturn(List.of(learnerDeck, systemDeck));
        when(deckRepository.findByIsActiveTrueAndExamTypeIsNullAndLevelIsNull(any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(learnerDeck, systemDeck)));
        when(flashcardRepository.findAllByDeckIdAndIsActiveTrue(700L)).thenReturn(learnerCards);
        when(flashcardRepository.findAllByDeckIdAndIsActiveTrue(1004L)).thenReturn(systemCards);
        stubBatchLookup(Map.of(700L, learnerCards, 1004L, systemCards));

        // Chủ bộ (learner) xem bộ của mình -> thấy đủ cả 4 thẻ; xem bộ hệ thống public -> bị lọc còn 8
        authenticate("test_batch1_user", "ROLE_LEARNER");
        when(cardProgressRepository.findAllByUserIdAndDeckId(491L, 700L)).thenReturn(List.of());
        assertEquals(4, deckService.getDeckById(700L).getTotalCards());
        assertEquals(4, flashcardService.getFlashcardsByDeck(700L, PageRequest.of(0, 20)).getTotalElements());
        assertEquals(4, studyService.getStudyCards(700L, "cram").size());
        assertEquals(8, deckService.getDeckById(1004L).getTotalCards());

        // Người học khác xem bộ public của learner (được chia sẻ/công khai) -> thấy đủ 4 thẻ; xem bộ hệ thống public -> bị lọc còn 8
        authenticate("other_learner", "ROLE_LEARNER");
        when(cardProgressRepository.findAllByUserIdAndDeckId(492L, 700L)).thenReturn(List.of());
        when(cardProgressRepository.findAllByUserIdAndDeckId(492L, 1004L)).thenReturn(List.of());

        Page<DeckResponse> otherDeckList = deckService.getAllDecks(null, null, null, null, null, null, null, null, PageRequest.of(0, 20));
        assertEquals(4, otherDeckList.getContent().get(0).getTotalCards());
        assertEquals(8, otherDeckList.getContent().get(1).getTotalCards());
        assertEquals(4, flashcardService.getFlashcardsByDeck(700L, PageRequest.of(0, 20)).getTotalElements());
        assertEquals(4, studyService.getStudyCards(700L, "cram").size());
        assertEquals(8, flashcardService.getFlashcardsByDeck(1004L, PageRequest.of(0, 50)).getTotalElements());
        assertEquals(8, studyService.getStudyCards(1004L, "cram").size());
    }

    @Test
    @DisplayName("7. Kiểm tra phân quyền ghi: Learner không thể mạo danh ownerId hoặc sửa/xóa bộ và thẻ của Admin")
    void learnerCannotSpoofOwnerIdOrModifyAdminDeckAndFlashcards() {
        Deck adminDeck = buildDeck(1004L, "System Oxford", 20);
        adminDeck.setOwner(admin);
        Flashcard adminCard = validCard(10042L, adminDeck, "abstract", "trừu tượng");

        when(deckRepository.findById(1004L)).thenReturn(Optional.of(adminDeck));
        when(flashcardRepository.findById(10042L)).thenReturn(Optional.of(adminCard));

        authenticate("test_batch1_user", "ROLE_LEARNER");

        // 1) POST /decks với ownerId của admin (2L) -> bị chặn 403
        com.lela.deck.dto.DeckRequest spoofDeckReq = new com.lela.deck.dto.DeckRequest();
        spoofDeckReq.setTitle("Fake System Deck");
        spoofDeckReq.setOwnerId(1L);
        assertThrows(org.springframework.security.access.AccessDeniedException.class,
                () -> deckService.createDeck(spoofDeckReq));

        // 2) PATCH / DELETE bộ thẻ của admin -> bị chặn 403
        com.lela.deck.dto.DeckRequest patchDeckReq = new com.lela.deck.dto.DeckRequest();
        patchDeckReq.setTitle("Hacked");
        assertThrows(org.springframework.security.access.AccessDeniedException.class,
                () -> deckService.updateDeck(1004L, patchDeckReq));
        assertThrows(org.springframework.security.access.AccessDeniedException.class,
                () -> deckService.deleteDeck(1004L));

        // 3) POST / PATCH / DELETE / Reorder thẻ trên bộ của admin -> bị chặn 403
        com.lela.flashcard.dto.FlashcardRequest cardReq = new com.lela.flashcard.dto.FlashcardRequest();
        cardReq.setDeckId(1004L);
        cardReq.setFrontText("hack");
        cardReq.setBackText("thử");
        assertThrows(org.springframework.security.access.AccessDeniedException.class,
                () -> flashcardService.createFlashcard(cardReq));

        // 3b) Bulk pha trộn: thẻ 1 thuộc bộ riêng của learner, thẻ 2 thuộc bộ admin -> phải chặn toàn bộ trước khi save
        Deck ownDeck = buildDeck(700L, "My Deck", 0);
        ownDeck.setOwner(learner);
        when(deckRepository.findById(700L)).thenReturn(Optional.of(ownDeck));
        com.lela.flashcard.dto.FlashcardRequest ownCardReq = new com.lela.flashcard.dto.FlashcardRequest();
        ownCardReq.setDeckId(700L);
        ownCardReq.setFrontText("hello");
        ownCardReq.setBackText("xin chào");
        assertThrows(org.springframework.security.access.AccessDeniedException.class,
                () -> flashcardService.bulkCreateFlashcards(List.of(ownCardReq, cardReq)));

        assertThrows(org.springframework.security.access.AccessDeniedException.class,
                () -> flashcardService.bulkCreateFlashcards(List.of(cardReq)));
        assertThrows(org.springframework.security.access.AccessDeniedException.class,
                () -> flashcardService.updateFlashcard(10042L, cardReq));
        assertThrows(org.springframework.security.access.AccessDeniedException.class,
                () -> flashcardService.deleteFlashcard(10042L));
        assertThrows(org.springframework.security.access.AccessDeniedException.class,
                () -> flashcardService.reorderFlashcards(1004L, List.of(10042L)));

        verify(flashcardRepository, never()).save(any());
        verify(deckRepository, never()).save(any());
    }
}
