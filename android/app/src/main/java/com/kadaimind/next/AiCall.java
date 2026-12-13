package com.kadaimind.next;

import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.SocketTimeoutException;
import java.net.URL;
import java.nio.charset.StandardCharsets;

final class AiCall {
    enum Kind { KEY, ACCESS, BILLING, MODEL, QUOTA, BUSY, TIMEOUT, NETWORK, REQUEST, RESPONSE, OUTPUT_LIMIT, BLOCKED }

    static final class Failure extends IOException {
        final Kind kind;
        final int http;
        final String code;

        Failure(Kind kind, int http) { this(kind, http, ""); }

        Failure(Kind kind, int http, String code) {
            super(kind.name());
            this.kind = kind;
            this.http = http;
            this.code = code.matches("[A-Za-z0-9_]{1,60}") ? code : "";
        }

        static Failure from(Exception error) {
            if (error instanceof Failure failure) return failure;
            if (error instanceof SocketTimeoutException) return new Failure(Kind.TIMEOUT, 0);
            if (error instanceof IOException) return new Failure(Kind.NETWORK, 0);
            return new Failure(Kind.RESPONSE, 0);
        }

        String details() {
            if (http > 0) return code.isEmpty() ? "HTTP " + http : "HTTP " + http + " · " + code;
            return code;
        }
    }

    static final class Session {
        volatile HttpURLConnection connection;
        volatile boolean cancelled;

        void cancel() {
            cancelled = true;
            HttpURLConnection active = connection;
            if (active != null) active.disconnect();
        }
    }

    record Answer(ShopAgent.Reply reply, String model) { }

    static HttpURLConnection post(Session session, String endpoint, String header, String authorization,
                                  JSONObject request, boolean stream) throws IOException {
        if (session.cancelled) throw new Failure(Kind.NETWORK, 0);
        HttpURLConnection connection = (HttpURLConnection) new URL(endpoint).openConnection();
        connection.setInstanceFollowRedirects(false);
        session.connection = connection;
        try {
            if (session.cancelled) throw new Failure(Kind.NETWORK, 0);
            connection.setConnectTimeout(5000);
            connection.setReadTimeout(20000);
            connection.setRequestMethod("POST");
            connection.setRequestProperty("Content-Type", "application/json");
            connection.setRequestProperty("Accept", stream ? "text/event-stream" : "application/json");
            connection.setRequestProperty(header, authorization);
            connection.setDoOutput(true);
            byte[] body = request.toString().getBytes(StandardCharsets.UTF_8);
            connection.setFixedLengthStreamingMode(body.length);
            try (var output = connection.getOutputStream()) { output.write(body); }
            return connection;
        } catch (IOException | RuntimeException error) {
            close(session, connection);
            throw error;
        }
    }

    static JSONObject readJson(InputStream input, int limit) throws Exception {
        if (input == null) return new JSONObject();
        try (var reader = new BufferedReader(new InputStreamReader(input, StandardCharsets.UTF_8))) {
            var result = new StringBuilder();
            char[] buffer = new char[2048];
            for (int count; (count = reader.read(buffer)) != -1; ) {
                if (result.length() + count > limit) throw new Failure(Kind.RESPONSE, 0);
                result.append(buffer, 0, count);
            }
            return new JSONObject(result.toString());
        }
    }

    static void close(Session session, HttpURLConnection connection) {
        connection.disconnect();
        if (session.connection == connection) session.connection = null;
    }
}
