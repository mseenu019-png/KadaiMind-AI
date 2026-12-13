package com.kadaimind.next;

import static com.kadaimind.next.Design.*;

import android.app.AlertDialog;
import android.os.Handler;
import android.os.Looper;
import android.text.InputFilter;
import android.text.InputType;
import android.text.method.PasswordTransformationMethod;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;

import java.util.List;
import java.util.concurrent.Executors;
import java.util.function.Consumer;

final class AiSettings {
    enum Provider {
        OPENAI("OpenAI (ChatGPT)", "oaKey"), GEMINI("Google Gemini", "geminiKey");

        final String label;
        final String keyLabel;

        Provider(String label, String keyLabel) {
            this.label = label;
            this.keyLabel = keyLabel;
        }
    }

    private final MainActivity app;
    private final Design ui;
    private final KeyVault openAiKey;
    private final KeyVault geminiKey;
    private final OpenAiAgent openAi;
    private final GeminiAgent gemini;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final java.util.concurrent.ExecutorService worker = Executors.newSingleThreadExecutor();
    private AiCall.Session check;

    AiSettings(MainActivity app) {
        this.app = app;
        ui = app.ui;
        openAiKey = new KeyVault(app.prefs, "openai_direct", "kadaimind_openai_api_key");
        geminiKey = new KeyVault(app.prefs, "ai", "kadaimind_gemini_private_key");
        var tools = new ShopTools();
        openAi = new OpenAiAgent(tools);
        gemini = new GeminiAgent(tools);
    }

    private KeyVault vault(Provider provider) { return provider == Provider.OPENAI ? openAiKey : geminiKey; }

    Provider active() {
        String saved = app.prefs.getString("ai_provider", "");
        if (saved.isEmpty()) {
            if (openAiKey.connected()) return Provider.OPENAI;
            if (geminiKey.connected()) return Provider.GEMINI;
            return null;
        }
        for (Provider provider : Provider.values()) {
            if (provider.name().equals(saved) && vault(provider).connected()) return provider;
        }
        return null;
    }

    private String modelKey(Provider provider) { return provider == Provider.OPENAI ? "openai_model" : "gemini_model"; }

    void remember(Provider provider, String model) { app.prefs.edit().putString(modelKey(provider), model).apply(); }

    AiCall.Answer answer(Provider provider, AiCall.Session session, List<ShopAgent.Turn> history,
                         String message, ShopStore shop, Language language, Consumer<String> stream) throws Exception {
        String key = vault(provider).read();
        String model = app.prefs.getString(modelKey(provider), "");
        return provider == Provider.OPENAI
                ? openAi.answer(session, key, model, history, message, shop, language, stream)
                : gemini.answer(session, key, model, history, message, shop, language, stream);
    }

    String describe(Provider provider, AiCall.Failure error) {
        String label = switch (error.kind) {
            case KEY -> "providerKeyError";
            case ACCESS, MODEL -> "providerAccess";
            case BILLING -> "providerBilling";
            case QUOTA -> "providerQuota";
            case BUSY, TIMEOUT -> "providerBusy";
            case NETWORK -> "providerNetwork";
            case REQUEST -> "providerRequest";
            case OUTPUT_LIMIT -> "providerOutputLimit";
            case BLOCKED -> "providerBlocked";
            case RESPONSE -> "providerIncomplete";
        };
        String details = error.details();
        return app.t(label, provider.label) + (details.isEmpty() ? "" : " (" + details + ")");
    }

    void addCards(LinearLayout body) {
        Provider active = active();
        for (Provider provider : Provider.values()) {
            boolean connected = vault(provider).connected();
            boolean selected = active == provider;
            LinearLayout card = ui.column();
            card.setBackground(ui.shape(selected ? MINT : PAPER, 20, LINE));
            ui.pad(card, 16, 15, 16, 15);
            ui.fill(card, ui.text(provider.label, 20, INK, 780));
            ui.gap(card, 7);
            String message = selected ? app.t("providerActive") : app.t(connected ? "providerReady" : "providerDisconnected");
            ui.fill(card, ui.text(message, 14, MUTED, 550));
            String model = app.prefs.getString(modelKey(provider), "");
            if (connected && !model.isEmpty()) ui.fill(card, ui.text(model, 12, MUTED, 500));
            ui.gap(card, 10);
            if (connected && !selected) {
                ui.fill(card, ui.button(app.t("providerUse", provider.label), FOREST, WHITE, 0, () -> select(provider)));
                ui.gap(card, 6);
            }
            ui.fill(card, ui.button(app.t(connected ? "providerEdit" : "providerConnect", provider.label),
                    connected ? PAPER : FOREST, connected ? FOREST : WHITE, connected ? LINE : 0,
                    () -> dialog(provider)));
            if (connected) {
                ui.gap(card, 6);
                ui.fill(card, ui.button(app.t("providerDisconnect", provider.label), PAPER, FOREST, 0,
                        () -> disconnect(provider)));
            }
            ui.fill(body, card);
            ui.gap(body, 10);
        }
    }

    private void select(Provider provider) {
        app.talk.providerChanged();
        app.prefs.edit().putString("ai_provider", provider.name()).apply();
        app.refreshSettings("settings");
    }

    private void disconnect(Provider provider) {
        cancelCheck();
        if (active() == provider) {
            app.talk.providerChanged();
            app.prefs.edit().putString("ai_provider", "OFF").apply();
        }
        vault(provider).remove();
        app.prefs.edit().remove(modelKey(provider)).apply();
        app.refreshSettings("settings");
    }

    private void dialog(Provider provider) {
        LinearLayout body = app.dialogBody();
        ui.fill(body, ui.text(app.t("providerHelp", provider.label), 14, MUTED, 500));
        ui.gap(body, 10);
        var input = app.field(body, app.t(provider.keyLabel), "", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        input.setFilters(provider == Provider.OPENAI ? new InputFilter[]{new InputFilter.LengthFilter(512)} : new InputFilter[0]);
        input.setTransformationMethod(PasswordTransformationMethod.getInstance());
        input.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);
        input.setSaveEnabled(false);
        var feedback = ui.text("", 14, FOREST, 650);
        feedback.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        ui.fill(body, feedback);
        ScrollView scroll = new ScrollView(app);
        scroll.addView(body);
        var dialog = new AlertDialog.Builder(app).setTitle(app.t("providerConnect", provider.label)).setView(scroll)
                .setNegativeButton(app.t("cancel"), null).setPositiveButton(app.t("aiVerifySave"), null).create();
        dialog.setOnDismissListener(ignored -> cancelCheck());
        dialog.setOnShowListener(ignored -> dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(button -> {
            String apiKey = MainActivity.value(input);
            boolean valid = provider == Provider.OPENAI ? OpenAiAgent.validKey(apiKey) : GeminiAgent.validKey(apiKey);
            if (!valid) { input.setError(app.t("providerKeyFormat", provider.label)); return; }
            var current = new AiCall.Session();
            check = current;
            button.setEnabled(false);
            input.setEnabled(false);
            feedback.setText(app.t("providerChecking", provider.label));
            worker.execute(() -> {
                AiCall.Failure error = null;
                String model = "";
                try {
                    model = provider == Provider.OPENAI ? openAi.verify(current, apiKey, "")
                            : gemini.verify(current, apiKey, "");
                } catch (Exception failed) { error = AiCall.Failure.from(failed); }
                AiCall.Failure result = error;
                String verified = model;
                main.post(() -> {
                    if (check != current || !dialog.isShowing()) return;
                    check = null;
                    if (result != null || !vault(provider).save(apiKey)) {
                        feedback.setText(result == null ? app.t("storeError") : describe(provider, result));
                        button.setEnabled(true);
                        input.setEnabled(true);
                        return;
                    }
                    input.setText("");
                    remember(provider, verified);
                    dialog.dismiss();
                    select(provider);
                    app.toast(app.t("providerVerified", provider.label));
                });
            });
        }));
        dialog.show();
    }

    private void cancelCheck() {
        var active = check;
        check = null;
        if (active != null) java.util.concurrent.ForkJoinPool.commonPool().execute(active::cancel);
    }

    void close() {
        cancelCheck();
        worker.shutdown();
        main.removeCallbacksAndMessages(null);
    }
}
