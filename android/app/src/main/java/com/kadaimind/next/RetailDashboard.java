package com.kadaimind.next;

import static com.kadaimind.next.Design.*;
import static com.kadaimind.next.ShopStore.money;

import android.app.AlertDialog;
import android.text.InputType;
import android.text.InputFilter;
import android.widget.ArrayAdapter;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Spinner;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;

final class RetailDashboard {
    private final MainActivity app;
    private final Design ui;

    RetailDashboard(MainActivity app) {
        this.app = app;
        ui = app.ui;
    }

    private String t(String key, Object... values) { return app.t(key, values); }
    private String label(ShopStore.Product product) { return product.label(app.language); }

    void today(LinearLayout body) {
        RetailInsights report = new RetailInsights(app.shop);
        LinearLayout card = card(MINT, 0);
        title(card, "today", t("insBriefing"));
        paragraph(card, t("insPriority", report.lowStock().size(), report.expiry.size()));
        ui.gap(card, 9);
        ui.fill(card, ui.button(t("insights"), PAPER, FOREST, 0, () -> app.go("insights")));
        ui.fill(body, card);
    }

    void insights(LinearLayout body) {
        RetailInsights report = new RetailInsights(app.shop);
        app.subheading(body, t("insights"), () -> app.go("today"));
        LinearLayout brief = card(MINT, 0);
        title(brief, "today", t("insBriefing"));
        paragraph(brief, report.answer(new RetailInsights.Query("briefing", 0, ""), app.language, ""));
        ui.gap(brief, 9);
        ui.fill(brief, ui.button(t("insAskKadai"), PAPER, FOREST, 0, () -> app.talkWith(t("insBriefPrompt"))));
        insert(body, brief);

        LinearLayout decisions = card(PAPER, LINE);
        title(decisions, "box", t("insAttention"));
        paragraph(decisions, report.answer(new RetailInsights.Query("stock", 0, ""), app.language, ""));
        ui.gap(decisions, 8);
        ui.fill(decisions, ui.button(t("expiry"), IVORY, FOREST, LINE, () -> app.go("expiry")));
        ui.gap(decisions, 7);
        ui.fill(decisions, ui.button(t("insPurchase"), FOREST, WHITE, 0, () -> budget(report)));
        insert(body, decisions);

        LinearLayout demand = card(PAPER, LINE);
        title(demand, "chart", t("insDemand"));
        paragraph(demand, report.answer(new RetailInsights.Query("demand", 0, ""), app.language, ""));
        if (report.unfilled > report.missingMarginUnits)
            paragraph(demand, t("insMargin", money(report.estimatedMargin)));
        if (report.missingMarginUnits > 0)
            paragraph(demand, t("insMarginUnknown", report.missingMarginUnits));
        if (report.unpricedUnmet > 0) paragraph(demand, t("insUnpriced", report.unpricedUnmet));
        insert(body, demand);

        LinearLayout forecast = card(PAPER, LINE);
        title(forecast, "chart", t("insForecast"));
        paragraph(forecast, report.answer(new RetailInsights.Query("forecast", 0, ""), app.language, ""));
        ui.gap(forecast, 8);
        ui.fill(forecast, ui.button(t("insWhatIf"), IVORY, FOREST, LINE, () -> price(report)));
        insert(body, forecast);
    }

    void batches(LinearLayout body) {
        app.subheading(body, t("expiry"), () -> app.go("stock"));
        paragraph(body, t("insBatchExplain"));
        ui.gap(body, 8);
        ui.fill(body, ui.button(t("insTrackBatch"), FOREST, WHITE, 0, () -> track(null)));
        ui.gap(body, 12);
        var snapshot = app.shop.retailSnapshot();
        var today = LocalDate.now();
        if (snapshot.batches().isEmpty()) paragraph(body, t("insNoBatches"));
        for (var batch : snapshot.batches()) {
            ShopStore.Product product = app.shop.productById(batch.productId());
            if (product == null) continue;
            boolean expired = batch.expiry().isBefore(today);
            LinearLayout tile = card(batch.expiry().isAfter(today.plusDays(7)) ? PAPER : 0xfffff2d9, LINE);
            title(tile, "box", label(product) + " · " + batch.code());
            paragraph(tile, t("insBatchDetails", batch.units(), batch.expiry().toString()));
            if (expired) paragraph(tile, t("insExpired"));
            ui.gap(tile, 8);
            ui.fill(tile, ui.button(t("edit"), PAPER, FOREST, LINE, () -> track(batch)));
            ui.gap(tile, 6);
            ui.fill(tile, ui.button(t("insWaste"), PAPER, FOREST, LINE, () -> confirmWaste(batch)));
            insert(body, tile);
        }
    }

    private void track(ShopStore.Batch previous) {
        var products = app.shop.products();
        if (products.isEmpty()) { app.toast(t("billEmpty")); return; }
        LinearLayout body = app.dialogBody();
        Spinner selected = previous == null ? picker(body, products) : null;
        var code = app.field(body, t("insBatchCode"), previous == null ? "" : previous.code(), InputType.TYPE_CLASS_TEXT);
        var units = app.field(body, t("qty"), previous == null ? "" : Integer.toString(previous.units()), InputType.TYPE_CLASS_NUMBER);
        var date = app.field(body, t("insExpiryDate"),
                (previous == null ? LocalDate.now().plusDays(7) : previous.expiry()).toString(), InputType.TYPE_CLASS_TEXT);
        app.form(t(previous == null ? "insTrackBatch" : "edit"), body, () -> {
            String productId = previous == null ? products.get(selected.getSelectedItemPosition()).id() : previous.productId();
            if (!app.shop.saveBatch(previous, productId,
                    MainActivity.value(code), ShopStore.units(MainActivity.value(units)), MainActivity.value(date))) {
                units.setError(t("insBatchInvalid"));
                return false;
            }
            app.go("expiry");
            return true;
        });
    }

    private void confirmWaste(ShopStore.Batch batch) {
        new AlertDialog.Builder(app).setTitle(t("insWaste")).setMessage(t("insWasteConfirm", batch.units()))
                .setNegativeButton(t("cancel"), null).setPositiveButton(t("save"), (dialog, which) -> {
                    if (app.shop.recordWaste(batch)) app.go("expiry");
                    else app.toast(t("redo"));
                }).show();
    }

    void bulkProducts() {
        LinearLayout body = app.dialogBody();
        paragraph(body, t("insImportHelp"));
        EditText rows = new EditText(app);
        rows.setGravity(android.view.Gravity.TOP);
        rows.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        rows.setMinLines(5);
        rows.setFilters(new InputFilter[]{new InputFilter.LengthFilter(9000)});
        rows.setHint("Rice | 10 | 65 | 53");
        ui.fill(body, rows);
        app.form(t("insImport"), body, t("insPreview"), () -> previewProducts(rows));
    }

    private boolean previewProducts(EditText rows) {
        String[] input = MainActivity.value(rows).split("\\R");
        List<ShopStore.NewProduct> products = new ArrayList<>();
        var names = new HashSet<String>();
        List<String> preview = new ArrayList<>();
        for (int i = 0; i < input.length; i++) {
            if (input[i].trim().isEmpty()) continue;
            var fields = input[i].split("\\|", -1);
            if (fields.length < 3 || fields.length > 4 || products.size() == 50) {
                rows.setError(t("insImportInvalid", i + 1));
                return false;
            }
            var product = new ShopStore.NewProduct(fields[0].trim(), ShopStore.units(fields[1]), ShopStore.paise(fields[2]),
                    fields.length == 3 || fields[3].trim().isEmpty() ? 0 : ShopStore.paise(fields[3]));
            if (!ShopStore.importable(product) || !names.add(ShopStore.normalize(product.name())) ||
                    app.shop.named(product.name()) != null) {
                rows.setError(t("insImportInvalid", i + 1));
                return false;
            }
            products.add(product);
            preview.add(t("insOpportunity", product.name(), product.units(), money(product.price())));
        }
        if (products.isEmpty()) return false;
        new AlertDialog.Builder(app).setTitle(t("insImportCount", products.size())).setMessage(String.join("\n", preview))
                .setNegativeButton(t("cancel"), null).setPositiveButton(t("save"), (dialog, which) -> {
                    var result = app.shop.importProducts(products);
                    if (result.status() == ShopStore.Status.SAVED) {
                        app.talk.keepUndo(result.undo());
                        app.go("stock");
                    } else app.toast(t(result.status() == ShopStore.Status.STALE ? "productExists" : "storeError"));
                }).show();
        return true;
    }

    private void budget(RetailInsights report) {
        LinearLayout body = app.dialogBody();
        paragraph(body, t("insPurchaseExplain"));
        var field = app.field(body, t("insBudget"), "", MainActivity.decimal());
        app.form(t("insPurchase"), body, t("insPreview"), () -> {
            long amount = ShopStore.paise(MainActivity.value(field));
            if (amount <= 0 || amount > ShopStore.MAX_PAISE) return false;
            plan(report, amount);
            return true;
        });
    }

    private void plan(RetailInsights report, long budget) {
        var result = report.plan(budget);
        LinearLayout body = app.dialogBody();
        if (result.items().isEmpty()) paragraph(body, t("insNoBuy"));
        else paragraph(body, t("insBudgetResult", money(result.spent()), money(budget - result.spent())));
        if (result.missingCosts() > 0) paragraph(body, t("insMissingCost", result.missingCosts()));
        ScrollView scroll = new ScrollView(app);
        scroll.addView(body);
        AlertDialog dialog = new AlertDialog.Builder(app).setTitle(t("insPurchase"))
                .setView(scroll).setPositiveButton(t("close"), null).create();
        for (var buy : result.items()) {
            ui.gap(body, 8);
            String summary = t("insOpportunity", label(buy.item().product()), buy.units(), money(buy.cost()));
            ui.fill(body, ui.button(summary + "\n" + t("insOrderDraft"), PAPER, FOREST, LINE, () -> {
                dialog.dismiss();
                app.preparePurchase(buy.item().product(), buy.units());
            }));
        }
        dialog.show();
    }

    private void price(RetailInsights report) {
        List<ShopStore.Product> products = app.shop.products();
        if (products.isEmpty()) { app.toast(t("billEmpty")); return; }
        LinearLayout body = app.dialogBody();
        paragraph(body, t("insScenarioExplain"));
        Spinner selected = picker(body, products);
        var units = app.field(body, t("qty"), "1", InputType.TYPE_CLASS_NUMBER);
        var proposed = app.field(body, t("insScenarioPrice"), "", MainActivity.decimal());
        app.form(t("insWhatIf"), body, t("insPreview"), () -> {
            int quantity = ShopStore.units(MainActivity.value(units));
            long value = ShopStore.paise(MainActivity.value(proposed));
            if (quantity <= 0 || quantity > ShopStore.MAX_UNITS || value <= 0 || value > ShopStore.MAX_PAISE) return false;
            var item = report.item(products.get(selected.getSelectedItemPosition()).id());
            if (item == null) return false;
            String result = report.scenario(report.priceImpact(item, quantity, value), app.language);
            new AlertDialog.Builder(app).setTitle(t("insWhatIf")).setMessage(result)
                    .setPositiveButton(t("close"), null).show();
            return true;
        });
    }

    private Spinner picker(LinearLayout body, List<ShopStore.Product> products) {
        Spinner picker = new Spinner(app);
        var names = new ArrayAdapter<>(app, android.R.layout.simple_spinner_item,
                products.stream().map(this::label).collect(java.util.stream.Collectors.toList()));
        names.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        picker.setAdapter(names);
        picker.setMinimumHeight(ui.dp(48));
        picker.setContentDescription(t("product"));
        ui.fill(body, picker);
        ui.gap(body, 7);
        return picker;
    }

    private LinearLayout card(int fill, int stroke) {
        LinearLayout card = ui.column();
        card.setBackground(ui.shape(fill, 21, stroke));
        ui.pad(card, 15, 14, 15, 14);
        return card;
    }

    private void title(LinearLayout parent, String icon, String title) {
        LinearLayout row = ui.row();
        ui.iconTo(row, icon, FOREST, 20);
        ui.space(row, 9);
        ui.stretch(row, ui.text(title, 19, INK, 800));
        ui.fill(parent, row);
    }

    private void paragraph(LinearLayout card, String text) {
        ui.gap(card, 6);
        ui.fill(card, ui.text(text, 15, MUTED, 550));
    }

    private void insert(LinearLayout body, LinearLayout card) {
        ui.fill(body, card);
        ui.gap(body, 11);
    }
}
