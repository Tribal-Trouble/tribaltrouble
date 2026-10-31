package com.oddlabs.matchmaking;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.ObjectReader;
import com.fasterxml.jackson.databind.ObjectWriter;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

/**
 * Carries {@link GameModeOptions} over the wire as a JSON string. A string field deserializes on every client, while a
 * field typed with a mode class or enum constant the reader lacks would fail the whole message.
 */
public final class GameModeOptionsJson {
    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final ObjectWriter WRITER = MAPPER.writerFor(GameModeOptions.class);
    private static final ObjectReader READER = MAPPER.readerFor(GameModeOptions.class);

    private GameModeOptionsJson() {
    }

    public static @NonNull String write(@NonNull GameModeOptions options) {
        try {
            return WRITER.writeValueAsString(options);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Cannot write mode options " + options, e);
        }
    }

    /**
     * @param json the options as written by {@link #write}, or null when the sender predates game modes
     * @return Standard defaults for null, or null when the JSON names a mode this build does not have
     */
    public static @Nullable GameModeOptions read(@Nullable String json) {
        if (json == null) {
            return StandardOptions.defaults();
        }
        try {
            return READER.readValue(json);
        } catch (JsonProcessingException e) {
            return null;
        }
    }
}
