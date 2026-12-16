package com.lela.Quiz;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

@Getter @Setter @Component
@ConfigurationProperties(prefix = "app.quiz.level-up")
public class QuizRoadmapProperties {
    private int requiredCompletedDecks = 3;
    private long requiredXp = 500;
}
