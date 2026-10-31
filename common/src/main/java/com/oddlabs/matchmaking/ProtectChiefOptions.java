package com.oddlabs.matchmaking;

import com.fasterxml.jackson.databind.annotation.JsonDeserialize;
import com.fasterxml.jackson.databind.annotation.JsonPOJOBuilder;
import org.jspecify.annotations.NonNull;

import java.io.Serial;

@JsonDeserialize(builder = ProtectChiefOptions.Builder.class)
public final class ProtectChiefOptions implements GameModeOptions {
    @Serial
    private static final long serialVersionUID = 1L;

    private ProtectChiefOptions() {
    }

    public static @NonNull ProtectChiefOptions defaults() {
        return new Builder().build();
    }

    @Override
    public @NonNull GameMode getMode() {
        return GameMode.PROTECT_CHIEF;
    }

    @JsonPOJOBuilder(buildMethodName = "build", withPrefix = "")
    public static final class Builder {
        private Builder() {
        }

        public @NonNull ProtectChiefOptions build() {
            return new ProtectChiefOptions();
        }
    }
}
