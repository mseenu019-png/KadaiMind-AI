package com.kadaimind.next;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

final class CounterVoice {
    private static final String BILL = "(?:create (?:a )?bill(?: for)?|make (?:a )?bill(?: for)?|bill(?: for)?|பில் போடு|బిల్లు చేయి|बिल बनाओ)";
    private static final String PRODUCT = "(?:add (?:a )?(?:new )?product|பொருள் சேர்|ఉత్పత్తి జోడించు|(?:प्रोडक्ट|उत्पाद) जोड़ो)";
    private static final String CREDIT = "(?:add credit(?: for)?|record credit(?: for)?|log credit(?: for)?|கடன் பதிவு|బాకీ నమోదు|उधार दर्ज करो)";
    private static final String PAYMENT = "(?:(?:record |log )?credit (?:payment|repayment)(?: from)?|கடன் திருப்புதல்|బాకీ చెల్లింపు|उधार वापसी)";
    private static final String STOCK = "(?:set stock(?: of| for)?|set inventory(?: for)?|இருப்பு மாற்று|స్టాక్ మార్చు|स्टॉक तय करो)";
    private static final String ADD_STOCK = "(?:received|add stock|restock received|வந்தது|వచ్చింది|स्टॉक आया)";
    private static final String LINK = "(?:and|plus|மற்றும்|మరియు|और)";
    private static final String UNIT = "(?:packets?|packs?|pieces?|units?|bottles?|kg|பாக்கெட்டுகள்?|பாக்கெட்|அலகுகள்|ప్యాకెట్లు|ప్యాకెట్|యూనిట్లు|पैकेट|पीस|इकाई)";
    private static final String CURRENCY = "(?:rupees?|rs\\.?|ரூபாய்|ரூ|రూపాయలు|రూపాయి|रुपये|रुपए|रुपया)";
    private static final Pattern CAUTION = Pattern.compile(
            "\\b(?:if|would|could|should|maybe|don.t|do not|never|tomorrow|example|test|practice)\\b|[?−]|-\\s*[\\p{Nd}]+|வேண்டாம்|வద్దు|मत करो|नहीं");

    private static final Pattern POLITE = Pattern.compile("(?iu)^(?:please\\s+)?(?:can you|could you)\\s+(?=(?:bill|create|make|add|record|log|set)\\s)");

    static boolean mayAct(String message) { return !CAUTION.matcher(command(message).toLowerCase(Locale.ROOT)).find(); }

    static String guidance(String message) {
        String raw = command(message);
        if (match("^" + BILL + "(?:\\s.*)?$", raw).matches()) return "billVoiceExample";
        if (match("^" + PRODUCT + "(?:\\s.*)?$", raw).matches()) return "productVoiceExample";
        if (match("^" + CREDIT + "(?:\\s.*)?$", raw).matches() ||
                match("^" + PAYMENT + "(?:\\s.*)?$", raw).matches()) return "creditVoiceExample";
        return "";
    }

    static String control(String message) {
        return switch (ShopStore.normalize(message)) {
            case "save", "confirm", "confirm save", "save it", "yes save", "சேமி", "சேமிக்கவும்", "సేవ్ చేయి", "सहेजो", "सेव करो" -> "save";
            case "save bill", "save the bill", "confirm bill", "confirm the bill", "பில்லைச் சேமி", "బిల్లును సేవ్ చేయి", "बिल सहेजो" -> "save_bill";
            case "cancel", "cancel it", "ரத்து செய்", "రద్దు చేయి", "रद्द करो" -> "cancel";
            case "undo", "undo last", "undo that", "திரும்பப்பெறு", "వెనక్కి తీసుకో", "वापस लो" -> "undo";
            case "stop listening", "stop rush mode", "கேட்பதை நிறுத்து", "వినడం ఆపు", "सुनना बंद करो" -> "stop";
            default -> "";
        };
    }

    static String screen(String message) {
        return switch (ShopStore.normalize(message)) {
            case "show bills", "open bills", "show receipts", "பில்களைக் காட்டு", "బిల్లులు చూపించు", "बिल दिखाओ" -> "bills";
            case "open billing", "open manual billing", "manual billing", "பில் திரையைத் திற", "బిల్లింగ్ తెరువు", "बिलिंग खोलो" -> "billing";
            case "show inventory", "open inventory", "show stock", "open products", "இருப்பைக் காட்டு", "స్టాక్ చూపించు", "स्टॉक दिखाओ" -> "stock";
            case "show sales", "open sales", "விற்பனையைக் காட்டு", "అమ్మకాలు చూపించు", "बिक्री दिखाओ" -> "sales";
            case "show credit", "open credit", "show credits", "கடனைக் காட்டு", "బాకీ చూపించు", "उधार दिखाओ" -> "credit";
            case "show suppliers", "open suppliers", "சப்ளையர்களைக் காட்டு", "సరఫరాదారులు చూపించు", "आपूर्तिकर्ता दिखाओ" -> "suppliers";
            case "show today", "open today", "இன்றைய கணக்கைக் காட்டு", "ఈ రోజు చూపించు", "आज का हिसाब दिखाओ" -> "today";
            case "open insights", "show insights", "open shop insights", "கடை நுண்ணறிவைத் திற", "దుకాణ విశ్లేషణ తెరువు", "दुकान की जानकारी खोलो" -> "insights";
            case "open expiry", "open batches", "தொகுதிகளைத் திற", "బ్యాచ్‌లు తెరువు", "बैच खोलो" -> "expiry";
            case "open my shop", "my shop", "என் கடையைத் திற", "నా దుకాణం తెరువు", "मेरी दुकान खोलो" -> "shop";
        default -> "";
        };
    }

    static String billObservation(String message) {
        return switch (ShopStore.normalize(message)) {
            case "current bill", "check current bill", "check the bill", "check my bill",
                    "what is on the bill", "what s on the bill", "what is the bill total", "what s the bill total",
                    "bill total", "current bill total", "show current bill", "read current bill",
                    "தற்போதைய பில்", "பில் மொத்தம்", "ప్రస్తుత బిల్లు", "బిల్లు మొత్తం", "मौजूदा बिल", "बिल का कुल" -> "draft";
            case "last bill", "latest bill", "last receipt", "latest receipt", "what was the last bill",
                    "show last bill", "show the last bill", "show last receipt", "read last bill",
                    "கடைசி பில்", "சமீபத்திய ரசீது", "చివరి బిల్లు", "చివరి రసీదు", "आखिरी बिल", "पिछली रसीद" -> "latest";
            default -> "";
        };
    }

    static ShopAgent.Reply read(String message, ShopStore shop, Language language) {
        String raw = clean(message).replaceFirst("\\?$", "").trim();
        Matcher due = match("^(?:how much does (.+?) owe|credit balance for (.+?)|(.+?) கடன் எவ்வளவு|(.+?) బాకీ ఎంత|(.+?) का उधार कितना)$", raw);
        if (!due.matches()) return null;
        for (int i = 1; i <= due.groupCount(); i++) {
            if (due.group(i) != null) {
                String name = due.group(i).trim();
                return new ShopAgent.Reply(language.text("creditBalance", name, ShopStore.money(shop.creditTotal(name))), null);
            }
        }
        return null;
    }

    static CounterCommand parse(String message, ShopStore shop) {
        if (!mayAct(message)) return null;
        String raw = command(message);
        Matcher bill = match("^" + BILL + "\\s+(.+)$", raw);
        if (bill.matches()) return bill(bill.group(1), shop);
        Matcher demand = match("^(?:record unmet demand for|log unmet demand for|கிடைக்காத தேவை பதிவு|తీరని డిమాండ్ నమోదు|अधूरी माँग दर्ज करो)\\s+(.+?)\\s+([\\p{Nd}]+)$", raw);
        if (demand.matches()) {
            int count = quantity(demand.group(2));
            return count > 0 && count <= ShopStore.MAX_UNITS ? CounterCommand.demand(clean(demand.group(1)), count) : null;
        }
        raw = raw.replaceAll("\\s*[,;]\\s+", " ");
        Matcher product = match("^" + PRODUCT + "\\s+(.+?)\\s+(?:with\\s+)?(?:stock|இருப்பு|స్టాక్|स्टॉक)\\s+(.+?)\\s+(?:at\\s+)?(?:price|விலை|ధర|कीमत|दाम)\\s+(.+)$", raw);
        if (product.matches()) return newProduct(product.group(1), product.group(2), product.group(3));
        product = match("^" + PRODUCT + "\\s+(.+?)\\s+with\\s+(.+?)\\s+(?:in stock|units|packets)\\s+at\\s+(.+)$", raw);
        if (product.matches()) return newProduct(product.group(1), product.group(2), product.group(3));
        Matcher payment = match("^" + PAYMENT + "\\s+(.+?)\\s+(₹?\\s*[\\p{Nd}][\\p{Nd},.]*\\s*(?:" + CURRENCY + ")?)$", raw);
        if (payment.matches()) {
            long value = amount(payment.group(2));
            return value > 0 ? CounterCommand.creditPayment(clean(payment.group(1)), value) : null;
        }
        Matcher credit = match("^" + CREDIT + "\\s+(.+?)\\s+(?:amount\\s+)?(₹?\\s*[\\p{Nd}][\\p{Nd},.]*\\s*(?:" + CURRENCY + ")?)$", raw);
        if (credit.matches()) return newCredit(credit.group(1), credit.group(2));
        credit = match("^(?:(?:" + CREDIT + ")|(?:add|record|log))\\s+(.+?)\\s+(?:credit\\s+)?(?:for|to)\\s+(.+)$", raw);
        if (credit.matches()) return newCredit(credit.group(2), credit.group(1));
        Matcher stock = match("^" + STOCK + "\\s+(.+?)\\s+(?:(?:to|ஆக|కు|से)\\s+)?([\\p{Nd}]+|[\\p{L}\\p{M}]+)$", raw);
        if (stock.matches()) return stock(shop, stock.group(1), stock.group(2));
        Matcher received = match("^" + ADD_STOCK + "\\s+(.+)$", raw);
        if (received.matches()) {
            CounterCommand.Line line = item(received.group(1), shop);
            if (line != null && line.quantity() <= ShopStore.MAX_UNITS - line.product().units()) {
                return CounterCommand.stock(line.product(), line.product().units() + line.quantity());
            }
        }
        return null;
    }

    private static CounterCommand stock(ShopStore shop, String name, String amount) {
        ShopStore.Product product = named(shop, name);
        int count = quantity(amount);
        if (product == null || count < 0 || count > ShopStore.MAX_UNITS) return null;
        return CounterCommand.stock(product, count);
    }

    private static CounterCommand newProduct(String name, String opening, String price) {
        int units = quantity(opening);
        long value = amount(price);
        return clean(name).isEmpty() || units < 0 || value <= 0 ? null : CounterCommand.product(clean(name), units, value);
    }

    private static CounterCommand newCredit(String name, String price) {
        long value = amount(price);
        return clean(name).isEmpty() || value <= 0 ? null : CounterCommand.credit(clean(name), value);
    }

    private static CounterCommand bill(String input, ShopStore shop) {
        String items = input;
        String customer = "";
        CounterCommand.Tender tender = CounterCommand.Tender.RECORDED;
        Matcher credit = match("^(.+?)\\s+(?:on credit (?:for|to)|கடன்|బాకీ|उधार)\\s+(.+)$", input);
        if (credit.matches()) {
            items = credit.group(1);
            customer = clean(credit.group(2));
            tender = CounterCommand.Tender.CREDIT;
        } else {
            if (match(".*\\s(?:on credit|கடன்|బాకీ|उधार)$", input).matches()) return null;
            Matcher paid = match("^(.+?)\\s+(?:(?:paid|by|in)\\s+)?(cash|upi|u\\s*p\\s*i|card|ரொக்கம்|నగదు|नकद)$", input);
            if (paid.matches()) {
                items = paid.group(1);
                String method = ShopStore.normalize(paid.group(2));
                tender = method.matches("upi|u p i") ? CounterCommand.Tender.UPI :
                        method.equals("card") ? CounterCommand.Tender.CARD : CounterCommand.Tender.CASH;
            }
        }
        List<CounterCommand.Line> result = new ArrayList<>();
        for (String part : items.split("(?iu)\\s+" + LINK + "\\s+|\\s*,\\s*")) {
            if (result.size() == 20) return null;
            CounterCommand.Line line = item(part, shop);
            if (line == null) return null;
            result.add(line);
        }
        return result.isEmpty() ? null : CounterCommand.bill(result, tender, customer);
    }

    private static CounterCommand.Line item(String raw, ShopStore shop) {
        String[] words = clean(raw).split("\\s+");
        for (int divider = 1; divider < Math.min(words.length, 5); divider++) {
            int count = quantity(String.join(" ", java.util.Arrays.copyOfRange(words, 0, divider)));
            ShopStore.Product product = named(shop, String.join(" ", java.util.Arrays.copyOfRange(words, divider, words.length)));
            if (product != null && count > 0) return new CounterCommand.Line(product, count);
        }
        for (int i = Math.max(1, words.length - 4); i < words.length; i++) {
            int count = quantity(String.join(" ", java.util.Arrays.copyOfRange(words, i, words.length)));
            ShopStore.Product product = named(shop, String.join(" ", java.util.Arrays.copyOfRange(words, 0, i)));
            if (product != null && count > 0) return new CounterCommand.Line(product, count);
        }
        return null;
    }

    static ShopStore.Product named(ShopStore shop, String input) {
        String name = ShopStore.normalize(input);
        ShopStore.Product exact = shop.named(name);
        if (exact != null) return exact;
        if (name.equals("paal") || name.equals("doodh")) return shop.named("milk");
        String trimmed = name.replaceFirst("^" + UNIT + "(?: of)?\\s+", "").replaceFirst("\\s+" + UNIT + "$", "");
        return shop.named(trimmed);
    }

    private static int quantity(String input) {
        long paise = amount(input);
        return paise < 0 || paise > ShopStore.MAX_UNITS * 100L || paise % 100 != 0 ? -1 : (int) (paise / 100);
    }

    private static long amount(String input) {
        String value = clean(input).toLowerCase(Locale.ROOT).replaceFirst("^₹\\s*", "")
                .replaceFirst("^" + CURRENCY + "\\s+", "").replaceFirst("\\s+" + CURRENCY + "$", "").trim();
        if (value.matches("[\\p{Nd}]+(?:\\.[\\p{Nd}]{1,2})?") ||
                value.matches("[\\p{Nd}]{1,3}(?:,[\\p{Nd}]{3})+(?:\\.[\\p{Nd}]{1,2})?")) {
            return ShopStore.paise(value.replace(",", ""));
        }
        String[][] small = {{"zero","பூஜ்ஜியம்","సున్నా","शून्य"},{"one","ஒன்று","ஒரு","ఒకటి","एक"},
                {"two","இரண்டு","రెండు","दो"},{"three","மூன்று","మూడు","तीन"},{"four","நான்கு","నాలుగు","चार"},
                {"five","ஐந்து","ఐదు","पाँच","पांच"},{"six","ஆறு","ఆరు","छह"},{"seven","ஏழு","ఏడు","सात"},
                {"eight","எட்டு","ఎనిమిది","आठ"},{"nine","ஒன்பது","తొమ్మిది","नौ"},{"ten","பத்து","పది","दस"},
                {"eleven"},{"twelve"},{"thirteen"},{"fourteen"},{"fifteen"},{"sixteen"},{"seventeen"},{"eighteen"},{"nineteen"}};
        int exact = word(value, small);
        if (exact >= 0) return exact * 100L;
        String[] tens = {"twenty","thirty","forty","fifty","sixty","seventy","eighty","ninety"};
        long total = 0;
        int current = 0;
        for (String token : value.replace('-', ' ').split("\\s+")) {
            int next = word(token, small);
            if (next >= 0 && (current % 100 == 0 || (current % 10 == 0 && current % 100 >= 20 && next < 10))) current += next;
            else if (token.equals("hundred") && current >= 1 && current <= 9) current *= 100;
            else if (token.equals("thousand") && current > 0 && total == 0) { total = (long) current * 1000; current = 0; }
            else if (token.equals("and") && (total > 0 || current >= 100)) continue;
            else {
                int index = java.util.Arrays.asList(tens).indexOf(token);
                if (index < 0 || current % 100 != 0) return -1;
                current += (index + 2) * 10;
            }
        }
        return (total + current) * 100;
    }

    private static int word(String token, String[][] names) {
        for (int i = 0; i < names.length; i++) for (String name : names[i]) if (name.equals(token)) return i;
        return -1;
    }

    private static Matcher match(String pattern, String value) {
        return Pattern.compile(pattern, Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE).matcher(value);
    }

    private static String clean(String value) { return value.trim().replaceFirst("[.!।]+$", "").trim(); }

    private static String command(String value) {
        String raw = clean(value);
        Matcher polite = POLITE.matcher(raw);
        if (polite.find()) return raw.substring(polite.end()).replaceFirst("\\?$", "").trim();
        return raw.replaceFirst("(?iu)^please\\s+", "");
    }
}
