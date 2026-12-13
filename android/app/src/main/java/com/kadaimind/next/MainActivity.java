package com.kadaimind.next;

import static com.kadaimind.next.Design.*;

import android.Manifest;
import android.animation.ValueAnimator;
import android.app.Activity;
import android.app.AlertDialog;
import android.app.KeyguardManager;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.speech.RecognizerIntent;
import android.text.InputFilter;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.WindowInsets;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

public final class MainActivity extends Activity {
    private static final int MIC = 20, UNLOCK = 21, DICTATION = 22;
    Design ui;
    Language language;
    SharedPreferences prefs;
    AiSettings ai;
    private AssistantVoice voice;
    private BillingUi billing;
    private WelcomeTour tour;
    private RetailDashboard retail;
    ShopStore shop;
    TalkScreen talk;
    private boolean demo;
    private String page = "welcome";
    private LinearLayout root;
    private View bottomNavigation;
    private String shopName;
    private String owner;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        prefs = getSharedPreferences("kadaimind", MODE_PRIVATE);
        ui = new Design(this);
        language = Language.from(prefs.getString("language", Language.EN.tag));
        ai = new AiSettings(this);
        voice = new AssistantVoice(this);
        talk = new TalkScreen(this);
        billing = new BillingUi(this);
        tour = new WelcomeTour(this);
        retail = new RetailDashboard(this);
        if (Build.VERSION.SDK_INT >= 30) getWindow().setDecorFitsSystemWindows(false);
        if (state != null) {
            tour.restore(state.getInt("welcome_step", 0));
            if (state.getBoolean("inside")) {
                demo = state.getBoolean("demo");
                restoreShop();
                billing.restore(state);
                page = state.getString("page", "today");
                talk.restore(state);
            } else if (state.getString("page", "").equals("setup")) page = "setup";
        }
        render();
    }

    @Override protected void onSaveInstanceState(Bundle state) {
        super.onSaveInstanceState(state);
        state.putBoolean("inside", shop != null);
        state.putBoolean("demo", demo);
        state.putString("page", page);
        state.putInt("welcome_step", tour.position());
        talk.save(state);
        billing.save(state);
    }

    String t(String label, Object... args) { return language.text(label, args); }

    private void restoreShop() {
        shop = new ShopStore(prefs, demo);
        billing.reset();
        shopName = demo ? t("demoName") : prefs.getString("shop_name", "");
        owner = demo ? t("meena") : prefs.getString("owner", "");
        talk.openHistory(demo ? "demo_chat" : "shop_chat");
    }

    void go(String next) {
        hideKeyboard();
        if (page.equals("talk") && !next.equals("talk")) talk.leave();
        boolean changed = !page.equals(next);
        page = next;
        render();
        if (changed && ValueAnimator.areAnimatorsEnabled()) {
            root.setAlpha(.88f);
            root.animate().alpha(1f).setDuration(130).start();
        }
    }

    void talkWith(String text) {
        go("talk");
        talk.send(text);
    }

    void preparePurchase(ShopStore.Product product, int units) {
        go("talk");
        talk.offerPurchase(product, units);
    }

    void openBillDraft(CounterCommand bill) {
        billing.load(bill);
        go("billing");
    }

    String currentBillSummary(Language language) { return billing.describeDraft(language); }

    private void enter(boolean demoShop) {
        talk.reset();
        demo = demoShop;
        restoreShop();
        go("today");
    }

    private void render() {
        root = ui.column();
        bottomNavigation = null;
        root.setBackgroundColor(IVORY);
        if (Build.VERSION.SDK_INT >= 30) {
            root.setOnApplyWindowInsetsListener((view, insets) -> {
                var bars = insets.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
                var keyboard = insets.getInsets(WindowInsets.Type.ime());
                view.setPadding(bars.left, bars.top, bars.right, Math.max(bars.bottom, keyboard.bottom));
                if (bottomNavigation != null) {
                    boolean show = !page.equals("talk") || keyboard.bottom <= bars.bottom;
                    bottomNavigation.setVisibility(show ? View.VISIBLE : View.GONE);
                }
                return insets;
            });
        }
        setContentView(root);
        if (page.equals("talk")) {
            talk.render(root);
        } else {
            LinearLayout content = ui.column();
            ui.pad(content, 20, 16, 20, 22);
            ScrollView scroll = new ScrollView(this);
            scroll.setFillViewport(false);
            scroll.setClipToPadding(false);
            int width = getResources().getConfiguration().screenWidthDp;
            ScrollView.LayoutParams contentSize = new ScrollView.LayoutParams(width > 680 ? ui.dp(640) : MATCH, WRAP);
            contentSize.gravity = Gravity.CENTER_HORIZONTAL;
            scroll.addView(content, contentSize);
            root.addView(scroll, new LinearLayout.LayoutParams(MATCH, 0, 1));
            switch (page) {
                case "welcome" -> tour.render(content, this::startSetup, () -> enter(true), this::signIn);
                case "setup" -> setup(content);
                case "today" -> today(content);
                case "shop" -> myShop(content);
                case "stock", "sales", "credit", "suppliers", "missed" -> records(content);
                case "bills" -> billing.bills(content);
                case "billing" -> billing.editor(content);
                case "insights" -> retail.insights(content);
                case "expiry" -> retail.batches(content);
                case "language" -> voiceSettings(content);
                case "settings" -> settings(content);
                default -> throw new IllegalStateException(page);
            }
        }
        if (shop != null) navigation();
    }

    private void startSetup() {
        if (prefs.contains("shop_name") && shop == null) {
            signIn();
            return;
        }
        go("setup");
    }

    private void setup(LinearLayout body) {
        subheading(body, t("setup"), () -> go(shop == null ? "welcome" : "settings"));
        ui.fill(body, ui.text(t("localprofile"), 16, MUTED, 450));
        ui.gap(body, 20);
        EditText name = field(body, t("name"), prefs.getString("shop_name", ""), InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_WORDS);
        EditText person = field(body, t("owner"), prefs.getString("owner", ""), InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_WORDS);
        EditText mobile = field(body, t("mobile"), prefs.getString("mobile", ""), InputType.TYPE_CLASS_PHONE);
        ui.gap(body, 8);
        ui.fill(body, ui.button(t("save"), FOREST, WHITE, 0, () -> {
            String number = value(mobile).replaceAll("[ ()-]", "");
            if (value(name).trim().isEmpty() || value(person).trim().isEmpty()) { person.setError(t("fillname")); return; }
            if (!number.isEmpty() && !number.matches("\\+?[0-9]{7,15}")) { mobile.setError(t("badphone")); return; }
            if (!prefs.edit().putString("shop_name", value(name)).putString("owner", value(person))
                    .putString("mobile", number).commit()) { toast(t("storeError")); return; }
            if (shop == null) enter(false);
            else { restoreShop(); go("shop"); }
        }));
    }

    @SuppressWarnings("deprecation")
    private void signIn() {
        if (!prefs.contains("shop_name")) {
            new AlertDialog.Builder(this).setTitle(t("signin")).setMessage(t("localprofile"))
                    .setPositiveButton(t("setup"), (dialog, which) -> go("setup"))
                    .setNegativeButton(t("cancel"), null).show();
            return;
        }
        KeyguardManager manager = getSystemService(KeyguardManager.class);
        if (manager != null && manager.isDeviceSecure()) {
            Intent intent = manager.createConfirmDeviceCredentialIntent(t("open"), prefs.getString("shop_name", ""));
            if (intent != null) { startActivityForResult(intent, UNLOCK); return; }
        }
        enter(false);
    }

    @Override protected void onActivityResult(int request, int response, Intent data) {
        super.onActivityResult(request, response, data);
        if (request == UNLOCK && response == RESULT_OK) enter(false);
        if (request == DICTATION && response == RESULT_OK && data != null && page.equals("talk")) {
            var words = data.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS);
            if (words != null && !words.isEmpty()) talk.dictated(words.get(0));
        }
    }

    private void today(LinearLayout body) {
        LinearLayout header = ui.row();
        icon(header, 35);
        ui.space(header, 9);
        ui.stretch(header, ui.text("KadaiMind AI", 20, INK, 800));
        header.addView(ui.pill(language.label + "  ▾", this::languageDialog));
        ui.fill(body, header);
        ui.gap(body, 23);
        ui.fill(body, ui.text(shopName, 14, MUTED, 600));
        ui.gap(body, 4);
        heading(body, t("welcome", owner), 34);
        ui.gap(body, 18);

        LinearLayout hero = ui.column();
        hero.setBackground(ui.counterSurface());
        ui.pad(hero, 19, 21, 19, 18);
        ui.fill(hero, ui.text(t("newBill"), 29, WHITE, 780));
        ui.gap(hero, 7);
        ui.fill(hero, ui.text(t("todayBillingHint"), 15, MINT, 500));
        ui.gap(hero, 15);
        ui.fill(hero, ui.button(t("todayOpenBilling"), IVORY, FOREST, 0, () -> go("billing")));
        ui.fill(body, hero);
        ui.gap(body, 8);
        LinearLayout shortcuts = ui.row();
        ui.stretch(shortcuts, ui.button(t("bills"), PAPER, FOREST, LINE, () -> go("bills")));
        ui.space(shortcuts, 8);
        ui.stretch(shortcuts, ui.button(t("talkTitleShort"), PAPER, FOREST, LINE, () -> go("talk")));
        ui.fill(body, shortcuts);
        ui.gap(body, 14);
        retail.today(body);
        ui.gap(body, 14);

        boolean compact = getResources().getConfiguration().screenWidthDp < 380 ||
                getResources().getConfiguration().fontScale >= 1.25f;
        LinearLayout tiles = compact ? ui.column() : ui.row();
        tile(tiles, "chart", ShopStore.money(shop.salesToday()), t("salesToday"), () -> go("sales"));
        if (compact) ui.gap(tiles, 7);
        else ui.space(tiles, 8);
        tile(tiles, "box", Long.toString(shop.lowStock()), t("low"), () -> go("stock"));
        if (compact) ui.gap(tiles, 7);
        else ui.space(tiles, 8);
        tile(tiles, "milk", Long.toString(shop.unfilled()), t("missed"), () -> go("missed"));
        ui.fill(body, tiles);
    }

    private void tile(LinearLayout parent, String icon, String value, String label, Runnable action) {
        if (parent.getOrientation() == LinearLayout.VERTICAL) {
            menuRow(parent, label + "  ·  " + value, icon, action);
            return;
        }
        LinearLayout child = ui.column();
        ui.pad(child, 11, 13, 9, 11);
        child.setMinimumHeight(ui.dp(132));
        ui.iconTo(child, icon, FOREST, 23);
        ui.gap(child, 8);
        ui.fill(child, ui.text(value, 22, INK, 800));
        ui.gap(child, 3);
        ui.fill(child, ui.text(label, 13, MUTED, 550));
        ui.action(child, MINT, 15, LINE, action);
        ui.stretch(parent, child);
    }

    private void myShop(LinearLayout body) {
        heading(body, t("shop"), 34);
        ui.gap(body, 17);
        LinearLayout account = ui.row();
        ui.pad(account, 16, 17, 16, 17);
        account.setBackground(ui.shape(MINT, 16, 0));
        icon(account, 53);
        ui.space(account, 14);
        LinearLayout labels = ui.column();
        ui.fill(labels, ui.text(shopName, 19, INK, 800));
        ui.gap(labels, 4);
        ui.fill(labels, ui.text(owner, 16, MUTED, 450));
        ui.stretch(account, labels);
        ui.fill(body, account);
        ui.gap(body, 13);
        menu(body, new String[]{"bills", "stock", "sales", "credit"}, new String[]{"chart", "box", "chart", "people"});
        ui.gap(body, 12);
        menu(body, new String[]{"insights", "expiry"}, new String[]{"chart", "today"});
        ui.gap(body, 12);
        menu(body, new String[]{"suppliers", "language", "settings"}, new String[]{"truck", "mic", "settings"});
    }

    private void menu(LinearLayout body, String[] pages, String[] icons) {
        LinearLayout group = ui.column();
        group.setBackground(ui.shape(PAPER, 15, LINE));
        group.setClipToOutline(true);
        for (int i = 0; i < pages.length; i++) {
            String entry = pages[i];
            if (i > 0) divider(group);
            menuRow(group, t(entry), icons[i], () -> go(entry));
        }
        ui.fill(body, group);
    }

    void menuRow(LinearLayout parent, String label, String icon, Runnable action) {
        LinearLayout item = ui.row();
        ui.pad(item, 13, 11, 12, 11);
        item.setMinimumHeight(ui.dp(54));
        ui.iconTo(item, icon, FOREST, 23);
        ui.space(item, 12);
        ui.stretch(item, ui.text(label, 16, INK, 700));
        ui.iconTo(item, "arrow", FOREST, 18);
        ui.action(item, PAPER, 11, 0, action);
        ui.fill(parent, item);
    }

    private void records(LinearLayout body) {
        subheading(body, t(page), () -> go(page.equals("missed") ? "today" : "shop"));
        if (page.equals("stock")) {
            ui.fill(body, ui.button(t("addProduct"), FOREST, WHITE, 0, () -> productForm(null)));
            ui.gap(body, 8);
            ui.fill(body, ui.button(t("insImport"), PAPER, FOREST, LINE, retail::bulkProducts));
            ui.gap(body, 8);
            ui.fill(body, ui.button(t("expiry"), PAPER, FOREST, LINE, () -> go("expiry")));
            ui.gap(body, 12);
            if (shop.products().isEmpty()) ui.fill(body, ui.text(t("empty"), 16, MUTED, 450));
            for (ShopStore.Product product : shop.products()) {
                menuRow(body, product.label(language) + "  ·  " + t("stockUnit", shop.saleable(product)) +
                        "  ·  " + ShopStore.money(product.price()), "box", () -> productForm(product));
                ui.gap(body, 6);
            }
            return;
        }
        if (page.equals("credit") || page.equals("suppliers")) {
            boolean supplier = page.equals("suppliers");
            ui.fill(body, ui.button(t(supplier ? "addSupplier" : "addCredit"), FOREST, WHITE, 0, () -> entryForm(supplier)));
            ui.gap(body, 12);
            if (supplier) for (String name : shop.suppliers()) recordRow(body, "truck", name, "");
        }
        String kind = switch (page) {
            case "sales" -> "SALE";
            case "credit" -> "CREDIT";
            case "suppliers" -> "ORDER";
            default -> "DEMAND";
        };
        if (kind.equals("DEMAND")) {
            ui.fill(body, ui.button(t("insLogDemand"), FOREST, WHITE, 0, this::logDemand));
            ui.gap(body, 9);
        }
        boolean empty = !page.equals("suppliers") || shop.suppliers().isEmpty();
        for (ShopStore.Entry entry : shop.entries()) {
            if (!entry.kind().equals(kind)) continue;
            empty = false;
            String display = switch (kind) {
                case "DEMAND" -> t("unfilled") + "  " + entry.units();
                case "ORDER" -> t("qty") + "  " + entry.units() + (entry.note().trim().isEmpty() ? "" : "  ·  " + entry.note());
                case "CREDIT" -> entry.amount() < 0 ? t("creditReceived", ShopStore.money(-entry.amount())) : ShopStore.money(entry.amount());
                default -> ShopStore.money(entry.amount());
            };
            ShopStore.Product product = shop.named(entry.label());
            recordRow(body, kind.equals("ORDER") ? "truck" : "chart",
                    product == null || kind.equals("CREDIT") ? entry.label() : product.label(language), display);
        }
        if (empty) ui.fill(body, ui.text(t("empty"), 16, MUTED, 450));
    }

    private void logDemand() {
        LinearLayout body = dialogBody();
        EditText name = field(body, t("product"), "", InputType.TYPE_CLASS_TEXT);
        EditText quantity = field(body, t("unfilled"), "", InputType.TYPE_CLASS_NUMBER);
        form(t("insLogDemand"), body, () -> {
            var change = shop.apply(CounterCommand.demand(value(name), ShopStore.units(value(quantity)))).change();
            if (change.status() != ShopStore.Status.SAVED) return false;
            talk.keepUndo(change.undo());
            render();
            return true;
        });
    }
    private void recordRow(LinearLayout body, String glyph, String title, String value) {
        LinearLayout item = ui.row();
        ui.pad(item, 13, 13, 13, 13);
        item.setBackground(ui.shape(PAPER, 13, LINE));
        ui.iconTo(item, glyph, FOREST, 22);
        ui.space(item, 10);
        ui.stretch(item, ui.text(title, 16, INK, 700));
        if (!value.isEmpty()) item.addView(ui.text(value, 14, FOREST, 600));
        ui.fill(body, item);
        ui.gap(body, 8);
    }

    private void productForm(ShopStore.Product product) {
        LinearLayout body = dialogBody();
        EditText name = field(body, t("product"), product == null ? "" : product.label(language), InputType.TYPE_CLASS_TEXT);
        if (product != null && !product.name().equals(product.label(language))) name.setEnabled(false);
        EditText qty = field(body, t("qty"), product == null ? "" : Integer.toString(product.units()), InputType.TYPE_CLASS_NUMBER);
        EditText price = field(body, t("price"), product == null ? "" : ShopStore.number(product.price()), decimal());
        EditText cost = field(body, t("insUnitCost"), product == null || product.cost() == 0 ? "" : ShopStore.number(product.cost()), decimal());
        EditText reorder = field(body, t("insReorderPoint"), product == null ? "5" : Integer.toString(product.reorder()), InputType.TYPE_CLASS_NUMBER);
        EditText alias = field(body, t("insAlias"), product == null ? "" : product.alias(), InputType.TYPE_CLASS_TEXT);
        form(t(product == null ? "addProduct" : "edit"), body, () -> {
            boolean saved = shop.saveProduct(product, name.isEnabled() ? value(name) : product.name(),
                    ShopStore.units(value(qty)), ShopStore.paise(value(price)),
                    value(cost).isEmpty() ? 0 : ShopStore.paise(value(cost)), ShopStore.units(value(reorder)), value(alias));
            if (saved) render();
            return saved;
        });
    }

    private void entryForm(boolean supplier) {
        LinearLayout body = dialogBody();
        EditText name = field(body, t(supplier ? "supplierName" : "customer"), "", InputType.TYPE_CLASS_TEXT);
        EditText amount = supplier ? null : field(body, t("amount"), "", decimal());
        form(t(supplier ? "addSupplier" : "addCredit"), body, () -> {
            boolean saved = supplier ? shop.addSupplier(value(name)) : shop.addCredit(value(name), ShopStore.paise(value(amount)));
            if (saved) render();
            return saved;
        });
    }

    private void voiceSettings(LinearLayout body) {
        subheading(body, t("language"), () -> go("shop"));
        ui.fill(body, ui.button(language.label + "  ▾", MINT, FOREST, 0, this::languageDialog));
        ui.gap(body, 15);
        LinearLayout voiceCard = ui.column();
        voiceCard.setBackground(ui.shape(PAPER, 19, LINE));
        ui.pad(voiceCard, 14, 14, 14, 12);
        ui.fill(voiceCard, ui.text(t("customVoice"), 20, INK, 780));
        ui.gap(voiceCard, 7);
        ui.fill(voiceCard, ui.text(t(voice.state()), 14, FOREST, 650));
        ui.gap(voiceCard, 12);
        ui.fill(voiceCard, ui.button(t("voiceTamilPreview"), FOREST, WHITE, 0,
                () -> voice.speak(Language.TA.text("voiceTestText"), Language.TA, true)));
        ui.gap(voiceCard, 7);
        ui.fill(voiceCard, ui.button(t("voiceSample"), PAPER, FOREST, LINE, voice::sample));
        ui.gap(voiceCard, 7);
        if (voice.configured() && language != Language.TA) {
            ui.fill(voiceCard, ui.button(t("voiceTest"), PAPER, FOREST, LINE,
                    () -> voice.speak(t("voiceTestText"), language, true)));
            ui.gap(voiceCard, 7);
        }
        ui.fill(voiceCard, ui.button(t(voice.configured() ? "voiceChange" : "voiceConnect"), PAPER, FOREST, LINE,
                this::voiceDialog));
        if (voice.configured()) {
            ui.gap(voiceCard, 5);
            ui.fill(voiceCard, ui.button(t("voiceTamilId"), PAPER, FOREST, LINE, this::tamilVoiceDialog));
            ui.gap(voiceCard, 5);
            ui.fill(voiceCard, ui.button(t("voiceRemove"), PAPER, FOREST, 0, () -> {
                voice.disconnect();
                render();
            }));
        }
        ui.fill(body, voiceCard);
        ui.gap(body, 10);
        Switch playback = new Switch(this);
        playback.setText(t("repeat"));
        playback.setMinHeight(ui.dp(50));
        playback.setChecked(prefs.getBoolean("spoken_auto", true));
        playback.setOnCheckedChangeListener((button, checked) -> prefs.edit().putBoolean("spoken_auto", checked).apply());
        ui.fill(body, playback);
    }

    private void tamilVoiceDialog() {
        LinearLayout body = dialogBody();
        ui.fill(body, ui.text(t("voiceTamilHelp"), 14, MUTED, 450));
        ui.gap(body, 12);
        EditText id = field(body, t("voiceId"), voice.tamilVoiceId(),
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        form(t("voiceTamilId"), body, () -> {
            if (!voice.saveTamilVoice(value(id))) return false;
            render();
            return true;
        });
    }

    private void voiceDialog() {
        LinearLayout body = dialogBody();
        ui.fill(body, ui.text(t("voiceHelp"), 14, MUTED, 450));
        ui.gap(body, 12);
        EditText id = field(body, t("voiceId"), voice.voiceId(), InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        EditText key = field(body, t("voiceKey"), "", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        key.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);
        key.setFilters(new InputFilter[]{new InputFilter.LengthFilter(512)});
        form(t("voiceConnect"), body, () -> {
            if (!voice.save(value(id), value(key))) return false;
            render();
            return true;
        });
    }

    private void settings(LinearLayout body) {
        subheading(body, t("settings"), () -> go("shop"));
        ai.addCards(body);
        ui.gap(body, 16);
        ui.fill(body, ui.button(t("clearChat"), PAPER, FOREST, LINE, () -> new AlertDialog.Builder(this)
                .setTitle(t("clearChat")).setMessage(t("clearChatExplain")).setNegativeButton(t("cancel"), null)
                .setPositiveButton(t("clearChat"), (dialog, button) -> { talk.clearHistory(); toast(t("chatCleared")); }).show()));
        ui.gap(body, 7);
        if (!demo) ui.fill(body, ui.button(t("edit"), PAPER, FOREST, LINE, () -> go("setup")));
        ui.gap(body, 7);
        ui.fill(body, ui.button(t("signout"), IVORY, FOREST, 0, () -> {
            talk.reset();
            shop = null;
            go("welcome");
        }));
    }

    void refreshSettings(String screen) { if (page.equals(screen) && !isFinishing()) render(); }

    void languageDialog() {
        Language[] all = Language.values();
        CharSequence[] labels = java.util.Arrays.stream(all).map(l -> l.label).toArray(CharSequence[]::new);
        new AlertDialog.Builder(this).setTitle(t("language")).setSingleChoiceItems(labels, language.ordinal(), (dialog, which) -> {
            dialog.dismiss();
            if (language == all[which]) return;
            talk.relanguage();
            language = all[which];
            prefs.edit().putString("language", language.tag).apply();
            if (demo) { shopName = t("demoName"); owner = t("meena"); }
            render();
        }).setNegativeButton(t("cancel"), null).show();
    }

    private void navigation() {
        LinearLayout nav = ui.row();
        bottomNavigation = nav;
        nav.setBackground(ui.shape(PAPER, 0, LINE));
        ui.pad(nav, 13, 5, 13, 4);
        String active = switch (page) {
            case "today", "missed", "insights" -> "today";
            case "talk" -> "talk";
            default -> "shop";
        };
        for (String item : new String[]{"today", "talk", "shop"}) {
            LinearLayout tab = ui.column();
            tab.setGravity(Gravity.CENTER);
            tab.setMinimumHeight(ui.dp(52));
            ui.iconTo(tab, item, FOREST, 22);
            ui.gap(tab, 3);
            TextView label = ui.text(t(item), 12, INK, active.equals(item) ? 750 : 550);
            label.setGravity(Gravity.CENTER);
            tab.addView(label);
            tab.setContentDescription(t(item));
            label.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            ui.action(tab, active.equals(item) ? MINT : PAPER, 17, 0, () -> go(item));
            tab.setSelected(active.equals(item));
            ui.stretch(nav, tab);
            if (!item.equals("shop")) ui.space(nav, 6);
        }
        ui.fill(root, nav);
    }

    void icon(LinearLayout layout, int size) {
        ImageView icon = new ImageView(this);
        icon.setImageResource(R.drawable.ic_launcher);
        layout.addView(icon, new LinearLayout.LayoutParams(ui.dp(size), ui.dp(size)));
    }

    void heading(LinearLayout body, String text, int size) {
        TextView view = ui.text(text, size, INK, 800);
        if (Build.VERSION.SDK_INT >= 28) view.setAccessibilityHeading(true);
        ui.fill(body, view);
    }

    void subheading(LinearLayout body, String title, Runnable back) {
        LinearLayout header = ui.row();
        LinearLayout action = ui.row();
        action.setGravity(Gravity.CENTER);
        ui.iconTo(action, "back", FOREST, 23);
        action.setContentDescription(t("back"));
        ui.action(action, MINT, 18, 0, back);
        header.addView(action, new LinearLayout.LayoutParams(ui.dp(44), ui.dp(44)));
        ui.space(header, 12);
        ui.stretch(header, ui.text(title, 28, INK, 800));
        ui.fill(body, header);
        ui.gap(body, 17);
    }

    void divider(LinearLayout parent) {
        View line = new View(this);
        line.setBackgroundColor(LINE);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(MATCH, ui.dp(1));
        params.setMargins(ui.dp(11), 0, ui.dp(11), 0);
        parent.addView(line, params);
    }

    EditText field(LinearLayout parent, String label, String value, int inputType) {
        TextView caption = ui.text(label, 14, INK, 650);
        EditText field = new EditText(this);
        field.setId(View.generateViewId());
        caption.setLabelFor(field.getId());
        ui.fill(parent, caption);
        ui.gap(parent, 5);
        field.setTextColor(INK);
        field.setBackground(ui.shape(PAPER, 13, LINE));
        ui.pad(field, 13, 8, 13, 8);
        field.setMinHeight(ui.dp(49));
        field.setInputType(inputType);
        field.setSingleLine();
        field.setText(value);
        field.setFilters(new InputFilter[]{new InputFilter.LengthFilter(80)});
        ui.fill(parent, field);
        ui.gap(parent, 11);
        return field;
    }

    LinearLayout dialogBody() {
        LinearLayout dialog = ui.column();
        ui.pad(dialog, 20, 12, 20, 4);
        return dialog;
    }

    void form(String title, LinearLayout body, java.util.function.BooleanSupplier save) {
        form(title, body, t("save"), save);
    }

    void form(String title, LinearLayout body, String confirm, java.util.function.BooleanSupplier save) {
        ScrollView scroll = new ScrollView(this);
        scroll.addView(body);
        AlertDialog dialog = new AlertDialog.Builder(this).setTitle(title).setView(scroll)
                .setNegativeButton(t("cancel"), null).setPositiveButton(confirm, null).create();
        dialog.setOnShowListener(ignored -> dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            if (save.getAsBoolean()) dialog.dismiss();
            else toast(t("invalid"));
        }));
        dialog.show();
    }

    static String value(EditText input) { return input.getText().toString().trim(); }
    static int decimal() { return InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL; }

    void hideKeyboard() {
        View focus = getCurrentFocus();
        if (focus == null) return;
        InputMethodManager input = getSystemService(InputMethodManager.class);
        if (input != null) input.hideSoftInputFromWindow(focus.getWindowToken(), 0);
        focus.clearFocus();
    }

    void toast(String message) { Toast.makeText(this, message, Toast.LENGTH_SHORT).show(); }

    void openVoice() { go("talk"); talk.microphone(); }

    void speak(String text, Language spoken) { voice.speak(text, spoken, false); }
    void speak(String text, Language spoken, Runnable onDone) { voice.speak(text, spoken, false, onDone); }

    void stopSpeech() { voice.stop(); }
    boolean micGranted() { return checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED; }
    void askMic() { requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, MIC); }

    void micSettings() {
        startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", getPackageName(), null)));
    }

    boolean hasAndroidDictation() {
        return SpeechInput.request(language).resolveActivity(getPackageManager()) != null;
    }

    void androidDictation() {
        try {
            startActivityForResult(SpeechInput.request(language), DICTATION);
        } catch (ActivityNotFoundException | SecurityException error) {
            toast(t("micService"));
        }
    }

    @Override public void onRequestPermissionsResult(int request, String[] permissions, int[] grants) {
        super.onRequestPermissionsResult(request, permissions, grants);
        if (request != MIC || !page.equals("talk")) return;
        if (micGranted()) talk.microphone();
        else talk.permissionDenied();
    }

    @Override protected void onStop() {
        super.onStop();
        talk.leave();
        stopSpeech();
    }

    @Override protected void onStart() {
        super.onStart();
        if (page.equals("talk") && !talk.attached()) render();
    }

    @Override protected void onDestroy() {
        talk.destroy();
        ai.close();
        voice.close();
        super.onDestroy();
    }

    @Override public void onBackPressed() {
        if (page.equals("welcome")) {
            if (!tour.back()) super.onBackPressed();
        }
        else if (shop == null) go("welcome");
        else if (page.equals("talk")) {
            if (!talk.back()) go("today");
        } else if (page.equals("today") || page.equals("shop")) {
            shop = null;
            talk.reset();
            go("welcome");
        } else if (page.equals("billing")) go("bills");
        else if (page.equals("insights")) go("today");
        else if (page.equals("expiry")) go("stock");
        else go("shop");
    }
}
