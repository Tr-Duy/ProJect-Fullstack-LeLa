package com.lela.chat;

import com.lela.chat.domain.ChatConversation;
import com.lela.chat.domain.ChatMessage;
import com.lela.chat.domain.ConversationStatus;
import com.lela.chat.domain.SenderType;
import com.lela.chat.dto.ChatMessageResponse;
import com.lela.chat.dto.SendMessageRequest;
import com.lela.common.exception.GlobalException;
import com.lela.users.UsersRepository;
import com.lela.users.domain.Users;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.modelmapper.ModelMapper;
import org.springframework.http.MediaType;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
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
class ChatSecurityTest {

    @Mock
    private ChatConversationRepository conversationRepository;

    @Mock
    private ChatMessageRepository messageRepository;

    @Mock
    private UsersRepository usersRepository;

    @Mock
    private SimpMessagingTemplate messagingTemplate;

    @Mock
    private ModelMapper modelMapper;

    @InjectMocks
    private ChatService chatService;

    private MockMvc mockMvc;
    private Users learnerA;
    private Users learnerB;
    private ChatConversation convOfB;
    private ChatConversation guestConv;

    @BeforeEach
    void setUp() {
        ChatController controller = new ChatController(chatService);
        mockMvc = MockMvcBuilders.standaloneSetup(controller)
                .setControllerAdvice(new GlobalException())
                .build();

        learnerA = new Users();
        learnerA.setId(10L);
        learnerA.setUsername("learnerA");

        learnerB = new Users();
        learnerB.setId(20L);
        learnerB.setUsername("learnerB");

        convOfB = ChatConversation.builder()
                .id(100L)
                .user(learnerB)
                .status(ConversationStatus.OPEN)
                .build();

        guestConv = ChatConversation.builder()
                .id(101L)
                .guestToken("valid-guest-token")
                .status(ConversationStatus.OPEN)
                .build();

        lenient().when(usersRepository.findByUsername("learnerA")).thenReturn(Optional.of(learnerA));
        lenient().when(usersRepository.findByUsername("learnerB")).thenReturn(Optional.of(learnerB));
        lenient().when(conversationRepository.findById(100L)).thenReturn(Optional.of(convOfB));
        lenient().when(conversationRepository.findById(101L)).thenReturn(Optional.of(guestConv));
        lenient().when(conversationRepository.findByGuestToken("valid-guest-token")).thenReturn(Optional.of(guestConv));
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
    void learnerCannotReadOrPostAnotherUsersConversation() throws Exception {
        setAuth("learnerA", "ROLE_LEARNER");

        mockMvc.perform(get("/chat/conversations/100/messages"))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/chat/conversations/101/messages"))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/chat/conversations/100/messages")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"content\":\"hello\"}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/chat/conversations/101/messages")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"content\":\"hello\"}"))
                .andExpect(status().isForbidden());

        verify(messageRepository, never()).save(any());
    }

    @Test
    void ownerAndAdminCanReadAndPostConversation() throws Exception {
        ChatMessage savedMsg = ChatMessage.builder()
                .id(1L)
                .conversation(convOfB)
                .senderType(SenderType.LEARNER)
                .senderId(20L)
                .content("hi")
                .build();
        when(messageRepository.findByConversationIdOrderByCreatedAtAsc(100L)).thenReturn(List.of(savedMsg));
        when(messageRepository.save(any(ChatMessage.class))).thenReturn(savedMsg);
        when(modelMapper.map(any(ChatMessage.class), org.mockito.ArgumentMatchers.eq(ChatMessageResponse.class)))
                .thenReturn(new ChatMessageResponse());

        setAuth("learnerB", "ROLE_LEARNER");
        mockMvc.perform(get("/chat/conversations/100/messages")).andExpect(status().isOk());
        mockMvc.perform(post("/chat/conversations/100/messages")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"content\":\"hi\"}"))
                .andExpect(status().isOk());

        setAuth("admin", "ROLE_ADMIN");
        mockMvc.perform(get("/chat/conversations/100/messages")).andExpect(status().isOk());
    }

    @Test
    void guestRequiresMatchingTokenForMessages() throws Exception {
        SendMessageRequest badReq = new SendMessageRequest();
        badReq.setConversationId(101L);
        badReq.setGuestToken("wrong-token");
        badReq.setContent("hi");

        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> chatService.sendMessage(badReq, SenderType.GUEST, null));
        assertEquals(403, ex.getStatusCode().value());

        when(messageRepository.findByConversationIdOrderByCreatedAtAsc(101L)).thenReturn(List.of());
        mockMvc.perform(get("/chat/guest/valid-guest-token/messages"))
                .andExpect(status().isOk());
    }
}
