package com.mir2.android.engine;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;

/** Optional user-owned login-gate configuration at /mir2/server.cfg. */
public final class Mir2ServerConfig {
    public final String host;
    public final int port;
    public final String serverName;
    public final int connectTimeoutMs;
    public final int responseTimeoutMs;

    private Mir2ServerConfig(String host, int port, String serverName,
                             int connectTimeoutMs, int responseTimeoutMs) {
        this.host = host;
        this.port = port;
        this.serverName = serverName;
        this.connectTimeoutMs = connectTimeoutMs;
        this.responseTimeoutMs = responseTimeoutMs;
    }

    public static Mir2ServerConfig read(File file) throws IOException {
        if (file == null || !file.isFile()) throw new IOException("server.cfg is missing");
        if (file.length() <= 0 || file.length() > 8192) throw new IOException("server.cfg size is invalid");
        Map<String, String> values = new LinkedHashMap<>();
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(
                new FileInputStream(file), StandardCharsets.UTF_8))) {
            String line;
            int lineNumber = 0;
            while ((line = reader.readLine()) != null) {
                lineNumber++;
                String trimmed = line.trim();
                if (trimmed.isEmpty() || trimmed.startsWith("#") || trimmed.startsWith(";")) continue;
                int separator = trimmed.indexOf('=');
                if (separator <= 0) throw new IOException("server.cfg line " + lineNumber + " must be key=value");
                String key = trimmed.substring(0, separator).trim().toLowerCase(java.util.Locale.ROOT);
                String value = trimmed.substring(separator + 1).trim();
                if (!key.equals("host") && !key.equals("port") && !key.equals("server_name")
                        && !key.equals("connect_timeout_ms") && !key.equals("response_timeout_ms")) {
                    throw new IOException("server.cfg contains unsupported key: " + key);
                }
                if (value.isEmpty() || values.put(key, value) != null) {
                    throw new IOException("server.cfg contains an empty or duplicate value for " + key);
                }
            }
        }

        String host = required(values, "host");
        if (!isValidHost(host)) {
            throw new IOException("server.cfg host must be a valid DNS name or IPv4 address");
        }
        int port = parseInt(required(values, "port"), "port", 1, 65535);
        String serverName = required(values, "server_name");
        if (serverName.length() > 64 || serverName.indexOf('/') >= 0 || serverName.indexOf('\\') >= 0) {
            throw new IOException("server_name must be 1..64 characters without path separators");
        }
        int connectTimeout = parseInt(values.getOrDefault("connect_timeout_ms", "5000"),
                "connect_timeout_ms", 1000, 60000);
        int responseTimeout = parseInt(values.getOrDefault("response_timeout_ms", "10000"),
                "response_timeout_ms", 1000, 60000);
        return new Mir2ServerConfig(host, port, serverName, connectTimeout, responseTimeout);
    }

    private static boolean isValidHost(String host) {
        if (host == null || host.isEmpty() || host.length() > 253
                || host.startsWith(".") || host.endsWith(".") || host.contains("..")) return false;
        for (String label : host.split("\\.", -1)) {
            if (label.isEmpty() || label.length() > 63
                    || label.charAt(0) == '-' || label.charAt(label.length() - 1) == '-') return false;
            for (int i = 0; i < label.length(); i++) {
                char c = label.charAt(i);
                if (!(c >= 'A' && c <= 'Z') && !(c >= 'a' && c <= 'z')
                        && !(c >= '0' && c <= '9') && c != '-') return false;
            }
        }
        return true;
    }

    private static String required(Map<String, String> values, String key) throws IOException {
        String value = values.get(key);
        if (value == null || value.trim().isEmpty()) throw new IOException("server.cfg requires " + key);
        return value;
    }

    private static int parseInt(String value, String key, int min, int max) throws IOException {
        try {
            int parsed = Integer.parseInt(value);
            if (parsed < min || parsed > max) throw new NumberFormatException("outside range");
            return parsed;
        } catch (NumberFormatException error) {
            throw new IOException("server.cfg " + key + " is outside " + min + ".." + max, error);
        }
    }
}
