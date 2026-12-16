package com.lela.voice.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.lela.deck.domain.Topic;
import com.lela.deckenrollment.DeckEnrollmentRepository;
import com.lela.deckenrollment.domain.DeckEnrollmentStatus;
import com.lela.users.domain.Users;
import com.lela.voice.config.VoiceConfigurationProperties;
import com.lela.voice.domain.ConversationScenario;
import com.lela.voice.domain.UserConversationLevel;
import com.lela.voice.repository.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class VoiceScenarioTopicFilterTest {
    @Mock ConversationQuotaService quotaService;
    @Mock ConversationLevelService levelService;
    @Mock TargetWordSelector targetWordSelector;
    @Mock VocabularyWhitelistService whitelistService;
    @Mock VoiceAiService voiceAiService;
    @Mock VoiceSessionFinalizer sessionFinalizer;
    @Mock ConversationScenarioRepository scenarioRepository;
    @Mock DeckEnrollmentRepository deckEnrollmentRepository;
    @Mock ConversationSessionRepository sessionRepository;
    @Mock ConversationTurnRepository turnRepository;
    @Mock ConversationTargetWordRepository targetWordRepository;
    @Mock UserConversationLevelRepository levelRepository;
    @Mock FoundationWordRepository foundationWordRepository;
    @Mock VoiceConfigurationProperties properties;
    @Mock ObjectMapper objectMapper;

    @InjectMocks VoiceConversationServiceImpl service;

    @Test
    void returnsOnlyActiveScenariosAtLearnerLevelForTopicsFromCurrentDeckEnrollments() {
        Users user = new Users();
        user.setId(41L);
        when(levelService.getOrCreateLevel(41L, user)).thenReturn(
                UserConversationLevel.builder().userId(41L).currentLevel(300).build());
        when(deckEnrollmentRepository.findTopicIdsForUser(41L,
                List.of(DeckEnrollmentStatus.ACTIVE, DeckEnrollmentStatus.COMPLETED)))
                .thenReturn(List.of(7L, 9L));

        Topic topic = new Topic();
        topic.setId(7L);
        topic.setName("Travel");
        ConversationScenario scenario = ConversationScenario.builder()
                .id(3L).title("At the airport").slug("airport")
                .levelMin(250).levelMax(400).topic(topic)
                .aiRole("Agent").userRole("Passenger")
                .description("Check in for a flight.").openingLine("Where are you flying today?")
                .isActive(true).build();
        when(scenarioRepository.findActiveForLevelAndTopics(300, List.of(7L, 9L)))
                .thenReturn(List.of(scenario));

        var result = service.getScenarios(user);

        assertEquals(1, result.size());
        assertEquals(7L, result.get(0).topicId());
        assertEquals("Travel", result.get(0).topicName());
        verify(scenarioRepository).findActiveForLevelAndTopics(300, List.of(7L, 9L));
        verify(scenarioRepository, never()).findByIsActiveTrue();
        verify(scenarioRepository, never()).findAll();
    }

    @Test
    void returnsNoScenariosWhenLearnerHasNoEnrolledDeckTopics() {
        Users user = new Users();
        user.setId(41L);
        when(levelService.getOrCreateLevel(41L, user)).thenReturn(
                UserConversationLevel.builder().userId(41L).currentLevel(300).build());
        when(deckEnrollmentRepository.findTopicIdsForUser(41L,
                List.of(DeckEnrollmentStatus.ACTIVE, DeckEnrollmentStatus.COMPLETED)))
                .thenReturn(List.of());

        assertEquals(List.of(), service.getScenarios(user));
        verifyNoInteractions(scenarioRepository);
    }

    @Test
    void rejectsStartingScenarioOutsideLearnerLevelAndEnrolledTopics() {
        Users user = new Users();
        user.setId(41L);
        when(levelService.getOrCreateLevel(41L, user)).thenReturn(
                UserConversationLevel.builder().userId(41L).currentLevel(300).build());
        when(deckEnrollmentRepository.findTopicIdsForUser(41L,
                List.of(DeckEnrollmentStatus.ACTIVE, DeckEnrollmentStatus.COMPLETED)))
                .thenReturn(List.of(7L));
        ConversationScenario available = ConversationScenario.builder().id(3L).slug("airport")
                .isActive(true).levelMin(200).levelMax(400).build();
        when(scenarioRepository.findActiveForLevelAndTopics(300, List.of(7L)))
                .thenReturn(List.of(available));

        var error = assertThrows(org.springframework.web.server.ResponseStatusException.class,
                () -> service.startSession(user, new com.lela.voice.dto.VoiceStartRequest("hidden-scenario", null)));

        assertEquals(org.springframework.http.HttpStatus.FORBIDDEN, error.getStatusCode());
        verifyNoInteractions(targetWordSelector, quotaService);
    }
}
