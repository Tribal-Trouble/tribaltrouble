package com.oddlabs.matchmaking;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GameModeOptionsJsonTest {
    @Test
    void roundTripsStandardOptions() {
        String json = GameModeOptionsJson.write(StandardOptions.builder().rated(true).build());
        StandardOptions read = assertInstanceOf(StandardOptions.class, GameModeOptionsJson.read(json));
        assertEquals(GameMode.STANDARD, read.getMode());
        assertTrue(read.isRated());
    }

    @Test
    void roundTripsProtectChiefOptions() {
        String json = GameModeOptionsJson.write(ProtectChiefOptions.defaults());
        assertInstanceOf(ProtectChiefOptions.class, GameModeOptionsJson.read(json));
    }

    @Test
    void missingOptionsReadAsStandard() {
        assertInstanceOf(StandardOptions.class, GameModeOptionsJson.read(null));
    }

    @Test
    void unknownModeReadsAsNull() {
        assertNull(GameModeOptionsJson.read("{\"mode\":\"NOT_A_MODE\"}"));
    }
}
