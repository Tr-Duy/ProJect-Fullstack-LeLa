package com.lela.Quiz.timed;

import com.lela.common.ApiResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/decks/{deckId}/vocab-quiz")
@RequiredArgsConstructor
@PreAuthorize("hasAnyRole('LEARNER','ADMIN')")
public class DeckVocabularyQuizController {
    private final TimedQuizEngine engine;

    @GetMapping("/availability")
    public ApiResponse<TimedQuizEngine.DeckAvailability> availability(@PathVariable Long deckId, @RequestParam String format) {
        String type = switch (format) {
            case "VOCAB_CHOICE" -> "MULTIPLE_CHOICE_MEANING";
            case "VOCAB_MATCH" -> "MATCHING_PAIRS";
            default -> throw new IllegalArgumentException("format phải là VOCAB_CHOICE hoặc VOCAB_MATCH");
        };
        return ApiResponse.success(engine.deckAvailability(type, deckId));
    }

    @PostMapping("/start")
    public ApiResponse<TimedQuizEngine.View> start(@PathVariable Long deckId, @RequestParam String format) {
        String type = switch (format) {
            case "VOCAB_CHOICE" -> "MULTIPLE_CHOICE_MEANING";
            case "VOCAB_MATCH" -> "MATCHING_PAIRS";
            default -> throw new IllegalArgumentException("format phải là VOCAB_CHOICE hoặc VOCAB_MATCH");
        };
        return ApiResponse.success(engine.startForDeck(type, deckId));
    }
}
