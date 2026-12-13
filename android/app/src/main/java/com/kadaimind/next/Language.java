package com.kadaimind.next;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

enum Language {
    EN("en-IN", "English", "English"),
    TA("ta-IN", "தமிழ்", "Tamil"),
    TE("te-IN", "తెలుగు", "Telugu"),
    HI("hi-IN", "हिन्दी", "Hindi");

    final String tag;
    final String label;
    final String modelName;
    private static final Map<String, String[]> TEXT = new HashMap<>();

    Language(String tag, String label, String modelName) {
        this.tag = tag;
        this.label = label;
        this.modelName = modelName;
    }

    Locale locale() { return Locale.forLanguageTag(tag); }

    String text(String key, Object... args) {
        String[] options = TEXT.get(key);
        if (options == null) throw new IllegalArgumentException("Unknown UI string: " + key);
        return args.length == 0 ? options[ordinal()] : String.format(locale(), options[ordinal()], args);
    }

    static Language from(String tag) {
        for (Language language : values()) if (language.tag.equals(tag)) return language;
        return EN;
    }

    static {
        addRows("""
            title|Your shop’s AI assistant|உங்கள் கடையின் AI உதவியாளர்|మీ దుకాణానికి AI సహాయకుడు|आपकी दुकान का AI सहायक
            subtitle|Ask about stock, sales, and what to buy next.|இருப்பு, விற்பனை, அடுத்து என்ன வாங்குவது என்று கேளுங்கள்.|స్టాక్, అమ్మకాలు, తర్వాత ఏం కొనాలో అడగండి.|स्टॉक, बिक्री और आगे क्या खरीदें, पूछें।
            setup|Set up my shop|என் கடையை அமை|నా దుకాణం ఏర్పాటు|मेरी दुकान सेट करें
            demo|Try a demo shop|மாதிரி கடையைத் திற|నమూనా దుకాణం చూడండి|नमूना दुकान देखें
            signin|Sign in|உள்நுழை|సైన్ ఇన్|साइन इन
            open|Open my shop|என் கடையைத் திற|నా దుకాణం తెరవండి|मेरी दुकान खोलें
            name|Shop name|கடையின் பெயர்|దుకాణం పేరు|दुकान का नाम
            owner|What should we call you?|உங்களை எப்படி அழைக்கலாம்?|మిమ్మల్ని ఏమని పిలవాలి?|हम आपको क्या बुलाएँ?
            mobile|Mobile number (optional)|கைபேசி எண் (விருப்பம்)|మొబైల్ నంబర్ (ఐచ్ఛికం)|मोबाइल नंबर (वैकल्पिक)
            localprofile|Your profile and shop records stay on this phone.|உங்கள் கடைப் பதிவுகள் இந்தக் கைபேசியில் சேமிக்கப்படும்.|మీ ప్రొఫైల్, దుకాణం రికార్డులు ఈ ఫోన్‌లో ఉంటాయి.|आपकी प्रोफ़ाइल और दुकान के रिकॉर्ड इसी फ़ोन पर रहते हैं।
            fillname|Enter a shop name and the name we should use for you.|கடையின் பெயரையும் உங்கள் பெயரையும் உள்ளிடுங்கள்.|దుకాణం పేరు, మీ పేరు నమోదు చేయండి.|दुकान का नाम और अपना नाम दर्ज करें।
            badphone|Enter a valid mobile number.|சரியான கைபேசி எண்ணை உள்ளிடுங்கள்.|సరైన మొబైల్ నంబర్ ఇవ్వండి.|मान्य मोबाइल नंबर दर्ज करें।
            welcome|Welcome, %s.|வணக்கம், %s.|స్వాగతం, %s.|नमस्ते, %s।
            today|Today|இன்று|ఈ రోజు|आज
            talk|Talk|பேசு|మాట్లాడండి|बात करें
            shop|My Shop|என் கடை|నా దుకాణం|मेरी दुकान
            voiceTitle|Talk to Kadai|கடையிடம் பேசுங்கள்|కడైతో మాట్లాడండి|कड़ै से बात करें
            voiceTap|Tap to talk|பேசத் தொடுங்கள்|మాట్లాడటానికి నొక్కండి|बोलने के लिए टैप करें
            listening|Listening…|கேட்கிறேன்…|వింటున్నాను…|सुन रहा हूँ…
            stop|Tap to stop|நிறுத்தத் தொடுங்கள்|ఆపడానికి నొక్కండి|रोकने के लिए टैप करें
            askVoice|Ask a question or tell me what happened at your shop.|கேள்வி கேளுங்கள் அல்லது கடையில் என்ன நடந்தது என்று சொல்லுங்கள்.|ఒక ప్రశ్న అడగండి లేదా మీ దుకాణంలో ఏమైందో చెప్పండి.|कोई सवाल पूछें या बताएं कि दुकान में क्या हुआ।
            heard|What I heard|நான் கேட்டது|నేను విన్నది|मैंने यह सुना
            type|Type a message|ஒரு செய்தியைத் தட்டச்சு செய்|సందేశం టైప్ చేయండి|संदेश लिखें
            send|Send|அனுப்பு|పంపండి|भेजें
            edit|Edit details|விவரங்களைத் திருத்து|వివరాలు మార్చండి|जानकारी बदलें
            read|Read aloud|சத்தமாகப் படி|చదివి వినిపించు|पढ़कर सुनाएँ
            micIssue|I couldn’t hear clearly. Try again or type your message.|தெளிவாகக் கேட்கவில்லை. மீண்டும் பேசுங்கள் அல்லது தட்டச்சு செய்யுங்கள்.|స్పష్టంగా వినిపించలేదు. మళ్లీ మాట్లాడండి లేదా టైప్ చేయండి.|आवाज़ साफ़ नहीं आई। फिर बोलें या अपना संदेश लिखें।
            micUnavailable|Android voice input couldn't use this language. Check your voice input language settings.|இந்த மொழியை Android குரல் உள்ளீட்டில் பயன்படுத்த முடியவில்லை. குரல் உள்ளீட்டு மொழி அமைப்புகளைச் சரிபார்க்கவும்.|ఈ భాషను Android వాయిస్ ఇన్‌పుట్‌లో ఉపయోగించలేకపోయాం. వాయిస్ భాష సెట్టింగ్‌లను చూడండి.|Android वॉइस इनपुट इस भाषा का इस्तेमाल नहीं कर पाया। वॉइस इनपुट की भाषा सेटिंग देखें।
            micPermission|Allow microphone access in Android app settings.|Android செயலி அமைப்புகளில் மைக் அனுமதி கொடுங்கள்.|Android యాప్ సెట్టింగ్‌లలో మైక్ అనుమతి ఇవ్వండి.|Android ऐप सेटिंग में माइक की अनुमति दें।
            ttsIssue|This language’s voice is unavailable. Check Android text-to-speech settings.|இந்த மொழிக்கான குரல் இல்லை. Android குரல் அமைப்புகளைச் சரிபார்க்கவும்.|ఈ భాషకు స్వరం అందుబాటులో లేదు. Android వాయిస్ సెట్టింగ్‌లు చూడండి.|इस भाषा की आवाज़ उपलब्ध नहीं है। Android की बोलने की सेटिंग देखें।
            stock|Products & stock|பொருட்களும் இருப்பும்|ఉత్పత్తులు, స్టాక్|उत्पाद और स्टॉक
            sales|Sales|விற்பனை|అమ్మకాలు|बिक्री
            credit|Customer credit|வாடிக்கையாளர் கடன்|కస్టమర్ బాకీ|ग्राहक उधार
            suppliers|Suppliers|சப்ளையர்கள்|సరఫరాదారులు|आपूर्तिकर्ता
            language|Language & voice|மொழியும் குரலும்|భాష, స్వరం|भाषा और आवाज़
            settings|Settings|அமைப்புகள்|సెట్టింగ్‌లు|सेटिंग
            back|Back|பின்செல்|వెనక్కి|वापस
            save|Save|சேமி|సేవ్ చేయండి|सहेजें
            cancel|Cancel|ரத்து செய்|రద్దు చేయండి|रद्द करें
            undo|Undo|செயலைத் திரும்பப்பெறு|రద్దు చేయండి|पूर्ववत करें
            close|Close|மூடு|మూసివేయండి|बंद करें
            preview|Play a voice preview|குரல் மாதிரியைக் கேள்|స్వరం నమూనా వినండి|आवाज़ का नमूना सुनें
            repeat|Read spoken replies aloud|பேசிக் கேட்ட பதில்களை வாசி|మాట్లాడి అడిగిన జవాబులను చదువు|बोले गए सवालों के जवाब सुनाएँ
            mode|AI connection|AI இணைப்பு|AI కనెక్షన్|AI कनेक्शन
            local|On-device shop tools|கைபேசியில் கடை கருவிகள்|ఫోన్‌లో దుకాణ సాధనాలు|फ़ोन पर दुकान के टूल
            keyMissing|Connect OpenAI or Gemini in Settings for open-ended chat. You can ask about stock or missed demand now.|விரிவாகப் பேச அமைப்புகளில் AI சேவையை இணைக்கவும். இப்போதே இருப்பு அல்லது நிறைவேறாத தேவை பற்றிக் கேட்கலாம்.|విస్తృత సంభాషణకు సెట్టింగ్‌లలో AI సేవను కనెక్ట్ చేయండి. స్టాక్ లేదా తీరని డిమాండ్ గురించి ఇప్పుడే అడగవచ్చు.|खुली बातचीत के लिए सेटिंग में AI सेवा जोड़ें। स्टॉक या अधूरी माँग के बारे में अभी पूछ सकते हैं।
            thinking|Working on it…|பார்க்கிறேன்…|చూస్తున్నాను…|देख रहा हूँ…
            promptStock|Do we have milk?|பால் இருக்கிறதா?|పాలు ఉన్నాయా?|दूध है?
            promptDemand|A customer asked for 10 milk packets. I sold 4.|ஒரு வாடிக்கையாளர் 10 பால் பாக்கெட் கேட்டார். 4 விற்றேன்.|ఒక కస్టమర్ 10 పాల ప్యాకెట్లు అడిగారు. 4 అమ్మాను.|ग्राहक ने 10 दूध के पैकेट माँगे। मैंने 4 बेचे।
            promptPlan|What shop could I start with a small budget?|குறைந்த பட்ஜெட்டில் என்ன கடை ஆரம்பிக்கலாம்?|తక్కువ బడ్జెట్‌తో ఏ దుకాణం మొదలుపెట్టాలి?|कम बजट में कौन सी दुकान शुरू करूँ?
            salesToday|Sales today|இன்றைய விற்பனை|ఈ రోజు అమ్మకాలు|आज की बिक्री
            low|Low stock|குறைந்த இருப்பு|తక్కువ స్టాక్|कम स्टॉक
            missed|Unfilled demand|பூர்த்தியாகாத தேவை|అందని డిమాండ్|अधूरी माँग
            requested|Requested|கேட்டது|అడిగినవి|माँगे गए
            supplied|Supplied|கொடுத்தது|ఇచ్చినవి|दिए गए
            unfilled|Unfilled|பூர்த்தியாகாதது|ఇవ్వలేనివి|अधूरे
            reviewDemand|Review %s request|%s தேவையைச் சரிபார்|%s అభ్యర్థన పరిశీలించండి|%s की माँग जाँचें
            demandAnswer|%s %s units went unfilled.|%s அளவு %s தேவை பூர்த்தியாகவில்லை.|%s %s యూనిట్లు ఇవ్వలేకపోయారు.|%s %s इकाइयों की माँग अधूरी रही।
            milkMissed|%s milk packets went unfilled.|%s பால் பாக்கெட்டுகள் கொடுக்க முடியவில்லை.|%s పాల ప్యాకెట్లు ఇవ్వలేకపోయారు.|दूध के %s पैकेट की माँग अधूरी रही।
            saveDemand|Save request|தேவையைச் சேமி|అభ్యర్థన సేవ్ చేయండి|माँग सहेजें
            saveSale|Save sale|விற்பனையைச் சேமி|అమ్మకం సేవ్ చేయండి|बिक्री सहेजें
            saleDraft|Review sale of %s|%s விற்பனையைச் சரிபார்|%s అమ్మకం పరిశీలించండి|%s की बिक्री जाँचें
            priceDraft|Review %s price|%s விலையைச் சரிபார்|%s ధర పరిశీలించండి|%s की कीमत जाँचें
            priceConfirm|%s price would change from %s to %s.|%s விலை %s இலிருந்து %s ஆகும்.|%s ధర %s నుంచి %s అవుతుంది.|%s की कीमत %s से %s होगी।
            oldPrice|Current price|தற்போதைய விலை|ప్రస్తుత ధర|मौजूदा कीमत
            newPrice|New price|புதிய விலை|కొత్త ధర|नई कीमत
            orderDraft|Review order for %s|%s ஆர்டரைச் சரிபார்|%s ఆర్డర్ పరిశీలించండి|%s का ऑर्डर जाँचें
            saveOrder|Save order draft|ஆர்டர் வரைவைச் சேமி|ఆర్డర్ ముసాయిదా సేవ్ చేయండి|ऑर्डर का मसौदा सहेजें
            orderSaved|Order draft saved on this phone.|ஆர்டர் வரைவு கைபேசியில் சேமிக்கப்பட்டது.|ఆర్డర్ ముసాయిదా ఈ ఫోన్‌లో సేవ్ అయింది.|ऑर्डर का मसौदा इस फ़ोन पर सहेजा गया।
            supplierName|Supplier|சப்ளையர்|సరఫరాదారు|आपूर्तिकर्ता
            total|Total|மொத்தம்|మొత్తం|कुल
            qty|Quantity|அளவு|పరిమాణం|मात्रा
            product|Product|பொருள்|ఉత్పత్తి|उत्पाद
            price|Selling price (₹)|விற்பனை விலை (₹)|అమ్మకం ధర (₹)|बिक्री मूल्य (₹)
            addProduct|Add product|பொருளைச் சேர்|ఉత్పత్తి జోడించండి|उत्पाद जोड़ें
            addCredit|Add credit entry|கடன் பதிவைச் சேர்|బాకీ నమోదు చేయండి|उधार दर्ज करें
            addSupplier|Add supplier|சப்ளையரைச் சேர்|సరఫరాదారు జోడించండి|आपूर्तिकर्ता जोड़ें
            customer|Customer name|வாடிக்கையாளர் பெயர்|కస్టమర్ పేరు|ग्राहक का नाम
            amount|Amount (₹)|தொகை (₹)|మొత్తం (₹)|राशि (₹)
            saved|Saved on this phone|இந்தக் கைபேசியில் சேமித்தோம்|ఈ ఫోన్‌లో సేవ్ అయింది|इस फ़ोन पर सहेजा गया
            undone|Change undone|செயல் திரும்பப்பெறப்பட்டது|మార్పు రద్దయింది|बदलाव वापस लिया गया
            redo|Stock or price has changed. Review the latest values.|இருப்பு அல்லது விலை மாறியுள்ளது. மீண்டும் சரிபார்க்கவும்.|స్టాక్ లేదా ధర మారింది. తాజా విలువలు చూడండి.|स्टॉक या कीमत बदल गई। नई जानकारी जाँचें।
            empty|No entries yet|இதுவரை பதிவுகள் இல்லை|ఇంకా నమోదులు లేవు|अभी कोई प्रविष्टि नहीं
            invalid|Check the quantities and details, then try again.|அளவுகளையும் விவரங்களையும் சரிபார்த்து மீண்டும் முயலுங்கள்.|పరిమాణం, వివరాలు చూసి మళ్లీ ప్రయత్నించండి.|मात्रा और जानकारी जाँचकर फिर कोशिश करें।
            currentStock|%s has %s units in stock.|%s இருப்பில் %s அலகுகள் உள்ளன.|%s స్టాక్‌లో %s యూనిట్లు ఉన్నాయి.|%s की %s इकाइयाँ स्टॉक में हैं।
            currentPrice|%s is priced at %s.|%s விலை %s.|%s ధర %s.|%s की कीमत %s है।
            shortfall|For %s units of %s, you need %s more. There are %s in stock.|%s அளவு %s கொடுக்க இன்னும் %s வேண்டும். இருப்பில் %s உள்ளது.|%s యూనిట్ల %s కోసం ఇంకా %s కావాలి. స్టాక్‌లో %s ఉన్నాయి.|%s इकाई %s देने के लिए %s और चाहिए। स्टॉक में %s हैं।
            enough|There are %s units of %s in stock. That covers the request for %s.|இருப்பில் %s அளவு %s உள்ளது. கேட்ட %s அளவுக்குப் போதும்.|స్టాక్‌లో %s యూనిట్ల %s ఉంది. అడిగిన %sకు సరిపోతుంది.|स्टॉक में %s इकाई %s हैं। यह %s की माँग के लिए काफ़ी हैं।
            askProduct|Which product are you asking about?|எந்தப் பொருளைப் பற்றிக் கேட்கிறீர்கள்?|ఏ ఉత్పత్తి గురించి అడుగుతున్నారు?|आप किस उत्पाद की बात कर रहे हैं?
            priceClarify|Should I add %s to the current price or set the price to %s?|தற்போதைய விலையில் %s சேர்க்கவா, அல்லது புதிய விலையை %s ஆக வைக்கவா?|ప్రస్తుత ధరకు %s కలపాలా లేదా ధరను %sగా పెట్టాలా?|मौजूदा कीमत में %s जोड़ें या कीमत %s कर दें?
            priceConflict|%s currently costs %s. What should the final price be?|%s தற்போதைய விலை %s. புதிய விலை என்ன?|%s ప్రస్తుత ధర %s. కొత్త ధర ఎంత?|%s की मौजूदा कीमत %s है। नई कीमत कितनी रखें?
            stockSummary|Today’s sales are %s. %s products are low on stock.|இன்றைய விற்பனை %s. %s பொருட்களின் இருப்பு குறைவு.|ఈ రోజు అమ్మకాలు %s. %s ఉత్పత్తుల స్టాక్ తక్కువగా ఉంది.|आज की बिक्री %s है। %s उत्पादों का स्टॉक कम है।
            plan|Start by checking what nearby customers buy repeatedly. Pick one product category, buy a small test batch, and track sales and costs for a week. What budget and space do you have?|அருகில் உள்ளவர்கள் அடிக்கடி என்ன வாங்குகிறார்கள் என்று அறியுங்கள். ஒரு பொருள் வகையைத் தேர்வு செய்து சிறிய அளவில் வாங்கி, ஒரு வாரம் விற்பனையையும் செலவையும் பதிவு செய்யுங்கள். உங்கள் பட்ஜெட்டும் இடமும் என்ன?|దగ్గరలోని వినియోగదారులు తరచూ ఏం కొంటారో చూడండి. ఒక రకం సరుకు చిన్న మొత్తంలో కొని, వారం పాటు అమ్మకాలు, ఖర్చులు రాయండి. మీ బడ్జెట్, స్థలం ఎంత?|देखें कि आस-पास के ग्राहक बार-बार क्या खरीदते हैं। एक श्रेणी का थोड़ा माल लेकर हफ़्ते भर बिक्री और खर्च लिखें। आपका बजट और जगह कितनी है?
            greeting|Ask me about your shop or tell me what you’d like to do.|உங்கள் கடையைப் பற்றிக் கேளுங்கள் அல்லது என்ன செய்ய விரும்புகிறீர்கள் என்று சொல்லுங்கள்.|మీ దుకాణం గురించి అడగండి లేదా ఏం చేయాలనుకుంటున్నారో చెప్పండి.|अपनी दुकान के बारे में पूछें या बताएं कि आप क्या करना चाहते हैं।
            signout|Return to welcome|வரவேற்புப் பக்கத்திற்குச் செல்|స్వాగత పేజీకి వెళ్లండి|स्वागत स्क्रीन पर लौटें
            recorded|Saved entries|சேமித்த பதிவுகள்|సేవ్ చేసిన నమోదులు|सहेजी गई प्रविष्टियाँ
            localOnly|On this phone|இந்தக் கைபேசியில்|ఈ ఫోన్‌లో|इस फ़ोन पर
            demoName|Sri Lakshmi Stores|ஸ்ரீ லட்சுமி ஸ்டோர்ஸ்|శ్రీ లక్ష్మి స్టోర్స్|श्री लक्ष्मी स्टोर्स
            meena|Meena|மீனா|మీనా|मीना
            stockUnit|%s in stock|இருப்பு %s|స్టాక్ %s|स्टॉक में %s
            reviewAdvice|Check the details before saving.|சேமிப்பதற்கு முன் விவரங்களைச் சரிபாருங்கள்.|సేవ్ చేసే ముందు వివరాలు చూడండి.|सहेजने से पहले जानकारी जाँचें।
            storeError|Couldn’t save on this phone. Try again.|இந்தக் கைபேசியில் சேமிக்க முடியவில்லை. மீண்டும் முயலுங்கள்.|ఈ ఫోన్‌లో సేవ్ చేయలేకపోయాం. మళ్లీ ప్రయత్నించండి.|इस फ़ोन पर सहेजा नहीं जा सका। फिर कोशिश करें।
            talkTitleShort|Talk to Kadai|கடையுடன் பேசு|కడైతో మాట్లాడండి|कड़ै से बात करें
            typeShort|Message Kadai|செய்தி எழுதுங்கள்|సందేశం రాయండి|संदेश लिखें
            editShort|Edit|திருத்து|మార్చండి|बदलें
            friendlyHello|Hello! What’s happening at your shop today?|வணக்கம்! இன்று உங்கள் கடையில் என்ன நடக்கிறது?|నమస్తే! ఈ రోజు మీ దుకాణంలో ఏం జరుగుతోంది?|नमस्ते! आज आपकी दुकान में क्या चल रहा है?
            abilities|I can prepare a bill for you to review and save in Billing, check stock, record credit, and help you add products. You can open shop records by voice.|நீங்கள் சரிபார்த்துச் சேமிக்க பில்லைத் தயாரிக்கலாம். இருப்பைப் பார்க்க, கடனைப் பதிவு செய்ய, புதிய பொருட்களைச் சேர்க்க உதவுவேன். குரலால் கடைப் பதிவுகளைத் திறக்கலாம்.|మీరు చూసి సేవ్ చేయడానికి బిల్లు సిద్ధం చేయగలను. స్టాక్ చూడటం, బాకీ నమోదు, ఉత్పత్తులు జోడించడంలో సహాయపడతాను. స్వరంతో రికార్డులు తెరవచ్చు.|मैं बिल तैयार कर सकता हूँ, जिसे आप बिलिंग में जाँचकर सहेज सकते हैं। मैं स्टॉक देख सकता हूँ, उधार दर्ज कर सकता हूँ और उत्पाद जोड़ने में मदद कर सकता हूँ। आवाज़ से रिकॉर्ड खोल सकते हैं।
            milkName|Milk|பால்|పాలు|दूध
            stockMissing|I don’t have a stock record for %s yet. Add it under My Shop → Products & stock.|%s பற்றிய இருப்புப் பதிவு இன்னும் இல்லை. என் கடை → பொருட்களும் இருப்பும் பகுதியில் சேர்க்கவும்.|%s స్టాక్ రికార్డు ఇంకా లేదు. నా దుకాణం → ఉత్పత్తులు, స్టాక్‌లో జోడించండి.|%s का स्टॉक रिकॉर्ड अभी मौजूद नहीं है। मेरी दुकान → उत्पाद और स्टॉक में जोड़ें।
            aiVerifySave|Verify and save|சரிபார்த்துச் சேமி|పరీక్షించి సేవ్ చేయండి|जाँचकर सहेजें
            aiSettings|Open AI settings|AI அமைப்புகளைத் திற|AI సెట్టింగ్‌లు తెరవండి|AI सेटिंग खोलें
            aiRetry|Try again|மீண்டும் முயலுங்கள்|మళ్లీ ప్రయత్నించండి|फिर कोशिश करें
            customVoice|Kadai’s voice|கடையின் குரல்|కడై స్వరం|कड़ै की आवाज़
            voiceSample|Play the saved voice sample|சேமித்த குரல் மாதிரியைக் கேள்|సేవ్ చేసిన స్వరం వినండి|सहेजी हुई आवाज़ सुनें
            voiceSampleError|Couldn’t play the voice sample.|குரல் மாதிரியை இயக்க முடியவில்லை.|స్వరం నమూనా ప్లే కాలేదు.|आवाज़ का नमूना नहीं चल सका।
            voiceDevice|Replies currently use your phone’s voice.|பதில்களுக்கு உங்கள் கைபேசியின் குரல் பயன்படுகிறது.|జవాబులకు ప్రస్తుతం ఫోన్ స్వరం వాడుతోంది.|जवाब अभी फ़ोन की आवाज़ में सुनाए जाते हैं।
            voiceConfigured|Custom voice saved. Test a new reply below.|தனிப்பயன் குரல் சேமிக்கப்பட்டது. கீழே புதிய பதிலைச் சோதிக்கவும்.|అనుకూల స్వరం సేవ్ అయింది. కింద కొత్త జవాబును పరీక్షించండి.|कस्टम आवाज़ सहेजी गई। नीचे नया जवाब सुनकर जाँचें।
            voiceVerified|Custom voice ready|தனிப்பயன் குரல் தயார்|అనుకూల స్వరం సిద్ధం|कस्टम आवाज़ तैयार है
            voiceFallback|Custom voice couldn’t connect. Check its key and Voice ID. Phone voice is available.|தனிப்பயன் குரலுடன் இணைக்க முடியவில்லை. விசையையும் குரல் அடையாளத்தையும் சரிபார்க்கவும். கைபேசிக் குரல் உள்ளது.|అనుకూల స్వరం కనెక్ట్ కాలేదు. కీ, Voice ID తనిఖీ చేయండి. ఫోన్ స్వరం ఉంది.|कस्टम आवाज़ से संपर्क नहीं हो सका। कुंजी और Voice ID जाँचें। फ़ोन की आवाज़ उपलब्ध है।
            voiceConnect|Connect the ElevenLabs voice|ElevenLabs குரலை இணை|ElevenLabs స్వరాన్ని కనెక్ట్ చేయండి|ElevenLabs आवाज़ जोड़ें
            voiceChange|Edit voice connection|குரல் இணைப்பைத் திருத்து|స్వరం కనెక్షన్ మార్చండి|आवाज़ का कनेक्शन बदलें
            voiceRemove|Disconnect custom voice|தனிப்பயன் குரலைத் துண்டி|అనుకూల స్వరం తొలగించండి|कस्टम आवाज़ हटाएँ
            voiceId|ElevenLabs Voice ID|ElevenLabs குரல் அடையாளம்|ElevenLabs Voice ID|ElevenLabs Voice ID
            voiceKey|ElevenLabs API key|ElevenLabs API விசை|ElevenLabs API కీ|ElevenLabs API कुंजी
            voiceHelp|Use the Voice ID of your saved ElevenLabs voice and a key with Text to Speech access. Reply text is sent to ElevenLabs to generate audio.|நீங்கள் சேமித்த ElevenLabs குரலின் அடையாளத்தையும் உரையைக் குரலாக்கும் அனுமதியுள்ள விசையையும் பயன்படுத்தவும். பதில்களின் உரை ElevenLabs-க்கு அனுப்பப்படும்.|సేవ్ చేసిన ElevenLabs Voice ID, Text to Speech అనుమతి ఉన్న కీ వాడండి. ఆడియో కోసం జవాబు ElevenLabsకు పంపబడుతుంది.|सहेजी हुई ElevenLabs आवाज़ का Voice ID और Text to Speech की अनुमति वाली कुंजी लगाएँ। ऑडियो के लिए जवाब ElevenLabs को भेजा जाता है।
            voiceTest|Test a new voice reply|புதிய குரல் பதிலைச் சோதி|కొత్త స్వర జవాబు పరీక్షించండి|नया बोला हुआ जवाब जाँचें
            voiceTamilPreview|Preview Tamil voice|தமிழ்க் குரலைக் கேளுங்கள்|తమిళ స్వరం వినండి|तमिल आवाज़ सुनें
            voiceTamilId|Tamil Voice ID|தமிழ்க் குரல் அடையாளம்|తమిళ Voice ID|तमिल Voice ID
            voiceTamilHelp|Use an ElevenLabs voice with a native Tamil accent. Leave this blank to use your main custom voice.|இயல்பான தமிழ் உச்சரிப்புள்ள ElevenLabs குரலைப் பயன்படுத்துங்கள். வழக்கமான தனிப்பயன் குரலைப் பயன்படுத்த இதைக் காலியாக விடுங்கள்.|సహజమైన తమిళ ఉచ్చారణ ఉన్న ElevenLabs స్వరాన్ని వాడండి. మీ ప్రధాన స్వరాన్ని వాడాలంటే ఖాళీగా ఉంచండి.|स्वाभाविक तमिल उच्चारण वाली ElevenLabs आवाज़ चुनें। अपनी मुख्य कस्टम आवाज़ के लिए इसे खाली छोड़ें।
            voiceTamilUnavailable|Tamil audio is unavailable. Check the Tamil voice in your phone’s text-to-speech settings.|தமிழ்க் குரல் இப்போது கிடைக்கவில்லை. கைபேசியின் உரையைக் குரலாக்கும் அமைப்பில் தமிழ்க் குரலைச் சரிபாருங்கள்.|తమిళ ఆడియో అందుబాటులో లేదు. ఫోన్ టెక్స్ట్-టు-స్పీచ్ సెట్టింగ్‌లలో తమిళ స్వరాన్ని తనిఖీ చేయండి.|तमिल ऑडियो उपलब्ध नहीं है। फ़ोन की टेक्स्ट-टू-स्पीच सेटिंग में तमिल आवाज़ जाँचें।
            voiceGenerating|Preparing a voice reply…|குரல் பதில் தயாராகிறது…|స్వర జవాబు సిద్ధమవుతోంది…|बोला हुआ जवाब तैयार हो रहा है…
            voiceTestText|Hi, I’m Kadai. There are four milk packets in stock, at thirty-three rupees each.|வணக்கம்! நான் கடை. நம்ம கடையில நாலு பால் பாக்கெட் இருக்கு. ஒரு பாக்கெட் முப்பத்து மூணு ரூபாய். இன்னைக்கு அரிசி இருப்பையும் பார்க்கலாமா?|నమస్తే, నేను కడై. స్టాక్‌లో నాలుగు పాల ప్యాకెట్లు ఉన్నాయి. ఒక్కోటి ముప్పై మూడు రూపాయలు.|नमस्ते, मैं कड़ै हूँ। स्टॉक में दूध के चार पैकेट हैं। एक पैकेट तैंतीस रुपये का है।
            bills|Bills|பில்கள்|బిల్లులు|बिल
            newBill|New bill|புதிய பில்|కొత్త బిల్లు|नया बिल
            billByVoice|Bill by voice|குரலில் பில் போடு|స్వరంతో బిల్లు చేయి|आवाज़ से बिल बनाएं
            billEmpty|Add a product before making a bill.|பில் போடும் முன் ஒரு பொருளைச் சேர்க்கவும்.|బిల్లు చేసే ముందు ఉత్పత్తిని జోడించండి.|बिल बनाने से पहले उत्पाद जोड़ें।
            addItem|Add another item|இன்னொரு பொருள் சேர்|మరో వస్తువు చేర్చండి|एक और सामान जोड़ें
            removeItem|Remove item|பொருளை நீக்கு|వస్తువును తీసివేయండి|सामान हटाएँ
            reviewBill|Review bill|பில்லைச் சரிபார்|బిల్లును తనిఖీ చేయండి|बिल जाँचें
            paymentMethod|Recorded payment method|பதிவு செய்யும் பணமுறை|నమోదు చేసే చెల్లింపు విధానం|भुगतान का दर्ज तरीका
            cash|Cash|ரொக்கம்|నగదు|नकद
            upi|UPI|UPI|UPI|UPI
            card|Card|அட்டை|కార్డు|कार्ड
            creditTender|On credit|கடனில்|బాకీగా|उधार
            recordedTender|Payment unspecified|பணமுறை குறிப்பிடவில்லை|చెల్లింపు విధానం చెప్పలేదు|भुगतान का तरीका दर्ज नहीं
            billDetails|%s. Total %s. %s.|%s. மொத்தம் %s. %s.|%s. మొత్తం %s. %s.|%s। कुल %s। %s।
            productDetails|%s, %s in stock at %s each.|%s, இருப்பு %s, ஒன்றின் விலை %s.|%s స్టాక్ %s, ఒక్కోటి %s.|%s, स्टॉक %s, प्रति इकाई %s।
            stockDetails|%s stock set to %s.|%s இருப்பு %s.|%s స్టాక్ %sకి మార్చబడింది.|%s का स्टॉक %s।
            creditDetails|%s credit for %s.|%2$s பெயரில் %1$s கடன்.|%2$s పేరుపై %1$s బాకీ.|%2$s के नाम %1$s उधार।
            creditPaymentDetails|%s credit repayment from %s.|%2$s செலுத்திய கடன் தொகை %1$s.|%2$s చెల్లించిన బాకీ %1$s.|%2$s से उधार की %1$s वापसी।
            creditTooMuch|That payment exceeds the customer’s recorded balance. Check the name and amount.|இந்தத் தொகை வாடிக்கையாளரின் கடனை விட அதிகம். பெயரையும் தொகையையும் சரிபார்க்கவும்.|ఈ మొత్తం కస్టమర్ బాకీ కంటే ఎక్కువ. పేరు, మొత్తం తనిఖీ చేయండి.|यह रकम ग्राहक के दर्ज उधार से ज़्यादा है। नाम और रकम जाँचें।
            creditReceived|Received %s|பெற்றது %s|అందింది %s|%s मिला
            billTotal|Total %s|மொத்தம் %s|మొత్తం %s|कुल %s
            creditBalance|Recorded credit for %s is %s.|%s பெயரில் தற்போது %s கடன் பதிவு உள்ளது.|%s పేరుపై నమోదైన బాకీ %s.|%s के नाम दर्ज उधार %s है।
            billCheck|The requested quantities exceed current stock, or a price changed. Check the items and try again.|கேட்ட அளவு இருப்பைவிட அதிகம் அல்லது விலை மாறிவிட்டது. பொருட்களைச் சரிபார்த்து மீண்டும் முயலுங்கள்.|అడిగిన పరిమాణం స్టాక్ కంటే ఎక్కువ లేదా ధర మారింది. వస్తువులు చూసి మళ్లీ ప్రయత్నించండి.|मात्रा स्टॉक से अधिक है या कीमत बदल गई है। सामान की जाँच करके फिर कोशिश करें।
            productExists|A product with that name already exists. Say “set stock” or “change the price” to update it.|அந்தப் பெயரில் பொருள் உள்ளது. மாற்ற இருப்பையோ விலையையோ சொல்லுங்கள்.|ఆ పేరుతో ఉత్పత్తి ఉంది. మార్చడానికి స్టాక్ లేదా ధర చెప్పండి.|उस नाम का उत्पाद मौजूद है। स्टॉक या कीमत बदलने के लिए बताएं।
            billSavedShort|Bill %s saved. Total %s.|பில் %s சேமிக்கப்பட்டது. மொத்தம் %s.|బిల్లు %s సేవ్ అయింది. మొత్తం %s.|बिल %s सहेजा गया। कुल %s।
            counterSaved|Saved. %s|சேமிக்கப்பட்டது. %s|సేవ్ అయింది. %s|सहेजा गया। %s
            saySave|Say “save” to confirm or “cancel” to discard.|உறுதிப்படுத்த “சேமி” அல்லது நீக்க “ரத்து செய்” என்று சொல்லுங்கள்.|నిర్ధారించడానికి “సేవ్ చేయి” లేదా రద్దు చేయడానికి “రద్దు చేయి” అనండి.|पुष्टि के लिए “सहेजो” या हटाने के लिए “रद्द करो” कहें।
            nothingToSave|There’s no change waiting to be saved.|சேமிக்க வேண்டிய மாற்றம் எதுவும் இல்லை.|సేవ్ చేయాల్సిన మార్పు లేదు.|सहेजने के लिए कोई बदलाव नहीं है।
            nothingToUndo|There’s no recent change to undo.|திரும்பப்பெற அண்மைய மாற்றம் இல்லை.|రద్దు చేయడానికి ఇటీవలి మార్పు లేదు.|वापस लेने के लिए हाल का बदलाव नहीं है।
            cancelled|Cancelled the pending change.|சேமிக்காத மாற்றத்தை ரத்து செய்தேன்.|పెండింగ్ మార్పు రద్దయింది.|लंबित बदलाव रद्द कर दिया।
            rushStart|Start rush mode|பரபரப்பு நேரப் பயன்முறை|రష్ మోడ్ ప్రారంభించండి|रश मोड शुरू करें
            rushStop|Stop rush mode|பயன்முறையை நிறுத்து|రష్ మోడ్ ఆపండి|रश मोड बंद करें
            rushOn|Rush mode on|பரபரப்பு நேரப் பயன்முறை இயங்குகிறது|రష్ మోడ్ ఆన్‌లో ఉంది|रश मोड चालू है
            rushPaused|Rush mode paused.|பரபரப்பு நேரப் பயன்முறை நிறுத்தப்பட்டது.|రష్ మోడ్ ఆగింది.|रश मोड रुक गया।
            clearChat|Clear recent chat|சமீப உரையாடலை அழி|ఇటీవలి చాట్ తొలగించండి|हाल की चैट मिटाएँ
            clearChatExplain|Clear this shop’s recent chat and conversation context?|இந்தக் கடையின் சமீப உரையாடலை அழிக்கவா?|ఈ దుకాణం ఇటీవలి చాట్‌ను తొలగించాలా?|इस दुकान की हाल की चैट मिटाएँ?
            chatCleared|Recent chat cleared.|சமீப உரையாடல் அழிக்கப்பட்டது.|ఇటీవలి చాట్ తొలగించబడింది.|हाल की चैट मिटा दी गई।
            """);
        addRows("""
            billVoiceExample|Say “Bill 2 milk and 1 rice, cash” to prepare a draft. Review it and tap Save bill in Billing.|“பில் போடு 2 பால் மற்றும் 1 அரிசி ரொக்கம்” என்று சொன்னால் வரைவு தயாராகும். பில் திரையில் பார்த்துச் சேமிக்கவும்.|“బిల్లు చేయి 2 పాలు మరియు 1 బియ్యం నగదు” అని చెబితే ముసాయిదా సిద్ధమవుతుంది. బిల్లింగ్‌లో చూసి సేవ్ చేయండి.|“बिल बनाओ 2 दूध और 1 चावल नकद” कहकर मसौदा बनाएँ। बिलिंग में जाँचकर सहेजें।
            micService|Android couldn't start voice input. Check your phone's speech service or use your keyboard mic.|Android குரல் உள்ளீட்டைத் தொடங்க முடியவில்லை. கைபேசியின் குரல் சேவையைச் சரிபாருங்கள் அல்லது விசைப்பலகை மைக்கைப் பயன்படுத்துங்கள்.|Android వాయిస్ ఇన్‌పుట్ ప్రారంభం కాలేదు. ఫోన్ స్పీచ్ సేవను చూడండి లేదా కీబోర్డ్ మైక్ వాడండి.|Android वॉइस इनपुट शुरू नहीं कर पाया। फ़ोन की स्पीच सेवा देखें या कीबोर्ड का माइक इस्तेमाल करें।
            micAudio|Android couldn't record audio. Check that microphone access is on.|Android ஒலியைப் பதிவு செய்ய முடியவில்லை. மைக் அணுகல் இயக்கப்பட்டுள்ளதா என்று பாருங்கள்.|Android ఆడియోను రికార్డ్ చేయలేకపోయింది. మైక్ యాక్సెస్ ఆన్‌లో ఉందో చూడండి.|Android आवाज़ रिकॉर्ड नहीं कर पाया। देखें कि माइक ऐक्सेस चालू है।
            micNetwork|Voice input couldn't connect. Check your internet and try again.|குரல் உள்ளீட்டை இணைக்க முடியவில்லை. இணையத்தைச் சரிபார்த்து மீண்டும் முயலுங்கள்.|వాయిస్ ఇన్‌పుట్ కనెక్ట్ కాలేదు. ఇంటర్నెట్ చూసి మళ్లీ ప్రయత్నించండి.|वॉइस इनपुट कनेक्ट नहीं हो पाया। इंटरनेट जाँचकर फिर कोशिश करें।
            micBusy|Android voice input is busy. Wait a moment and try again.|Android குரல் உள்ளீடு இப்போது பிஸியாக உள்ளது. சிறிது நேரத்தில் மீண்டும் முயலுங்கள்.|Android వాయిస్ ఇన్‌పుట్ బిజీగా ఉంది. కాసేపు ఆగి మళ్లీ ప్రయత్నించండి.|Android वॉइस इनपुट व्यस्त है। थोड़ी देर बाद फिर कोशिश करें।
            micSettings|Open app settings|செயலி அமைப்புகளைத் திற|యాప్ సెట్టింగ్‌లు తెరవండి|ऐप सेटिंग खोलें
            micDictate|Use Android dictation|Android குரல் உள்ளீட்டைப் பயன்படுத்து|Android డిక్టేషన్ వాడండి|Android डिक्टेशन इस्तेमाल करें
            micDictated|Check the text, then tap Send.|உரையைச் சரிபார்த்து அனுப்பு என்பதைத் தொடுங்கள்.|వచనం చూసి పంపండి నొక్కండి.|लिखे हुए संदेश को जाँचें और भेजें दबाएँ।
            productVoiceExample|Say the name, opening stock, and selling price. For example, “Add product turmeric, stock 10, price 40 rupees.”|பெயர், தொடக்க இருப்பு, விலையைச் சொல்லுங்கள். “பொருள் சேர் மஞ்சள் இருப்பு 10 விலை 40” என்று சொல்லலாம்.|పేరు, ప్రారంభ స్టాక్, ధర చెప్పండి. “ఉత్పత్తి జోడించు పసుపు స్టాక్ 10 ధర 40” అనండి.|नाम, शुरुआती स्टॉक और बिक्री कीमत बताएं। कहें “उत्पाद जोड़ो हल्दी स्टॉक 10 कीमत 40।”
            creditVoiceExample|Tell me the customer and amount. For example, “Add credit Ravi, 150 rupees.”|வாடிக்கையாளர் பெயரையும் தொகையையும் சொல்லுங்கள். “கடன் பதிவு ரவி 150 ரூபாய்” என்று சொல்லலாம்.|కస్టమర్ పేరు, మొత్తం చెప్పండి. “బాకీ నమోదు రవి 150 రూపాయలు” అనండి.|ग्राहक का नाम और रकम बताएं। कहें “उधार दर्ज करो रवि 150 रुपये।”
            tourProgress|Step %d of %d|படி %d / %d|దశ %d / %d|चरण %d / %d
            tourWelcomeTitle|Welcome to KadaiMind|KadaiMind-க்கு வரவேற்கிறோம்|KadaiMind‌కు స్వాగతం|KadaiMind में आपका स्वागत है
            tourWelcomeDescription|Get to know your shop’s daily tools. Swipe the photo or tap Continue for a quick tour.|கடையின் தினசரி வசதிகளைப் பாருங்கள். படத்தை இடப்புறம் நகர்த்தவும் அல்லது தொடரவும் என்பதைத் தொடவும்.|దుకాణానికి రోజూ అవసరమైన సాధనాలు చూడండి. ఫోటోను స్వైప్ చేయండి లేదా కొనసాగించండి నొక్కండి.|दुकान के रोज़मर्रा के कामों की झलक देखें। फ़ोटो स्वाइप करें या आगे बढ़ें पर टैप करें।
            tourTodayTitle|See your shop at a glance|ஒரே பார்வையில் உங்கள் கடை|ఒక్క చూపులో మీ దుకాణం|एक नज़र में अपनी दुकान
            tourTodayDescription|See today’s sales and stock alerts. Open My Shop for products, bills and customer credit.|இன்றைய விற்பனையையும் இருப்பு எச்சரிக்கைகளையும் பாருங்கள். பொருட்கள், பில்கள், கடனுக்கு என் கடையைத் திறக்கவும்.|ఈ రోజు అమ్మకాలు, స్టాక్ హెచ్చరికలు చూడండి. వస్తువులు, బిల్లులు, బాకీల కోసం నా దుకాణం తెరవండి.|आज की बिक्री और स्टॉक अलर्ट देखें। सामान, बिल और उधार के लिए मेरी दुकान खोलें।
            tourTodayPath|Today • My Shop|இன்று • என் கடை|ఈ రోజు • నా దుకాణం|आज • मेरी दुकान
            tourBillingTitle|Make a bill at the counter|கவுண்டரில் பில் போடுங்கள்|కౌంటర్ వద్ద బిల్లు చేయండి|काउंटर पर बिल बनाएँ
            tourBillingDescription|Choose products and quantities. Kadai checks stock and the total while you work. Review the bill and tap Save bill.|பொருட்களையும் அளவையும் தேர்வு செய்யுங்கள். இருப்பையும் மொத்தத்தையும் Kadai சரிபார்க்கும். பில்லைப் பார்த்துச் சேமிக்கவும்.|వస్తువులు, పరిమాణాలు ఎంచుకోండి. Kadai స్టాక్, మొత్తాన్ని తనిఖీ చేస్తుంది. బిల్లును చూసి సేవ్ చేయండి.|सामान और मात्रा चुनें। Kadai स्टॉक और कुल रकम जाँचता है। बिल देखकर सहेजें।
            tourBillingPath|My Shop → Bills → New bill|என் கடை → பில்கள் → புதிய பில்|నా దుకాణం → బిల్లులు → కొత్త బిల్లు|मेरी दुकान → बिल → नया बिल
            tourTalkTitle|Talk to Kadai|Kadai-யிடம் பேசுங்கள்|Kadaiతో మాట్లాడండి|Kadai से बात करें
            tourTalkDescription|Ask about stock, find a saved bill, or start a bill draft with your voice. Try the demo when you’re ready.|இருப்பைக் கேளுங்கள், சேமித்த பில்லைத் தேடுங்கள் அல்லது குரலில் பில் வரைவைத் தொடங்குங்கள். தயாரானதும் மாதிரிக் கடையைப் பாருங்கள்.|స్టాక్ గురించి అడగండి, బిల్లును వెతకండి లేదా స్వరంతో బిల్లు ముసాయిదా ప్రారంభించండి. సిద్ధమైనప్పుడు నమూనా చూడండి.|स्टॉक पूछें, सहेजा बिल ढूँढें या आवाज़ से बिल का मसौदा बनाएँ। तैयार हों तो डेमो आज़माएँ।
            tourTalkPath|Talk → Microphone|பேசு → மைக்|మాట్లాడండి → మైక్|बात करें → माइक
            tourContinue|Continue|தொடரவும்|కొనసాగించండి|आगे बढ़ें
            tourExplore|Explore demo|மாதிரிக் கடையைப் பாருங்கள்|నమూనా చూడండి|डेमो देखें
            billSaveManually|Bill is ready. Review and tap Save in Billing.|பில் தயார். பில் திரையில் சரிபார்த்துச் சேமிக்கவும்.|బిల్లు సిద్ధం. బిల్లింగ్‌లో చూసి సేవ్ చేయండి.|बिल तैयार है। बिलिंग में जाँचकर सहेजें।
            billNeedsManualSave|Review this bill and tap Save Bill in Billing.|பில்லைப் பார்த்து பில் சேமி என்பதைத் தொடுங்கள்.|బిల్లింగ్‌లో బిల్లును చూసి బిల్లు సేవ్ చేయండి నొక్కండి.|बिलिंग में बिल देखकर बिल सहेजें पर टैप करें।
            saveBill|Save bill|பில் சேமி|బిల్లు సేవ్ చేయండి|बिल सहेजें
            billAssist|Kadai bill check|Kadai பில் சரிபார்ப்பு|Kadai బిల్లు తనిఖీ|Kadai बिल जाँच
            billCheckingEmpty|Choose a product to start this bill.|பில் போட ஒரு பொருளைத் தேர்வு செய்யுங்கள்.|బిల్లు ప్రారంభించడానికి ఒక ఉత్పత్తిని ఎంచుకోండి.|बिल शुरू करने के लिए सामान चुनें।
            billReady|All items are in stock. This bill is ready to review.|அனைத்துப் பொருட்களும் இருப்பில் உள்ளன. பில்லைச் சரிபார்க்கலாம்.|అన్ని వస్తువులూ స్టాక్‌లో ఉన్నాయి. బిల్లు తనిఖీకి సిద్ధం.|सारा सामान स्टॉक में है। बिल जाँच के लिए तैयार है।
            billUnitsAvailable|%s has only %s in stock.|%s இருப்பில் %s மட்டுமே உள்ளது.|%s స్టాక్‌లో %s మాత్రమే ఉంది.|%s की स्टॉक में केवल %s इकाइयाँ हैं।
            billQtyInvalid|Enter a whole quantity greater than zero.|பூஜ்ஜியத்தைவிட அதிகமான முழு எண்ணை உள்ளிடுங்கள்.|సున్నా కంటే ఎక్కువ పూర్ణ సంఖ్యను నమోదు చేయండి.|शून्य से ज़्यादा पूरी संख्या डालें।
            billAmountLimit|The total is over this bill’s limit.|மொத்தம் இந்தப் பில்லின் வரம்பை மீறுகிறது.|మొత్తం ఈ బిల్లు పరిమితిని మించింది.|कुल रकम इस बिल की सीमा से ज़्यादा है।
            billNoRecent|There are no saved bills yet.|இதுவரை பில்கள் சேமிக்கப்படவில்லை.|ఇంకా బిల్లులు సేవ్ కాలేదు.|अभी कोई बिल सहेजा नहीं गया है।
            billNoDraft|There is no bill open. Open Billing to start one.|திறந்த பில் எதுவும் இல்லை. புதிய பில்லைத் தொடங்க பில்களைத் திறக்கவும்.|బిల్లు తెరిచి లేదు. ప్రారంభించడానికి బిల్లింగ్ తెరవండి.|कोई बिल खुला नहीं है। शुरू करने के लिए बिलिंग खोलें।
            billSavedObserved|Last saved bill %s. Total %s.|கடைசியாகச் சேமித்த பில் %s. மொத்தம் %s.|చివరిగా సేవ్ చేసిన బిల్లు %s. మొత్తం %s.|आखिरी सहेजा गया बिल %s। कुल %s।
            billOpenReview|Open billing|பில் திரையைத் திற|బిల్లింగ్ తెరవండి|बिलिंग खोलें
            billManualOnly|A cashier saves bills after review.|பில்லைச் சரிபார்த்தபின் கடைக்காரர் சேமிப்பார்.|క్యాషియర్ చూసిన తర్వాత బిల్లును సేవ్ చేస్తారు.|कैशियर जाँच के बाद बिल सहेजता है।
            billPickProduct|Choose a product|ஒரு பொருளைத் தேர்வு செய்|ఒక ఉత్పత్తిని ఎంచుకోండి|सामान चुनें
            billCustomerNeeded|Enter the customer’s name for this credit bill.|இந்தக் கடன் பில்லுக்கு வாடிக்கையாளர் பெயரை உள்ளிடுங்கள்.|ఈ బాకీ బిల్లుకు కస్టమర్ పేరు నమోదు చేయండి.|इस उधार के बिल में ग्राहक का नाम डालें।
            todayBillingHint|Choose products, check the total and save the receipt at the counter.|பொருட்களைத் தேர்வு செய்து மொத்தத்தைச் சரிபார்த்து ரசீதைச் சேமிக்கவும்.|వస్తువులను ఎంచుకుని, మొత్తం తనిఖీ చేసి రసీదును సేవ్ చేయండి.|सामान चुनें, कुल रकम जाँचें और रसीद सहेजें।
            todayOpenBilling|Open billing|பில் திரையைத் திற|బిల్లింగ్ తెరవండి|बिलिंग खोलें
            """);
        addRows("""
            insights|Shop insights|கடை நுண்ணறிவு|దుకాణ విశ్లేషణ|दुकान की जानकारी
            expiry|Batches & expiry|தொகுதிகளும் காலாவதியும்|బ్యాచ్‌లు, గడువు|बैच और समाप्ति
            insBriefing|Daily briefing|தினசரி சுருக்கம்|రోజువారీ సారాంశం|दैनिक सारांश
            insBriefPrompt|Give me today’s briefing|இன்றைய கடைச் சுருக்கம்|ఈ రోజు దుకాణ సారాంశం|आज की दुकान का हाल
            insAskKadai|Ask Kadai for the briefing|சுருக்கத்தைக் கடாயிடம் கேளுங்கள்|కడాయిని సారాంశం అడగండి|कडाई से सारांश पूछें
            insBriefText|Today’s sales %s. %d products need stock attention. %d units of unmet demand in the last 28 days. Outstanding credit %s.|இன்றைய விற்பனை %s. %d பொருட்களின் இருப்பைக் கவனிக்கவும். கடந்த 28 நாட்களில் கிடைக்காத அளவு %d. நிலுவைக் கடன் %s.|నేటి అమ్మకాలు %s. %d వస్తువుల స్టాక్ చూడాలి. గత 28 రోజుల్లో తీరని డిమాండ్ %d యూనిట్లు. బాకీ %s.|आज की बिक्री %s। %d उत्पादों का स्टॉक देखें। पिछले 28 दिनों में %d इकाइयों की माँग पूरी नहीं हुई। बकाया उधार %s।
            insPriority|%d products low on stock · %d batches expiring soon or expired|குறைந்த இருப்பு %d · விரைவில் அல்லது ஏற்கெனவே காலாவதியான தொகுதிகள் %d|తక్కువ స్టాక్ %d · గడువు దగ్గరలో ఉన్నవి లేదా ముగిసిన బ్యాచ్‌లు %d|कम स्टॉक वाले %d · जल्द या पहले ही समाप्त हुए %d बैच
            insAttention|Needs attention|கவனிக்க வேண்டியவை|దృష్టి పెట్టాల్సినవి|ध्यान देने योग्य
            insAvailable|%s · %d ready to sell|%s · விற்கக்கூடியவை %d|%s · అమ్మడానికి సిద్ధంగా %d|%s · बिक्री के लिए %d
            insNoLow|Stock is above the reorder points you set.|இருப்பு நீங்கள் அமைத்த மறுகொள்முதல் அளவுக்கு மேல் உள்ளது.|స్టాక్ మీరు పెట్టిన తిరిగి కొనుగోలు స్థాయి కంటే ఎక్కువ ఉంది.|स्टॉक तय की गई दोबारा खरीद की सीमा से ऊपर है।
            insNoExpiry|No tracked batches expire within seven days or are already expired.|அடுத்த ஏழு நாட்களில் அல்லது ஏற்கெனவே காலாவதியான பதிவு தொகுதிகள் இல்லை.|ఏడు రోజుల్లో గడువు ముగిసేవి లేదా ఇప్పటికే ముగిసిన నమోదిత బ్యాచ్‌లు లేవు.|दर्ज बैचों में कोई सात दिनों के भीतर या पहले ही समाप्त नहीं हुआ है।
            insNoBatches|Track a batch to see its expiry here.|காலாவதியை இங்கே பார்க்க ஒரு தொகுதியைப் பதிவு செய்யுங்கள்.|గడువు చూడడానికి ఒక బ్యాచ్ నమోదు చేయండి.|समाप्ति देखने के लिए बैच दर्ज करें।
            insBatchExplain|Assign units already in stock to a batch. Sales use the earliest valid expiry first. Expired units stay out of billing.|இருப்பில் உள்ள அலகுகளைத் தொகுதியாகப் பதிவு செய்யுங்கள். முதலில் விரைவில் காலாவதியாகும் தொகுதியிலிருந்து விற்கப்படும். காலாவதியானவை பில்லில் சேராது.|స్టాక్‌లో ఉన్న యూనిట్లను బ్యాచ్‌కు కేటాయించండి. ముందుగా గడువు దగ్గరలో ఉన్న బ్యాచ్ నుంచి అమ్ముతాం. గడువు ముగిసినవి బిల్లులో చేరవు.|मौजूदा स्टॉक की इकाइयाँ बैच में दर्ज करें। बिक्री में पहले सबसे नज़दीकी वैध समाप्ति वाला बैच इस्तेमाल होता है। समाप्त माल बिल में शामिल नहीं होता।
            insTrackBatch|Track a batch|தொகுதியைப் பதிவு செய்|బ్యాచ్ నమోదు|बैच दर्ज करें
            insBatchCode|Batch name or code|தொகுதிப் பெயர் அல்லது குறியீடு|బ్యాచ్ పేరు లేదా కోడ్|बैच का नाम या कोड
            insExpiryDate|Expiry date (YYYY-MM-DD)|காலாவதி தேதி (YYYY-MM-DD)|గడువు తేదీ (YYYY-MM-DD)|समाप्ति तारीख (YYYY-MM-DD)
            insBatchDetails|%d units · expires %s|%d அலகுகள் · காலாவதி %s|%d యూనిట్లు · గడువు %s|%d इकाइयाँ · समाप्ति %s
            insExpiryLine|%s · %d units · %s|%s · %d அலகுகள் · %s|%s · %d యూనిట్లు · %s|%s · %d इकाइयाँ · %s
            insBatchInvalid|Check the batch code, date, and how many unassigned units are in stock.|தொகுதிக் குறியீடு, தேதி, ஒதுக்காத இருப்பு அளவு ஆகியவற்றைச் சரிபார்க்கவும்.|బ్యాచ్ కోడ్, తేదీ, ఇంకా కేటాయించని స్టాక్‌ను తనిఖీ చేయండి.|बैच कोड, तारीख और बिना बैच वाला स्टॉक जाँचें।
            insExpired|Expired · excluded from saleable stock|காலாவதி · விற்கக்கூடிய இருப்பில் சேராது|గడువు ముగిసింది · అమ్మదగిన స్టాక్‌లో లేదు|समाप्त · बिक्री योग्य स्टॉक से अलग
            insWaste|Record batch as waste|தொகுதியை வீணானதாகப் பதிவு செய்|బ్యాచ్‌ను వ్యర్థంగా నమోదు చేయండి|बैच की बर्बादी दर्ज करें
            insWasteConfirm|Remove %d units from physical stock and record the loss?|நேரடி இருப்பிலிருந்து %d அலகுகளை நீக்கி இழப்பைப் பதிவு செய்யவா?|స్టాక్ నుంచి %d యూనిట్లు తీసివేసి నష్టం నమోదు చేయాలా?|भौतिक स्टॉक से %d इकाइयाँ घटाकर नुकसान दर्ज करें?
            insDemand|Missed sales opportunities|தவறிய விற்பனை வாய்ப்புகள்|కోల్పోయిన అమ్మకాల అవకాశాలు|छूटी हुई बिक्री के अवसर
            insMissedText|In 28 days customers asked for %d units you could not supply. Estimated sales at current prices %s.|28 நாட்களில் வாடிக்கையாளர்கள் கேட்ட %d அலகுகளை வழங்க முடியவில்லை. தற்போதைய விலைப்படி மதிப்பிட்ட விற்பனை %s.|28 రోజుల్లో కస్టమర్లు అడిగిన %d యూనిట్లు ఇవ్వలేకపోయారు. ప్రస్తుత ధరలతో అంచనా అమ్మకాలు %s.|28 दिनों में ग्राहकों की माँगी %d इकाइयाँ उपलब्ध नहीं थीं। मौजूदा दाम पर अनुमानित बिक्री %s।
            insOpportunity|%s · %d units · %s|%s · %d அலகுகள் · %s|%s · %d యూనిట్లు · %s|%s · %d इकाइयाँ · %s
            insMargin|Estimated gross profit using saved unit costs %s.|சேமித்த கொள்முதல் விலைப்படி மதிப்பிட்ட மொத்த லாபம் %s.|సేవ్ చేసిన కొనుగోలు ధర ప్రకారం అంచనా స్థూల లాభం %s.|दर्ज इकाई लागत पर अनुमानित सकल लाभ %s।
            insMarginUnknown|Cost data unavailable for %d units.|%d அலகுகளுக்கு கொள்முதல் விலை இல்லை.|%d యూనిట్ల కొనుగోలు ఖర్చు తెలియదు.|%d इकाइयों की लागत उपलब्ध नहीं है।
            insUnpriced|%d units lack a current selling price.|%d அலகுகளுக்கு தற்போதைய விற்பனை விலை இல்லை.|%d యూనిట్లకు ప్రస్తుత అమ్మకం ధర లేదు.|%d इकाइयों का मौजूदा बिक्री मूल्य उपलब्ध नहीं है।
            insPurchase|Purchase planner|கொள்முதல் திட்டம்|కొనుగోలు ప్రణాళిక|खरीद योजना
            insPurchaseExplain|Enter a spending limit. The plan uses saleable stock, saved unit costs, recent drafts, and recorded sales.|செலவு வரம்பை உள்ளிடுங்கள். விற்கக்கூடிய இருப்பு, சேமித்த விலை, சமீப வரைவுகள், பதிவான விற்பனையைத் திட்டம் பயன்படுத்தும்.|ఖర్చు పరిమితి ఇవ్వండి. అమ్మదగిన స్టాక్, సేవ్ చేసిన ఖర్చులు, తాజా ముసాయిదాలు, నమోదైన అమ్మకాలు వాడుతుంది.|खर्च की सीमा डालें। योजना बिक्री योग्य स्टॉक, दर्ज लागत, हाल के मसौदे और दर्ज बिक्री का इस्तेमाल करती है।
            insBudget|Purchase budget (₹)|கொள்முதல் செலவு வரம்பு (₹)|కొనుగోలు బడ్జెట్ (₹)|खरीद बजट (₹)
            insAskBudget|What is your budget in rupees? Try “Purchase plan under ₹500”.|ரூபாயில் உங்கள் செலவு வரம்பு எவ்வளவு? வாங்கும் திட்டத்தில் தொகையை உள்ளிடுங்கள்.|రూపాయల్లో మీ బడ్జెట్ ఎంత? కొనుగోలు ప్రణాళికలో మొత్తం ఇవ్వండి.|आपका बजट कितने रुपये है? खरीद योजना में रकम डालें।
            insBudgetResult|Estimated spend %s · budget left %s|மதிப்பிட்ட செலவு %s · மீதம் %s|అంచనా ఖర్చు %s · మిగిలిన బడ్జెట్ %s|अनुमानित खर्च %s · बचा बजट %s
            insNoBuy|No eligible purchase fits this budget with the records available.|தற்போதைய பதிவுகளின்படி இந்த வரம்பில் பொருத்தமான கொள்முதல் இல்லை.|ప్రస్తుత రికార్డులతో ఈ బడ్జెట్‌కు సరిపోయే కొనుగోలు లేదు.|मौजूदा रिकॉर्ड के अनुसार इस बजट में कोई उपयुक्त खरीद नहीं मिली।
            insMissingCost|Add purchase costs for %d products to include them.|%d பொருட்களின் கொள்முதல் விலையைச் சேர்த்தால் திட்டத்தில் சேர்க்கலாம்.|%d వస్తువుల కొనుగోలు ఖర్చులు చేరిస్తే ప్రణాళికలో వస్తాయి.|योजना में शामिल करने के लिए %d उत्पादों की खरीद लागत डालें।
            insOrderDraft|Prepare order draft|ஆர்டர் வரைவு தயார் செய்|ఆర్డర్ ముసాయిదా సిద్ధం చేయండి|ऑर्डर का मसौदा बनाएँ
            insForecast|Seven-day demand estimate|ஏழு நாள் தேவை மதிப்பீடு|ఏడు రోజుల డిమాండ్ అంచనా|सात दिन की माँग का अनुमान
            insNoForecast|A seven-day estimate needs at least a week of shop history and sales on three different days for the product.|ஏழு நாள் மதிப்பீட்டுக்கு குறைந்தது ஒரு வாரக் கடைப் பதிவும், பொருளுக்கு மூன்று வெவ்வேறு நாட்களின் விற்பனையும் தேவை.|ఏడు రోజుల అంచనాకు దుకాణ చరిత్ర కనీసం వారం, వస్తువుకు మూడు వేర్వేరు రోజుల అమ్మకాలు కావాలి.|सात दिन के अनुमान के लिए कम से कम एक हफ़्ते का दुकान रिकॉर्ड और उत्पाद की तीन अलग दिनों की बिक्री चाहिए।
            insForecastLine|%s · around %d units in seven days, based on %d sold over %d days.|%s · ஏழு நாட்களில் சுமார் %d அலகுகள். கடந்த %d அலகு விற்பனை, %d நாள் தரவின் அடிப்படையில்.|%s · ఏడు రోజుల్లో దాదాపు %d యూనిట్లు. %d యూనిట్ల అమ్మకం, %d రోజుల ఆధారంగా.|%s · सात दिन में लगभग %d इकाइयाँ। %d इकाइयों की बिक्री और %d दिनों की अवधि के आधार पर।
            insWhatIf|Price what-if|விலை மாறினால்|ధర మారితే|कीमत बदलने पर
            insScenarioExplain|Choose a product, a fixed quantity, and a trial selling price to compare revenue.|விற்பனை வருவாயை ஒப்பிட பொருள், நிலையான அளவு மற்றும் சோதனை விலையைத் தேர்வு செய்யுங்கள்.|ఆదాయం పోల్చడానికి వస్తువు, స్థిర పరిమాణం, పరీక్ష ధర ఎంచుకోండి.|बिक्री की तुलना के लिए उत्पाद, तय मात्रा और परीक्षण कीमत चुनें।
            insScenarioPrice|Trial unit price (₹)|சோதனை அலகு விலை (₹)|పరీక్ష యూనిట్ ధర (₹)|परीक्षण इकाई मूल्य (₹)
            insScenarioResult|Current-price revenue %s. Trial-price revenue %s at the same quantity.|தற்போதைய விலை வருவாய் %s. அதே அளவில் சோதனை விலை வருவாய் %s.|ప్రస్తుత ధర ఆదాయం %s. అదే పరిమాణానికి పరీక్ష ధర ఆదాయం %s.|मौजूदा कीमत पर बिक्री %s। उसी मात्रा पर परीक्षण कीमत वाली बिक्री %s।
            insScenarioMissing|Add a unit purchase cost to see estimated gross profit.|மதிப்பிட்ட மொத்த லாபத்தைப் பார்க்க கொள்முதல் விலையைச் சேர்க்கவும்.|అంచనా స్థూల లాభం కోసం యూనిట్ కొనుగోలు ఖర్చు నమోదు చేయండి.|अनुमानित सकल लाभ देखने के लिए इकाई खरीद लागत डालें।
            insPreview|Preview|முன்னோட்டம்|ముందస్తు వీక్షణ|पूर्वावलोकन
            insUnitCost|Unit purchase cost (₹, optional)|அலகு கொள்முதல் விலை (₹, விருப்பம்)|యూనిట్ కొనుగోలు ఖర్చు (₹, ఐచ్ఛికం)|इकाई खरीद लागत (₹, वैकल्पिक)
            insReorderPoint|Low-stock threshold|குறைந்த இருப்பு வரம்பு|తక్కువ స్టాక్ పరిమితి|कम स्टॉक की सीमा
            insAlias|What you call this product (optional)|நீங்கள் அழைக்கும் பொருள் பெயர் (விருப்பம்)|మీరు పిలిచే వస్తువు పేరు (ఐచ్ఛికం)|आप इस सामान को क्या कहते हैं (वैकल्पिक)
            insUnknownProduct|Which saved product should I use? Say its name as it appears in your stock list.|எந்தப் பதிவு பொருளைப் பயன்படுத்த வேண்டும்? இருப்புப் பட்டியலில் உள்ள பெயரைச் சொல்லுங்கள்.|ఏ సేవ్ చేసిన వస్తువు వాడాలి? స్టాక్ జాబితాలోని పేరు చెప్పండి.|कौन सा दर्ज उत्पाद इस्तेमाल करूँ? स्टॉक सूची में दिया नाम बताएँ।
            insLogDemand|Record a missed request|கிடைக்காத தேவையைப் பதிவு செய்|తీరని అభ్యర్థన నమోదు|छूटी माँग दर्ज करें
            insDemandRecord|%s · %d requested units not supplied|%s · வழங்காத அளவு %d|%s · ఇవ్వలేకపోయినవి %d యూనిట్లు|%s · %d माँगी गई इकाइयाँ उपलब्ध नहीं थीं
            insImport|Add products from a list|பட்டியலிலிருந்து பொருட்களைச் சேர்|జాబితా నుంచి వస్తువులు జోడించండి|सूची से उत्पाद जोड़ें
            insImportHelp|One product per line. Separate name, stock, selling price, and optional purchase cost with vertical bars.|ஒரு வரிக்கு ஒரு பொருள். பெயர், இருப்பு, விற்பனை விலை, விருப்பமான கொள்முதல் விலையை செங்குத்துக் கோடுகளால் பிரிக்கவும்.|ఒక లైన్‌కు ఒక వస్తువు. పేరు, స్టాక్, అమ్మకం ధర, కావాలంటే కొనుగోలు ధరను నిలువు గీతలతో వేరు చేయండి.|हर पंक्ति में एक उत्पाद। नाम, स्टॉक, बिक्री मूल्य और वैकल्पिक खरीद लागत को खड़ी लकीरों से अलग करें।
            insImportInvalid|Check line %d for duplicate names or invalid values.|வரி %d இல் ஒரே பெயர் மீண்டும் உள்ளதா அல்லது தவறான மதிப்பு உள்ளதா என்று பாருங்கள்.|లైన్ %d లో నకిలీ పేర్లు లేదా చెల్లని విలువలు ఉన్నాయో చూడండి.|पंक्ति %d में दोहराए गए नाम या ग़लत मान देखें।
            insImportCount|Review %d new products|புதிய %d பொருட்களைச் சரிபார்|కొత్త %d వస్తువులను తనిఖీ చేయండి|नए %d उत्पाद जाँचें
            oaKey|OpenAI API key|OpenAI API விசை|OpenAI API కీ|OpenAI API कुंजी
            geminiKey|Gemini API key|Gemini API விசை|Gemini API కీ|Gemini API कुंजी
            providerActive|Active for conversation|உரையாடலுக்கான தற்போதைய சேவை|సంభాషణకు ప్రస్తుత సేవ|बातचीत के लिए सक्रिय
            providerReady|Connected and ready to select|இணைக்கப்பட்டுள்ளது, தேர்வு செய்யலாம்|కనెక్ట్ అయింది, ఎంచుకోవచ్చు|जुड़ा है और चुनने के लिए तैयार है
            providerDisconnected|Connect with your API key|API விசையுடன் இணைக்கவும்|మీ API కీతో కనెక్ట్ చేయండి|अपनी API कुंजी से जोड़ें
            providerUse|Use %s|%s-ஐப் பயன்படுத்து|%s ఉపయోగించండి|%s इस्तेमाल करें
            providerEdit|Change %s key|%s விசையை மாற்று|%s కీ మార్చండి|%s कुंजी बदलें
            providerConnect|Connect %s|%s-ஐ இணை|%s కనెక్ట్ చేయండి|%s जोड़ें
            providerDisconnect|Disconnect %s|%s இணைப்பை நீக்கு|%s వేరుచేయండి|%s हटाएँ
            providerHelp|Enter your %s API key. KadaiMind encrypts it on this phone. Recent messages and relevant shop details go to your selected provider.|உங்கள் %s API விசையை உள்ளிடுங்கள். KadaiMind அதை இந்தக் கைபேசியில் குறியாக்கம் செய்கிறது. சமீபச் செய்திகளும் தொடர்புடைய கடைத் தகவலும் தேர்ந்தெடுத்த சேவைக்குச் செல்லும்.|మీ %s API కీని నమోదు చేయండి. KadaiMind దాన్ని ఈ ఫోన్‌లో ఎన్‌క్రిప్ట్ చేస్తుంది. తాజా సందేశాలు, సంబంధిత దుకాణ వివరాలు ఎంచుకున్న సేవకు వెళ్తాయి.|अपनी %s API कुंजी डालें। KadaiMind इसे इस फ़ोन पर एन्क्रिप्ट करता है। हाल के संदेश और ज़रूरी दुकान की जानकारी चुनी गई सेवा को जाती है।
            providerKeyFormat|Enter the complete %s API key.|முழு %s API விசையை உள்ளிடுங்கள்.|పూర్తి %s API కీని నమోదు చేయండి.|पूरी %s API कुंजी डालें।
            providerChecking|Testing %s…|%s இணைப்பைச் சோதிக்கிறோம்…|%s కనెక్షన్ తనిఖీ చేస్తున్నాం…|%s कनेक्शन जाँच रहे हैं…
            providerVerified|%s connection verified|%s இணைப்பு சரிபார்க்கப்பட்டது|%s కనెక్షన్ నిర్ధారించబడింది|%s कनेक्शन की पुष्टि हुई
            providerKeyError|%s rejected this key. Check or replace it.|%s இந்த விசையை ஏற்கவில்லை. சரிபார்க்கவும் அல்லது மாற்றவும்.|%s ఈ కీని తిరస్కరించింది. తనిఖీ చేయండి లేదా మార్చండి.|%s ने यह कुंजी अस्वीकार की। इसे जाँचें या बदलें।
            providerAccess|Check your %s project's API permissions and model access.|%s திட்டத்தின் API அனுமதியையும் மாடல் அணுகலையும் சரிபார்க்கவும்.|%s ప్రాజెక్ట్ API, మోడల్ అనుమతులను చూడండి.|अपने %s प्रोजेक्ट की API अनुमति और मॉडल ऐक्सेस जाँचें।
            providerBilling|Check your API credits or billing in %s.|%s-இல் API இருப்புத்தொகை அல்லது கட்டணத்தைச் சரிபார்க்கவும்.|%s లో API క్రెడిట్లు లేదా బిల్లింగ్ చూడండి.|%s में API क्रेडिट या बिलिंग जाँचें।
            providerQuota|%s reached a usage limit. Check your project or try again later.|%s பயன்பாட்டு வரம்பை அடைந்தது. திட்டத்தைப் பாருங்கள் அல்லது பிறகு முயலுங்கள்.|%s వినియోగ పరిమితి చేరింది. ప్రాజెక్ట్ చూడండి లేదా తర్వాత ప్రయత్నించండి.|%s उपयोग सीमा तक पहुँच गया। प्रोजेक्ट जाँचें या बाद में कोशिश करें।
            providerBusy|%s is taking longer than expected. Try again in a moment.|%s பதிலுக்கு அதிக நேரம் ஆகிறது. சிறிது நேரத்தில் மீண்டும் முயலுங்கள்.|%s సమాధానం ఆలస్యమవుతోంది. కాసేపటికి ప్రయత్నించండి.|%s को जवाब देने में समय लग रहा है। थोड़ी देर में कोशिश करें।
            providerNetwork|Couldn’t reach %s. Check your internet connection.|%s-ஐ அணுக முடியவில்லை. இணையத்தைச் சரிபார்க்கவும்.|%s ని చేరుకోలేకపోయాం. ఇంటర్నెట్ కనెక్షన్ చూడండి.|%s से संपर्क नहीं हो सका। इंटरनेट जाँचें।
            providerRequest|%s rejected this request. Check the error code below.|%s இந்தக் கோரிக்கையை ஏற்கவில்லை. பிழைக் குறியீட்டைப் பாருங்கள்.|%s ఈ అభ్యర్థనను తిరస్కరించింది. లోపం కోడ్ చూడండి.|%s ने अनुरोध अस्वीकार किया। नीचे त्रुटि कोड देखें।
            providerIncomplete|The %s reply ended early. Try again.|%s பதில் முழுமையடையவில்லை. மீண்டும் முயலுங்கள்.|%s సమాధానం మధ్యలో ఆగింది. మళ్లీ ప్రయత్నించండి.|%s का जवाब बीच में रुक गया। फिर कोशिश करें।
            providerOutputLimit|%s reached its response limit. Try a shorter question.|%s பதில் அளவு வரம்பை அடைந்தது. கேள்வியைச் சுருக்கமாகக் கேளுங்கள்.|%s సమాధాన పరిమితి చేరింది. చిన్న ప్రశ్న అడగండి.|%s जवाब की सीमा तक पहुँच गया। छोटा सवाल पूछें।
            providerBlocked|%s declined to answer. Try asking another way.|%s பதிலளிக்கவில்லை. வேறு விதமாகக் கேளுங்கள்.|%s సమాధానం ఇవ్వలేదు. మరో విధంగా అడగండి.|%s ने जवाब देने से मना किया। दूसरे ढंग से पूछें।
            """);
    }

    private static void addRows(String rows) {
        for (String row : rows.trim().split("\\R")) {
            String[] parts = row.split("\\|", -1);
            TEXT.put(parts[0], new String[]{parts[1], parts[2], parts[3], parts[4]});
        }
    }
}
