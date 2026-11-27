package com.lela.ai.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.lela.Quiz.QuizService;
import com.lela.Quiz.decktest.DeckCardFilter;
import com.lela.Quiz.dto.QuizResponse;
import com.lela.ai.controller.AiGenerationController;
import com.lela.cardprogress.CardProgressRepository;
import com.lela.common.exception.GlobalException;
import com.lela.deck.DeckRepository;
import com.lela.deck.domain.Deck;
import com.lela.flashcard.DeckValidCardService;
import com.lela.flashcard.FlashcardRepository;
import com.lela.users.UsersRepository;
import com.lela.users.domain.Users;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.net.http.HttpResponse;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ExtendWith(MockitoExtension.class)
class AiQuizGenerationSecurityTest {

    @Mock private GeminiClient geminiClient;
    @Mock private QuizService quizService;
    @Mock private UsersRepository usersRepository;
    @Mock private DeckRepository deckRepository;
    @Mock private FlashcardRepository flashcardRepository;
    @Mock private CardProgressRepository cardProgressRepository;

    private MockMvc mockMvc;
    private Users learner;
    private Users admin;
    private Deck adminDeck;
    private Deck learnerDeck;

    @BeforeEach
    void setUp() {
        DeckValidCardService deckValidCardService = new DeckValidCardService(
                flashcardRepository, cardProgressRepository, new DeckCardFilter(), deckRepository, usersRepository
        );
        AiQuizGeneratorService generatorService = new AiQuizGeneratorService(
                geminiClient, new ObjectMapper(), quizService, usersRepository, deckRepository, deckValidCardService
        );
        mockMvc = MockMvcBuilders.standaloneSetup(new AiGenerationController(generatorService))
                .setControllerAdvice(new GlobalException())
                .build();

        learner = new Users();
        learner.setId(10L);
        learner.setUsername("learner1");

        admin = new Users();
        admin.setId(1L);
        admin.setUsername("admin");

        adminDeck = new Deck();
        adminDeck.setId(1004L);
        adminDeck.setOwner(admin);

        learnerDeck = new Deck();
        learnerDeck.setId(700L);
        learnerDeck.setOwner(learner);

        lenient().when(usersRepository.findByUsername("learner1")).thenReturn(Optional.of(learner));
        lenient().when(usersRepository.findByUsername("admin")).thenReturn(Optional.of(admin));
        lenient().when(deckRepository.findById(1004L)).thenReturn(Optional.of(adminDeck));
        lenient().when(deckRepository.findById(700L)).thenReturn(Optional.of(learnerDeck));
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void learnerCannotGenerateQuizIntoOtherUsersOrSystemDeck() throws Exception {
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken("learner1", null, List.of(new SimpleGrantedAuthority("ROLE_LEARNER")))
        );

        mockMvc.perform(post("/ai/generate/quiz")
                        .param("topic", "Business")
                        .param("targetDeckId", "1004"))
                .andExpect(status().isForbidden());

        verify(geminiClient, never()).generateContent(any());
        verify(quizService, never()).create(any());
    }

    @Test
    @SuppressWarnings("unchecked")
    void deckOwnerCanGenerateQuizIntoOwnDeck() throws Exception {
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken("learner1", null, List.of(new SimpleGrantedAuthority("ROLE_LEARNER")))
        );

        HttpResponse<String> httpResponse = mock(HttpResponse.class);
        when(httpResponse.statusCode()).thenReturn(200);
        when(httpResponse.body()).thenReturn(
                "{\"candidates\":[{\"content\":{\"parts\":[{\"text\":\"[{\\\"questionText\\\":\\\"Q1\\\",\\\"options\\\":[\\\"A\\\",\\\"B\\\",\\\"C\\\",\\\"D\\\"],\\\"correctOptionIndex\\\":0,\\\"explanation\\\":\\\"Exp\\\"}]\"}]}}]}"
        );
        when(geminiClient.generateContent(any())).thenReturn(CompletableFuture.completedFuture(httpResponse));
        when(quizService.create(any())).thenReturn(QuizResponse.builder().id(99L).deckId(700L).build());

        mockMvc.perform(post("/ai/generate/quiz")
                        .param("topic", "Business")
                        .param("targetDeckId", "700"))
                .andExpect(status().isOk());

        verify(quizService).create(any());
    }
}
