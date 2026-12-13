package com.kadaimind.next;

import static com.kadaimind.next.Design.*;

import android.app.AlertDialog;
import android.os.Bundle;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.View;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.Spinner;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

final class BillingUi {
    private static final int LINE_LIMIT = 20;
    private final MainActivity app;
    private final Design ui;
    private final List<DraftLine> draft = new ArrayList<>();
    private CounterCommand.Tender tender = CounterCommand.Tender.CASH;
    private String customer = "";

    private static final class DraftLine {
        String productId;
        String quantity;

        DraftLine(String productId, String quantity) {
            this.productId = productId;
            this.quantity = quantity;
        }
    }

    private record Notice(String key, Object... args) {
        String text(Language language) { return language.text(key, args); }
    }

    private record Preview(List<CounterCommand.Line> lines, long total, Notice notice) {
        boolean ready() { return notice.key().equals("billReady"); }
    }

    BillingUi(MainActivity app) {
        this.app = app;
        ui = app.ui;
        reset();
    }

    void reset() {
        draft.clear();
        draft.add(new DraftLine("", "1"));
        tender = CounterCommand.Tender.CASH;
        customer = "";
    }

    void load(CounterCommand bill) {
        if (bill.kind() != CounterCommand.Kind.BILL || bill.lines().isEmpty()) return;
        draft.clear();
        for (CounterCommand.Line line : bill.lines())
            draft.add(new DraftLine(line.product().id(), String.valueOf(line.quantity())));
        tender = bill.tender();
        customer = bill.name();
    }

    void save(Bundle state) {
        ArrayList<String> products = new ArrayList<>();
        ArrayList<String> quantities = new ArrayList<>();
        for (DraftLine line : draft) {
            products.add(line.productId);
            quantities.add(line.quantity);
        }
        state.putStringArrayList("billing.products", products);
        state.putStringArrayList("billing.quantities", quantities);
        state.putString("billing.tender", tender.name());
        state.putString("billing.customer", customer);
    }

    void restore(Bundle state) {
        ArrayList<String> products = state.getStringArrayList("billing.products");
        ArrayList<String> quantities = state.getStringArrayList("billing.quantities");
        if (products == null || quantities == null || products.isEmpty() ||
                products.size() != quantities.size() || products.size() > LINE_LIMIT) return;
        draft.clear();
        for (int i = 0; i < products.size(); i++) draft.add(new DraftLine(products.get(i), quantities.get(i)));
        tender = CounterCommand.Tender.valueOf(state.getString("billing.tender", CounterCommand.Tender.CASH.name()));
        customer = state.getString("billing.customer", "");
    }

    String describeDraft(Language language) {
        if (draft.stream().noneMatch(line -> !line.productId.isEmpty())) return language.text("billNoDraft");
        Preview preview = preview(app.shop.products(), language);
        String details = preview.ready()
                ? CounterCommand.bill(preview.lines(), tender, customerForBill()).details(language)
                : language.text("billTotal", ShopStore.money(preview.total())) + "\n" + preview.notice().text(language);
        return details + "\n" + language.text("billNeedsManualSave");
    }

    void bills(LinearLayout body) {
        app.subheading(body, app.t("bills"), () -> app.go("shop"));
        ui.fill(body, ui.button(app.t("newBill"), FOREST, WHITE, 0, () -> app.go("billing")));
        ui.gap(body, 8);
        ui.fill(body, ui.button(app.t("billByVoice"), PAPER, FOREST, LINE, app::openVoice));
        ui.gap(body, 16);
        List<ShopStore.Bill> bills = app.shop.bills();
        if (bills.isEmpty()) ui.fill(body, ui.text(app.t("empty"), 15, MUTED, 550));
        for (ShopStore.Bill bill : bills) {
            app.menuRow(body, bill.number() + "  ·  " + ShopStore.money(bill.total()), "chart", () -> show(bill));
            ui.gap(body, 7);
        }
    }

    private void show(ShopStore.Bill bill) {
        String summary = bill.date() + "\n" + app.t(bill.tender().label) +
                (bill.customer().isEmpty() ? "" : " · " + bill.customer()) + "\n\n";
        StringBuilder text = new StringBuilder(summary);
        for (ShopStore.BillLine line : bill.items()) {
            ShopStore.Product product = app.shop.named(line.item());
            text.append(line.quantity()).append(" × ").append(product == null ? line.item() : product.label(app.language))
                    .append("  ·  ").append(ShopStore.money(line.quantity() * line.unitPrice())).append('\n');
        }
        text.append('\n').append(app.t("billTotal", ShopStore.money(bill.total())));
        new AlertDialog.Builder(app).setTitle(bill.number()).setMessage(text.toString())
                .setPositiveButton(app.t("close"), null).show();
    }

    void editor(LinearLayout body) {
        app.subheading(body, app.t("newBill"), () -> app.go("bills"));
        List<ShopStore.Product> products = app.shop.products();
        if (products.isEmpty()) {
            ui.fill(body, ui.text(app.t("billEmpty"), 16, MUTED, 550));
            ui.gap(body, 12);
            ui.fill(body, ui.button(app.t("stock"), FOREST, WHITE, 0, () -> app.go("stock")));
            return;
        }
        ui.fill(body, ui.text(app.t("billManualOnly"), 15, MUTED, 550));
        ui.gap(body, 12);
        LinearLayout items = ui.column();
        ui.fill(body, items);
        String[] names = new String[products.size() + 1];
        names[0] = app.t("billPickProduct");
        for (int i = 0; i < products.size(); i++) {
            var product = products.get(i);
            names[i + 1] = product.label(app.language) + " · " + ShopStore.money(product.price());
        }
        TextView add = ui.button(app.t("addItem"), PAPER, FOREST, LINE, () -> {});
        ui.fill(body, add);
        ui.gap(body, 13);
        ui.fill(body, ui.text(app.t("paymentMethod"), 15, INK, 650));
        CounterCommand.Tender[] tenders = CounterCommand.Tender.values();
        String[] choices = new String[tenders.length];
        for (int i = 0; i < tenders.length; i++) choices[i] = app.t(tenders[i].label);
        Spinner method = selector(body, choices);
        method.setContentDescription(app.t("paymentMethod"));
        method.setSelection(tender.ordinal());
        LinearLayout credit = ui.column();
        EditText name = app.field(credit, app.t("customer"), customer, InputType.TYPE_CLASS_TEXT);
        credit.setVisibility(tender == CounterCommand.Tender.CREDIT ? View.VISIBLE : View.GONE);
        ui.fill(body, credit);
        ui.gap(body, 10);

        LinearLayout check = ui.column();
        check.setBackground(ui.shape(MINT, 18, 0));
        ui.pad(check, 16, 14, 16, 14);
        TextView total = ui.text("", 24, INK, 750);
        ui.fill(check, total);
        ui.gap(check, 7);
        ui.fill(check, ui.text(app.t("billAssist"), 14, FOREST, 700));
        ui.gap(check, 3);
        TextView notice = ui.text("", 15, FOREST, 500);
        ui.fill(check, notice);
        ui.fill(body, check);
        ui.gap(body, 12);
        TextView review = ui.button(app.t("reviewBill"), FOREST, WHITE, 0, () -> review(products));
        ui.fill(body, review);

        Runnable refresh = () -> {
            Preview preview = preview(products, app.language);
            total.setText(app.t("billTotal", ShopStore.money(preview.total())));
            notice.setText(preview.notice().text(app.language));
            review.setEnabled(preview.ready());
            review.setAlpha(preview.ready() ? 1f : .48f);
            add.setEnabled(draft.size() < LINE_LIMIT);
            add.setAlpha(add.isEnabled() ? 1f : .48f);
        };
        for (DraftLine line : draft) addRow(items, line, products, names, refresh);
        add.setOnClickListener(view -> {
            if (draft.size() >= LINE_LIMIT) return;
            DraftLine line = new DraftLine("", "1");
            draft.add(line);
            addRow(items, line, products, names, refresh);
            refresh.run();
        });
        onSelection(method, position -> {
            tender = tenders[position];
            credit.setVisibility(tender == CounterCommand.Tender.CREDIT ? View.VISIBLE : View.GONE);
            refresh.run();
        });
        onChange(name, value -> {
            customer = value.trim();
            refresh.run();
        });
        refresh.run();
    }

    private void addRow(LinearLayout items, DraftLine line, List<ShopStore.Product> products,
                        String[] names, Runnable refresh) {
        LinearLayout item = ui.column();
        item.setBackground(ui.shape(PAPER, 14, LINE));
        ui.pad(item, 12, 10, 12, 6);
        ui.fill(item, ui.text(app.t("product"), 14, INK, 650));
        Spinner product = selector(item, names);
        product.setContentDescription(app.t("product"));
        for (int index = 0; index < products.size(); index++) {
            if (products.get(index).id().equals(line.productId)) {
                product.setSelection(index + 1);
                break;
            }
        }
        EditText qty = app.field(item, app.t("qty"), line.quantity, InputType.TYPE_CLASS_NUMBER);
        onSelection(product, position -> {
            if (!draft.contains(line)) return;
            line.productId = position == 0 ? "" : products.get(position - 1).id();
            refresh.run();
        });
        onChange(qty, value -> {
            line.quantity = value;
            refresh.run();
        });
        ui.fill(item, ui.button(app.t("removeItem"), PAPER, FOREST, 0, () -> {
            draft.remove(line);
            items.removeView(item);
            if (draft.isEmpty()) {
                DraftLine empty = new DraftLine("", "1");
                draft.add(empty);
                addRow(items, empty, products, names, refresh);
            }
            refresh.run();
        }));
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(MATCH, WRAP);
        params.bottomMargin = ui.dp(8);
        items.addView(item, params);
    }

    private Preview preview(List<ShopStore.Product> products, Language language) {
        if (draft.stream().noneMatch(line -> !line.productId.isEmpty()))
            return new Preview(Collections.emptyList(), 0, new Notice("billCheckingEmpty"));
        Map<String, ShopStore.Product> catalog = new HashMap<>();
        for (ShopStore.Product product : products) catalog.put(product.id(), product);
        Map<String, Integer> quantities = new HashMap<>();
        var lines = new ArrayList<CounterCommand.Line>();
        long total = 0;
        Notice issue = null;
        for (DraftLine line : draft) {
            ShopStore.Product product = catalog.get(line.productId);
            if (product == null) {
                if (issue == null) issue = new Notice(line.productId.isEmpty() ? "billPickProduct" : "billCheck");
                continue;
            }
            int units = ShopStore.units(line.quantity);
            if (units < 1 || units > ShopStore.MAX_UNITS) {
                if (issue == null) issue = new Notice("billQtyInvalid");
                continue;
            }
            int requested = quantities.merge(product.id(), units, Integer::sum);
            if (issue == null) {
                int saleable = app.shop.saleable(product);
                if (requested > saleable) issue = new Notice("billUnitsAvailable", product.label(language), saleable);
            }
            if (issue == null && (product.price() <= 0 || product.price() > ShopStore.MAX_PAISE))
                issue = new Notice("billCheck");
            var entry = new CounterCommand.Line(product, units);
            lines.add(entry);
            total += entry.total();
        }
        if (issue != null) return new Preview(lines, total, issue);
        if (total <= 0 || total > ShopStore.MAX_PAISE) return new Preview(lines, total, new Notice("billAmountLimit"));
        if (tender == CounterCommand.Tender.CREDIT && (customer.isEmpty() || customer.length() > 80))
            return new Preview(lines, total, new Notice("billCustomerNeeded"));
        return new Preview(lines, total, new Notice("billReady"));
    }

    private String customerForBill() { return tender == CounterCommand.Tender.CREDIT ? customer : ""; }

    private void review(List<ShopStore.Product> products) {
        Preview preview = preview(products, app.language);
        if (!preview.ready()) return;
        CounterCommand bill = CounterCommand.bill(preview.lines(), tender, customerForBill());
        ShopStore store = app.shop;
        app.hideKeyboard();
        new AlertDialog.Builder(app).setTitle(app.t("reviewBill")).setMessage(bill.details(app.language))
                .setNegativeButton(app.t("cancel"), null).setPositiveButton(app.t("saveBill"), (dialog, button) -> {
                    if (app.shop != store) return;
                    ShopStore.CounterResult result = store.apply(bill);
                    if (result.change().status() == ShopStore.Status.SAVED) {
                        app.talk.keepUndo(result.change().undo());
                        reset();
                        app.toast(app.t("billSavedShort", result.receipt(), ShopStore.money(bill.total())));
                        app.go("bills");
                        List<ShopStore.Bill> receipts = store.bills();
                        if (!receipts.isEmpty() && receipts.get(0).number().equals(result.receipt())) show(receipts.get(0));
                    } else {
                        app.toast(app.t(result.change().status() == ShopStore.Status.FAILED ? "storeError" : "billCheck"));
                        app.go("billing");
                    }
                }).show();
    }

    private static void onChange(EditText field, java.util.function.Consumer<String> changed) {
        field.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence text, int start, int count, int after) { }
            @Override public void onTextChanged(CharSequence text, int start, int before, int count) { changed.accept(text.toString()); }
            @Override public void afterTextChanged(Editable text) { }
        });
    }

    private static void onSelection(Spinner spinner, java.util.function.IntConsumer selected) {
        spinner.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                if (position >= 0) selected.accept(position);
            }
            @Override public void onNothingSelected(AdapterView<?> parent) { }
        });
    }

    private Spinner selector(LinearLayout body, String[] values) {
        Spinner spinner = new Spinner(app);
        ArrayAdapter<String> adapter = new ArrayAdapter<>(app, android.R.layout.simple_spinner_item, values);
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spinner.setAdapter(adapter);
        spinner.setMinimumHeight(ui.dp(47));
        ui.fill(body, spinner);
        return spinner;
    }
}
