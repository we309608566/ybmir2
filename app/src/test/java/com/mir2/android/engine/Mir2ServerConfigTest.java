package com.mir2.android.engine;

import org.junit.Test;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.fail;

public class Mir2ServerConfigTest {
    @Test public void readsRequiredLoginGateAndServerNameWithDefaultTimeouts() throws Exception {
        File config = write("host=login.example.com\nport=7000\nserver_name=一区\n");
        Mir2ServerConfig parsed = Mir2ServerConfig.read(config);
        assertEquals("login.example.com", parsed.host);
        assertEquals(7000, parsed.port);
        assertEquals("一区", parsed.serverName);
        assertEquals(5000, parsed.connectTimeoutMs);
        assertEquals(10000, parsed.responseTimeoutMs);
    }

    @Test public void acceptsExplicitBoundedTimeoutsAndComments() throws Exception {
        File config = write("# Mir2 login gate\n; optional values\nhost=127.0.0.1\nport=65535\n"
                + "server_name=测试区\nconnect_timeout_ms=2500\nresponse_timeout_ms=30000\n");
        Mir2ServerConfig parsed = Mir2ServerConfig.read(config);
        assertEquals(2500, parsed.connectTimeoutMs);
        assertEquals(30000, parsed.responseTimeoutMs);
    }

    @Test public void rejectsMissingKeysDuplicateKeysAndUnsafeHosts() throws Exception {
        assertInvalid("host=login.example.com\nport=7000\n");
        assertInvalid("host=login.example.com\nhost=other.example.com\nport=7000\nserver_name=一区\n");
        assertInvalid("host=login.example.com/path\nport=7000\nserver_name=一区\n");
        assertInvalid("host=-login.example.com\nport=7000\nserver_name=一区\n");
        assertInvalid("host=login-.example.com\nport=7000\nserver_name=一区\n");
        assertInvalid("host=" + repeat('a', 64) + ".example.com\nport=7000\nserver_name=一区\n");
    }

    @Test public void rejectsInvalidPortsTimeoutsAndUnknownKeys() throws Exception {
        assertInvalid("host=login.example.com\nport=0\nserver_name=一区\n");
        assertInvalid("host=login.example.com\nport=7000\nserver_name=一区\nconnect_timeout_ms=100\n");
        assertInvalid("host=login.example.com\nport=7000\nserver_name=一区\npassword=secret\n");
    }

    private static String repeat(char value, int count) {
        StringBuilder result = new StringBuilder(count);
        for (int i = 0; i < count; i++) result.append(value);
        return result.toString();
    }

    private static File write(String contents) throws Exception {
        Path path = Files.createTempFile("mir2-server", ".cfg");
        Files.write(path, contents.getBytes(StandardCharsets.UTF_8));
        return path.toFile();
    }

    private static void assertInvalid(String contents) throws Exception {
        try {
            Mir2ServerConfig.read(write(contents));
            fail("Expected invalid server.cfg");
        } catch (java.io.IOException expected) {
            // Expected.
        }
    }
}
