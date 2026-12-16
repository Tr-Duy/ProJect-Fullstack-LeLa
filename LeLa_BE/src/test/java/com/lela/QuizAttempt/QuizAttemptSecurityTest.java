package com.lela.QuizAttempt;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.lela.Quiz.QuizRepository;
import com.lela.Quiz.decktest.DeckTestController;
import com.lela.Quiz.decktest.DeckTestService;
import com.lela.Quiz.decktest.DeckTestServiceImpl;
import com.lela.Quiz.domain.Quiz;
import com.lela.Quiz.domain.QuizCategory;
import com.lela.Quiz.timed.TimedQuizController;
import com.lela.Quiz.timed.TimedQuizEngine;
import com.lela.Quiz.timed.TimedQuizProperties;
import com.lela.Quiz.timed.TimedQuizState;
import com.lela.Quiz.timed.TimedQuizStateRepository;
import com.lela.Quiz.timed.VocabularyGenerator;
import com.lela.Quiz.timed.VocabularyQuizRewards;
import com.lela.Quiz.timed.VocabularyRepository;
import com.lela.QuizAnswer.QuizAnswerRepository;
import com.lela.QuizAttempt.domain.QuizAttempt;
import com.lela.QuizAttempt.dto.QuizSubmitRequest;
import com.lela.QuizAttemptOption.QuizAttemptOptionRepository;
import com.lela.QuizAttemptQuestion.QuizAttemptQuestionRepository;
import com.lela.QuizQuestion.QuizQuestionRepository;
import com.lela.QuizQuestionOption.QuizQuestionOptionRepository;
import com.lela.achievement.AchievementService;
import com.lela.common.exception.GlobalException;
import com.lela.deck.DeckRepository;
import com.lela.deckenrollment.DeckEnrollmentRepository;
import com.lela.flashcard.DeckValidCardService;
import com.lela.users.UsersRepository;
import com.lela.users.domain.Users;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.modelmapper.ModelMapper;
import org.springframework.http.MediaType;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ExtendWith(MockitoExtension.class)
class QuizAttemptSecurityTest {

    @Mock private QuizAttemptRepository quizAttemptRepository;
    @Mock private QuizRepository quizRepository;
    @Mock private UsersRepository usersRepository;
    @Mock private com.lela.common.ProficiencyLevelRepository levelRepository;
    @Mock private QuizAttemptQuestionRepository quizAttemptQuestionRepository;
    @Mock private QuizQuestionOptionRepository quizQuestionOptionRepository;
    @Mock private QuizAttemptOptionRepository quizAttemptOptionRepository;
    @Mock private QuizAnswerRepository quizAnswerRepository;
    @Mock private AchievementService achievementService;
    @Mock private DeckRepository deckRepository;
    @Mock private DeckEnrollmentRepository deckEnrollmentRepository;
    @Mock private DeckValidCardService deckValidCardService;
    @Mock private ModelMapper mapper;
    @Mock private VocabularyQuizRewards vocabularyQuizRewards;
    @Mock private DeckTestService deckTestService;
    @Mock private TimedQuizProperties timedQuizProperties;
    @Mock private VocabularyRepository vocabularyRepository;
    @Mock private VocabularyGenerator vocabularyGenerator;
    @Mock private TimedQuizStateRepository timedQuizStateRepository;

    private TimedQuizEngine timedQuizEngine;
    private QuizAttemptServiceImpl quizAttemptService;
    private MockMvc quizAttemptMvc;
    private MockMvc timedQuizMvc;
    private MockMvc deckTestMvc;

    private Users learnerA;
    private Users learnerB;
    private QuizAttempt normalAttemptOfB;
    private QuizAttempt timedAttemptOfB;

    @BeforeEach
    void setUp() {
        ObjectMapper objectMapper = new ObjectMapper();
        timedQuizEngine = new TimedQuizEngine(
                timedQuizProperties, vocabularyRepository, vocabularyGenerator, quizRepository,
                quizAttemptRepository, quizAttemptQuestionRepository, quizAttemptOptionRepository,
                usersRepository, timedQuizStateRepository, objectMapper, deckRepository, deckValidCardService
        );
        quizAttemptService = new QuizAttemptServiceImpl(
                quizAttemptRepository, quizRepository, usersRepository, levelRepository,
                quizAttemptQuestionRepository, quizAttemptOptionRepository,
                quizQuestionOptionRepository, quizAnswerRepository, achievementService,
                deckRepository, deckEnrollmentRepository, deckValidCardService, mapper,
                timedQuizEngine, vocabularyQuizRewards, deckTestService
        );

        quizAttemptMvc = MockMvcBuilders.standaloneSetup(new QuizAttemptController(quizAttemptService))
                .setControllerAdvice(new GlobalException())
                .build();
        timedQuizMvc = MockMvcBuilders.standaloneSetup(new TimedQuizController(timedQuizEngine))
                .setControllerAdvice(new GlobalException())
                .build();
        deckTestMvc = MockMvcBuilders.standaloneSetup(new DeckTestController(deckTestService, timedQuizEngine))
                .setControllerAdvice(new GlobalException())
                .build();

        learnerA = new Users();
        learnerA.setId(10L);
        learnerA.setUsername("learnerA");

        learnerB = new Users();
        learnerB.setId(20L);
        learnerB.setUsername("learnerB");

        Quiz normalQuiz = new Quiz();
        normalQuiz.setId(1L);
        normalQuiz.setTitle("Normal Quiz");
        normalQuiz.setQuizCategory(QuizCategory.NORMAL);

        normalAttemptOfB = new QuizAttempt();
        normalAttemptOfB.setId(500L);
        normalAttemptOfB.setPublicId("pub-500");
        normalAttemptOfB.setUser(learnerB);
        normalAttemptOfB.setQuiz(normalQuiz);

        timedAttemptOfB = new QuizAttempt();
        timedAttemptOfB.setId(600L);
        timedAttemptOfB.setPublicId("pub-600");
        timedAttemptOfB.setUser(learnerB);

        lenient().when(usersRepository.findByUsername("learnerA")).thenReturn(Optional.of(learnerA));
        lenient().when(usersRepository.findByUsername("learnerB")).thenReturn(Optional.of(learnerB));
        lenient().when(quizAttemptRepository.findById(500L)).thenReturn(Optional.of(normalAttemptOfB));
        lenient().when(quizAttemptRepository.findByPublicId("pub-500")).thenReturn(Optional.of(normalAttemptOfB));
        lenient().when(quizAttemptRepository.findById(600L)).thenReturn(Optional.of(timedAttemptOfB));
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
    void learnerCannotSubmitOrViewOrEventAnotherUsersAttempt() throws Exception {
        setAuth("learnerA", "ROLE_LEARNER");

        TimedQuizState timedState = new TimedQuizState();
        timedState.setAttemptId(600L);
        when(timedQuizStateRepository.lockByAttemptId(600L)).thenReturn(Optional.of(timedState));

        quizAttemptMvc.perform(post("/quiz-attempts/500/submit")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"answers\":[]}"))
                .andExpect(status().isForbidden());

        quizAttemptMvc.perform(get("/quiz-attempts/pub-500/detail"))
                .andExpect(status().isForbidden());

        timedQuizMvc.perform(post("/quiz-attempts/vocabulary/600/event")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"action\":\"OPEN\",\"index\":0,\"requestId\":\"req-1\"}"))
                .andExpect(status().isForbidden());

        deckTestMvc.perform(post("/deck-tests/600/event")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"action\":\"OPEN\",\"index\":0,\"requestId\":\"req-2\"}"))
                .andExpect(status().isForbidden());

        verify(quizAnswerRepository, never()).deleteAll(any());
        verify(quizAttemptRepository, never()).save(any());
    }

    @Test
    void deckTestServiceSubmitBlocksNonOwnerLearner() {
        setAuth("learnerA", "ROLE_LEARNER");
        DeckTestServiceImpl realDeckTestService = new DeckTestServiceImpl(
                deckRepository, null, deckEnrollmentRepository, null, quizRepository,
                quizAttemptRepository, quizAttemptQuestionRepository, quizAttemptOptionRepository,
                quizAnswerRepository, usersRepository, timedQuizStateRepository, null,
                timedQuizEngine, vocabularyQuizRewards, null, null, null, null, null, null, achievementService,
                deckValidCardService, mapper, new ObjectMapper()
        );

        assertThrows(AccessDeniedException.class,
                () -> realDeckTestService.submitDeckTest(500L, new QuizSubmitRequest()));
    }

    @Test
    void adminCanSubmitAlreadySubmittedAttemptWithoutOwnerMatch() {
        setAuth("admin", "ROLE_ADMIN");
        normalAttemptOfB.setSubmittedAt(LocalDateTime.now());
        lenient().when(quizAttemptQuestionRepository.findByAttemptId(500L)).thenReturn(List.of());
        lenient().when(quizAnswerRepository.findByAttemptId(500L)).thenReturn(List.of());
        lenient().when(mapper.map(normalAttemptOfB, com.lela.QuizAttempt.dto.QuizAttemptDetailResponse.class))
                .thenReturn(new com.lela.QuizAttempt.dto.QuizAttemptDetailResponse());

        assertNotNull(quizAttemptService.submit(500L, new QuizSubmitRequest()));
    }
}
