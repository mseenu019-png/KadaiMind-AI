package com.kadaimind.next;

import static com.kadaimind.next.ShopStore.obj;

import com.kadaimind.next.AiCall.Failure;
import com.kadaimind.next.AiCall.Kind;
import com.kadaimind.next.AiCall.Session;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;

final class GeminiAgent {
    private static final String BASE = "https://generativelanguage.googleapis.com/v1beta/models/";
    private static final String MODEL = "gemini-3.8-flash";
    private static final String BACKUP_MODEL = "gemini-3.5-flash-lite";
    private final ShopTools tools;

    record Round(String text, JSONArray parts) { }

    GeminiAgent(ShopTools tools) { this.tools = tools; }

    static boolean validKey(String key) {
        // Google validates the key format. Only guard the header value and common provider mix-ups here.
        return !key.startsWith("sk-") && !key.startsWith("kdm_") && key.matches("[!-~]{1,4096}");
    }

    String verify(Session session, String key, String preferred) throws Exception {
        JSONArray input = new JSONArray().put(turn("user", "Reply with the single word OK."));
        Failure last = null;
        for (String model : modelOrder(preferred)) {
            try {
                Round response = request(session, key, model, obj("contents", input), false, ignored -> { });
                if (response.text().trim().isEmpty()) throw new Failure(Kind.RESPONSE, 0, "empty_output");
                return model;
            } catch (Failure error) {
                if (!retryable(error) && error.kind != Kind.RESPONSE) throw error;
                last = error;
            }
        }
        throw last;
    }

    AiCall.Answer answer(Session session, String key, String preferred, List<ShopAgent.Turn> history,
                         String message, ShopStore shop, Language language, Consumer<String> stream) throws Exception {
        boolean[] showed = {false};
        Consumer<String> track = text -> {
            if (!text.isEmpty()) showed[0] = true;
            stream.accept(text);
        };
        Failure last = null;
        for (String model : modelOrder(preferred)) {
            try {
                return new AiCall.Answer(answerWith(session, key, model, history, message, shop, language, track), model);
            } catch (Failure error) {
                if (showed[0] || !retryable(error)) throw error;
                last = error;
            }
        }
        throw last;
    }

    private static boolean retryable(Failure error) {
        return error.kind == Kind.MODEL || error.kind == Kind.BUSY || error.kind == Kind.OUTPUT_LIMIT;
    }

    private static String[] modelOrder(String preferred) {
        return BACKUP_MODEL.equals(preferred) ? new String[]{BACKUP_MODEL, MODEL} : new String[]{MODEL, BACKUP_MODEL};
    }

    private ShopAgent.Reply answerWith(Session session, String key, String model, List<ShopAgent.Turn> history,
                                      String message, ShopStore shop, Language language, Consumer<String> stream) throws Exception {
        var input = new JSONArray();
        for (var previous : history) input.put(turn(previous.user() ? "user" : "model", previous.text()));
        input.put(turn("user", message));
        String instruction = tools.instructions(shop, language);
        for (int round = 0; round < 3; round++) {
            Round result = request(session, key, model, requestBody(input, instruction, round < 2), true, stream);
            JSONArray outputs = new JSONArray();
            for (int i = 0; i < result.parts().length(); i++) {
                JSONObject part = result.parts().optJSONObject(i);
                JSONObject call = part == null ? null : part.optJSONObject("functionCall");
                if (call == null) continue;
                if (round == 2) throw new Failure(Kind.RESPONSE, 0, "tool_limit");
                String name = call.optString("name");
                var tool = tools.shopTool(shop, language, message, name, call.optJSONObject("args"));
                if (tool.review() != null) return tool.review();
                var response = obj("name", name, "response", tool.output());
                String id = call.optString("id");
                if (!id.isEmpty()) response.put("id", id);
                outputs.put(obj("functionResponse", response));
            }
            if (outputs.length() == 0) {
                if (result.text().trim().isEmpty()) throw new Failure(Kind.RESPONSE, 0, "empty_output");
                return new ShopAgent.Reply(result.text().trim(), null);
            }
            input.put(obj("role", "model", "parts", result.parts()));
            input.put(obj("role", "user", "parts", outputs));
        }
        throw new Failure(Kind.RESPONSE, 0);
    }

    JSONObject requestBody(JSONArray input, String instruction, boolean allowTools) throws Exception {
        var body = obj("contents", input, "systemInstruction", obj("parts", new JSONArray().put(obj("text", instruction))),
                "tools", new JSONArray().put(obj("functionDeclarations", tools.declarations())),
                "generationConfig", obj("maxOutputTokens", 3200));
        if (!allowTools) body.put("toolConfig", obj("functionCallingConfig", obj("mode", "NONE")));
        return body;
    }

    private static JSONObject turn(String role, String text) {
        return obj("role", role, "parts", new JSONArray().put(obj("text", text)));
    }

    private Round request(Session session, String key, String model, JSONObject body,
                          boolean streaming, Consumer<String> stream) throws Exception {
        if (!validKey(key)) throw new Failure(Kind.KEY, 0);
        String method = streaming ? ":streamGenerateContent?alt=sse" : ":generateContent";
        var connection = AiCall.post(session, BASE + model + method, "x-goog-api-key", key, body, streaming);
        try {
            int http = connection.getResponseCode();
            if (http != 200) {
                JSONObject detail = null;
                try { detail = AiCall.readJson(connection.getErrorStream(), 12000).optJSONObject("error"); }
                catch (Exception ignored) { }
                throw apiFailure(http, detail);
            }
            if (!streaming) {
                var complete = new Output();
                complete.consume(AiCall.readJson(connection.getInputStream(), 320000));
                return complete.finish();
            }
            try (var reader = new BufferedReader(new InputStreamReader(connection.getInputStream(), StandardCharsets.UTF_8))) {
                return readResponse(reader, session, stream);
            }
        } finally {
            AiCall.close(session, connection);
        }
    }

    static Round readResponse(BufferedReader reader, Session session, Consumer<String> stream) throws Exception {
        var output = new Output();
        for (String line; !session.cancelled && (line = reader.readLine()) != null; ) {
            if (!line.startsWith("data:")) continue;
            String data = line.substring(5).trim();
            if (data.isEmpty() || data.equals("[DONE]")) continue;
            int before = output.text.length();
            output.consume(new JSONObject(data));
            if (output.text.length() > before) stream.accept(output.text.toString());
        }
        return output.finish();
    }

    private static final class Output {
        final StringBuilder text = new StringBuilder();
        final JSONArray parts = new JSONArray();
        String finishReason = "";

        void consume(JSONObject response) throws Failure {
            JSONObject error = response.optJSONObject("error");
            if (error != null) throw apiFailure(error.optInt("code"), error);
            JSONObject feedback = response.optJSONObject("promptFeedback");
            if (feedback != null) {
                String reason = feedback.optString("blockReason");
                if (!reason.isEmpty() && !reason.equals("BLOCK_REASON_UNSPECIFIED"))
                    throw new Failure(Kind.BLOCKED, 0, reason);
            }
            JSONArray candidates = response.optJSONArray("candidates");
            JSONObject candidate = candidates == null ? null : candidates.optJSONObject(0);
            if (candidate == null) return;
            String finish = candidate.optString("finishReason");
            if (!finish.isEmpty() && !finish.equals("FINISH_REASON_UNSPECIFIED")) finishReason = finish;
            JSONObject content = candidate.optJSONObject("content");
            JSONArray chunk = content == null ? null : content.optJSONArray("parts");
            for (int i = 0; chunk != null && i < chunk.length(); i++) {
                JSONObject part = chunk.optJSONObject(i);
                if (part == null) continue;
                parts.put(part);
                if (!part.optBoolean("thought")) text.append(part.optString("text"));
            }
        }

        Round finish() throws Failure {
            if (finishReason.equals("STOP")) return new Round(text.toString(), parts);
            Kind kind = switch (finishReason) {
                case "MAX_TOKENS" -> Kind.OUTPUT_LIMIT;
                case "SAFETY", "RECITATION", "BLOCKLIST", "PROHIBITED_CONTENT", "SPII" -> Kind.BLOCKED;
                default -> Kind.RESPONSE;
            };
            throw new Failure(kind, 0, finishReason.isEmpty() ? "stream_ended" : finishReason);
        }
    }

    static Failure apiFailure(int http, JSONObject error) {
        String status = error == null ? "" : error.optString("status");
        String message = error == null ? "" : error.optString("message").toLowerCase(Locale.ROOT);
        JSONArray details = error == null ? null : error.optJSONArray("details");
        for (int i = 0; details != null && i < details.length(); i++) {
            JSONObject detail = details.optJSONObject(i);
            if (detail == null) continue;
            String reason = detail.optString("reason");
            if (reason.equals("API_KEY_INVALID") || reason.equals("API_KEY_EXPIRED") ||
                    reason.equals("ACCESS_TOKEN_TYPE_UNSUPPORTED"))
                return new Failure(Kind.KEY, http, reason);
        }
        Kind kind = switch (http) {
            case 401 -> Kind.KEY;
            case 402 -> Kind.BILLING;
            case 403 -> Kind.ACCESS;
            case 404 -> Kind.MODEL;
            case 429 -> Kind.QUOTA;
            case 504 -> Kind.TIMEOUT;
            default -> {
                if (message.contains("billing")) yield Kind.BILLING;
                if (http >= 500 || status.equals("UNAVAILABLE")) yield Kind.BUSY;
                yield http == 0 ? Kind.RESPONSE : Kind.REQUEST;
            }
        };
        return new Failure(kind, http, status);
    }
}
