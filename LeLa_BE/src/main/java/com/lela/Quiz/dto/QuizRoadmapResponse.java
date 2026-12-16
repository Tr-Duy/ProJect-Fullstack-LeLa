package com.lela.Quiz.dto;

import java.util.List;

public record QuizRoadmapResponse(String currentLevel, String nextLevel,
                                 List<QuizResponse> placement,
                                 List<QuizResponse> levelUp,
                                 List<QuizResponse> finalLevel,
                                 List<QuizResponse> deckTests,
                                 long completedDecks, long requiredCompletedDecks,
                                 long currentXp, long requiredXp) {}
