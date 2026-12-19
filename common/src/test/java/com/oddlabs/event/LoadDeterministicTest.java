package com.oddlabs.event;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.File;
import java.io.InvalidClassException;
import java.io.Serializable;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.util.List;
import java.util.PriorityQueue;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;

final class LoadDeterministicTest {
    @TempDir
    Path dir;

    private LoadDeterministic record(Object... objects) {
        Path file = dir.resolve("event.log");
        SaveDeterministic save = new SaveDeterministic(file);
        for (Object object : objects)
            save.log(object);
        save.endLog();
        return new LoadDeterministic(file, false);
    }

    @Test
    void loadsTypesTheGameRecords() throws Exception {
        KeyPair keys = KeyPairGenerator.getInstance("DH").generateKeyPair();
        InetSocketAddress address = new InetSocketAddress(InetAddress.getLoopbackAddress(), 1);
        LoadDeterministic load = record(7, "text", new File("a"), address, keys, new byte[]{1, 2},
                new NoSuchFileException("b"), null);
        assertEquals(7, load.log((Object) null));
        assertEquals("text", load.log((Object) null));
        assertEquals(new File("a"), load.log((Object) null));
        assertEquals(address, load.log((Object) null));
        assertEquals(keys.getPublic(), assertInstanceOf(KeyPair.class, load.log((Object) null)).getPublic());
        assertInstanceOf(byte[].class, load.log((Object) null));
        assertInstanceOf(NoSuchFileException.class, load.log((Object) null));
        load.endLog();
    }

    @Test
    void refusesOtherTypes() {
        LoadDeterministic load = record(new PriorityQueue<>(List.of("a", "b")));
        RuntimeException e = assertThrows(RuntimeException.class, () -> load.log((Object) null));
        assertInstanceOf(InvalidClassException.class, e.getCause());
        load.endLog();
    }

    @Test
    void refusesOtherTypesInsideArrays() {
        LoadDeterministic load = record((Object) new Serializable[]{new PriorityQueue<>(List.of("a", "b"))});
        assertThrows(RuntimeException.class, () -> load.log((Object) null));
        load.endLog();
    }
}
