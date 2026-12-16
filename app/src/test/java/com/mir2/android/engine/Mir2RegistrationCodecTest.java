package com.mir2.android.engine;

import org.junit.Test;

import static org.junit.Assert.*;

public class Mir2RegistrationCodecTest {
    private static String[] sample() {
        return new String[]{
                "profile01", "secret1", "secret1", "Test User", "ID123456",
                "1990/01/01", "First question", "First answer",
                "Second question", "Second answ", "1234567890",
                "123456789012345", "user@example.test"
        };
    }

    @Test public void registrationBuffersRoundTripAllThirteenFormFields() {
        String[] fields = sample();
        byte[] encoded = Mir2RegistrationCodec.encode(fields);
        assertEquals(389, encoded.length);
        String[] decoded = Mir2RegistrationCodec.decode(encoded);
        for (int index = 0; index < fields.length; index++) {
            assertEquals("registration field " + index, fields[index], decoded[index]);
        }
        assertArrayEquals(fields, decoded);
    }

    @Test public void registrationBodyContainsTwoSeparatelyEncodedDelphiBuffers() {
        byte[] encoded = Mir2RegistrationCodec.encode(sample());
        byte[] userEntry = java.util.Arrays.copyOfRange(encoded, 0, 198);
        byte[] userEntryAdd = java.util.Arrays.copyOfRange(encoded, 198, 389);
        assertEquals(148, Mir2ProtocolCodec.decode6Bit(userEntry).length);
        assertEquals(143, Mir2ProtocolCodec.decode6Bit(userEntryAdd).length);
    }

    @Test public void fixedShortStringsRespectDelphiByteCapacity() {
        String[] fields = sample();
        fields[0] = "accountname-too-long";
        fields[3] = "A very long user display name";
        String[] decoded = Mir2RegistrationCodec.decode(Mir2RegistrationCodec.encode(fields));
        assertEquals("accountnam", decoded[0]);
        assertEquals("A very long user dis", decoded[3]);
    }
}
