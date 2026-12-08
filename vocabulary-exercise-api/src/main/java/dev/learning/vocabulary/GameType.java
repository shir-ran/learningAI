package dev.learning.vocabulary;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonValue;

public enum GameType {
    WORD_SCRAMBLE("word_scramble"),
    MATCHING_CARDS("matching_cards"),
    VOCABULARY_QUIZ("vocabulary_quiz");

    private final String jsonName;

    GameType(String jsonName) {
        this.jsonName = jsonName;
    }

    @JsonValue
    public String jsonName() {
        return jsonName;
    }

    @JsonCreator
    public static GameType fromJson(String value) {
        for (GameType type : values()) {
            if (type.jsonName.equals(value)) {
                return type;
            }
        }
        throw new IllegalArgumentException("Unsupported game type: " + value);
    }
}
