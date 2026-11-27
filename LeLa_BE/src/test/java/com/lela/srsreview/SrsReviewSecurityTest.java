package com.lela.srsreview;

import com.lela.achievement.AchievementService;
import com.lela.cardprogress.CardProgressRepository;
import com.lela.common.exception.GlobalException;
import com.lela.dailylearningactivity.DailyLearningActivityService;
import com.lela.flashcard.DeckValidCardService;
import com.lela.flashcard.FlashcardRepository;
import com.lela.reviewsession.ReviewSessionRepository;
import com.lela.users.UsersRepository;
import com.lela.users.domain.Users;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.modelmapper.ModelMapper;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableHandlerMethodArgumentResolver;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.List;
import java.util.Optional;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ExtendWith(MockitoExtension.class)
class SrsReviewSecurityTest {

    @Mock private SrsReviewRepository srsReviewRepository;
    @Mock private ReviewSessionRepository reviewSessionRepository;
    @Mock private UsersRepository usersRepository;
    @Mock private FlashcardRepository flashcardRepository;
    @Mock private CardProgressRepository cardProgressRepository;
    @Mock private ModelMapper modelMapper;
    @Mock private DailyLearningActivityService dailyLearningActivityService;
    @Mock private SrsAlgorithmStrategy srsAlgorithmStrategy;
    @Mock private ApplicationEventPublisher eventPublisher;
    @Mock private AchievementService achievementService;
    @Mock private DeckValidCardService deckValidCardService;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        SrsReviewServiceImpl service = new SrsReviewServiceImpl(
                srsReviewRepository, reviewSessionRepository, usersRepository, flashcardRepository,
                cardProgressRepository, modelMapper, dailyLearningActivityService, srsAlgorithmStrategy,
                eventPublisher, achievementService, deckValidCardService
        );
        mockMvc = MockMvcBuilders.standaloneSetup(new SrsReviewController(service))
                .setCustomArgumentResolvers(new PageableHandlerMethodArgumentResolver())
                .setControllerAdvice(new GlobalException())
                .build();

        Users learner = new Users();
        learner.setId(10L);
        learner.setUsername("learner10");
        lenient().when(usersRepository.findByUsername("learner10")).thenReturn(Optional.of(learner));

        Users admin = new Users();
        admin.setId(1L);
        admin.setUsername("admin");
        lenient().when(usersRepository.findByUsername("admin")).thenReturn(Optional.of(admin));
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
    void learnerCannotReadOtherUsersSrsHistoryOrStatistics() throws Exception {
        setAuth("learner10", "ROLE_LEARNER");

        mockMvc.perform(get("/srs-reviews/history").param("userId", "20"))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/srs-reviews/statistics").param("userId", "20"))
                .andExpect(status().isForbidden());

        verify(srsReviewRepository, never()).findAllByUserId(any(), any());
        verify(deckValidCardService, never()).getValidUserProgressStats(any());
    }

    @Test
    void learnerCanReadOwnAndAdminCanReadAnyUser() throws Exception {
        Page<com.lela.srsreview.domain.SrsReview> emptyPage = new PageImpl<>(List.of(), PageRequest.of(0, 20), 0);
        when(srsReviewRepository.findAllByUserId(eq(10L), any(Pageable.class))).thenReturn(emptyPage);
        when(srsReviewRepository.findAllByUserId(eq(20L), any(Pageable.class))).thenReturn(emptyPage);
        when(deckValidCardService.getValidUserProgressStats(20L))
                .thenReturn(new DeckValidCardService.ValidProgressStats(5L, 2L, 1L, 0L));

        setAuth("learner10", "ROLE_LEARNER");
        mockMvc.perform(get("/srs-reviews/history")).andExpect(status().isOk());
        mockMvc.perform(get("/srs-reviews/history").param("userId", "10")).andExpect(status().isOk());

        setAuth("admin", "ROLE_ADMIN");
        mockMvc.perform(get("/srs-reviews/history").param("userId", "20")).andExpect(status().isOk());
        mockMvc.perform(get("/srs-reviews/statistics").param("userId", "20")).andExpect(status().isOk());
    }
}
