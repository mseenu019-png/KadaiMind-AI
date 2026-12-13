package com.kadaimind.next;

import static com.kadaimind.next.ShopStore.money;
import static com.kadaimind.next.ShopStore.obj;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import org.json.JSONObject;

final class RetailInsights {
    private static final int LOOKBACK = 28;
    private static final int FORECAST_DAYS = 7;
    private static final int MIN_DAYS = 7;
    private static final int MIN_SALES_DAYS = 3;
    private static final Pattern BUDGET = Pattern.compile(
            "^(?:purchase|buying|restock) plan (?:under|within|for|with)\\s+₹?\\s*([0-9][0-9,]*(?:\\.[0-9]{1,2})?)\\s*(?:rupees?|rs\\.?)?[.?]?$",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern PRODUCT_FORECAST = Pattern.compile("^(?:demand |sales )?forecast for (.+?)[.?]?$",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern SCENARIO = Pattern.compile(
            "^what if (?:i )?sell ([0-9]+) (.+?) at ₹?\\s*([0-9][0-9,]*(?:\\.[0-9]{1,2})?)\\s*(?:rupees?|rs\\.?)?[.?]?$",
            Pattern.CASE_INSENSITIVE);

    record Item(ShopStore.Product product, int saleable, long sold, int saleDays, long unmet, long draftUnits, Long forecast) {
        long opportunity() { return unmet * product.price(); }
        boolean low() { return saleable <= product.reorder(); }
    }

    record Buy(Item item, int units) {
        long cost() { return units * item.product().cost(); }
    }

    record Plan(List<Buy> items, long spent, int missingCosts) { }
    record PriceImpact(long currentRevenue, long scenarioRevenue, Long scenarioGrossMargin) { }
    record Unlisted(String name, long units) { }
    record Query(String topic, long amount, String product, int quantity) {
        Query(String topic, long amount, String product) { this(topic, amount, product, 0); }
    }

    private static final class Totals {
        long sold, unmet, order;
        final Set<String> saleDays = new HashSet<>();
    }

    final List<Item> items;
    final List<ShopStore.Batch> expiry;
    final long salesToday;
    final long outstandingCredit;
    final long unfilled;
    final long opportunitiesValue;
    final long estimatedMargin;
    final long missingMarginUnits;
    final long unpricedUnmet;
    final List<Unlisted> unlisted;
    final int observedDays;

    RetailInsights(ShopStore shop) { this(shop.retailSnapshot(), LocalDate.now()); }

    RetailInsights(ShopStore.RetailSnapshot snapshot, LocalDate today) {
        String now = today.toString();
        String start = today.minusDays(LOOKBACK - 1).toString();
        String recentOrders = today.minusDays(6).toString();
        Map<String, Totals> totals = new HashMap<>();
        Map<String, ShopStore.Product> names = new HashMap<>();
        Map<String, Unlisted> requested = new HashMap<>();
        Set<String> receipts = new HashSet<>();
        for (var bill : snapshot.bills()) receipts.add(bill.number());
        for (var product : snapshot.products()) {
            totals.put(product.id(), new Totals());
            names.put(ShopStore.normalize(product.name()), product);
            if (!product.alias().isEmpty()) names.put(ShopStore.normalize(product.alias()), product);
        }
        String firstSale = now;
        long sales = 0, credit = 0, unknown = 0;
        for (var entry : snapshot.entries()) {
            if (entry.kind().equals("CREDIT")) credit += entry.amount();
            if (!within(entry.date(), start, now)) continue;
            if (entry.kind().equals("SALE")) {
                if (entry.date().equals(now)) sales += entry.amount();
                if (entry.date().compareTo(firstSale) < 0) firstSale = entry.date();
            }
            Totals product = totals.get(resolve(entry.productId(), entry.label(), names));
            if (product == null) {
                if (entry.kind().equals("DEMAND") && entry.units() > 0) {
                    unknown += entry.units();
                    requested.merge(ShopStore.normalize(entry.label()), new Unlisted(entry.label(), entry.units()),
                            (previous, next) -> new Unlisted(previous.name(), previous.units() + next.units()));
                }
                continue;
            }
            switch (entry.kind()) {
                case "SALE" -> {
                    if (!entry.productId().isEmpty() || !receipts.contains(entry.label()))
                        sale(product, entry.units(), entry.date());
                }
                case "DEMAND" -> product.unmet += Math.max(0, entry.units());
                case "ORDER" -> {
                    if (entry.date().compareTo(recentOrders) >= 0) product.order += Math.max(0, entry.units());
                }
                default -> { }
            }
        }
        for (var bill : snapshot.bills()) {
            if (!within(bill.date(), start, now)) continue;
            if (bill.date().compareTo(firstSale) < 0) firstSale = bill.date();
            for (var line : bill.items()) {
                Totals product = totals.get(resolve(line.productId(), line.item(), names));
                if (product != null) sale(product, line.quantity(), bill.date());
            }
        }
        int days = (int) java.time.temporal.ChronoUnit.DAYS.between(LocalDate.parse(firstSale), today) + 1;
        List<Item> calculated = new ArrayList<>();
        long missed = unknown, value = 0, margin = 0, missing = unknown;
        for (var product : snapshot.products()) {
            Totals row = totals.get(product.id());
            Long forecast = days >= MIN_DAYS && row.saleDays.size() >= MIN_SALES_DAYS
                    ? (long) Math.ceil(row.sold * (double) FORECAST_DAYS / days) : null;
            var item = new Item(product, ShopStore.saleable(product, snapshot.batches(), today),
                    row.sold, row.saleDays.size(), row.unmet, row.order, forecast);
            calculated.add(item);
            missed += item.unmet();
            value += item.opportunity();
            if (product.cost() > 0) margin += item.unmet() * (product.price() - product.cost());
            else missing += item.unmet();
        }
        items = calculated;
        expiry = snapshot.batches().stream().filter(b -> !b.expiry().isAfter(today.plusDays(7))).collect(Collectors.toList());
        salesToday = sales;
        outstandingCredit = credit;
        unfilled = missed;
        opportunitiesValue = value;
        estimatedMargin = margin;
        missingMarginUnits = missing;
        unpricedUnmet = unknown;
        unlisted = requested.values().stream().sorted(Comparator.comparingLong(Unlisted::units).reversed()
                .thenComparing(Unlisted::name)).collect(Collectors.toList());
        observedDays = days;
    }

    private static boolean within(String date, String start, String end) {
        return date.length() == 10 && date.compareTo(start) >= 0 && date.compareTo(end) <= 0;
    }

    private static String resolve(String id, String label, Map<String, ShopStore.Product> names) {
        if (!id.isEmpty()) return id;
        var match = names.get(ShopStore.normalize(label));
        return match == null ? "" : match.id();
    }

    private static void sale(Totals row, int count, String date) {
        if (count <= 0) return;
        row.sold += count;
        row.saleDays.add(date);
    }

    List<Item> lowStock() {
        return items.stream().filter(Item::low).sorted(Comparator.comparingInt(Item::saleable)).collect(Collectors.toList());
    }

    List<Item> opportunities() {
        return items.stream().filter(item -> item.unmet() > 0)
                .sorted(Comparator.comparingLong(Item::opportunity).reversed()).collect(Collectors.toList());
    }

    Item item(String id) {
        return items.stream().filter(row -> row.product().id().equals(id)).findFirst().orElse(null);
    }

    PriceImpact priceImpact(Item item, long quantity, long scenarioPrice) {
        long current = item.product().price() * quantity;
        long scenario = scenarioPrice * quantity;
        return new PriceImpact(current, scenario, item.product().cost() > 0 ? scenario - item.product().cost() * quantity : null);
    }

    Plan plan(long budget) {
        var priority = new ArrayList<>(items);
        priority.sort(Comparator.comparingInt(Item::saleable)
                .thenComparing(Comparator.comparingLong(Item::unmet).reversed())
                .thenComparing(i -> i.product().id()));
        List<Buy> purchases = new ArrayList<>();
        int missingCosts = 0;
        long remaining = budget;
        for (Item item : priority) {
            long expected = item.forecast() == null ? 0 : item.forecast();
            long target = item.low() ? Math.max(item.product().reorder() + 1L, expected) : expected;
            if (item.saleable() == 0 && item.unmet() > 0) target = Math.max(target, Math.min(10, item.unmet()));
            long need = Math.min(ShopStore.MAX_UNITS - item.product().units(), target - item.saleable() - item.draftUnits());
            if (need <= 0) continue;
            long cost = item.product().cost();
            if (cost <= 0) { missingCosts++; continue; }
            int units = (int) Math.min(need, remaining / cost);
            if (units <= 0) continue;
            var purchase = new Buy(item, units);
            purchases.add(purchase);
            remaining -= purchase.cost();
        }
        return new Plan(purchases, budget - remaining, missingCosts);
    }

    static List<Query> queries(String message) {
        Query whole = query(message);
        if (whole != null) return java.util.Collections.singletonList(whole);
        String[] parts = message.split("(?iu)\\s+(?:and|மற்றும்|మరియు|और)\\s+|\\s*;\\s*", 4);
        if (parts.length < 2 || parts.length > 3) return java.util.Collections.emptyList();
        List<Query> result = new ArrayList<>();
        for (String part : parts) {
            Query query = query(part);
            if (query == null) return java.util.Collections.emptyList();
            result.add(query);
        }
        return result;
    }

    private static Query query(String message) {
        var budget = BUDGET.matcher(message.trim());
        if (budget.matches()) {
            long paise = ShopStore.paise(budget.group(1).replace(",", ""));
            return new Query("purchase", paise > 0 && paise <= ShopStore.MAX_PAISE ? paise : 0, "");
        }
        var product = PRODUCT_FORECAST.matcher(message.trim());
        if (product.matches()) return new Query("forecast", 0, product.group(1));
        var scenario = SCENARIO.matcher(message.trim());
        if (scenario.matches()) return new Query("price", ShopStore.paise(scenario.group(3).replace(",", "")),
                scenario.group(2), ShopStore.units(scenario.group(1)));
        String topic = switch (ShopStore.normalize(message)) {
            case "briefing", "daily briefing", "shop briefing", "give me today s briefing",
                    "இன்றைய கடைச் சுருக்கம்", "ఈ రోజు దుకాణ సారాంశం", "आज की दुकान का हाल" -> "briefing";
            case "low stock", "what is low in stock", "show low stock",
                    "குறைந்த இருப்பு", "తక్కువ స్టాక్", "कम स्टॉक" -> "stock";
            case "what expires soon", "expiry alerts", "show expiry alerts",
                    "விரைவில் காலாவதியாகும் பொருட்கள்", "త్వరలో గడువు ముగిసేవి", "जल्द समाप्त होने वाली वस्तुएँ" -> "expiry";
            case "missed revenue", "missed demand", "what sales did i miss",
                    "தவறிய விற்பனை", "కోల్పోయిన అమ్మకాలు", "छूटी हुई बिक्री" -> "demand";
            case "forecast", "demand forecast", "sales forecast", "what might sell next week",
                    "தேவை கணிப்பு", "డిమాండ్ అంచనా", "माँग का अनुमान" -> "forecast";
            case "purchase plan", "buying plan", "what should i buy", "what should i reorder",
                    "கொள்முதல் திட்டம்", "కొనుగోలు ప్రణాళిక", "खरीद योजना" -> "purchase";
            default -> "";
        };
        return topic.isEmpty() ? null : new Query(topic, 0, "");
    }

    String answer(Query query, Language language, String productId) {
        return switch (query.topic()) {
            case "briefing" -> language.text("insBriefText", money(salesToday), lowStock().size(), unfilled, money(outstandingCredit));
            case "stock" -> lowStock().isEmpty() ? language.text("insNoLow") : lines(lowStock(), item ->
                    language.text("insAvailable", item.product().label(language), item.saleable()));
            case "expiry" -> expiry.isEmpty() ? language.text("insNoExpiry") : lines(expiry, batch -> {
                Item item = item(batch.productId());
                return language.text("insExpiryLine", item == null ? batch.code() : item.product().label(language), batch.units(),
                        batch.expiry().toString());
            });
            case "demand" -> language.text("insMissedText", unfilled, money(opportunitiesValue)) +
                    (opportunities().isEmpty() ? "" : "\n" + lines(opportunities(), item ->
                            language.text("insOpportunity", item.product().label(language), item.unmet(), money(item.opportunity())))) +
                    (unlisted.isEmpty() ? "" : "\n" + lines(unlisted, item ->
                            language.text("insDemandRecord", item.name(), item.units())));
            case "forecast" -> {
                if (productId.isEmpty()) {
                    var ready = items.stream().filter(item -> item.forecast() != null)
                            .sorted(Comparator.comparingLong((Item item) -> item.forecast()).reversed()).collect(Collectors.toList());
                    yield ready.isEmpty() ? language.text("insNoForecast") : lines(ready, item -> forecast(item, language));
                }
                var item = item(productId);
                yield item == null || item.forecast() == null ? language.text("insNoForecast") : forecast(item, language);
            }
            case "purchase" -> {
                if (query.amount() <= 0 || query.amount() > ShopStore.MAX_PAISE) yield language.text("insAskBudget");
                var plan = plan(query.amount());
                String text = plan.items().isEmpty() ? language.text("insNoBuy") :
                        language.text("insBudgetResult", money(plan.spent()), money(query.amount() - plan.spent())) + "\n" +
                                lines(plan.items(), buy -> language.text("insOpportunity", buy.item().product().label(language),
                                        buy.units(), money(buy.cost())));
                if (plan.missingCosts() > 0) text += "\n" + language.text("insMissingCost", plan.missingCosts());
                yield text;
            }
            case "price" -> {
                Item item = item(productId);
                if (item == null || query.quantity() <= 0 || query.quantity() > ShopStore.MAX_UNITS ||
                        query.amount() <= 0 || query.amount() > ShopStore.MAX_PAISE) yield language.text("insScenarioExplain");
                yield scenario(priceImpact(item, query.quantity(), query.amount()), language);
            }
            default -> "";
        };
    }

    String forecast(Item item, Language language) {
        return language.text("insForecastLine", item.product().label(language), item.forecast(), item.sold(), observedDays);
    }

    String scenario(PriceImpact change, Language language) {
        return language.text("insScenarioResult", money(change.currentRevenue()), money(change.scenarioRevenue())) + "\n" +
                (change.scenarioGrossMargin() == null ? language.text("insScenarioMissing") :
                        language.text("insMargin", money(change.scenarioGrossMargin())));
    }

    private static <T> String lines(List<T> list, java.util.function.Function<T, String> format) {
        return list.stream().limit(4).map(format).collect(Collectors.joining("\n"));
    }

    JSONObject tool(ShopStore shop, Language language, String topic, String name, long amount, int units) {
        switch (topic) {
            case "briefing", "stock", "expiry", "demand", "forecast", "purchase", "price" -> { }
            default -> { return obj("available", false); }
        }
        String selected = name.trim();
        ShopStore.Product product = selected.isEmpty() ? null : shop.productById(selected);
        if (product == null && !selected.isEmpty()) product = shop.named(selected);
        if (product == null && (topic.equals("price") || (topic.equals("forecast") && !selected.isEmpty())))
            return obj("productFound", false);
        return obj("summary", answer(new Query(topic, amount, name, units), language, product == null ? "" : product.id()),
                "observationWindowDays", LOOKBACK, "forecastHorizonDays", FORECAST_DAYS,
                "forecastsUseRecordedSalesOnly", true, "purchaseCommitted", false);
    }
}
