package com.kadaimind.next;

import android.accessibilityservice.AccessibilityServiceInfo;
import android.app.Activity;
import android.app.Instrumentation;
import android.app.UiAutomation;
import android.content.Context;
import android.content.Intent;
import android.media.MediaPlayer;
import android.os.Bundle;
import android.os.SystemClock;
import android.speech.RecognizerIntent;
import android.speech.SpeechRecognizer;
import android.speech.tts.TextToSpeech;
import android.speech.tts.Voice;
import android.view.View;
import android.view.ViewGroup;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONObject;
import java.io.BufferedReader;
import java.io.StringReader;
import java.time.LocalDate;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import static com.kadaimind.next.ShopStore.obj;

public final class CounterChecks extends Instrumentation {
    @Override public void onCreate(Bundle arguments) {
        super.onCreate(arguments);
        start();
    }

    @Override public void onStart() {
        Bundle output = new Bundle();
        try {
            checks();
            output.putString("stream", "\nPASS: direct OpenAI and Gemini tools, provider errors and streaming, private key storage, retail insights, expiry-aware billing, inventory import, multilingual voice commands, Tamil voice playback routing, and manual bill approval.\n");
            finish(Activity.RESULT_OK, output);
        } catch (Throwable error) {
            var trace = new java.io.StringWriter();
            error.printStackTrace(new java.io.PrintWriter(trace));
            output.putString("stream", "\nFAIL: " + trace + "\n");
            finish(Activity.RESULT_CANCELED, output);
        }
    }

    private void checks() throws Exception {
        recognitionChecks();
        retailChecks();
        var prefs = getTargetContext().getSharedPreferences("qa_" + System.nanoTime(), Context.MODE_PRIVATE);
        ShopStore store = new ShopStore(prefs, true);
        ShopAgent agent = new ShopAgent();
        check(agent.answer("Vanakkam", store, Language.TA, false).text().startsWith("வணக்கம்"), "Romanized Tamil greeting stays in Tamil");
        check(agent.answer("What can u do", store, Language.EN, false).text().contains("check stock"), "capabilities work offline");
        ShopStore empty = new ShopStore(prefs, false);
        check(agent.answer("Do we have milk?", empty, Language.EN, false).text().contains("stock record for Milk"), "no cloud needed for empty-shop stock questions");
        check(agent.answer("பால் இருக்கிறதா?", empty, Language.TA, false).text().contains("பால்"), "Tamil empty-stock fallback");
        check(agent.answer("Do we have time to set up a shop?", empty, Language.EN, false) == null, "free-form question stays eligible for OpenAI");
        check(agent.answer("Do I still have milk on the shelf?", store, Language.EN, true).text().contains("4"), "English stock");
        check(agent.answer("Customer asks for 10", store, Language.EN, true).text().contains("need 6 more"), "remembered product for quantity");
        check(agent.answer("పాలు ఉన్నాయా?", store, Language.TE, true).text().contains("యూనిట్లు"), "Telugu stock");
        check(agent.answer("दूध है?", store, Language.HI, true).text().contains("इकाइयाँ"), "Hindi stock");
        check(agent.answer("பால் இருக்கிறதா?", store, Language.TA, true).text().contains("இருப்பில்"), "Tamil stock");
        ShopStore.Draft price = agent.answer("பால் விலை ரூபாய் ஐந்து ஏற்றப்படுகிறது", store, Language.TA, true).draft();
        check(price.kind() == ShopStore.Kind.PRICE && price.price() == 3300, "Tamil price means +₹5");
        check(store.productById("milk").price() == 2800, "draft does not change price");
        check(store.apply(price).status() == ShopStore.Status.SAVED, "apply confirmed price");
        check(store.apply(price).status() == ShopStore.Status.DUPLICATE, "retry does not duplicate");
        check(new ShopStore(prefs, true).productById("milk").price() == 3300, "saved price persists");
        check(agent.answer("raise milk price from ₹28 by ₹5 or ₹27 to ₹33", store, Language.EN, true).draft() == null, "conflicting amounts require clarification");
        check(agent.answer("do not increase milk price by ₹5", store, Language.EN, true) == null, "negative direction does not draft price");
        ShopStore.Draft order = agent.answer("Put the order of 2 milk right now", store, Language.EN, true).draft();
        check(order.kind() == ShopStore.Kind.ORDER, "purchase order distinct from a sale");
        check(store.apply(order).status() == ShopStore.Status.SAVED && store.productById("milk").units() == 4, "order draft never deducts inventory");
        ShopStore.Draft demand = agent.answer("A customer asked for 10 milk packets. I sold 4.", store, Language.EN, true).draft();
        check(demand.kind() == ShopStore.Kind.DEMAND && demand.quantity() == 10 && demand.supplied() == 4, "missed demand extraction");
        ShopStore.Change change = store.apply(demand);
        check(change.status() == ShopStore.Status.SAVED && store.unfilled() == 6, "approved demand is persisted");
        check(store.undo(change.undo()) && store.unfilled() == 0, "undo restores previous data");
        check(new ShopStore(prefs, false).productById("milk") == null, "demo isolated from shop data");
        ShopStore.Draft sale = agent.answer("I sold two milk packets", store, Language.EN, true).draft();
        check(store.apply(sale).status() == ShopStore.Status.SAVED && store.salesToday() == 6600, "sale total derived from saved price");
        ShopStore.Draft outdated = ShopStore.Draft.create(ShopStore.Kind.SALE, sale.product(), 1, 0, 0, "");
        check(store.apply(outdated).status() == ShopStore.Status.STALE, "stale review cannot oversell");
        openAiChecks(store);
        geminiChecks();
        voiceCounterChecks();
        tamilVoiceChecks();
        spokenFlowChecks();
        MediaPlayer sample = MediaPlayer.create(getTargetContext(), R.raw.kadai_voice);
        check(sample != null, "supplied voice opens as media");
        try { check(sample.getDuration() > 1000, "voice recording has audio duration"); }
        finally { sample.release(); }
    }

    private void tamilVoiceChecks() {
        String message = "ஒரு பாக்கெட் ₹33. மொத்தம் ₹ 1,250.50.";
        JSONObject tamil = AssistantVoice.voiceRequest(message, Language.TA);
        check(tamil.optString("language_code").equals("ta") && tamil.optString("model_id").equals("eleven_multilingual_v2"),
                "Tamil uses the quality model with Tamil pronunciation");
        check(tamil.optString("text").equals("ஒரு பாக்கெட் 33 ரூபாய். மொத்தம் 1,250.50 ரூபாய்."),
                "Tamil currency playback preserves values and sentence punctuation");
        check(AssistantVoice.voiceRequest("₹33", Language.EN).optString("text").equals("₹33")
                && AssistantVoice.voiceRequest("Hi", Language.HI).optString("model_id").equals("eleven_flash_v2_5")
                && AssistantVoice.voiceRequest("Hi", Language.TE).optString("model_id").equals("eleven_v3"),
                "non-Tamil model and formatting behavior is preserved");

        Locale india = Language.TA.locale();
        Voice local = new Voice("local", india, Voice.QUALITY_NORMAL, Voice.LATENCY_LOW, false, Set.of());
        Voice online = new Voice("online", india, Voice.QUALITY_HIGH, Voice.LATENCY_NORMAL, true, Set.of());
        Voice missing = new Voice("missing", india, Voice.QUALITY_VERY_HIGH, Voice.LATENCY_LOW, false,
                Set.of(TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED));
        Voice english = new Voice("english", Language.EN.locale(), Voice.QUALITY_VERY_HIGH, Voice.LATENCY_LOW, false, Set.of());
        Voice sriLanka = new Voice("other-region", Locale.forLanguageTag("ta-LK"), Voice.QUALITY_VERY_HIGH,
                Voice.LATENCY_LOW, false, Set.of());
        Set<Voice> voices = Set.of(local, online, missing, english, sriLanka);
        check(AssistantVoice.preferredTamilVoice(voices, true) == online, "best available Indian Tamil voice when online");
        check(AssistantVoice.preferredTamilVoice(voices, false) == local, "installed Indian Tamil voice when offline");
        check(AssistantVoice.preferredTamilVoice(Set.of(english, missing), false) == null,
                "uninstalled voices and English are excluded from automatic Tamil voice selection");
    }

    private void openAiChecks(ShopStore store) throws Exception {
        check(OpenAiAgent.ENDPOINT.equals("https://api.openai.com/v1/responses"), "only the official HTTPS endpoint receives the key");
        String fixture = "sk-proj-fixture-only_123456789";
        check(OpenAiAgent.validKey(fixture) && !OpenAiAgent.validKey("kdm_fixture_only_123456789") &&
                !OpenAiAgent.validKey("sk-proj-with spaces"), "direct OpenAI project keys accepted and old relay tokens rejected");
        var prefs = getTargetContext().getSharedPreferences("qa_openai_key", Context.MODE_PRIVATE);
        var vault = new KeyVault(prefs, "fixture", "kadaimind_qa_key");
        check(vault.save(fixture) && vault.read().equals(fixture) && !prefs.getAll().containsValue(fixture),
                "private key round-trips without storing plaintext in preferences");
        vault.remove();
        check(vault.read().isEmpty(), "disconnect clears the saved key");
        ShopTools shared = new ShopTools();
        OpenAiAgent agent = new OpenAiAgent(shared);
        var definitions = agent.toolDefinitions();
        check(definitions.length() == 4 && definitions.optJSONObject(0).optString("type").equals("function"),
                "OpenAI tools are adapted from the shared shop tool declarations");
        var lookup = shared.shopTool(store, Language.EN, "What stock do we have?", "read_shop", obj("product", "milk"));
        check(lookup.output().optBoolean("found") && lookup.review() == null, "OpenAI can read live stock");
        var preview = shared.shopTool(store, Language.EN, "Prepare a bill for 1 Milk", "prepare_counter",
                obj("kind", "BILL", "items", new JSONArray().put(obj("product", "milk", "quantity", 1))));
        check(preview.review() != null && preview.review().counter().kind() == CounterCommand.Kind.BILL &&
                store.bills().isEmpty(), "provider billing tool prepares a draft without recording a sale");
        JSONArray input = new JSONArray().put(obj("role", "user", "content", "OK"));
        JSONObject body = agent.requestBody("gpt-6.2-sol", input, true, true);
        check(body.optBoolean("stream") && !body.optBoolean("store", true) &&
                body.optJSONArray("tools").length() == 4 && !body.has("api_key"), "direct Responses request streams and enables shop tools");
        JSONObject verify = agent.requestBody("gpt-6.2-sol", input, false, false);
        check(!verify.optBoolean("stream", true) && !verify.has("tools") && !verify.has("include") &&
                verify.optInt("max_output_tokens") >= 2048, "key verification uses regular JSON with a sufficient output allowance");
        check(OpenAiAgent.apiFailure(429, "insufficient_quota").kind == AiCall.Kind.BILLING &&
                OpenAiAgent.apiFailure(401, "").kind == AiCall.Kind.KEY &&
                OpenAiAgent.apiFailure(503, "").kind == AiCall.Kind.BUSY, "provider authentication, billing, and busy statuses differ");
        JSONObject completed = obj("output", new JSONArray().put(obj("type", "message", "content",
                new JSONArray().put(obj("type", "output_text", "text", "OK")))));
        var fragments = new java.util.ArrayList<String>();
        var events = "data: " + obj("type", "response.output_text.delta", "delta", "O") + "\n\n" +
                "data: " + obj("type", "response.output_text.delta", "delta", "K") + "\n\n" +
                "data: " + obj("type", "response.completed", "response", completed) + "\n\n";
        try (var reader = new BufferedReader(new StringReader(events))) {
            JSONObject result = OpenAiAgent.readResponse(reader, new AiCall.Session(), fragments::add);
            check(OpenAiAgent.outputText(result).equals("OK") && fragments.size() == 2 && fragments.get(1).equals("OK"),
                    "Responses streams text and reads the final message");
        }
        try {
            OpenAiAgent.checkResponse(obj("status", "incomplete", "incomplete_details", obj("reason", "max_output_tokens")));
            throw new AssertionError("incomplete response must be reported");
        } catch (AiCall.Failure error) {
            check(error.kind == AiCall.Kind.OUTPUT_LIMIT && error.details().equals("max_output_tokens"),
                    "output limit is distinct from an interrupted stream");
        }
    }

    private void geminiChecks() throws Exception {
        check(GeminiAgent.validKey("AIza_fixture_123456789_0123456789") &&
                GeminiAgent.validKey("AQ.fixture-0123456789.segment_2") &&
                GeminiAgent.validKey("AQ." + new String(new char[600]).replace('\0', 'a')) &&
                !GeminiAgent.validKey("sk-proj-fixture-only_123456789") &&
                !GeminiAgent.validKey("kdm_fixture_only_123456789"),
                "Gemini accepts dotted and longer authorization keys and catches provider mix-ups");
        check(!GeminiAgent.validKey("") && !GeminiAgent.validKey("AQ.segment\r\nother-header"),
                "empty and unsafe header values are rejected locally");
        var agent = new GeminiAgent(new ShopTools());
        JSONObject body = agent.requestBody(new JSONArray(), "Answer with shop data", false);
        JSONArray tool = body.optJSONArray("tools").optJSONObject(0).optJSONArray("functionDeclarations");
        check(tool.length() == 4 &&
                body.optJSONObject("toolConfig").optJSONObject("functionCallingConfig").optString("mode").equals("NONE"),
                "Gemini shares the tool declarations and stops tool calls after the round limit");
        var call = obj("functionCall", obj("name", "read_shop", "id", "tool1", "args", obj("product", "milk")),
                "thoughtSignature", "test-signature");
        var chunk = obj("candidates", new JSONArray().put(obj("finishReason", "STOP", "content",
                obj("parts", new JSONArray().put(call)))));
        String events = "data: " + chunk + "\n\n";
        try (var reader = new BufferedReader(new StringReader(events))) {
            var result = GeminiAgent.readResponse(reader, new AiCall.Session(), ignored -> { });
            check(result.parts().optJSONObject(0).optString("thoughtSignature").equals("test-signature"),
                    "Gemini keeps the function response context for the next request");
        }
        var invalid = obj("status", "INVALID_ARGUMENT", "details", new JSONArray().put(obj("reason", "API_KEY_INVALID")));
        var unsupported = obj("status", "UNAUTHENTICATED", "details",
                new JSONArray().put(obj("reason", "ACCESS_TOKEN_TYPE_UNSUPPORTED")));
        check(GeminiAgent.apiFailure(400, invalid).kind == AiCall.Kind.KEY &&
                GeminiAgent.apiFailure(401, unsupported).code.equals("ACCESS_TOKEN_TYPE_UNSUPPORTED") &&
                GeminiAgent.apiFailure(503, obj("status", "UNAVAILABLE")).kind == AiCall.Kind.BUSY,
                "Gemini distinguishes invalid credentials from a busy service");
    }

    private void retailChecks() {
        var prefs = getTargetContext().getSharedPreferences("retail_qa_" + System.nanoTime(), Context.MODE_PRIVATE);
        ShopStore shop = new ShopStore(prefs, true);
        var today = LocalDate.now();
        var milk = shop.productById("milk");
        check(shop.named("paal").equals(milk), "saved aliases resolve the same saleable product");
        check(shop.saveBatch(null, "milk", "expired", 1, today.minusDays(1).toString()), "track expired stock");
        check(shop.saveBatch(null, "milk", "early", 1, today.plusDays(2).toString()), "track earlier stock");
        check(!shop.saveBatch(null, "milk", "Early", 1, today.plusDays(3).toString()), "duplicate lot code is rejected");
        check(shop.saveBatch(null, "milk", "later", 2, today.plusDays(5).toString()), "track later stock");
        check(!shop.saveBatch(null, "milk", "duplicate stock", 1, today.plusDays(5).toString()), "batch cannot exceed existing stock");
        var early = shop.batches().get(1);
        check(shop.saveBatch(early, "milk", "early", 1, today.plusDays(1).toString()) &&
                shop.productById("milk").units() == 4, "correcting batch details leaves physical stock unchanged");
        check(shop.saleable(milk) == 3, "expired units excluded from saleable count");
        var denied = CounterCommand.bill(java.util.Collections.singletonList(new CounterCommand.Line(milk, 4)),
                CounterCommand.Tender.CASH, "");
        check(shop.apply(denied).change().status() == ShopStore.Status.STALE && shop.bills().isEmpty(),
                "expired stock cannot be billed");
        var sell = CounterCommand.bill(java.util.Collections.singletonList(new CounterCommand.Line(milk, 2)),
                CounterCommand.Tender.CASH, "");
        var sale = shop.apply(sell);
        check(sale.change().status() == ShopStore.Status.SAVED, "valid batch sale saves normally");
        check(shop.batches().size() == 2 && shop.batches().stream().noneMatch(b -> b.code().equals("early")) &&
                shop.batches().stream().anyMatch(b -> b.code().equals("later") && b.units() == 1), "earliest valid batch used first");
        check(shop.undo(sale.change().undo()) && shop.batches().size() == 3, "undo restores stock and batches together");
        check(shop.recordWaste(shop.batches().get(0)) && shop.productById("milk").units() == 3 &&
                shop.saleable(shop.productById("milk")) == 3, "waste removes expired physical stock only");
        var request = CounterVoice.parse("Record unmet demand for mango juice 4", shop);
        check(request != null && shop.apply(request).change().status() == ShopStore.Status.SAVED, "unlisted requests can be recorded");
        RetailInsights report = new RetailInsights(shop);
        check(report.unlisted.get(0).name().equals("mango juice") && report.unpricedUnmet == 4 &&
                report.opportunitiesValue == 0, "unlisted requests surface without invented prices");
        check(report.plan(6500).spent() > 0 && report.plan(6500).spent() <= 6500, "purchase estimate respects budget");
        check(report.item("milk").forecast() == null, "undocumented forecasts stay unavailable");
        check(RetailInsights.queries("Low stock and missed demand").size() == 2 &&
                RetailInsights.queries("Change stock and missed demand").isEmpty(), "compound reads only match known read-only requests");
        var scenario = RetailInsights.queries("What if I sell 10 milk at ₹30?").get(0);
        check(report.answer(scenario, Language.EN, "milk").contains("₹300") &&
                shop.productById("milk").price() == 2800, "price what-if uses the trial price without changing records");

        var products = java.util.Arrays.asList(new ShopStore.NewProduct("mango juice", 7, 4500, 3100),
                new ShopStore.NewProduct("jaggery", 12, 6500, 4900));
        var imported = shop.importProducts(products);
        check(imported.status() == ShopStore.Status.SAVED && shop.named("jaggery").cost() == 4900,
                "bulk inventory import saves cost data");
        check(shop.importProducts(products).status() == ShopStore.Status.STALE &&
                new RetailInsights(shop).opportunitiesValue == 18000, "duplicate import is rejected and new prices value past requests");

        var date = LocalDate.of(2026, 1, 25);
        var receipts = java.util.Collections.singletonList(new ShopStore.Bill("KM-00001",
                java.util.Collections.singletonList(new ShopStore.BillLine("Old name", 4, 2800, milk.id())),
                "", CounterCommand.Tender.CASH, 11200, date.minusDays(1).toString()));
        var ledger = java.util.Arrays.asList(
                new ShopStore.Entry("one", "SALE", "Milk", 2, 5600, "", date.minusDays(7).toString(), ""),
                new ShopStore.Entry("two", "SALE", "Milk", 2, 5600, "", date.minusDays(3).toString(), milk.id()),
                new ShopStore.Entry("receipt", "SALE", "KM-00001", 4, 11200, "", date.minusDays(1).toString(), ""));
        var history = new RetailInsights(new ShopStore.RetailSnapshot(java.util.Collections.singletonList(milk), ledger,
                receipts, java.util.Collections.emptyList()), date);
        check(history.item("milk").sold() == 8 && history.item("milk").forecast() == 7L,
                "legacy and new records forecast using dates and avoid counting the receipt twice");
    }

    private void recognitionChecks() {
        check(SpeechInput.Failure.fromError(SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS) ==
                SpeechInput.Failure.PERMISSION, "microphone denial is reported separately from language support");
        check(SpeechInput.Failure.fromError(SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED) ==
                SpeechInput.Failure.LANGUAGE, "language rejection keeps a language-specific error");
        check(SpeechInput.Failure.fromError(SpeechRecognizer.ERROR_SERVER_DISCONNECTED) ==
                SpeechInput.Failure.SERVICE, "service failure is reported separately from language support");
        for (Language language : Language.values()) {
            Intent request = SpeechInput.request(language);
            check(language.tag.equals(request.getStringExtra(RecognizerIntent.EXTRA_LANGUAGE)),
                    "speech recognition and Android dictation use the selected language");
            check(!request.hasExtra(RecognizerIntent.EXTRA_ENABLE_LANGUAGE_DETECTION),
                    "providers receive a compatible single-language request");
        }
    }

    private void spokenFlowChecks() {
        Context context = getTargetContext();
        var preferences = context.getSharedPreferences("voice_flow_qa_" + System.nanoTime(), Context.MODE_PRIVATE);
        preferences.edit().putBoolean("spoken_auto", false).apply();
        ShopStore shop = new ShopStore(preferences, true);
        UiAutomation automation = getUiAutomation();
        AccessibilityServiceInfo service = automation.getServiceInfo();
        service.flags |= AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS;
        automation.setServiceInfo(service);
        MainActivity screen = (MainActivity) startActivitySync(new Intent(context, MainActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        try {
            runOnMainSync(() -> {
                screen.prefs = preferences;
                screen.shop = shop;
                screen.language = Language.EN;
                screen.ai.close();
                screen.ai = new AiSettings(screen);
                var oa = new KeyVault(preferences, "openai_direct", "kadaimind_openai_api_key");
                var google = new KeyVault(preferences, "ai", "kadaimind_gemini_private_key");
                check(oa.save("sk-proj-fixture-only_123456789") && google.save("AIza_fixture_123456789_0123456789"),
                        "separate encrypted provider credentials are available for switching");
                screen.go("settings");
                check(screen.ai.active() == AiSettings.Provider.OPENAI, "legacy direct OpenAI key remains selected");
                View useGemini = clickableText(screen.getWindow().getDecorView(), screen.t("providerUse", AiSettings.Provider.GEMINI.label));
                check(useGemini != null && useGemini.performClick() && screen.ai.active() == AiSettings.Provider.GEMINI,
                        "select Google Gemini explicitly");
                View useOpenAi = clickableText(screen.getWindow().getDecorView(), screen.t("providerUse", AiSettings.Provider.OPENAI.label));
                check(useOpenAi != null && useOpenAi.performClick() && screen.ai.active() == AiSettings.Provider.OPENAI,
                        "switch back to OpenAI without editing either credential");
                View disconnect = clickableText(screen.getWindow().getDecorView(),
                        screen.t("providerDisconnect", AiSettings.Provider.OPENAI.label));
                check(disconnect != null && disconnect.performClick() && screen.ai.active() == null && google.connected(),
                        "disconnecting one provider does not automatically send to the other");
                google.remove();
                screen.go("today");
                View insights = clickableText(screen.getWindow().getDecorView(), screen.t("insights"));
                check(insights != null && insights.performClick(), "open the redesigned insights screen from Today");
                check(clickableText(screen.getWindow().getDecorView(), screen.t("insPurchase")) != null &&
                        clickableText(screen.getWindow().getDecorView(), screen.t("insWhatIf")) != null,
                        "purchase and price simulator actions are reachable");
                screen.go("talk");
                screen.talk.openHistory("qa_recent");
                screen.talk.send("last bill");
                check(preferences.getString("qa_recent", "").contains("There are no saved bills yet"), "empty bill history uses saved records");
                screen.talk.acceptTranscript("Bill 2 milk and 1 rice cash", .95f);
                check(shop.bills().isEmpty() && shop.productById("milk").units() == 4, "one recognized bill prepares a draft only");
                screen.talk.send("daily briefing");
                check(preferences.getString("qa_recent", "").contains("products need stock attention"),
                        "briefing reads actual stock in offline conversation");
                screen.talk.acceptTranscript("Save", .96f);
                check(shop.bills().isEmpty() && shop.salesToday() == 0, "spoken save cannot commit a bill");
                screen.talk.acceptTranscript("current bill", .96f);
                check(preferences.getString("qa_recent", "").contains("2 × Milk, 1 × Rice. Total ₹121"), "bill observation reads and preserves the spoken draft");
                View open = clickableText(screen.getWindow().getDecorView(), screen.t("billOpenReview"));
                check(open != null && open.performClick(), "open the voice draft in the cashier editor");
                check(screen.currentBillSummary(Language.EN).contains("₹121") && shop.bills().isEmpty(), "cashier editor preserves items without saving");
                View review = clickableText(screen.getWindow().getDecorView(), screen.t("reviewBill"));
                check(review != null && review.isEnabled() && review.performClick(), "review opens the manual confirmation");
                check(shop.bills().isEmpty() && shop.productById("rice").units() == 24, "opening confirmation has no ledger effect");
            });
            tapDialogButton(automation, Language.EN.text("saveBill"));
            tapDialogButton(automation, Language.EN.text("close"));
            runOnMainSync(() -> {
                check(shop.bills().size() == 1 && shop.bills().get(0).total() == 12100 &&
                        shop.productById("milk").units() == 2 && shop.productById("rice").units() == 23,
                        "cashier tap saves one itemized receipt and deducts stock");
                screen.go("talk");
                screen.talk.send("last bill");
                check(preferences.getString("qa_recent", "").contains("Last saved bill KM-00001"), "last bill observation uses the receipt");
                screen.talk.acceptTranscript("I sold one milk packet", .96f);
                screen.talk.acceptTranscript("Save bill", .96f);
                check(shop.bills().size() == 1 && shop.salesToday() == 12100 && shop.productById("milk").units() == 2,
                        "reported sales follow the same manual approval path");
                screen.talk.acceptTranscript("Add product turmeric stock 10 price 40", .97f);
                check(shop.named("turmeric") != null, "recognized product command saves without taps");
                screen.talk.acceptTranscript("Add credit Ravi 150 rupees", .40f);
                check(shop.creditTotal("Ravi") == 0, "low-confidence action awaits approval");
                screen.talk.acceptTranscript("Save", .96f);
                check(shop.creditTotal("Ravi") == 15000, "spoken confirmation saves the pending credit");
                screen.talk.acceptTranscript("Undo last", .96f);
                check(shop.creditTotal("Ravi") == 0, "spoken undo reverses the last change");
                check(preferences.getString("qa_recent", "").contains("Last saved bill KM-00001"), "recent local conversation is saved");
            });
        } finally {
            runOnMainSync(screen::finish);
        }
    }

    private static View clickableText(View view, String label) {
        if (view instanceof TextView text && view.isClickable() && text.getText().toString().equals(label)) return view;
        if (view instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) {
                View match = clickableText(group.getChildAt(i), label);
                if (match != null) return match;
            }
        }
        return null;
    }

    private void tapDialogButton(UiAutomation automation, String label) {
        waitForIdleSync();
        long deadline = SystemClock.uptimeMillis() + 5_000;
        do {
            if (clickDialogButton(automation.getRootInActiveWindow(), label)) {
                waitForIdleSync();
                return;
            }
            for (var window : automation.getWindows()) {
                if ((window.isActive() || window.isFocused()) && clickDialogButton(window.getRoot(), label)) {
                    waitForIdleSync();
                    return;
                }
            }
            SystemClock.sleep(100);
        } while (SystemClock.uptimeMillis() < deadline);
        throw new AssertionError("No enabled and visible billing dialog button for " + label);
    }

    private static boolean clickDialogButton(AccessibilityNodeInfo root, String label) {
        if (root == null) return false;
        for (AccessibilityNodeInfo node : root.findAccessibilityNodeInfosByText(label)) {
            if (node.isVisibleToUser() && node.isClickable() && node.isEnabled() &&
                    node.performAction(AccessibilityNodeInfo.ACTION_CLICK)) return true;
        }
        return false;
    }

    private void voiceCounterChecks() {
        var prefs = getTargetContext().getSharedPreferences("counter_qa_" + System.nanoTime(), Context.MODE_PRIVATE);
        var shop = new ShopStore(prefs, true);
        CounterCommand bill = CounterVoice.parse("Can you make a bill for two milk and one rice cash?", shop);
        check(bill != null && bill.total() == 12100 && bill.tender() == CounterCommand.Tender.CASH, "spoken multi-item bill");
        var sale = shop.apply(bill);
        check(sale.change().status() == ShopStore.Status.SAVED && sale.receipt().equals("KM-00001"), "first receipt");
        check(shop.productById("milk").units() == 2 && shop.productById("rice").units() == 23 && shop.salesToday() == 12100, "bill reduces each product exactly once");
        check(shop.apply(bill).change().status() == ShopStore.Status.DUPLICATE && shop.bills().size() == 1, "duplicate bill delivery");
        check(new ShopStore(prefs, true).bills().get(0).items().size() == 2, "receipt survives opening shop");
        CounterCommand unavailable = CounterVoice.parse("Bill 1 rice and 5 milk cash", shop);
        check(unavailable != null && shop.apply(unavailable).change().status() == ShopStore.Status.STALE
                && shop.productById("rice").units() == 23 && shop.bills().size() == 1, "out-of-stock bill changes nothing");
        check(shop.undo(sale.change().undo()) && shop.bills().isEmpty() && shop.salesToday() == 0 && shop.productById("milk").units() == 4, "undo bill restores inventory and totals");
        check(CounterVoice.parse("Bill 1 milk on credit", shop) == null, "credit bill requires a named customer");
        CounterCommand creditSale = CounterVoice.parse("Bill 1 milk on credit for Ravi", shop);
        var onCredit = shop.apply(creditSale);
        check(onCredit.receipt().equals("KM-00002") && shop.creditTotal("Ravi") == 2800 && shop.salesToday() == 2800, "credit bill records one debt and one sale");
        check(shop.undo(onCredit.change().undo()) && shop.creditTotal("Ravi") == 0, "undo credit bill removes the debt");
        CounterCommand credit = CounterVoice.parse("Add credit Ravi, 150 rupees", shop);
        check(credit != null && shop.apply(credit).change().status() == ShopStore.Status.SAVED && shop.creditTotal("Ravi") == 15000, "voice credit records amount for the named customer");
        check(CounterVoice.read("How much does Ravi owe?", shop, Language.EN).text().contains("₹150"), "voice credit balance reads the ledger");
        CounterCommand repayment = CounterVoice.parse("Record credit payment Ravi 50", shop);
        check(repayment != null && shop.apply(repayment).change().status() == ShopStore.Status.SAVED
                && shop.creditTotal("Ravi") == 10000 && shop.salesToday() == 0, "voice records a credit repayment separately from sales");
        check(shop.apply(CounterVoice.parse("Record credit payment Ravi 200", shop)).change().status() == ShopStore.Status.STALE
                && shop.creditTotal("Ravi") == 10000, "credit repayment cannot exceed the balance");
        CounterCommand product = CounterVoice.parse("Add product turmeric, stock 10, price forty rupees", shop);
        check(product != null && shop.apply(product).change().status() == ShopStore.Status.SAVED && shop.named("Turmeric").price() == 4000, "voice registers new named product");
        check(shop.apply(CounterVoice.parse("Add product turmeric stock 10 price 40", shop)).change().status() == ShopStore.Status.STALE, "duplicate product does not overwrite stock");
        CounterCommand recount = CounterVoice.parse("Set stock of turmeric to 7", shop);
        check(recount != null && shop.apply(recount).change().status() == ShopStore.Status.SAVED && shop.named("turmeric").units() == 7, "voice sets inventory");
        check(CounterVoice.parse("If I bill 2 milk and 1 rice", shop) == null &&
                CounterVoice.parse("Do not bill 2 milk", shop) == null, "hypothetical and negative speech cannot mutate");
        check(CounterVoice.parse("பில் போடு 2 பால் மற்றும் 1 அரிசி ரொக்கம்", shop).total() == 12100, "Tamil bill");
        check(CounterVoice.parse("బిల్లు చేయి 2 పాలు మరియు 1 బియ్యం నగదు", shop).total() == 12100, "Telugu bill");
        check(CounterVoice.parse("बिल बनाओ २ दूध और १ चावल नकद", shop).total() == 12100, "Hindi bill with native digits");
        check(CounterVoice.control("save it").equals("save") && CounterVoice.screen("show bills").equals("bills"), "voice controls");
    }

    private static void check(boolean actual, String test) {
        if (!actual) throw new AssertionError(test);
    }
}
