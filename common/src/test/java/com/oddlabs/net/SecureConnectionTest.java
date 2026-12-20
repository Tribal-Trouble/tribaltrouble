package com.oddlabs.net;

import com.oddlabs.event.NotDeterministic;
import com.oddlabs.util.KeyManager;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import javax.crypto.Cipher;
import javax.crypto.KeyAgreement;
import javax.crypto.SealedObject;
import java.io.IOException;
import java.io.Serializable;
import java.security.KeyPair;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

final class SecureConnectionTest {
    private static final int EVENT_VALUE = 42;

    private interface Remote {
        void send(int value, byte[] data);
    }

    private static class Wire extends AbstractConnection {
        @Override
        public void handle(ARMIEvent event) {
        }

        @Override
        protected void doClose() {
        }
    }

    private static final class Recorder implements ConnectionInterface {
        private final List<ARMIEvent> events = new ArrayList<>();
        private IOException error;

        @Override
        public void handle(Object sender, ARMIEvent event) {
            events.add(event);
        }

        @Override
        public void writeBufferDrained(AbstractConnection conn) {
        }

        @Override
        public void error(AbstractConnection conn, IOException e) {
            error = e;
        }

        @Override
        public void connected(AbstractConnection conn) {
        }
    }

    private final Recorder recorder = new Recorder();
    private SecureConnection connection;
    private Cipher cipher;

    @BeforeAll
    static void installFilter() {
        DefaultARMIArgumentReader.installProcessFilter();
    }

    @BeforeEach
    void agreeOnKey() throws Exception {
        System.setProperty("jdk.crypto.KeyAgreement.legacyKDF", "true");
        Wire wire = new Wire() {
            @Override
            public void handle(ARMIEvent event) {
                try {
                    event.execute(new ARMIInterfaceMethods(SecureConnectionInterface.class),
                            new SecureConnectionInterface() {
                                @Override
                                public void initAgreement(byte[] public_key) {
                                    peer_key = public_key;
                                }

                                @Override
                                public void tunnelEvent(SealedObject sealed_event) {
                                }
                            });
                } catch (IllegalARMIEventException e) {
                    throw new AssertionError(e);
                }
            }
        };
        connection = new SecureConnection(new NotDeterministic(), wire, KeyManager.generateParameterSpec());
        connection.setConnectionInterface(recorder);
        var server_key = KeyManager.readPublicKey(peer_key, KeyManager.AGREEMENT_ALGORITHM);
        KeyPair own_keys = KeyManager.generateKeyPairFromKey(server_key);
        KeyAgreement agreement = KeyManager.generateAgreement(own_keys.getPrivate());
        cipher = KeyManager.createCipher(Cipher.ENCRYPT_MODE, agreement, server_key);
        connection.initAgreement(own_keys.getPublic().getEncoded());
    }

    private byte[] peer_key;

    private SealedObject seal(Serializable content) throws Exception {
        return new SealedObject(content, cipher);
    }

    @Test
    void acceptsSealedEvent() throws Exception {
        ARMIEvent[] event = new ARMIEvent[1];
        Remote remote = (Remote) ARMIEvent.createProxy(e -> event[0] = e, Remote.class);
        remote.send(EVENT_VALUE, new byte[ARMIEvent.MAX_COMMAND_STREAM_SIZE / 2]);

        connection.tunnelEvent(seal(event[0]));

        assertNull(recorder.error);
        assertEquals(1, recorder.events.size());
        assertEquals(event[0].getEventSize(), recorder.events.getFirst().getEventSize());
    }

    @Test
    void rejectsOtherSealedClasses() throws Exception {
        connection.tunnelEvent(seal(new ArrayList<>(List.of("text"))));

        assertNotNull(recorder.error);
        assertEquals(0, recorder.events.size());
    }
}
