package com.lela.deck;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.lela.auth.JwtService;
import com.lela.common.exception.GlobalException;
import com.lela.deck.dto.TopicDTO;
import com.lela.tag.TagController;
import com.lela.tag.TagService;
import com.lela.tag.dto.TagRequest;
import com.lela.tag.dto.TagResponse;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest({TopicController.class, TagController.class})
@AutoConfigureMockMvc(addFilters = false)
@Import({TopicsTagsControllerSecurityTest.MethodSecurityTestConfig.class, GlobalException.class})
class TopicsTagsControllerSecurityTest {

    @TestConfiguration
    @EnableMethodSecurity
    static class MethodSecurityTestConfig {
    }

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @MockitoBean
    private TopicService topicService;

    @MockitoBean
    private TagService tagService;

    @MockitoBean
    private JwtService jwtService;

    @Test
    @WithMockUser(username = "learner1", roles = {"LEARNER"})
    void learnerCannotWriteTopicsOrTags() throws Exception {
        TopicDTO topic = new TopicDTO();
        topic.setName("Grammar");

        TagRequest tag = new TagRequest();
        tag.setName("TOEIC");

        mockMvc.perform(post("/topics")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(topic)))
                .andExpect(status().isForbidden());
        mockMvc.perform(patch("/topics/1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(topic)))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/tags")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(tag)))
                .andExpect(status().isForbidden());
        mockMvc.perform(patch("/tags/1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(tag)))
                .andExpect(status().isForbidden());
        mockMvc.perform(delete("/tags/1"))
                .andExpect(status().isForbidden());

        verifyNoInteractions(topicService, tagService);
    }

    @Test
    @WithMockUser(username = "creator1", roles = {"CONTENT_CREATOR"})
    void contentCreatorCanWriteTopicsAndTags() throws Exception {
        TopicDTO topic = new TopicDTO();
        topic.setId(1L);
        topic.setName("Grammar");
        when(topicService.createTopic(any(TopicDTO.class))).thenReturn(topic);
        when(topicService.updateTopic(eq(1L), any(TopicDTO.class))).thenReturn(topic);

        TagRequest tagReq = new TagRequest();
        tagReq.setName("TOEIC");
        TagResponse tagRes = TagResponse.builder().id(1L).name("TOEIC").slug("toeic").build();
        when(tagService.createTag(any(TagRequest.class))).thenReturn(tagRes);
        when(tagService.updateTag(eq(1L), any(TagRequest.class))).thenReturn(tagRes);

        mockMvc.perform(post("/topics")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(topic)))
                .andExpect(status().isCreated());
        mockMvc.perform(patch("/topics/1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(topic)))
                .andExpect(status().isOk());

        mockMvc.perform(post("/tags")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(tagReq)))
                .andExpect(status().isCreated());
        mockMvc.perform(patch("/tags/1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(tagReq)))
                .andExpect(status().isOk());
        mockMvc.perform(delete("/tags/1"))
                .andExpect(status().isOk());
    }

    @Test
    @WithMockUser(username = "mod1", roles = {"MODERATOR"})
    void moderatorCanWriteTopicsAndTags() throws Exception {
        TagRequest tagReq = new TagRequest();
        tagReq.setName("Part5");
        when(tagService.createTag(any(TagRequest.class)))
                .thenReturn(TagResponse.builder().id(2L).name("Part5").slug("part5").build());

        mockMvc.perform(post("/tags")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(tagReq)))
                .andExpect(status().isCreated());
    }
}
