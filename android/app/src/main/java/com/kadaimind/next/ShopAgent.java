package com.kadaimind.next;

import static com.kadaimind.next.ShopStore.Kind.*;
import static com.kadaimind.next.ShopStore.money;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

final class ShopAgent {
    record Reply(String text, ShopStore.Draft draft, CounterCommand counter) {
        Reply(String text, ShopStore.Draft draft) { this(text, draft, null); }
    }
    record Turn(boolean user, String text) { }
    private String lastProduct;
    String focus() { return lastProduct == null ? "" : lastProduct; }
    void focus(String id) { lastProduct = id == null || id.isEmpty() ? null : id; }
    private static final Pattern NEGATIVE_AMOUNT = Pattern.compile("[-−]\\s*\\p{Nd}");

    String latestBill(ShopStore store, Language language) {
        List<ShopStore.Bill> bills = store.bills();
        if (bills.isEmpty()) return language.text("billNoRecent");
        ShopStore.Bill recent = bills.get(0);
        return language.text("billSavedObserved", recent.number(), money(recent.total()));
    }

    Reply answer(String original, ShopStore store, Language language, boolean allowGuidance) {
        String message = original.toLowerCase(Locale.ROOT);
        String words = " " + ShopStore.normalize(message) + " ";
        if (contains(words, "what can you do", "what can u do", "how can you help", "என்ன செய்ய முடியும்",
                "ఏం చేయగలవు", "क्या कर सकते हो", "क्या कर सकते हैं")) return reply(language.text("abilities"));
        if (words.trim().matches("hi|hey|hello|vanakkam|vanakam|வணக்கம்|namaste|namaskaram|నమస్తే|నమస్కారం|नमस्ते|नमस्कार")) {
            return reply(language.text("friendlyHello"));
        }
        ShopStore.Product product = null;
        boolean milkMentioned = contains(words, " milk ", " பால் ", " பாலின் ", " பாலுக்கு ", " பால்விலை ",
                " paal ", " పాలు ", " పాల ", " పాలను ", " दूध ", " doodh ");
        for (ShopStore.Product item : store.products()) {
            boolean mentioned = has(words, ShopStore.normalize(item.name())) ||
                    (!item.alias().isEmpty() && has(words, ShopStore.normalize(item.alias())));
            for (Language candidate : Language.values()) mentioned |= has(words, ShopStore.normalize(item.label(candidate)));
            if (item.id().equals("milk")) mentioned |= milkMentioned;
            if (!mentioned) continue;
            if (product != null) return null;
            product = item;
        }
        boolean named = product != null;
        if (product != null) lastProduct = product.id();
        else if (lastProduct != null) product = store.productById(lastProduct);

        boolean askDemand = contains(words, "asked for", "customer asks", "customer wants", "need to fulfill",
                "கேட்டார்", "கேட்டாங்க", "అడిగారు", "మాగారు", "माँगे", "मांगे", "चाहिए");
        boolean supplied = contains(words, "sold", "supplied", "gave", "விற்றேன்", "கொடுத்தேன்", "అమ్మాను", "ఇచ్చాను", "बेचे", "दिए");
        boolean price = contains(words, "price", "cost", "விலை", "ధర", "कीमत", "दाम");
        boolean priceAdd = contains(words, "raise", "increase", "add", "ஏற்ற", "உயர்த்", "கூட்டு", "சேர்", "పెంచ", "बढ़ा", "जोड़");
        boolean priceSet = contains(words, "set", "change to", "ஆக மாற்று", "நிர்ணயி", "గా పెట్టు", "कर दो", "तय करो");
        boolean stock = contains(words, "stock", "on the shelf", "do we have", "is there any", "how many", "left", "இருப்பு", "இருக்கிறதா",
                "எத்தனை", "స్టాక్", "ఉన్నాయా", "ఎన్ని", "स्टॉक", "कितने", "दूध है");
        boolean order = contains(words, "order", "restock", "supplier", "ஆர்டர்", "சப்ளையர்", "ఆర్డర్", "సరఫరా", "ऑर्डर", "मँगवा");
        boolean question = message.contains("?") || contains(words, "what if", "could i", "how do", "how to", "can you explain",
                "should i", "எப்படி", "ఎలా", "कैसे");
        boolean conditional = contains(words, " do not ", " don t ", " never ", " if ", " would ", " could ",
                " not ", "வேண்டாம்", "వద్దు", "मत ", "नहीं ") || NEGATIVE_AMOUNT.matcher(message).find();
        List<Long> numbers = amounts(message);

        if (product != null && price && (priceAdd || priceSet) && !question && !conditional) {
            if (contains(message, "$", "€", "£", "dollar", "euro", "pound")) return reply(language.text("invalid"));
            if (numbers.size() != 1) return reply(language.text("priceConflict", product.label(language), money(product.price())));
            long amount = numbers.get(0);
            if (priceAdd && priceSet) return reply(language.text("priceClarify", money(amount), money(amount)));
            long next = priceAdd ? product.price() + amount : amount;
            return draft(language, ShopStore.Draft.create(PRICE, product, 0, 0, next, ""));
        }
        if (product != null && price && numbers.isEmpty() && (named || words.trim().matches("(and |what is |what s |the )?(price|cost)")) && !order) {
            return reply(language.text("currentPrice", product.label(language), money(product.price())));
        }
        if (product != null && askDemand && supplied && numbers.size() == 2 && !question && !conditional && !order && !price) {
            // This shortcut only covers speech in chronological order. More complex phrasing uses cloud chat.
            int askedAt = first(words, "asked for", "கேட்டார்", "கேட்டாங்க", "అడిగారు", "माँगे", "मांगे");
            int soldAt = first(words, "sold", "supplied", "gave", "விற்றேன்", "கொடுத்தேன்", "అమ్మాను", "ఇచ్చాను", "बेचे", "दिए");
            boolean soldFirst = askedAt >= 0 && soldAt >= 0 && soldAt < askedAt;
            int asked = whole(numbers.get(soldFirst ? 1 : 0));
            int gave = whole(numbers.get(soldFirst ? 0 : 1));
            return draft(language, ShopStore.Draft.create(DEMAND, product, asked, gave, 0, ""));
        }
        if (product != null && order && !question && !conditional && !price && numbers.size() == 1 &&
                contains(words, "order ", "restock", "ஆர்டர்", "ఆర్డర్", "ऑर्डर", "मँगवा")) {
            String supplier = "";
            for (String name : store.suppliers()) if (has(words, ShopStore.normalize(name))) supplier = name;
            return draft(language, ShopStore.Draft.create(ORDER, product, whole(numbers.get(0)), 0, 0, supplier));
        }
        if (product != null && supplied && !question && !conditional && named && !askDemand && !price && !order &&
                !contains(words, "should", "if ", "would", "might", "may ", "could", "plan", "credit", "tomorrow")
                && numbers.size() == 1) {
            return draft(language, ShopStore.Draft.create(SALE, product, whole(numbers.get(0)), 0, 0, ""));
        }
        if (product != null && numbers.size() == 1 && (askDemand || (question && contains(words, "need", "enough", "stock", "can i serve")))) {
            int quantity = whole(numbers.get(0));
            if (quantity <= 0) return reply(language.text("invalid"));
            int stockOnHand = store.saleable(product);
            if (stockOnHand < quantity) return reply(language.text("shortfall", quantity, product.label(language),
                    quantity - stockOnHand, stockOnHand));
            return reply(language.text("enough", stockOnHand, product.label(language), quantity));
        }
        if (stock && !price && !order && !supplied && numbers.isEmpty() && words.length() < 125) {
            if (product != null && named) return reply(language.text("currentStock", product.label(language), store.saleable(product)));
            String query = unknownStock(words);
            if (milkMentioned || !query.isEmpty()) {
                lastProduct = null;
                return reply(language.text("stockMissing", milkMentioned ? language.text("milkName") : query));
            }
        }
        if (contains(words, "sales today", "today s sales", "இன்றைய விற்பனை", "ఈ రోజు అమ్మకాలు", "आज की बिक्री")) {
            return reply(language.text("stockSummary", money(store.salesToday()), store.lowStock()));
        }
        if (allowGuidance && contains(words, "shop could i start", "start a shop", "shop should i start", "கடை ஆரம்பிக்க",
                "దుకాణం మొదలుపెట్టాలి", "दुकान शुरू")) return reply(language.text("plan"));
        return null;
    }

    private static String unknownStock(String words) {
        Matcher direct = Pattern.compile("^ (?:do (?:we|i) have|is there any) ([a-z][a-z \\-]{0,44}) $").matcher(words);
        if (!direct.matches()) return "";
        String name = direct.group(1).replaceFirst(" (?:in stock|on the shelf|left)$", "").trim();
        if (name.isEmpty() || name.matches(".*\\b(?:time|budget|space|customers|need|ways|ideas|permission|a|an|to)\\b.*")) return "";
        return name.substring(0, 1).toUpperCase(Locale.ROOT) + name.substring(1);
    }

    static Reply draft(Language language, ShopStore.Draft draft) {
        if (!draft.valid()) return reply(language.text("invalid"));
        String name = draft.product().label(language);
        String text = switch (draft.kind()) {
            case DEMAND -> draft.product().id().equals("milk")
                    ? language.text("milkMissed", draft.quantity() - draft.supplied())
                    : language.text("demandAnswer", draft.quantity() - draft.supplied(), name);
            case SALE -> language.text("saleDraft", name);
            case PRICE -> language.text("priceConfirm", name, money(draft.product().price()), money(draft.price()));
            case ORDER -> language.text("orderDraft", name);
        };
        return new Reply(text, draft);
    }

    private static Reply reply(String text) { return new Reply(text, null); }

    private static boolean has(String spacedWords, String phrase) {
        return !phrase.trim().isEmpty() && spacedWords.contains(" " + phrase + " ");
    }

    private static boolean contains(String words, String... alternatives) {
        for (String phrase : alternatives) if (words.contains(phrase)) return true;
        return false;
    }

    private static int first(String value, String... words) {
        int match = Integer.MAX_VALUE;
        for (String word : words) {
            int index = value.indexOf(word);
            if (index >= 0) match = Math.min(index, match);
        }
        return match == Integer.MAX_VALUE ? -1 : match;
    }

    private static final String[][] NUMBER_WORDS = {
            {"zero", "பூஜ்ஜியம்", "సున్నా", "शून्य"},
            {"one", "ஒன்று", "ஒரு", "ఒకటి", "एक"},
            {"two", "இரண்டு", "రెండు", "दो"},
            {"three", "மூன்று", "మూడు", "तीन"},
            {"four", "நான்கு", "నాలుగు", "चार"},
            {"five", "ஐந்து", "அஞ்சு", "ఐదు", "पाँच", "पांच"},
            {"six", "ஆறு", "ఆరు", "छह"},
            {"seven", "ஏழு", "ఏడు", "सात"},
            {"eight", "எட்டு", "ఎనిమిది", "आठ"},
            {"nine", "ஒன்பது", "తొమ్మిది", "नौ"},
            {"ten", "பத்து", "పది", "दस"}
    };
    private static final Pattern TOKENS = Pattern.compile("\\p{Nd}+(?:[.,]\\p{Nd}+)*|[\\p{L}\\p{M}]+");

    private static List<Long> amounts(String message) {
        List<Long> numbers = new ArrayList<>();
        Matcher matcher = TOKENS.matcher(message);
        while (matcher.find()) {
            String token = matcher.group();
            if (Character.isDigit(token.charAt(0))) {
                StringBuilder decimal = new StringBuilder();
                for (char ch : token.toCharArray()) if (ch != ',') decimal.append(ch == '.' ? "." : Character.toString('0' + Character.digit(ch, 10)));
                long amount = ShopStore.paise(decimal.toString());
                if (amount >= 0) numbers.add(amount);
                continue;
            }
            // Articles in Tamil and Telugu are excluded so a customer is not counted as a quantity.
            for (int i = 0; i < NUMBER_WORDS.length; i++) {
                for (String word : NUMBER_WORDS[i]) {
                    if (!word.equals("ஒரு") && token.equals(word)) numbers.add(i * 100L);
                }
            }
        }
        return numbers;
    }

    private static int whole(long amount) {
        return amount >= 0 && amount <= ShopStore.MAX_UNITS * 100L && amount % 100 == 0 ? (int) (amount / 100) : -1;
    }
}
