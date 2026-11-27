package com.lela.Quiz;

import com.lela.QuizQuestionOption.QuizQuestionOptionController;
import com.lela.QuizQuestionOption.QuizQuestionOptionService;
import com.lela.QuizQuestionOption.dto.QuizQuestionOptionResponse;
import com.lela.auth.JwtService;
import com.lela.common.exception.GlobalException;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(QuizQuestionOptionController.class)
@AutoConfigureMockMvc(addFilters = false)
@Import({QuizQuestionOptionControllerSecurityTest.MethodSecurityTestConfig.class, GlobalException.class})
class QuizQuestionOptionControllerSecurityTest {

    @TestConfiguration
    @EnableMethodSecurity
    static class MethodSecurityTestConfig {
    }

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private QuizQuestionOptionService service;

    @MockitoBean
    private JwtService jwtService;

    @Test
    @WithMockUser(username = "learner1", roles = {"LEARNER"})
    void learnerCannotListQuizQuestionOptions() throws Exception {
        mockMvc.perform(get("/quiz-question-options"))
                .andExpect(status().isForbidden());

        verifyNoInteractions(service);
    }

    @Test
    @WithMockUser(username = "creator1", roles = {"CONTENT_CREATOR"})
    void staffCanListQuizQuestionOptions() throws Exception {
        QuizQuestionOptionResponse option = new QuizQuestionOptionResponse();
        option.setId(1L);
        when(service.findAll(any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(option), PageRequest.of(0, 10), 1));

        mockMvc.perform(get("/quiz-question-options"))
                .andExpect(status().isOk());
    }
}
