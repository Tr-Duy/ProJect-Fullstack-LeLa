package com.lela.deck;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.lela.Quiz.QuizRepository;
import com.lela.Quiz.decktest.DeckCardFilter;
import com.lela.Quiz.decktest.DeckTestQuestionGenerator;
import com.lela.Quiz.decktest.DeckTestServiceImpl;
import com.lela.QuizAnswer.QuizAnswerRepository;
import com.lela.QuizAttempt.QuizAttemptRepository;
import com.lela.QuizAttemptOption.QuizAttemptOptionRepository;
import com.lela.QuizAttemptQuestion.QuizAttemptQuestionRepository;
import com.lela.Quiz.timed.TimedQuizEngine;
import com.lela.Quiz.timed.TimedQuizStateRepository;
import com.lela.Quiz.timed.VocabularyQuizRewards;
import com.lela.Quiz.timed.VocabularyRepository;
import com.lela.achievement.AchievementService;
import com.lela.auth.JwtService;
import com.lela.cardprogress.CardProgressRepository;
import com.lela.cardprogress.CardProgressServiceImpl;
import com.lela.common.domain.ExamType;
import com.lela.common.domain.ProficiencyLevel;
import com.lela.common.exception.GlobalException;
import com.lela.dailylearningactivity.DailyLearningActivityRepository;
import com.lela.dailylearningactivity.DailyLearningActivityService;
import com.lela.dailylearningactivity.DailyXpBudget;
import com.lela.deck.domain.Deck;
import com.lela.deck.domain.DeckStatus;
import com.lela.deck.domain.DeckVisibility;
import com.lela.deckenrollment.DeckEnrollmentRepository;
import com.lela.deckenrollment.DeckEnrollmentServiceImpl;
import com.lela.deckenrollment.dto.DeckEnrollmentRequest;
import com.lela.flashcard.DeckValidCardService;
import com.lela.flashcard.FlashcardController;
import com.lela.flashcard.FlashcardRepository;
import com.lela.flashcard.FlashcardServiceImpl;
import com.lela.flashcard.FlashcardTagRepository;
import com.lela.flashcard.domain.Flashcard;
import com.lela.role.domain.Role;
import com.lela.study.StudyController;
import com.lela.study.StudyServiceImpl;
import com.lela.typinggame.TypingGameAntiCheatValidator;
import com.lela.typinggame.TypingGameDeckConfigRepository;
import com.lela.typinggame.TypingGameHighScoreRepository;
import com.lela.typinggame.TypingGameRunRepository;
import com.lela.typinggame.TypingGameRunWordRepository;
import com.lela.typinggame.TypingGameServiceImpl;
import com.lela.typinggame.domain.TypingGameMode;
import com.lela.typinggame.dto.StartTypingRunRequest;
import com.lela.userroleassignment.domain.UserRoleAssignment;
import com.lela.users.UsersRepository;
import com.lela.users.domain.Users;
import com.lela.usersubscription.UserSubscriptionRepository;
import com.lela.voice.config.VoiceConfigurationProperties;
import io.jsonwebtoken.Claims;
import jakarta.persistence.EntityManager;
import jakarta.servlet.http.HttpServletRequest;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.modelmapper.ModelMapper;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableHandlerMethodArgumentResolver;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ExtendWith(MockitoExtension.class)
class DeckReadAccessSecurityTest {

    @Mock private DeckRepository deckRepository;
    @Mock private TopicRepository topicRepository;
    @Mock private FlashcardRepository flashcardRepository;
    @Mock private FlashcardTagRepository flashcardTagRepository;
    @Mock private CardProgressRepository cardProgressRepository;
    @Mock private UsersRepository usersRepository;
    @Mock private EntityManager entityManager;
    @Mock private DeckEnrollmentRepository deckEnrollmentRepository;
    @Mock private TypingGameRunRepository typingGameRunRepository;
    @Mock private TypingGameRunWordRepository typingGameRunWordRepository;
    @Mock private TypingGameHighScoreRepository typingGameHighScoreRepository;
    @Mock private TypingGameDeckConfigRepository typingGameDeckConfigRepository;
    @Mock private UserSubscriptionRepository userSubscriptionRepository;
    @Mock private DailyLearningActivityRepository dailyLearningActivityRepository;

    private DeckValidCardService deckValidCardService;
    private DeckServiceImpl deckService;
    private FlashcardServiceImpl flashcardService;
    private StudyServiceImpl studyService;
    private DeckEnrollmentServiceImpl deckEnrollmentService;
    private TypingGameServiceImpl typingGameService;
    private CardProgressServiceImpl cardProgressService;
    private DeckTestServiceImpl deckTestService;

    private MockMvc deckMvc;
    private MockMvc flashcardMvc;
    private MockMvc studyMvc;

    private Users ownerUser;
    private Users otherLearnerL1;
    private Deck publicPublishedL1;
    private Deck privateDeckOfOwner;
    private Deck draftDeckOfOwner;
    private Deck toeicLevel3Deck;
    private Flashcard cardPrivate;
    private Flashcard cardPublic;
    private Flashcard cardLevel3;

    @BeforeEach
    void setUp() {
        deckValidCardService = new DeckValidCardService(
                flashcardRepository, cardProgressRepository, new DeckCardFilter(), deckRepository, usersRepository
        );
        deckService = new DeckServiceImpl(deckRepository, topicRepository, entityManager, usersRepository, deckValidCardService);
        flashcardService = new FlashcardServiceImpl(flashcardRepository, flashcardTagRepository, deckRepository, entityManager, deckValidCardService);
        studyService = new StudyServiceImpl(deckRepository, flashcardRepository, flashcardTagRepository, cardProgressRepository, usersRepository, deckValidCardService);
        deckEnrollmentService = new DeckEnrollmentServiceImpl(deckEnrollmentRepository, usersRepository, entityManager, deckValidCardService);
        typingGameService = new TypingGameServiceImpl(
                typingGameRunRepository, typingGameRunWordRepository, typingGameHighScoreRepository,
                typingGameDeckConfigRepository, deckRepository, flashcardRepository, usersRepository,
                cardProgressRepository, userSubscriptionRepository, dailyLearningActivityRepository,
                new TypingGameAntiCheatValidator(), deckValidCardService
        );

        HttpServletRequest req = mock(HttpServletRequest.class);
        JwtService jwtService = mock(JwtService.class);
        Claims claims = mock(Claims.class);
        lenient().when(req.getHeader("Authorization")).thenReturn("Bearer tok");
        lenient().when(jwtService.parseClaims("tok")).thenReturn(claims);
        lenient().when(claims.get("userId", Long.class)).thenReturn(20L);
        cardProgressService = new CardProgressServiceImpl(cardProgressRepository, new ModelMapper(), jwtService, req, deckValidCardService);

        deckTestService = new DeckTestServiceImpl(
                deckRepository, flashcardRepository, deckEnrollmentRepository, cardProgressRepository,
                mock(QuizRepository.class), mock(QuizAttemptRepository.class), mock(QuizAttemptQuestionRepository.class),
                mock(QuizAttemptOptionRepository.class), mock(QuizAnswerRepository.class), usersRepository,
                mock(TimedQuizStateRepository.class), mock(VocabularyRepository.class), mock(TimedQuizEngine.class),
                mock(VocabularyQuizRewards.class), null, new DeckCardFilter(), mock(DeckTestQuestionGenerator.class),
                mock(DailyXpBudget.class), mock(DailyLearningActivityService.class), new VoiceConfigurationProperties(),
                mock(AchievementService.class), deckValidCardService, new ModelMapper(), new ObjectMapper()
        );

        deckMvc = MockMvcBuilders.standaloneSetup(new DeckController(deckService))
                .setCustomArgumentResolvers(new PageableHandlerMethodArgumentResolver())
                .setControllerAdvice(new GlobalException())
                .build();
        flashcardMvc = MockMvcBuilders.standaloneSetup(new FlashcardController(flashcardService))
                .setCustomArgumentResolvers(new PageableHandlerMethodArgumentResolver())
                .setControllerAdvice(new GlobalException())
                .build();
        studyMvc = MockMvcBuilders.standaloneSetup(new StudyController(studyService))
                .setControllerAdvice(new GlobalException())
                .build();

        ExamType toeic = new ExamType();
        toeic.setId(1L);

        ProficiencyLevel level1 = new ProficiencyLevel();
        level1.setId(1L);
        level1.setDisplayOrder(1);
        level1.setExamType(toeic);

        ProficiencyLevel level3 = new ProficiencyLevel();
        level3.setId(3L);
        level3.setDisplayOrder(3);
        level3.setExamType(toeic);

        Role learnerRole = new Role();
        learnerRole.setRoleCode("LEARNER");
        UserRoleAssignment learnerAssign = new UserRoleAssignment();
        learnerAssign.setRole(learnerRole);

        ownerUser = new Users();
        ownerUser.setId(10L);
        ownerUser.setUsername("owner10");
        ownerUser.setCurrentLevel(level1);
        ownerUser.setRoleAssignments(Set.of(learnerAssign));

        otherLearnerL1 = new Users();
        otherLearnerL1.setId(20L);
        otherLearnerL1.setUsername("learner20");
        otherLearnerL1.setCurrentLevel(level1);
        otherLearnerL1.setRoleAssignments(Set.of(learnerAssign));

        publicPublishedL1 = makeDeck(100L, ownerUser, DeckStatus.PUBLISHED, DeckVisibility.PUBLIC, toeic, level1);
        privateDeckOfOwner = makeDeck(101L, ownerUser, DeckStatus.PUBLISHED, DeckVisibility.PRIVATE, null, null);
        draftDeckOfOwner = makeDeck(102L, ownerUser, DeckStatus.DRAFT, DeckVisibility.PUBLIC, null, null);
        toeicLevel3Deck = makeDeck(103L, ownerUser, DeckStatus.PUBLISHED, DeckVisibility.PUBLIC, toeic, level3);

        cardPublic = makeCard(1001L, publicPublishedL1, "book", "Quyển sách");
        cardPrivate = makeCard(1002L, privateDeckOfOwner, "secret", "Từ riêng tư");
        cardLevel3 = makeCard(1003L, toeicLevel3Deck, "acquire", "Đạt được");

        lenient().when(usersRepository.findByUsername("owner10")).thenReturn(Optional.of(ownerUser));
        lenient().when(usersRepository.findByUsername("learner20")).thenReturn(Optional.of(otherLearnerL1));
        lenient().when(deckRepository.findById(100L)).thenReturn(Optional.of(publicPublishedL1));
        lenient().when(deckRepository.findById(101L)).thenReturn(Optional.of(privateDeckOfOwner));
        lenient().when(deckRepository.findById(102L)).thenReturn(Optional.of(draftDeckOfOwner));
        lenient().when(deckRepository.findById(103L)).thenReturn(Optional.of(toeicLevel3Deck));
        lenient().when(flashcardRepository.findById(1002L)).thenReturn(Optional.of(cardPrivate));
        lenient().when(flashcardRepository.findById(1003L)).thenReturn(Optional.of(cardLevel3));
    }

    private Deck makeDeck(Long id, Users owner, DeckStatus status, DeckVisibility visibility, ExamType examType, ProficiencyLevel level) {
        Deck d = new Deck();
        d.setId(id);
        d.setTitle("Deck " + id);
        d.setOwner(owner);
        d.setStatus(status);
        d.setVisibility(visibility);
        d.setExamType(examType);
        d.setLevel(level);
        d.isActive = true;
        return d;
    }

    private Flashcard makeCard(Long id, Deck deck, String front, String back) {
        Flashcard f = new Flashcard();
        f.setId(id);
        f.setDeck(deck);
        f.setFrontText(front);
        f.setBackText(back);
        f.isActive = true;
        return f;
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    private void setAuth(String username, String role) {
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(username, null, List.of(new SimpleGrantedAuthority(role)))
        );
    }

    @Test
    void privateDraftAndHigherLevelDecksAreBlockedAcrossReadEndpoints() throws Exception {
        setAuth("learner20", "ROLE_LEARNER");

        for (Long blockedDeckId : List.of(101L, 102L, 103L)) {
            deckMvc.perform(get("/decks/" + blockedDeckId)).andExpect(status().isForbidden());
            flashcardMvc.perform(get("/flashcards/deck/" + blockedDeckId)).andExpect(status().isForbidden());
            studyMvc.perform(get("/study/decks/" + blockedDeckId + "/cards")).andExpect(status().isForbidden());
        }
        flashcardMvc.perform(get("/flashcards/1002")).andExpect(status().isForbidden());
        flashcardMvc.perform(get("/flashcards/1003")).andExpect(status().isForbidden());

        // Guest on level-gated & private/draft decks
        SecurityContextHolder.clearContext();
        flashcardMvc.perform(get("/flashcards/deck/103")).andExpect(status().isForbidden());
        studyMvc.perform(get("/study/decks/103/cards")).andExpect(status().isForbidden());
        flashcardMvc.perform(get("/flashcards/deck/101")).andExpect(status().isForbidden());
        studyMvc.perform(get("/study/decks/102/cards")).andExpect(status().isForbidden());

        // Owner can still view own DRAFT & PRIVATE decks
        setAuth("owner10", "ROLE_LEARNER");
        when(flashcardRepository.findAllByDeckIdAndIsActiveTrue(101L)).thenReturn(List.of(cardPrivate));
        flashcardMvc.perform(get("/flashcards/deck/101")).andExpect(status().isOk());
        flashcardMvc.perform(get("/flashcards/1002")).andExpect(status().isOk());
        studyMvc.perform(get("/study/decks/101/cards")).andExpect(status().isOk());
    }

    @Test
    void tagAndOwnerQueriesFilterOutPrivateDraftAndHigherLevelDecksForOtherLearners() throws Exception {
        when(flashcardRepository.findByTagIdAndIsActiveTrue(eq(5L), eq(Pageable.unpaged())))
                .thenReturn(new PageImpl<>(List.of(cardPublic, cardPrivate, cardLevel3)));
        when(deckRepository.findByOwnerIdAndIsActiveTrue(eq(10L), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(publicPublishedL1, privateDeckOfOwner, draftDeckOfOwner, toeicLevel3Deck), PageRequest.of(0, 20), 4));

        setAuth("learner20", "ROLE_LEARNER");
        flashcardMvc.perform(get("/flashcards/tag/5"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].id").value(1001));

        deckMvc.perform(get("/decks/owner/10"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].id").value(100));

        // Self sees all 4 owned decks
        setAuth("owner10", "ROLE_LEARNER");
        deckMvc.perform(get("/decks/owner/10"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(4));
    }

    @Test
    void enrollTypingDeckTestAndCardProgressRejectHigherLevelOrPrivateDecks() {
        setAuth("learner20", "ROLE_LEARNER");

        DeckEnrollmentRequest enrollReq = new DeckEnrollmentRequest();
        enrollReq.setDeckId(103L);
        assertThrows(AccessDeniedException.class, () -> deckEnrollmentService.enrollDeck(enrollReq));
        verify(deckEnrollmentRepository, never()).save(any());

        StartTypingRunRequest typingReq = StartTypingRunRequest.builder().deckId(101L).mode(TypingGameMode.EASY).build();
        assertThrows(AccessDeniedException.class, () -> typingGameService.startRun(typingReq));
        verify(typingGameRunRepository, never()).save(any());

        assertThrows(AccessDeniedException.class, () -> deckTestService.startDeckTest(103L));
        assertThrows(AccessDeniedException.class, () -> cardProgressService.getProgressByDeck(103L, PageRequest.of(0, 10)));
        assertThrows(AccessDeniedException.class, () -> cardProgressService.getReviewCards(101L, PageRequest.of(0, 10)));
        assertThrows(AccessDeniedException.class, () -> cardProgressService.getNewCards(102L, PageRequest.of(0, 10)));

        when(deckRepository.findAll()).thenReturn(List.of(publicPublishedL1, privateDeckOfOwner, draftDeckOfOwner, toeicLevel3Deck));
        when(flashcardRepository.findAllByDeckIdInAndIsActiveTrue(any())).thenReturn(List.of(cardPublic));
        assertEquals(1, typingGameService.getDecks().size());
        assertEquals(100L, typingGameService.getDecks().get(0).getDeckId());
    }
}
