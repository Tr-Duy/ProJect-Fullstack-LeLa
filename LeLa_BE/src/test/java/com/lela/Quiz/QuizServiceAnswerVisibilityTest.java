package com.lela.Quiz;

import com.lela.Quiz.domain.Quiz;
import com.lela.Quiz.domain.QuizCategory;
import com.lela.Quiz.dto.QuizResponse;
import com.lela.QuizAttempt.QuizAttemptRepository;
import com.lela.QuizQuestion.dto.QuizQuestionResponse;
import com.lela.QuizQuestionOption.dto.QuizQuestionOptionResponse;
import com.lela.common.ExamTypeRepository;
import com.lela.common.ProficiencyLevelRepository;
import com.lela.common.exception.GlobalException;
import com.lela.deck.DeckRepository;
import com.lela.users.UsersRepository;
import com.lela.users.domain.Users;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.modelmapper.ModelMapper;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.List;
import java.util.Optional;

import static org.hamcrest.Matchers.nullValue;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ExtendWith(MockitoExtension.class)
class QuizServiceAnswerVisibilityTest {

    @Mock private QuizRepository quizRepository;
    @Mock private DeckRepository deckRepository;
    @Mock private UsersRepository usersRepository;
    @Mock private ExamTypeRepository examTypeRepository;
    @Mock private ProficiencyLevelRepository proficiencyLevelRepository;
    @Mock private QuizAttemptRepository quizAttemptRepository;
    @Mock private com.lela.deckenrollment.DeckEnrollmentRepository deckEnrollmentRepository;
    @Mock private com.lela.Quiz.decktest.DeckTestService deckTestService;
    @Mock private ModelMapper mapper;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        QuizServiceImpl quizService = new QuizServiceImpl(
                quizRepository, deckRepository, usersRepository, examTypeRepository,
                proficiencyLevelRepository, quizAttemptRepository, deckEnrollmentRepository, new QuizRoadmapProperties(), deckTestService, mapper
        );
        mockMvc = MockMvcBuilders.standaloneSetup(new QuizController(quizService))
                .setControllerAdvice(new GlobalException())
                .build();

        Quiz quiz = new Quiz();
        quiz.setId(5L);
        quiz.setQuizCategory(QuizCategory.NORMAL);
        quiz.setTitle("TOEIC Part 5");

        QuizQuestionOptionResponse opt = new QuizQuestionOptionResponse();
        opt.setId(100L);
        opt.setOptionText("Answer A");
        opt.setIsCorrect(true);

        QuizQuestionResponse q = new QuizQuestionResponse();
        q.setId(10L);
        q.setQuestionText("Q1");
        q.setOptions(List.of(opt));

        QuizResponse fullRes = QuizResponse.builder()
                .id(5L)
                .quizCategory(QuizCategory.NORMAL)
                .title("TOEIC Part 5")
                .questions(List.of(q))
                .build();

        when(quizRepository.findById(5L)).thenReturn(Optional.of(quiz));
        when(mapper.map(quiz, QuizResponse.class)).thenReturn(fullRes);

        Users learner = new Users();
        learner.setId(10L);
        learner.setUsername("learner1");
        lenient().when(usersRepository.findByUsername("learner1")).thenReturn(Optional.of(learner));

        Users admin = new Users();
        admin.setId(1L);
        admin.setUsername("admin");
        lenient().when(usersRepository.findByUsername("admin")).thenReturn(Optional.of(admin));
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void learnerAndGuestDoNotReceiveQuestionsOrIsCorrectFromGetQuizById() throws Exception {
        mockMvc.perform(get("/quizzes/5"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.quizCategory").value("NORMAL"))
                .andExpect(jsonPath("$.data.questions").value(nullValue()));

        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken("learner1", null, List.of(new SimpleGrantedAuthority("ROLE_LEARNER")))
        );
        mockMvc.perform(get("/quizzes/5"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.quizCategory").value("NORMAL"))
                .andExpect(jsonPath("$.data.questions").value(nullValue()));
    }

    @Test
    void adminStillReceivesQuestionsFromGetQuizById() throws Exception {
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken("admin", null, List.of(new SimpleGrantedAuthority("ROLE_ADMIN")))
        );

        mockMvc.perform(get("/quizzes/5"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.questions[0].options[0].isCorrect").value(true));
    }
}
