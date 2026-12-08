package dev.learning.vocabulary;

public final class VocabularyGameCreationException extends RuntimeException {
    private static final String CREATOR_MESSAGE =
            "The game could not be created. Please try again later.";

    public VocabularyGameCreationException(Throwable cause) {
        super(CREATOR_MESSAGE, cause);
    }
}
