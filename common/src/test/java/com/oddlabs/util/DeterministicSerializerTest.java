package com.oddlabs.util;

import com.oddlabs.event.Deterministic;
import com.oddlabs.event.LoadDeterministic;
import com.oddlabs.event.NotDeterministic;
import com.oddlabs.event.SaveDeterministic;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;

final class DeterministicSerializerTest {
    @TempDir
    Path dir;

    private static final class Result implements DeterministicSerializerLoopbackInterface<String> {
        private Object value;

        @Override
        public void loadSucceeded(String object) {
            value = object;
        }

        @Override
        public void saveSucceeded() {
            value = "saved";
        }

        @Override
        public void failed(Throwable e) {
            value = e;
        }
    }

    private static Object save(Deterministic deterministic, Path file) {
        Result result = new Result();
        DeterministicSerializer.save(deterministic, "state", file, result);
        return result.value;
    }

    private static Object load(Deterministic deterministic, Path file) {
        Result result = new Result();
        DeterministicSerializer.load(deterministic, file, result);
        return result.value;
    }

    @Test
    void savesAndLoadsDuringPlay() {
        Path file = dir.resolve("savegames");
        assertInstanceOf(NoSuchFileException.class, load(new NotDeterministic(), file));
        assertEquals("saved", save(new NotDeterministic(), file));
        assertEquals("state", load(new NotDeterministic(), file));
    }

    @Test
    void replayUsesTheLogInsteadOfTheDisk() {
        Path log = dir.resolve("event.log");
        Path file = dir.resolve("savegames");
        SaveDeterministic recording = new SaveDeterministic(log);
        save(recording, file);
        load(recording, file);
        recording.endLog();

        Path untouched = dir.resolve("untouched");
        LoadDeterministic replay = new LoadDeterministic(log, false);
        assertEquals("saved", save(replay, untouched));
        assertEquals("state", load(replay, untouched));
        replay.endLog();
        assertFalse(Files.exists(untouched));
    }
}
