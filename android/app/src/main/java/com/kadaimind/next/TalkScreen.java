package com.kadaimind.next;

import static com.kadaimind.next.Design.*;
import static com.kadaimind.next.SpeechInput.Failure.NO_SPEECH;
import static com.kadaimind.next.SpeechInput.Failure.PERMISSION;

import android.animation.ValueAnimator;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.text.InputFilter;
import android.text.InputType;
import android.util.Log;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.View;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONException;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

final class TalkScreen {
    private final MainActivity app;
    private final Design ui;
    private final SpeechInput speech;
    private final ExecutorService work = Executors.newFixedThreadPool(2);
    private final Handler main = new Handler(Looper.getMainLooper());
    private ShopAgent agent = new ShopAgent();
    private final ArrayList<ShopAgent.Turn> turns = new ArrayList<>();
    private AiCall.Session session;
    private Runnable deadline;
    private Runnable voiceSubmit;
    private Runnable voiceTimeout;
    private final Runnable nextListen = this::continueRush;
    private EditText composer;
    private ScrollView scroll;
    private LinearLayout content;
    private VoiceOrb orb;
    private TextView micLabel;
    private TextView micHint;
    private TextView heard;
    private TextView streamed;
    private TextView rushButton;
    private TextView rushLabel;
    private String composed = "";
    private String liveVoice = "";
    private String partial = "";
    private String status = "";
    private SpeechInput.Failure speechFailure;
    private String failure = "";
    private boolean retryAllowed;
    private String retryMessage = "";
    private boolean retrySpoken;
    private boolean listening;
    private boolean finishing;
    private boolean waiting;
    private boolean attached;
    private boolean rush;
    private int silence;
    private float confidence = -1;
    private long sequence;
    private long started;
    private ShopStore.Draft review;
    private CounterCommand counterReview;
    private ShopStore.Undo undo;
    private String historyKey = "";

    TalkScreen(MainActivity app) {
        this.app = app;
        ui = app.ui;
        speech = new SpeechInput(app);
    }

    private String t(String key, Object... args) { return app.t(key, args); }

    boolean attached() { return attached; }

    void render(LinearLayout root) {
        captureComposer();
        attached = true;
        LinearLayout header = ui.row();
        ui.pad(header, 16, 8, 14, 8);
        app.icon(header, 32);
        ui.space(header, 8);
        TextView title = ui.text(t("talkTitleShort"), 21, INK, 780);
        title.setMaxLines(2);
        ui.stretch(header, title);
        header.addView(ui.pill(app.language.label + "  ▾", app::languageDialog));
        ui.fill(root, header);
        LinearLayout live = ui.row();
        ui.pad(live, 16, 0, 14, 4);
        rushLabel = ui.text("", 13, FOREST, 650);
        ui.stretch(live, rushLabel);
        rushButton = ui.pill("", this::toggleRush);
        live.addView(rushButton);
        ui.fill(root, live);
        scroll = new ScrollView(app);
        scroll.setClipToPadding(false);
        content = ui.column();
        ui.pad(content, 16, 11, 16, 12);
        scroll.addView(content, new ScrollView.LayoutParams(MATCH, WRAP));
        root.addView(scroll, new LinearLayout.LayoutParams(MATCH, 0, 1));
        rebuild(false);
        composer(root);
    }

    private void rebuild(boolean toBottom) {
        if (!attached || content == null) return;
        rushButton.setText(t(rush ? "rushStop" : "rushStart"));
        AiSettings.Provider provider = app.ai.active();
        rushLabel.setText(rush ? t(listening ? "listening" : "rushOn") : provider == null ? t("local") : provider.label);
        int previous = scroll.getScrollY();
        content.removeAllViews();
        streamed = null;
        boolean capturing = listening || finishing || voiceSubmit != null;
        boolean reviewing = !capturing && (review != null || counterReview != null);
        if (reviewing) {
            if (review != null) review(content, review);
            else counterCard();
            if (!turns.isEmpty()) {
                ui.gap(content, 12);
                bubble(content, turns.get(Math.max(0, turns.size() - 2)));
            }
            ui.gap(content, 7);
            ui.fill(content, ui.text(t(billPending() ? "billNeedsManualSave" : "saySave"), 13, FOREST, 650));
            if (!status.isEmpty()) ui.fill(content, ui.text(status, 14, FOREST, 600));
        } else {
            if (turns.isEmpty()) microphoneCard(content);
            if (turns.isEmpty() && !listening && !finishing && liveVoice.trim().isEmpty()) {
                ui.gap(content, 11);
                ui.fill(content, ui.button(t("insBriefPrompt"), MINT, FOREST, 0, () -> send(t("insBriefPrompt"))));
                ui.gap(content, 6);
                ui.fill(content, ui.button(t("promptStock"), PAPER, FOREST, LINE, () -> send(t("promptStock"))));
                ui.gap(content, 6);
                ui.fill(content, ui.button(t("promptDemand"), PAPER, FOREST, LINE, () -> send(t("promptDemand"))));
                ui.gap(content, 10);
                ui.fill(content, ui.text(t("billVoiceExample"), 14, MUTED, 550));
            }
            for (ShopAgent.Turn turn : turns) {
                ui.gap(content, 8);
                bubble(content, turn);
            }
            if (capturing && !turns.isEmpty()) {
                ui.gap(content, 9);
                microphoneCard(content);
            }
            if (waiting) {
                ui.gap(content, 8);
                streamed = ui.text(partial.trim().isEmpty() ? t("thinking") : partial, 16, INK, 550);
                streamed.setBackground(ui.shape(PAPER, 15, LINE));
                ui.pad(streamed, 13, 12, 13, 12);
                ui.fill(content, streamed);
                ui.gap(content, 5);
                content.addView(ui.button(t("cancel"), IVORY, FOREST, 0, this::cancel));
            }
            if (!failure.isEmpty()) failureCard(content);
            if (!status.isEmpty()) {
                ui.gap(content, 8);
                ui.fill(content, ui.text(status, 14, FOREST, 600));
            }
            if (undo != null) {
                ui.gap(content, 7);
                content.addView(ui.button(t("undo"), PAPER, FOREST, LINE, this::undo),
                        new LinearLayout.LayoutParams(WRAP, WRAP));
            }
        }
        if (speechFailure != null) speechHelp();
        ScrollView target = scroll;
        if (reviewing || (capturing && turns.isEmpty())) target.post(() -> target.scrollTo(0, 0));
        else if (toBottom || capturing) toBottom();
        else if (previous > 0) target.post(() -> target.scrollTo(0, previous));
    }

    private void speechHelp() {
        ui.gap(content, 8);
        String key = switch (speechFailure) {
            case NO_SPEECH -> "micIssue";
            case PERMISSION -> "micPermission";
            case SERVICE -> "micService";
            case LANGUAGE -> "micUnavailable";
            case NETWORK -> "micNetwork";
            case AUDIO -> "micAudio";
            case BUSY -> "micBusy";
        };
        ui.fill(content, ui.text(t(key), 14, FOREST, 600));
        if (speechFailure == PERMISSION) {
            ui.fill(content, ui.button(t("micSettings"), PAPER, FOREST, LINE, app::micSettings));
        } else if (speechFailure.canSwitchRecognizer() && app.hasAndroidDictation()) {
            ui.fill(content, ui.button(t("micDictate"), PAPER, FOREST, LINE, app::androidDictation));
        }
    }

    private void counterCard() {
        LinearLayout card = ui.column();
        card.setBackground(ui.shape(MINT, 16, 0));
        ui.pad(card, 14, 14, 14, 12);
        ui.fill(card, ui.text(counterReview.details(app.language), 18, INK, 700));
        ui.gap(card, 10);
        ui.fill(card, ui.button(t(billPending() ? "billOpenReview" : "save"), FOREST, WHITE, 0, () -> {
            CounterCommand action = counterReview;
            if (action == null) return;
            if (action.kind() == CounterCommand.Kind.BILL) {
                openBill();
                return;
            }
            counterReview = null;
            status = commit(action, app.language);
            rebuild(true);
        }));
        ui.gap(card, 6);
        ui.fill(card, ui.button(t("cancel"), MINT, FOREST, 0, () -> {
            counterReview = null;
            rebuild(true);
        }));
        ui.fill(content, card);
    }

    private void microphoneCard(LinearLayout parent) {
        LinearLayout panel = ui.column();
        panel.setGravity(Gravity.CENTER_HORIZONTAL);
        panel.setBackground(ui.counterSurface());
        ui.pad(panel, 13, 12, 13, 16);
        orb = new VoiceOrb(app);
        orb.listening(listening);
        int diameter = ui.dp(176);
        panel.addView(orb, new LinearLayout.LayoutParams(diameter, diameter));
        micLabel = ui.text(t(listening ? "listening" : finishing ? "thinking" : "voiceTap"), 25, IVORY, 780);
        micLabel.setGravity(Gravity.CENTER);
        ui.fill(panel, micLabel);
        micHint = ui.text(t(listening ? "stop" : finishing ? "heard" : "askVoice"), 14, MINT, 470);
        micHint.setGravity(Gravity.CENTER);
        ui.gap(panel, 5);
        ui.fill(panel, micHint);
        ui.action(panel, FOREST, 19, 0, this::microphone);
        panel.setContentDescription(t(listening ? "stop" : "voiceTap"));
        ui.fill(parent, panel);

        heard = null;
        if (listening || finishing || voiceSubmit != null) {
            ui.gap(parent, 10);
            LinearLayout card = ui.column();
            card.setBackground(ui.shape(PAPER, 15, LINE));
            card.setClipToOutline(true);
            LinearLayout title = ui.row();
            ui.pad(title, 12, 1, 10, 1);
            title.setBackgroundColor(MINT);
            ui.iconTo(title, "talk", FOREST, 19);
            ui.space(title, 7);
            ui.stretch(title, ui.text(t("heard"), 15, INK, 750));
            TextView edit = ui.button(t("editShort"), MINT, FOREST, 0, this::editTranscript);
            edit.setMinHeight(ui.dp(42));
            title.addView(edit);
            ui.fill(card, title);
            heard = ui.text(liveVoice.trim().isEmpty() ? "…" : liveVoice, 17, INK, 500);
            ui.pad(heard, 13, 11, 13, 11);
            ui.fill(card, heard);
            ui.fill(parent, card);
        }
    }

    private void composer(LinearLayout root) {
        LinearLayout dock = ui.row();
        ui.pad(dock, 13, 7, 13, 7);
        LinearLayout box = ui.row();
        box.setBackground(ui.shape(PAPER, 17, LINE));
        ui.pad(box, 9, 3, 5, 3);
        composer = new EditText(app);
        composer.setTextSize(16);
        composer.setTextColor(INK);
        composer.setHintTextColor(MUTED);
        composer.setHint(t("typeShort"));
        composer.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        composer.setMaxLines(4);
        composer.setFilters(new InputFilter[]{new InputFilter.LengthFilter(1800)});
        composer.setBackgroundColor(0);
        ui.pad(composer, 4, 5, 4, 5);
        composer.setText(composed);
        ui.stretch(box, composer);
        control(box, "mic", t("voiceTap"), IVORY, FOREST, this::microphone);
        ui.space(box, 4);
        control(box, "send", t("send"), FOREST, WHITE, () -> send(MainActivity.value(composer)));
        ui.stretch(dock, box);
        ui.fill(root, dock);
    }

    private void control(LinearLayout row, String glyph, String label, int fill, int ink, Runnable click) {
        LinearLayout button = ui.row();
        button.setGravity(Gravity.CENTER);
        ui.iconTo(button, glyph, ink, 20);
        ui.action(button, fill, 20, 0, click);
        button.setContentDescription(label);
        row.addView(button, new LinearLayout.LayoutParams(ui.dp(44), ui.dp(44)));
    }

    private void bubble(LinearLayout parent, ShopAgent.Turn turn) {
        LinearLayout box = ui.row();
        box.setBackground(ui.shape(turn.user() ? MINT : PAPER, 16, turn.user() ? 0 : LINE));
        ui.pad(box, 13, turn.user() ? 10 : 4, turn.user() ? 13 : 5, turn.user() ? 10 : 4);
        TextView copy = ui.text(turn.text(), 16, INK, 480);
        int viewport = app.getResources().getConfiguration().screenWidthDp;
        copy.setMaxWidth(ui.dp(Math.max(155, Math.min(520, viewport - (turn.user() ? 91 : 105)))));
        box.addView(copy, new LinearLayout.LayoutParams(WRAP, WRAP));
        if (!turn.user()) {
            ui.space(box, 3);
            control(box, "speaker", t("read"), PAPER, FOREST, () -> app.speak(turn.text(), spokenLanguage(turn.text())));
        }
        LinearLayout.LayoutParams size = new LinearLayout.LayoutParams(WRAP, WRAP);
        size.gravity = turn.user() ? Gravity.END : Gravity.START;
        parent.addView(box, size);
    }

    private void failureCard(LinearLayout parent) {
        ui.gap(parent, 10);
        LinearLayout card = ui.column();
        ui.pad(card, 13, 11, 13, 10);
        card.setBackground(ui.shape(AMBER, 15, 0));
        ui.fill(card, ui.text(failure, 15, INK, 620));
        ui.gap(card, 7);
        card.addView(ui.button(t("aiSettings"), PAPER, FOREST, 0, () -> app.go("settings")));
        if (retryAllowed && !retryMessage.isEmpty()) {
            ui.gap(card, 6);
            card.addView(ui.button(t("aiRetry"), PAPER, FOREST, 0, () -> submit(retryMessage, retrySpoken)));
        }
        ui.fill(parent, card);
    }

    private void review(LinearLayout parent, ShopStore.Draft draft) {
        ShopAgent.Reply result = ShopAgent.draft(app.language, draft);
        if (draft.kind() == ShopStore.Kind.DEMAND || draft.kind() == ShopStore.Kind.PRICE) {
            TextView resultText = ui.text(result.text(), 22, INK, 800);
            resultText.setBackground(ui.shape(MINT, 16, 0));
            ui.pad(resultText, 14, 16, 14, 16);
            ui.fill(parent, resultText);
            ui.gap(parent, 15);
        }

        LinearLayout box = ui.column();
        box.setBackground(ui.shape(PAPER, 16, LINE));
        box.setClipToOutline(true);
        LinearLayout title = ui.row();
        ui.pad(title, 12, 13, 12, 13);
        title.setBackgroundColor(MINT);
        ui.iconTo(title, draft.product().id().equals("milk") ? "milk" : "box", FOREST, 27);
        ui.space(title, 9);
        String product = draft.product().label(app.language);
        String key = switch (draft.kind()) {
            case DEMAND -> "reviewDemand";
            case SALE -> "saleDraft";
            case PRICE -> "priceDraft";
            case ORDER -> "orderDraft";
        };
        ui.stretch(title, ui.text(t(key, product), 18, INK, 780));
        ui.fill(box, title);
        switch (draft.kind()) {
            case DEMAND -> {
                metric(box, t("requested"), draft.quantity() + "", false);
                app.divider(box);
                metric(box, t("supplied"), draft.supplied() + "", false);
                metric(box, t("unfilled"), (draft.quantity() - draft.supplied()) + "", true);
            }
            case SALE -> {
                metric(box, t("qty"), draft.quantity() + "", false);
                app.divider(box);
                metric(box, t("total"), ShopStore.money(draft.quantity() * draft.product().price()), true);
            }
            case PRICE -> {
                metric(box, t("oldPrice"), ShopStore.money(draft.product().price()), false);
                app.divider(box);
                metric(box, t("newPrice"), ShopStore.money(draft.price()), true);
            }
            case ORDER -> {
                metric(box, t("qty"), draft.quantity() + "", false);
                if (!draft.supplier().trim().isEmpty()) {
                    app.divider(box);
                    metric(box, t("supplierName"), draft.supplier(), true);
                }
            }
        }
        ui.fill(parent, box);
        ui.gap(parent, 17);
        String action = switch (draft.kind()) {
            case DEMAND -> "saveDemand";
            case SALE -> "saveSale";
            case PRICE -> "save";
            case ORDER -> "saveOrder";
        };
        ui.fill(parent, ui.button(t(action), FOREST, WHITE, 0, this::approve));
        ui.gap(parent, 8);
        ui.fill(parent, ui.button(t("edit"), IVORY, FOREST, FOREST, () -> editReview(draft)));
        ui.gap(parent, 3);
        ui.fill(parent, ui.button(t("cancel"), IVORY, FOREST, 0, () -> {
            review = null;
            rebuild(true);
        }));
    }

    private void metric(LinearLayout box, String label, String number, boolean attention) {
        LinearLayout row = ui.row();
        ui.pad(row, 13, 11, 13, 11);
        if (attention) row.setBackground(ui.shape(AMBER, 11, 0));
        ui.stretch(row, ui.text(label, 16, INK, 650));
        row.addView(ui.text(number, 19, INK, 800));
        LinearLayout.LayoutParams margins = new LinearLayout.LayoutParams(MATCH, WRAP);
        if (attention) margins.setMargins(ui.dp(6), ui.dp(3), ui.dp(6), ui.dp(5));
        box.addView(row, margins);
    }

    private void editReview(ShopStore.Draft draft) {
        LinearLayout body = app.dialogBody();
        EditText first;
        EditText second = null;
        switch (draft.kind()) {
            case DEMAND -> {
                first = app.field(body, t("requested"), draft.quantity() + "", InputType.TYPE_CLASS_NUMBER);
                second = app.field(body, t("supplied"), draft.supplied() + "", InputType.TYPE_CLASS_NUMBER);
            }
            case ORDER -> {
                first = app.field(body, t("qty"), draft.quantity() + "", InputType.TYPE_CLASS_NUMBER);
                second = app.field(body, t("supplierName"), draft.supplier(), InputType.TYPE_CLASS_TEXT);
            }
            case PRICE -> first = app.field(body, t("price"), ShopStore.number(draft.price()), MainActivity.decimal());
            default -> first = app.field(body, t("qty"), draft.quantity() + "", InputType.TYPE_CLASS_NUMBER);
        }
        EditText extra = second;
        app.form(t("edit"), body, () -> {
            int quantity = draft.kind() == ShopStore.Kind.PRICE ? 0 : ShopStore.units(MainActivity.value(first));
            ShopStore.Draft revised = draft.edit(quantity,
                    draft.kind() == ShopStore.Kind.DEMAND ? ShopStore.units(MainActivity.value(extra)) : draft.supplied(),
                    draft.kind() == ShopStore.Kind.PRICE ? ShopStore.paise(MainActivity.value(first)) : draft.price(),
                    draft.kind() == ShopStore.Kind.ORDER ? MainActivity.value(extra) : draft.supplier());
            if (!revised.valid()) return false;
            review = revised;
            if (!turns.isEmpty()) turns.set(turns.size() - 1, new ShopAgent.Turn(false, ShopAgent.draft(app.language, revised).text()));
            rebuild(false);
            return true;
        });
    }

    private void approve() {
        if (review == null) return;
        ShopStore.Kind type = review.kind();
        if (type == ShopStore.Kind.SALE) {
            counterReview = legacyBill(review);
            review = null;
            openBill();
            return;
        }
        ShopStore.Change result = app.shop.apply(review);
        switch (result.status()) {
            case SAVED, DUPLICATE -> {
                if (result.undo() != null) undo = result.undo();
                status = t(type == ShopStore.Kind.ORDER ? "orderSaved" : "saved");
                review = null;
                app.toast(status);
                rebuild(true);
            }
            case STALE -> { status = t("redo"); review = null; rebuild(true); }
            case INVALID -> app.toast(t("invalid"));
            case FAILED -> app.toast(t("storeError"));
        }
    }

    private void undo() {
        if (undo == null) return;
        status = app.shop.undo(undo) ? t("undone") : t("redo");
        undo = null;
        rebuild(true);
    }

    void keepUndo(ShopStore.Undo change) { undo = change; }

    private void toggleRush() {
        if (rush) {
            stopRush();
            app.stopSpeech();
            status = t("rushPaused");
            rebuild(false);
            return;
        }
        rush = true;
        silence = 0;
        if (!listening && !finishing) microphone();
        rebuild(false);
    }

    private void continueRush() {
        if (rush && attached && !listening && !finishing && !waiting && voiceSubmit == null) {
            microphone();
        }
    }

    private void stopRush() {
        rush = false;
        main.removeCallbacks(nextListen);
        releaseMic();
    }

    void permissionDenied() {
        missedSpeech(PERMISSION);
    }

    void microphone() {
        if (listening) {
            listening = false;
            finishing = true;
            speech.stop();
            rebuild(false);
            return;
        }
        if (finishing) return;
        if (!app.micGranted()) { app.askMic(); return; }
        if (waiting) cancel();
        releaseMic();
        app.stopSpeech();
        app.hideKeyboard();
        captureComposer();
        listening = true;
        liveVoice = "";
        status = "";
        speechFailure = null;
        if (orb != null) orb.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
        rebuild(false);
        speech.start(app.language, new SpeechInput.Callback() {
            @Override public void partial(String text) {
                liveVoice = text;
                if (heard != null) heard.setText(text);
            }
            @Override public void finalText(String text, float score) {
                stopTimeout();
                listening = finishing = false;
                liveVoice = text;
                silence = 0;
                voiceSubmit = () -> {
                    voiceSubmit = null;
                    acceptTranscript(text, score);
                };
                rebuild(false);
                main.postDelayed(voiceSubmit, rush ? 150 : 460);
            }
            @Override public void level(float level) { if (orb != null) orb.level(level); }
            @Override public void waiting() {
                listening = false;
                finishing = true;
                if (orb != null) orb.listening(false);
                if (micLabel != null) micLabel.setText(t("thinking"));
                if (micHint != null) micHint.setText(t("heard"));
            }
            @Override public void failed(SpeechInput.Failure failure) {
                stopTimeout();
                listening = finishing = false;
                missedSpeech(failure);
            }
        });
        if (listening || finishing) {
            voiceTimeout = () -> {
                releaseMic();
                missedSpeech(NO_SPEECH);
            };
            main.postDelayed(voiceTimeout, 18_000);
        }
    }

    private void missedSpeech(SpeechInput.Failure failure) {
        speechFailure = failure;
        if (rush && failure == NO_SPEECH && silence++ == 0) {
            rebuild(true);
            main.postDelayed(nextListen, 500);
            return;
        }
        if (rush) stopRush();
        rebuild(true);
    }

    void dictated(String text) {
        if (text == null || text.trim().isEmpty()) return;
        captureComposer();
        composed = composed.isEmpty() ? text.trim() : composed + " " + text.trim();
        if (composer != null) {
            composer.setText(composed);
            composer.setSelection(composer.length());
        }
        speechFailure = null;
        status = t("micDictated");
        rebuild(true);
    }

    private void editTranscript() {
        if (liveVoice.trim().isEmpty() || composer == null) return;
        releaseMic();
        composer.setText(liveVoice);
        composer.setSelection(composer.length());
        composer.requestFocus();
        InputMethodManager manager = app.getSystemService(InputMethodManager.class);
        if (manager != null) manager.showSoftInput(composer, InputMethodManager.SHOW_IMPLICIT);
        rebuild(false);
    }

    void send(String text) { submit(text, false); }

    void acceptTranscript(String text, float score) {
        confidence = score;
        submit(text, true);
    }

    private void submit(String text, boolean spoken) {
        String message = text.trim();
        if (message.isEmpty() || app.shop == null) return;
        speechFailure = null;
        if (handleControl(message, spoken)) return;
        String target = CounterVoice.screen(message);
        if (!target.isEmpty()) {
            if (composer != null) composer.setText("");
            if (target.equals("billing") && billPending()) openBill();
            else app.go(target);
            return;
        }
        String observation = CounterVoice.billObservation(message);
        List<RetailInsights.Query> questions = RetailInsights.queries(message);
        if (!turns.isEmpty() && turns.get(turns.size() - 1).user()) turns.remove(turns.size() - 1);
        stopRequest();
        releaseMic();
        app.stopSpeech();
        app.hideKeyboard();
        started = SystemClock.elapsedRealtime();
        if (observation.isEmpty() && questions.isEmpty()) {
            review = null;
            counterReview = null;
        }
        status = "";
        failure = retryMessage = "";
        liveVoice = spoken ? message : "";
        composed = "";
        if (composer != null) composer.setText("");
        List<ShopAgent.Turn> history = cloudHistory();
        turns.add(new ShopAgent.Turn(true, message));
        Language language = spokenLanguage(message);
        ShopStore activeShop = app.shop;
        if (!questions.isEmpty()) {
            RetailInsights report = new RetailInsights(activeShop);
            String answer = questions.stream().map(query -> {
                if (query.product().isEmpty()) return report.answer(query, language, "");
                var product = switch (ShopStore.normalize(query.product())) {
                    case "it", "that", "this product" -> activeShop.productById(agent.focus());
                    default -> activeShop.named(query.product());
                };
                if (product == null) return language.text("insUnknownProduct");
                agent.focus(product.id());
                return report.answer(query, language, product.id());
            }).collect(java.util.stream.Collectors.joining("\n\n"));
            if (review != null || counterReview != null) status = answer;
            showReply(answer, spoken, language, "local-insights");
            return;
        }
        if (!observation.isEmpty()) {
            String answer = observation.equals("latest") ? agent.latestBill(activeShop, language) :
                    billPending() ? counterReview.details(language) + "\n" + language.text("billNeedsManualSave") :
                            app.currentBillSummary(language);
            if (review != null || counterReview != null) status = answer;
            showReply(answer, spoken, language, "local-bill");
            return;
        }
        CounterCommand action = CounterVoice.parse(message, activeShop);
        ShopAgent.Reply local = action == null ? CounterVoice.read(message, activeShop, language)
                : new ShopAgent.Reply(action.details(language), null, action);
        AiSettings.Provider provider = app.ai.active();
        if (local == null) local = agent.answer(message, activeShop, language, provider == null);
        if (local != null) {
            finish(local, spoken, language, "local");
            return;
        }
        if (provider == null) {
            String hint = CounterVoice.guidance(message);
            if (hint.isEmpty()) fail(t("keyMissing"), message, spoken, false);
            else finish(new ShopAgent.Reply(language.text(hint), null), spoken, language, "local-clarify");
            return;
        }
        long token = ++sequence;
        session = new AiCall.Session();
        AiCall.Session activeSession = session;
        waiting = true;
        partial = "";
        rebuild(true);
        deadline = () -> {
            if (sequence != token) return;
            fail(app.ai.describe(provider, new AiCall.Failure(AiCall.Kind.TIMEOUT, 0)), message, spoken, true);
        };
        main.postDelayed(deadline, 32_000);
        work.execute(() -> {
            try {
                java.util.function.Consumer<String> stream = textSoFar -> main.post(() -> {
                            if (sequence != token || !waiting) return;
                            if (partial.trim().isEmpty() && !textSoFar.trim().isEmpty())
                                Log.i("KadaiLatency", "cloud first text ms=" + (SystemClock.elapsedRealtime() - started));
                            partial = textSoFar;
                            if (streamed != null && attached) {
                                boolean follow = !scroll.canScrollVertically(1);
                                streamed.setText(textSoFar);
                                if (follow) toBottom();
                            }
                        });
                AiCall.Answer answer = app.ai.answer(provider, activeSession, history, message, activeShop, language, stream);
                main.post(() -> {
                    if (sequence != token) return;
                    app.ai.remember(provider, answer.model());
                    finish(answer.reply(), spoken, language, "cloud");
                });
            } catch (Exception unavailable) {
                AiCall.Failure error = AiCall.Failure.from(unavailable);
                main.post(() -> {
                    if (sequence != token) return;
                    ShopAgent.Reply fallback = agent.answer(message, activeShop, language, true);
                    if (fallback != null) finish(fallback, spoken, language, "cloud-fallback");
                    else {
                        String hint = CounterVoice.guidance(message);
                        boolean retry = switch (error.kind) {
                            case BUSY, TIMEOUT, NETWORK, RESPONSE, QUOTA -> true;
                            default -> false;
                        };
                        if (hint.isEmpty()) fail(app.ai.describe(provider, error), message, spoken, retry);
                        else finish(new ShopAgent.Reply(language.text(hint), null), spoken, language, "local-clarify");
                    }
                });
            }
        });
    }

    private List<ShopAgent.Turn> cloudHistory() {
        List<ShopAgent.Turn> history = new ArrayList<>();
        boolean localObservation = false;
        for (int i = Math.max(0, turns.size() - 12); i < turns.size(); i++) {
            ShopAgent.Turn turn = turns.get(i);
            if (turn.user()) localObservation = !CounterVoice.billObservation(turn.text()).isEmpty() ||
                    !RetailInsights.queries(turn.text()).isEmpty();
            if (!localObservation) history.add(turn);
        }
        return history;
    }

    private boolean billPending() { return counterReview != null && counterReview.kind() == CounterCommand.Kind.BILL; }

    void offerPurchase(ShopStore.Product product, int units) {
        stopRequest();
        releaseMic();
        app.stopSpeech();
        review = ShopStore.Draft.create(ShopStore.Kind.ORDER, product, units, 0, 0, "");
        counterReview = null;
        status = failure = retryMessage = liveVoice = "";
        started = SystemClock.elapsedRealtime();
        turns.add(new ShopAgent.Turn(true, t("insOrderDraft")));
        showReply(ShopAgent.draft(app.language, review).text(), false, app.language, "local-purchase-draft");
    }

    private void openBill() {
        if (!billPending()) return;
        CounterCommand bill = counterReview;
        counterReview = null;
        status = "";
        app.openBillDraft(bill);
    }

    private static CounterCommand legacyBill(ShopStore.Draft sale) {
        return CounterCommand.bill(java.util.Collections.singletonList(
                new CounterCommand.Line(sale.product(), sale.quantity())), CounterCommand.Tender.RECORDED, "");
    }

    private Language spokenLanguage(String text) {
        int ta = 0, te = 0, hi = 0;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c >= 0x0b80 && c <= 0x0bff) ta++;
            else if (c >= 0x0c00 && c <= 0x0c7f) te++;
            else if (c >= 0x0900 && c <= 0x097f) hi++;
        }
        if (ta >= 3 && ta >= hi && ta >= te) return Language.TA;
        if (te >= 3 && te >= hi) return Language.TE;
        return hi >= 3 ? Language.HI : app.language;
    }

    private void finish(ShopAgent.Reply reply, boolean spoken, Language language, String source) {
        stopRequest();
        if (!turns.isEmpty() && !turns.get(turns.size() - 1).user()) return;
        String text = reply.text();
        review = reply.draft();
        counterReview = reply.counter();
        if (review != null && review.kind() == ShopStore.Kind.SALE) {
            counterReview = legacyBill(review);
            review = null;
        }
        boolean oneCommand = spoken && source.equals("local") && heardClearly() && !turns.isEmpty() &&
                CounterVoice.mayAct(turns.get(turns.size() - 1).text());
        if (billPending()) {
            text = counterReview.details(language) + " " + language.text("billSaveManually");
        } else if (oneCommand && counterReview != null) {
            text = commit(counterReview, language);
            counterReview = null;
        } else if (oneCommand && review != null && review.kind() == ShopStore.Kind.DEMAND) {
            text = commitLegacy(review, language);
            review = null;
        } else if (spoken && (counterReview != null || review != null)) {
            text += " " + language.text("saySave");
        }
        showReply(text, spoken, language, source);
    }

    private void showReply(String text, boolean spoken, Language language, String source) {
        turns.add(new ShopAgent.Turn(false, text));
        while (turns.size() > 24) turns.remove(0);
        persistHistory();
        if (attached && (review != null || counterReview != null) && ValueAnimator.areAnimatorsEnabled()) {
            content.setAlpha(.72f);
            content.animate().alpha(1f).setDuration(150).start();
        }
        rebuild(true);
        Log.i("KadaiLatency", source + " useful response ms=" + (SystemClock.elapsedRealtime() - started));
        replyAloud(text, spoken, language);
    }

    private boolean heardClearly() { return confidence < 0 || confidence >= .60f; }

    private String commit(CounterCommand action, Language language) {
        if (action.kind() == CounterCommand.Kind.BILL) return language.text("billNeedsManualSave");
        ShopStore.CounterResult result = app.shop.apply(action);
        if (result.change().status() != ShopStore.Status.SAVED) {
            return language.text(switch (result.change().status()) {
                case DUPLICATE -> "saved";
                case FAILED -> "storeError";
                case STALE -> action.kind() == CounterCommand.Kind.PRODUCT ? "productExists" :
                        action.kind() == CounterCommand.Kind.CREDIT_PAYMENT ? "creditTooMuch" : "redo";
                default -> "invalid";
            });
        }
        undo = result.change().undo();
        if (action.kind() == CounterCommand.Kind.PRODUCT || action.kind() == CounterCommand.Kind.STOCK) {
            ShopStore.Product product = app.shop.named(action.name());
            if (product != null) agent.focus(product.id());
        }
        return language.text("counterSaved", action.details(language));
    }

    private String commitLegacy(ShopStore.Draft action, Language language) {
        if (action.kind() == ShopStore.Kind.SALE) return language.text("billNeedsManualSave");
        ShopStore.Change result = app.shop.apply(action);
        return switch (result.status()) {
            case SAVED -> {
                undo = result.undo();
                yield switch (action.kind()) {
                    case ORDER -> language.text("orderSaved");
                    case PRICE -> language.text("counterSaved", language.text("currentPrice",
                            action.product().label(language), ShopStore.money(action.price())));
                    default -> language.text("counterSaved", ShopAgent.draft(language, action).text());
                };
            }
            case DUPLICATE -> language.text("saved");
            case STALE -> language.text("redo");
            case INVALID -> language.text("invalid");
            case FAILED -> language.text("storeError");
        };
    }

    private boolean handleControl(String message, boolean spoken) {
        String control = CounterVoice.control(message);
        if (control.isEmpty()) return false;
        Language language = spokenLanguage(message);
        if (spoken && !heardClearly() && (control.equals("undo") || control.equals("save"))) {
            status = t("micIssue");
            rebuild(true);
            replyAloud(status, true, language);
            return true;
        }
        if (composer != null) composer.setText("");
        if (waiting) cancel();
        app.hideKeyboard();
        if (control.equals("stop")) {
            stopRush();
            app.stopSpeech();
            status = t("rushPaused");
            rebuild(true);
            return true;
        }
        switch (control) {
            case "save_bill" -> status = language.text("billNeedsManualSave");
            case "save" -> {
                if (billPending()) {
                    status = language.text("billNeedsManualSave");
                    break;
                }
                if (counterReview != null) status = commit(counterReview, language);
                else if (review != null) status = commitLegacy(review, language);
                else status = t("nothingToSave");
                counterReview = null;
                review = null;
            }
            case "cancel" -> {
                counterReview = null;
                review = null;
                cancel();
                status = t("cancelled");
            }
            case "undo" -> {
                review = null;
                counterReview = null;
                if (undo == null) status = t("nothingToUndo");
                else undo();
            }
        }
        persistHistory();
        rebuild(true);
        replyAloud(status, spoken, language);
        return true;
    }

    private void replyAloud(String text, boolean spoken, Language language) {
        if (!attached) return;
        if (rush) app.speak(text, language, () -> {
            if (rush && attached) {
                main.removeCallbacks(nextListen);
                main.postDelayed(nextListen, 260);
            }
        });
        else if (spoken && app.prefs.getBoolean("spoken_auto", true)) app.speak(text, language);
    }

    private void fail(String text, String message, boolean spoken, boolean canRetry) {
        stopRequest();
        failure = text;
        retryAllowed = canRetry;
        retryMessage = message;
        retrySpoken = spoken;
        rebuild(true);
        if (rush) replyAloud(text, spoken, app.language);
    }

    private void toBottom() {
        ScrollView target = scroll;
        LinearLayout list = content;
        if (target != null && list != null) target.post(() -> target.scrollTo(0, list.getHeight()));
    }

    private void stopTimeout() {
        if (voiceTimeout != null) main.removeCallbacks(voiceTimeout);
        voiceTimeout = null;
    }

    private void stopRequest() {
        sequence++;
        if (deadline != null) main.removeCallbacks(deadline);
        deadline = null;
        if (session != null) {
            AiCall.Session old = session;
            work.execute(old::cancel);
        }
        session = null;
        waiting = false;
        partial = "";
    }

    void cancel() {
        boolean wasWaiting = waiting;
        stopRequest();
        if (wasWaiting && !turns.isEmpty() && turns.get(turns.size() - 1).user()) turns.remove(turns.size() - 1);
        rebuild(false);
    }

    void providerChanged() {
        failure = retryMessage = "";
        retryAllowed = false;
        cancel();
    }

    private void releaseMic() {
        if (voiceSubmit != null) main.removeCallbacks(voiceSubmit);
        voiceSubmit = null;
        stopTimeout();
        speech.dispose();
        listening = finishing = false;
    }

    private void captureComposer() {
        if (composer != null) composed = MainActivity.value(composer);
    }

    void leave() {
        if (!attached) return;
        captureComposer();
        if (rush) app.stopSpeech();
        stopRush();
        attached = false;
        composer = null;
        orb = null;
        heard = null;
        streamed = null;
        content = null;
        scroll = null;
    }

    void relanguage() { captureComposer(); stopRush(); app.stopSpeech(); speechFailure = null; }

    void reset() {
        leave();
        cancel();
        agent = new ShopAgent();
        turns.clear();
        composed = status = liveVoice = failure = retryMessage = "";
        speechFailure = null;
        review = null;
        counterReview = null;
        undo = null;
        historyKey = "";
    }

    boolean back() {
        if (listening || finishing || rush) { stopRush(); app.stopSpeech(); rebuild(false); return true; }
        if (review != null) { review = null; rebuild(false); return true; }
        if (counterReview != null) { counterReview = null; rebuild(false); return true; }
        if (waiting) { cancel(); return true; }
        return false;
    }

    void save(Bundle bundle) {
        captureComposer();
        bundle.putString("composer", composed);
        ArrayList<String> items = new ArrayList<>();
        for (ShopAgent.Turn turn : turns) items.add((turn.user() ? "U" : "A") + turn.text());
        bundle.putStringArrayList("turns", items);
    }

    void restore(Bundle bundle) {
        composed = bundle.getString("composer", "");
        ArrayList<String> items = bundle.getStringArrayList("turns");
        if (items != null) turns.clear();
        if (items != null) for (String turn : items) {
            if (!turn.isEmpty()) turns.add(new ShopAgent.Turn(turn.charAt(0) == 'U', turn.substring(1)));
        }
        if (!turns.isEmpty() && turns.get(turns.size() - 1).user()) {
            composed = turns.remove(turns.size() - 1).text();
        }
    }

    void openHistory(String key) {
        if (historyKey.equals(key)) return;
        historyKey = key;
        turns.clear();
        agent.focus(app.prefs.getString(key + "_topic", ""));
        try {
            JSONArray data = new JSONArray(app.prefs.getString(key, "[]"));
            for (int i = Math.max(0, data.length() - 24); i < data.length(); i++) {
                String item = data.optString(i);
                if (!item.isEmpty()) turns.add(new ShopAgent.Turn(item.charAt(0) == 'U', item.substring(1)));
            }
        } catch (JSONException ignored) { }
    }

    private void persistHistory() {
        if (historyKey.isEmpty()) return;
        JSONArray list = new JSONArray();
        int count = turns.size();
        if (count > 0 && turns.get(count - 1).user()) count--;
        for (int i = Math.max(0, count - 24); i < count; i++) {
            ShopAgent.Turn turn = turns.get(i);
            list.put((turn.user() ? "U" : "A") + turn.text());
        }
        app.prefs.edit().putString(historyKey, list.toString())
                .putString(historyKey + "_topic", agent.focus()).apply();
    }

    void clearHistory() {
        cancel();
        turns.clear();
        agent.focus("");
        review = null;
        counterReview = null;
        if (!historyKey.isEmpty()) app.prefs.edit().remove(historyKey).remove(historyKey + "_topic").apply();
    }

    void destroy() {
        reset();
        work.shutdownNow();
        main.removeCallbacksAndMessages(null);
    }
}
