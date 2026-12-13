package com.kadaimind.next;

import static com.kadaimind.next.ShopStore.obj;

import com.kadaimind.next.AiCall.Failure;
import com.kadaimind.next.AiCall.Kind;
import com.kadaimind.next.AiCall.Session;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.function.Consumer;

final class OpenAiAgent {
    static final String ENDPOINT = "https://api.openai.com/v1/responses";
    private static final String MODEL = "gpt-6.2-sol";
    private static final String BACKUP_MODEL = "gpt-5-mini";
    private final ShopTools tools;

    OpenAiAgent(ShopTools tools) { this.tools = tools; }

    static boolean validKey(String key) { return key.matches("sk-[a-zA-Z0-9_-]{16,509}"); }

    String verify(Session session, String key, String preferred) throws Exception {
        JSONArray input = new JSONArray().put(obj("role", "user", "content", "Reply with the single word OK."));
        Failure last = null;
        for (String model : modelOrder(preferred)) {
            try {
                JSONObject response = request(session, key, model, input, false, false, ignored -> { });
                if (outputText(response).isEmpty()) throw new Failure(Kind.RESPONSE, 0, "empty_output");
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

    private static String[] modelOrder(String preferred) {
        return BACKUP_MODEL.equals(preferred) ? new String[]{BACKUP_MODEL, MODEL} : new String[]{MODEL, BACKUP_MODEL};
    }

    private static boolean retryable(Failure error) {
        return error.kind == Kind.MODEL || error.kind == Kind.BUSY || error.kind == Kind.OUTPUT_LIMIT;
    }

    private ShopAgent.Reply answerWith(Session session, String key, String model, List<ShopAgent.Turn> history,
                                      String message, ShopStore shop, Language language, Consumer<String> stream) throws Exception {
        JSONArray input = new JSONArray().put(obj("role", "developer", "content", tools.instructions(shop, language)));
        for (var turn : history) input.put(obj("role", turn.user() ? "user" : "assistant", "content", turn.text()));
        input.put(obj("role", "user", "content", message));
        for (int round = 0; round < 3; round++) {
            JSONObject result = request(session, key, model, input, round < 2, true, stream);
            JSONArray items = result.optJSONArray("output");
            if (items == null) throw new Failure(Kind.RESPONSE, 0);
            JSONArray outputs = new JSONArray();
            for (int i = 0; i < items.length(); i++) {
                JSONObject item = items.optJSONObject(i);
                if (item == null) continue;
                String type = item.optString("type");
                if (type.equals("reasoning") && item.isNull("encrypted_content")) continue;
                input.put(item);
                if (!type.equals("function_call")) continue;
                String id = item.optString("call_id");
                if (id.isEmpty() || round == 2) throw new Failure(Kind.RESPONSE, 0, "tool_limit");
                JSONObject args;
                try { args = new JSONObject(item.optString("arguments")); }
                catch (JSONException invalid) { args = null; }
                var tool = tools.shopTool(shop, language, message, item.optString("name"), args);
                if (tool.review() != null) return tool.review();
                outputs.put(obj("type", "function_call_output", "call_id", id, "output", tool.output().toString()));
            }
            if (outputs.length() == 0) {
                String reply = outputText(result);
                if (!reply.isEmpty()) return new ShopAgent.Reply(reply, null);
                if (hasRefusal(items)) throw new Failure(Kind.BLOCKED, 0, "refusal");
                throw new Failure(Kind.RESPONSE, 0, "empty_output");
            }
            for (int i = 0; i < outputs.length(); i++) input.put(outputs.getJSONObject(i));
        }
        throw new Failure(Kind.RESPONSE, 0);
    }

    JSONArray toolDefinitions() {
        JSONArray schemas = tools.declarations();
        JSONArray definitions = new JSONArray();
        for (int i = 0; i < schemas.length(); i++) {
            JSONObject schema = schemas.optJSONObject(i);
            definitions.put(obj("type", "function", "name", schema.optString("name"),
                    "description", schema.optString("description"), "parameters", schema.optJSONObject("parametersJsonSchema"),
                    "strict", false));
        }
        return definitions;
    }

    private JSONObject request(Session session, String key, String model, JSONArray input, boolean allowTools,
                               boolean streaming, Consumer<String> stream) throws Exception {
        if (!validKey(key)) throw new Failure(Kind.KEY, 0);
        var connection = AiCall.post(session, ENDPOINT, "Authorization", "Bearer " + key,
                requestBody(model, input, allowTools, streaming), streaming);
        try {
            int http = connection.getResponseCode();
            if (http != 200) {
                String code = "";
                try {
                    JSONObject error = AiCall.readJson(connection.getErrorStream(), 12000).optJSONObject("error");
                    if (error != null) code = errorCode(error);
                } catch (Exception ignored) { }
                throw apiFailure(http, code);
            }
            if (!streaming) return checkResponse(AiCall.readJson(connection.getInputStream(), 320000));
            try (var reader = new BufferedReader(new InputStreamReader(connection.getInputStream(), StandardCharsets.UTF_8))) {
                return readResponse(reader, session, stream);
            }
        } finally {
            AiCall.close(session, connection);
        }
    }

    JSONObject requestBody(String model, JSONArray input, boolean allowTools, boolean stream) throws JSONException {
        var body = obj("model", model, "reasoning", obj("effort", "low"), "input", input,
                "stream", stream, "store", false, "max_output_tokens", stream ? 2400 : 2048);
        if (stream) body.put("include", new JSONArray().put("reasoning.encrypted_content"));
        if (allowTools) {
            body.put("tools", toolDefinitions());
            body.put("parallel_tool_calls", false);
        }
        return body;
    }

    static JSONObject readResponse(BufferedReader reader, Session session, Consumer<String> stream) throws IOException, JSONException {
        StringBuilder partial = new StringBuilder();
        for (String line; !session.cancelled && (line = reader.readLine()) != null; ) {
            if (!line.startsWith("data:")) continue;
            String data = line.substring(5).trim();
            if (data.isEmpty() || data.equals("[DONE]")) continue;
            JSONObject event = new JSONObject(data);
            switch (event.optString("type")) {
                case "response.output_text.delta" -> {
                    partial.append(event.optString("delta"));
                    stream.accept(partial.toString());
                }
                case "response.completed" -> {
                    JSONObject response = event.optJSONObject("response");
                    if (response != null) return checkResponse(response);
                }
                case "response.failed", "response.incomplete" -> {
                    JSONObject response = event.optJSONObject("response");
                    if (response != null) checkResponse(response);
                    throw new Failure(Kind.RESPONSE, 0, "stream_incomplete");
                }
                case "error" -> throw apiFailure(0, errorCode(event));
                default -> { }
            }
        }
        throw new Failure(Kind.RESPONSE, 0, "stream_ended");
    }

    static JSONObject checkResponse(JSONObject response) throws Failure {
        JSONObject error = response.optJSONObject("error");
        if (error != null) throw apiFailure(0, errorCode(error));
        if (response.optString("status").equals("incomplete")) {
            JSONObject details = response.optJSONObject("incomplete_details");
            String code = details == null ? "" : details.optString("reason");
            Kind kind = switch (code) {
                case "max_output_tokens" -> Kind.OUTPUT_LIMIT;
                case "content_filter" -> Kind.BLOCKED;
                default -> Kind.RESPONSE;
            };
            throw new Failure(kind, 0, code);
        }
        if (response.optString("status").equals("failed")) throw new Failure(Kind.RESPONSE, 0);
        return response;
    }

    private static String errorCode(JSONObject error) {
        String code = error.optString("code");
        return code.isEmpty() || code.equals("null") ? error.optString("type") : code;
    }

    static Failure apiFailure(int status, String code) {
        Kind kind = switch (code) {
            case "invalid_api_key" -> Kind.KEY;
            case "insufficient_quota", "billing_hard_limit_reached" -> Kind.BILLING;
            case "model_not_found" -> Kind.MODEL;
            case "rate_limit_exceeded" -> Kind.QUOTA;
            case "server_error", "model_overloaded" -> Kind.BUSY;
            case "content_policy_violation" -> Kind.BLOCKED;
            default -> switch (status) {
                case 401 -> Kind.KEY;
                case 402 -> Kind.BILLING;
                case 403 -> Kind.ACCESS;
                case 404 -> Kind.MODEL;
                case 429 -> Kind.QUOTA;
                case 504 -> Kind.TIMEOUT;
                default -> status >= 500 ? Kind.BUSY : status == 0 ? Kind.RESPONSE : Kind.REQUEST;
            };
        };
        return new Failure(kind, status, code);
    }

    static String outputText(JSONObject response) {
        var text = new StringBuilder();
        var items = response.optJSONArray("output");
        if (items == null) return "";
        for (int i = 0; i < items.length(); i++) {
            JSONObject item = items.optJSONObject(i);
            JSONArray content = item == null ? null : item.optJSONArray("content");
            if (content == null) continue;
            for (int j = 0; j < content.length(); j++) {
                JSONObject part = content.optJSONObject(j);
                if (part != null && part.optString("type").equals("output_text")) text.append(part.optString("text"));
            }
        }
        return text.toString().trim();
    }

    private static boolean hasRefusal(JSONArray items) {
        for (int i = 0; i < items.length(); i++) {
            JSONObject item = items.optJSONObject(i);
            JSONArray content = item == null ? null : item.optJSONArray("content");
            for (int j = 0; content != null && j < content.length(); j++) {
                JSONObject part = content.optJSONObject(j);
                if (part != null && part.optString("type").equals("refusal")) return true;
            }
        }
        return false;
    }
}
