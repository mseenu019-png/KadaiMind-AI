package com.kadaimind.next;

import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

final class ShopStore {
    static final int MAX_UNITS = 100_000;
    static final long MAX_PAISE = 100_000_000L;

    record Product(String id, String name, int units, long price, long cost, int reorder, String alias) {
        Product(String id, String name, int units, long price) { this(id, name, units, price, 0, 5, ""); }
        Product atStock(int stock) { return new Product(id, name, stock, price, cost, reorder, alias); }
        Product atPrice(long amount) { return new Product(id, name, units, amount, cost, reorder, alias); }
        String label(Language language) {
            return switch (id) {
                case "milk" -> new String[]{"Milk", "பால்", "పాలు", "दूध"}[language.ordinal()];
                case "rice" -> new String[]{"Rice", "அரிசி", "బియ్యం", "चावल"}[language.ordinal()];
                case "eggs" -> new String[]{"Eggs", "முட்டை", "గుడ్లు", "अंडे"}[language.ordinal()];
                case "sugar" -> new String[]{"Sugar", "சர்க்கரை", "చక్కెర", "चीनी"}[language.ordinal()];
                default -> name;
            };
        }
    }

    record Entry(String id, String kind, String label, int units, long amount, String note,
                 String date, String productId) { }

    record Batch(String id, String productId, String code, int units, LocalDate expiry) { }
    record NewProduct(String name, int units, long price, long cost) { }
    record RetailSnapshot(List<Product> products, List<Entry> entries, List<Bill> bills, List<Batch> batches) { }

    enum Kind { DEMAND, SALE, PRICE, ORDER }

    record Draft(String id, Kind kind, Product product, int quantity, int supplied, long price,
                 String supplier) {
        static Draft create(Kind kind, Product product, int quantity, int supplied, long price, String supplier) {
            return new Draft(UUID.randomUUID().toString(), kind, product, quantity, supplied, price, supplier);
        }

        Draft edit(int quantity, int supplied, long price, String supplier) {
            return new Draft(id, kind, product, quantity, supplied, price, supplier);
        }

        boolean valid() {
            return switch (kind) {
                case DEMAND -> quantity > 0 && quantity <= MAX_UNITS && supplied >= 0 && supplied <= quantity;
                case SALE -> quantity > 0 && quantity <= product.units();
                case PRICE -> price > 0 && price <= MAX_PAISE;
                case ORDER -> quantity > 0 && quantity <= MAX_UNITS && supplier.length() <= 80;
            };
        }
    }

    record Undo(String before, String after) { }
    enum Status { SAVED, DUPLICATE, STALE, INVALID, FAILED }
    record Change(Status status, Undo undo) { }
    record BillLine(String item, int quantity, long unitPrice, String productId) { }
    record Bill(String number, List<BillLine> items, String customer, CounterCommand.Tender tender, long total, String date) { }
    record CounterResult(Change change, String receipt) { }

    private final SharedPreferences preferences;
    private final String dataKey;
    private JSONObject data;

    ShopStore(SharedPreferences preferences, boolean demo) {
        this.preferences = preferences;
        dataKey = demo ? "demo_records" : "shop_records";
        data = read(preferences.getString(dataKey, ""));
        if (data.has("products")) return;
        data = obj("products", new JSONArray(), "entries", new JSONArray(), "suppliers", new JSONArray());
        if (demo) {
            JSONArray products = data.optJSONArray("products");
            products.put(product(new Product("milk", "Milk", 4, 2800, 2200, 5, "paal")));
            products.put(product(new Product("rice", "Rice", 24, 6500, 5300, 5, "arisi")));
            products.put(product(new Product("eggs", "Eggs", 18, 800, 600, 5, "muttai")));
            products.put(product(new Product("sugar", "Sugar", 3, 4700, 3900, 5, "sakkarai")));
            data.optJSONArray("suppliers").put("Lakshmi Dairy");
        }
    }

    synchronized List<Product> products() {
        List<Product> result = new ArrayList<>();
        JSONArray rows = data.optJSONArray("products");
        for (int i = 0; i < rows.length(); i++) {
            JSONObject row = rows.optJSONObject(i);
            result.add(new Product(row.optString("id"), row.optString("name"), row.optInt("units"), row.optLong("price"),
                    row.optLong("cost"), row.optInt("reorder", 5), row.optString("alias")));
        }
        return result;
    }

    synchronized Product productById(String id) {
        for (Product product : products()) if (product.id().equals(id)) return product;
        return null;
    }

    synchronized Product named(String name) {
        String query = normalize(name).trim();
        for (Product item : products()) {
            if (!query.isEmpty() && (normalize(item.name()).equals(query) || normalize(item.alias()).equals(query))) return item;
            for (Language language : Language.values()) {
                if (normalize(item.label(language)).equals(query)) return item;
            }
        }
        return null;
    }

    static String normalize(String text) {
        return text.toLowerCase(Locale.ROOT).replaceAll("[^\\p{L}\\p{M}\\p{Nd}]+", " ").trim();
    }

    synchronized List<Entry> entries() {
        List<Entry> result = new ArrayList<>();
        JSONArray rows = data.optJSONArray("entries");
        for (int i = rows.length() - 1; i >= 0; i--) {
            JSONObject row = rows.optJSONObject(i);
            result.add(new Entry(row.optString("id"), row.optString("kind"), row.optString("label"),
                    row.optInt("units"), row.optLong("amount"), row.optString("note"), row.optString("date"),
                    row.optString("productId")));
        }
        return result;
    }

    synchronized List<String> suppliers() {
        List<String> result = new ArrayList<>();
        JSONArray rows = data.optJSONArray("suppliers");
        for (int i = 0; i < rows.length(); i++) result.add(rows.optString(i));
        return result;
    }

    synchronized long salesToday() {
        String today = LocalDate.now().toString();
        return entries().stream().filter(e -> e.kind().equals("SALE") && e.date().equals(today))
                .mapToLong(Entry::amount).sum();
    }

    synchronized long lowStock() {
        List<Batch> batches = batches();
        LocalDate today = LocalDate.now();
        return products().stream().filter(p -> saleable(p, batches, today) <= p.reorder()).count();
    }

    synchronized long unfilled() {
        return entries().stream().filter(e -> e.kind().equals("DEMAND")).mapToLong(Entry::units).sum();
    }

    synchronized boolean saveProduct(Product previous, String name, int units, long price) {
        return saveProduct(previous, name, units, price, previous == null ? 0 : previous.cost(),
                previous == null ? 5 : previous.reorder(), previous == null ? "" : previous.alias());
    }

    synchronized boolean saveProduct(Product previous, String name, int units, long price, long cost, int reorder, String alias) {
        if (!validName(name) || !validStock(units) || !validPrice(price) || cost < 0 || cost > MAX_PAISE ||
                !validStock(reorder) || (!alias.isEmpty() && !validName(alias))) return false;
        Product duplicate = named(name);
        if (duplicate != null && (previous == null || !duplicate.id().equals(previous.id()))) return false;
        Product aliasOwner = alias.isEmpty() ? null : named(alias);
        if (aliasOwner != null && (previous == null || !aliasOwner.id().equals(previous.id()))) return false;
        if (previous != null && (!previous.equals(productById(previous.id())) || units < tracked(previous.id(), batches()))) return false;
        JSONObject next = read(data.toString());
        Product product = new Product(previous == null ? UUID.randomUUID().toString() : previous.id(),
                name.trim(), units, price, cost, reorder, alias.trim());
        putProduct(next, product);
        append(next, UUID.randomUUID().toString(), previous == null ? "PRODUCT" : "PRODUCT_EDIT",
                product.name(), product.units(), product.price(), "", product.id());
        return commit(next);
    }

    synchronized RetailSnapshot retailSnapshot() {
        return new RetailSnapshot(products(), entries(), bills(), batches());
    }

    static boolean importable(NewProduct product) {
        return validName(product.name()) && validStock(product.units()) && validPrice(product.price()) &&
                product.cost() >= 0 && product.cost() <= MAX_PAISE;
    }

    synchronized Change importProducts(List<NewProduct> products) {
        if (products.isEmpty() || products.size() > 50) return new Change(Status.INVALID, null);
        var names = new HashSet<String>();
        for (var item : products) {
            if (!importable(item) || !names.add(normalize(item.name()))) return new Change(Status.INVALID, null);
            if (named(item.name()) != null) return new Change(Status.STALE, null);
        }
        String before = data.toString();
        JSONObject next = read(before);
        for (var item : products) {
            String id = UUID.randomUUID().toString();
            var product = new Product(id, item.name(), item.units(), item.price(), item.cost(), 5, "");
            putProduct(next, product);
            append(next, id, "PRODUCT", product.name(), product.units(), product.price(), "", id);
        }
        if (!commit(next)) return new Change(Status.FAILED, null);
        return new Change(Status.SAVED, new Undo(before, next.toString()));
    }

    synchronized List<Batch> batches() {
        List<Batch> result = new ArrayList<>();
        JSONArray rows = data.optJSONArray("batches");
        if (rows == null) return result;
        for (int i = 0; i < rows.length(); i++) {
            JSONObject row = rows.optJSONObject(i);
            if (row == null || row.optInt("units") <= 0) continue;
            try {
                result.add(new Batch(row.optString("id"), row.optString("productId"), row.optString("code"),
                        row.optInt("units"), LocalDate.parse(row.optString("expiry"))));
            } catch (DateTimeParseException ignored) { }
        }
        result.sort(Comparator.comparing(Batch::expiry).thenComparing(Batch::id));
        return result;
    }

    synchronized boolean saveBatch(Batch previous, String productId, String code, int units, String date) {
        Product product = productById(productId);
        List<Batch> batches = batches();
        if (product == null || !validName(code) || units < 1) return false;
        if (previous != null && (!productId.equals(previous.productId()) || !batches.contains(previous))) return false;
        int capacity = product.units() - tracked(productId, batches) + (previous == null ? 0 : previous.units());
        if (units > capacity || batches.stream().anyMatch(batch -> !batch.equals(previous) && productId.equals(batch.productId())
                && normalize(code).equals(normalize(batch.code())))) return false;
        LocalDate expiry;
        try { expiry = LocalDate.parse(date); }
        catch (DateTimeParseException invalid) { return false; }
        if (expiry.getYear() < 2000 || expiry.getYear() > 2100) return false;
        JSONObject next = read(data.toString());
        String id = previous == null ? UUID.randomUUID().toString() : previous.id();
        JSONObject row = obj("id", id, "productId", productId, "code", code, "units", units, "expiry", expiry.toString());
        JSONArray rows = batchRows(next);
        if (previous == null) rows.put(row);
        else {
            int index = batchIndex(rows, id);
            try { rows.put(index, row); }
            catch (JSONException invalid) { return false; }
        }
        append(next, UUID.randomUUID().toString(), "BATCH", product.name(), units, 0, code, product.id());
        return commit(next);
    }

    synchronized boolean recordWaste(Batch batch) {
        if (!batches().contains(batch)) return false;
        Product product = productById(batch.productId());
        if (product == null || batch.units() > product.units()) return false;
        JSONObject next = read(data.toString());
        JSONArray rows = batchRows(next);
        int index = batchIndex(rows, batch.id());
        if (index < 0) return false;
        rows.remove(index);
        putProduct(next, product.atStock(product.units() - batch.units()));
        append(next, UUID.randomUUID().toString(), "WASTE", product.name(), batch.units(),
                product.cost() * batch.units(), batch.code(), product.id());
        return commit(next);
    }

    synchronized int saleable(Product product) {
        return saleable(product, batches(), LocalDate.now());
    }

    static int saleable(Product product, List<Batch> batches, LocalDate today) {
        int expired = batches.stream().filter(b -> b.productId().equals(product.id()) && b.expiry().isBefore(today))
                .mapToInt(Batch::units).sum();
        return Math.max(0, product.units() - expired);
    }

    private static int tracked(String productId, List<Batch> batches) {
        return batches.stream().filter(b -> b.productId().equals(productId)).mapToInt(Batch::units).sum();
    }

    private static JSONArray batchRows(JSONObject target) {
        JSONArray rows = target.optJSONArray("batches");
        if (rows != null) return rows;
        rows = new JSONArray();
        write(target, "batches", rows);
        return rows;
    }

    private static int batchIndex(JSONArray rows, String id) {
        for (int i = 0; i < rows.length(); i++) {
            JSONObject row = rows.optJSONObject(i);
            if (row != null && id.equals(row.optString("id"))) return i;
        }
        return -1;
    }

    private static void consumeBatches(JSONObject next, List<Batch> batches, Product product, int units, LocalDate date) {
        if (!next.has("batches")) return;
        JSONArray rows = batchRows(next);
        int remaining = units;
        for (Batch batch : batches) {
            if (remaining == 0) break;
            if (!batch.productId().equals(product.id()) || batch.expiry().isBefore(date)) continue;
            int index = batchIndex(rows, batch.id());
            if (index < 0) continue;
            int consumed = Math.min(remaining, batch.units());
            if (consumed == batch.units()) rows.remove(index);
            else write(rows.optJSONObject(index), "units", batch.units() - consumed);
            remaining -= consumed;
        }
    }

    synchronized boolean addCredit(String customer, long paise) {
        if (customer.trim().isEmpty() || customer.length() > 80 || paise <= 0 || paise > MAX_PAISE) return false;
        JSONObject next = read(data.toString());
        append(next, UUID.randomUUID().toString(), "CREDIT", customer, 0, paise, "");
        return commit(next);
    }

    synchronized boolean addSupplier(String name) {
        if (name.trim().isEmpty() || name.length() > 80) return false;
        if (suppliers().stream().anyMatch(name::equalsIgnoreCase)) return true;
        JSONObject next = read(data.toString());
        next.optJSONArray("suppliers").put(name);
        return commit(next);
    }

    synchronized List<Bill> bills() {
        List<Bill> result = new ArrayList<>();
        JSONArray rows = data.optJSONArray("bills");
        if (rows == null) return result;
        for (int i = rows.length() - 1; i >= 0; i--) {
            JSONObject row = rows.optJSONObject(i);
            List<BillLine> items = new ArrayList<>();
            JSONArray lines = row.optJSONArray("items");
            for (int n = 0; n < lines.length(); n++) {
                JSONObject item = lines.optJSONObject(n);
                items.add(new BillLine(item.optString("name"), item.optInt("quantity"), item.optLong("unitPrice"),
                        item.optString("productId")));
            }
            result.add(new Bill(row.optString("number"), items, row.optString("customer"),
                    CounterCommand.Tender.valueOf(row.optString("tender")), row.optLong("total"), row.optString("date")));
        }
        return result;
    }

    synchronized long creditTotal(String customer) {
        String match = normalize(customer);
        return entries().stream().filter(e -> e.kind().equals("CREDIT") &&
                (match.isEmpty() || normalize(e.label()).equals(match))).mapToLong(Entry::amount).sum();
    }

    synchronized CounterResult apply(CounterCommand action) {
        if (entries().stream().anyMatch(e -> e.id().equals(action.id()))) return counter(Status.DUPLICATE);
        String before = data.toString();
        JSONObject next = read(before);
        LocalDate date = LocalDate.now();
        String receipt = "";
        switch (action.kind()) {
            case DEMAND -> {
                if (!validName(action.name()) || action.units() < 1 || action.units() > MAX_UNITS) return counter(Status.INVALID);
                Product product = named(action.name());
                append(next, action.id(), "DEMAND", product == null ? action.name() : product.name(), action.units(), 0,
                        "", product == null ? "" : product.id());
            }
            case PRODUCT -> {
                if (!validName(action.name()) || !validPrice(action.price()) || !validStock(action.units())) return counter(Status.INVALID);
                if (named(action.name()) != null) return counter(Status.STALE);
                putProduct(next, new Product(action.id(), action.name(), action.units(), action.price()));
                append(next, action.id(), "PRODUCT", action.name(), action.units(), action.price(), "", action.id());
            }
            case STOCK -> {
                if (!validStock(action.units()) || action.lines().size() != 1) return counter(Status.INVALID);
                Product product = action.lines().get(0).product();
                if (!product.equals(productById(product.id()))) return counter(Status.STALE);
                if (action.units() < tracked(product.id(), batches())) return counter(Status.INVALID);
                putProduct(next, product.atStock(action.units()));
                append(next, action.id(), "STOCK", product.name(), action.units(), 0, "", product.id());
            }
            case CREDIT -> {
                if (!validName(action.name()) || !validPrice(action.price())) return counter(Status.INVALID);
                append(next, action.id(), "CREDIT", action.name(), 0, action.price(), "");
            }
            case CREDIT_PAYMENT -> {
                if (!validName(action.name()) || !validPrice(action.price())) return counter(Status.INVALID);
                if (creditTotal(action.name()) < action.price()) return counter(Status.STALE);
                append(next, action.id(), "CREDIT", action.name(), 0, -action.price(), "repayment");
            }
            case BILL -> {
                if (action.lines().isEmpty() || action.lines().size() > 20 || action.name().length() > 80 ||
                        (action.tender() == CounterCommand.Tender.CREDIT && !validName(action.name()))) return counter(Status.INVALID);
                var quantities = new java.util.LinkedHashMap<Product, Integer>();
                List<Batch> batches = batches();
                for (CounterCommand.Line line : action.lines()) {
                    Product product = line.product();
                    if (!product.equals(productById(product.id()))) return counter(Status.STALE);
                    if (!validPrice(product.price()) || line.quantity() < 1 || line.quantity() > MAX_UNITS) return counter(Status.INVALID);
                    int requested = quantities.getOrDefault(product, 0) + line.quantity();
                    if (requested > saleable(product, batches, date)) return counter(Status.STALE);
                    quantities.put(product, requested);
                }
                if (!validPrice(action.total())) return counter(Status.INVALID);
                JSONArray items = new JSONArray();
                int units = 0;
                for (var line : quantities.entrySet()) {
                    Product product = line.getKey();
                    int quantity = line.getValue();
                    units += quantity;
                    putProduct(next, product.atStock(product.units() - quantity));
                    consumeBatches(next, batches, product, quantity, date);
                    items.put(obj("name", product.name(), "quantity", quantity, "unitPrice", product.price(), "productId", product.id()));
                }
                long number = next.optLong("bill_sequence") + 1;
                receipt = "KM-" + String.format(Locale.ROOT, "%05d", number);
                JSONArray bills = next.optJSONArray("bills");
                if (bills == null) bills = new JSONArray();
                bills.put(obj("number", receipt, "items", items, "customer", action.name(), "total", action.total(),
                        "tender", action.tender().name(), "date", date.toString()));
                write(next, "bills", bills);
                write(next, "bill_sequence", number);
                append(next, action.id(), "SALE", receipt, units, action.total(), "");
                if (action.tender() == CounterCommand.Tender.CREDIT)
                    append(next, action.id() + "-credit", "CREDIT", action.name(), 0, action.total(), receipt);
            }
        }
        if (!commit(next)) return counter(Status.FAILED);
        return new CounterResult(new Change(Status.SAVED, new Undo(before, next.toString())), receipt);
    }

    private static CounterResult counter(Status status) { return new CounterResult(new Change(status, null), ""); }

    private static boolean validName(String name) { return !normalize(name).isEmpty() && name.length() <= 80; }
    private static boolean validPrice(long price) { return price > 0 && price <= MAX_PAISE; }
    private static boolean validStock(int units) { return units >= 0 && units <= MAX_UNITS; }

    synchronized Change apply(Draft draft) {
        if (entries().stream().anyMatch(entry -> entry.id().equals(draft.id()))) return new Change(Status.DUPLICATE, null);
        if (!draft.valid()) return new Change(Status.INVALID, null);
        Product current = productById(draft.product().id());
        if (current == null || !current.equals(draft.product())) return new Change(Status.STALE, null);
        String before = data.toString();
        JSONObject next = read(before);
        switch (draft.kind()) {
            case DEMAND -> append(next, draft.id(), "DEMAND", current.name(), draft.quantity() - draft.supplied(),
                    0, draft.quantity() + " / " + draft.supplied(), current.id());
            case SALE -> {
                List<Batch> batches = batches();
                LocalDate today = LocalDate.now();
                if (draft.quantity() > saleable(current, batches, today)) return new Change(Status.STALE, null);
                putProduct(next, current.atStock(current.units() - draft.quantity()));
                consumeBatches(next, batches, current, draft.quantity(), today);
                append(next, draft.id(), "SALE", current.name(), draft.quantity(), current.price() * draft.quantity(), "", current.id());
            }
            case PRICE -> {
                putProduct(next, current.atPrice(draft.price()));
                append(next, draft.id(), "PRICE", current.name(), 0, draft.price(), "", current.id());
            }
            case ORDER -> append(next, draft.id(), "ORDER", current.name(), draft.quantity(), 0, draft.supplier(), current.id());
        }
        if (!commit(next)) return new Change(Status.FAILED, null);
        return new Change(Status.SAVED, new Undo(before, next.toString()));
    }

    synchronized boolean undo(Undo undo) {
        if (!data.toString().equals(undo.after())) return false;
        JSONObject restored = read(undo.before());
        long sequence = data.optLong("bill_sequence");
        if (sequence > restored.optLong("bill_sequence")) write(restored, "bill_sequence", sequence);
        return commit(restored);
    }

    private static void write(JSONObject target, String key, Object value) {
        try { target.put(key, value); }
        catch (JSONException error) { throw new IllegalArgumentException(error); }
    }

    private boolean commit(JSONObject next) {
        if (!preferences.edit().putString(dataKey, next.toString()).commit()) return false;
        data = next;
        return true;
    }

    private static JSONObject product(Product product) {
        return obj("id", product.id(), "name", product.name(), "units", product.units(), "price", product.price(),
                "cost", product.cost(), "reorder", product.reorder(), "alias", product.alias());
    }

    private static void putProduct(JSONObject target, Product product) {
        JSONArray rows = target.optJSONArray("products");
        for (int i = 0; i < rows.length(); i++) {
            if (rows.optJSONObject(i).optString("id").equals(product.id())) {
                try { rows.put(i, product(product)); } catch (JSONException error) { throw new IllegalStateException(error); }
                return;
            }
        }
        rows.put(product(product));
    }

    private static void append(JSONObject next, String id, String kind, String label, int units,
                               long amount, String note) {
        append(next, id, kind, label, units, amount, note, "");
    }

    private static void append(JSONObject next, String id, String kind, String label, int units,
                               long amount, String note, String productId) {
        next.optJSONArray("entries").put(obj("id", id, "kind", kind, "label", label, "units", units,
                "amount", amount, "note", note, "date", LocalDate.now().toString(), "productId", productId));
    }

    static JSONObject obj(Object... values) {
        JSONObject json = new JSONObject();
        try {
            for (int i = 0; i < values.length; i += 2) json.put((String) values[i], values[i + 1]);
        } catch (JSONException error) {
            throw new IllegalArgumentException(error);
        }
        return json;
    }

    private static JSONObject read(String json) {
        try { return new JSONObject(json); } catch (JSONException ignored) { return new JSONObject(); }
    }

    static int units(String value) {
        try { return Integer.parseInt(value.trim()); }
        catch (NumberFormatException invalid) { return -1; }
    }

    static long paise(String value) {
        try { return new BigDecimal(value.trim()).movePointRight(2).longValueExact(); }
        catch (ArithmeticException | NumberFormatException invalid) { return -1; }
    }

    static String money(long paise) { return "₹" + number(paise); }
    static String number(long paise) { return BigDecimal.valueOf(paise, 2).stripTrailingZeros().toPlainString(); }
}
