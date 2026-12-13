# KadaiMind AI for Android

Install the KadaiMind Next preview APK on Android 8 or later. Swipe through the welcome photos or tap **Continue** to see Today, Billing, and Talk. **Explore demo** opens the sample shop without setup. Updates signed with the original KadaiMind preview certificate keep shop records and settings.

- **Today** shows sales, low inventory, and unfilled demand. **Talk** accepts typed and spoken conversation. **My Shop** contains bills, products, sales, customer credit, suppliers, language and voice, and settings.
- Select **English, தமிழ், తెలుగు, or हिन्दी** in the header or under **My Shop → Language & voice**. Android supplies speech recognition. Partial captions depend on the device’s speech provider. When available, a low confidence score keeps the change in review.
- **Set up my shop** creates a profile on this phone. Products can be added from **My Shop → Products & stock**. The welcome screen’s **Sign in** action opens that local profile and uses the Android lock screen when configured.

## Bill at the counter

Open **Today → Open billing** or **My Shop → Bills → New bill**. Choose products, enter quantities, and select a payment method. The bill check updates the total as you work and shows missing details or stock limits. Review the bill and tap **Save bill** to save the receipt and update inventory, sales, and any customer credit together.

## Use Kadai alongside billing

Open **Talk**, then tap the microphone once. **Start rush mode** listens again after each spoken reply while Talk is open. It pauses when you leave Talk, after silence, or when you say “Stop listening.”

Allow microphone access while using the app. If Android's speech service is unavailable, try **Use Android dictation** when offered, or use your keyboard microphone. Android dictation puts the transcript in the message box for review before you tap **Send**.

| Say | What KadaiMind does |
| --- | --- |
| “Bill 2 milk and 1 rice, cash” | Prepares a draft using your current prices. Tap **Open billing** to review and save it. |
| “Bill 1 milk on credit for Ravi” | Prepares a credit bill draft. Saving it records one receipt and one credit entry. |
| “Check my bill” or “Show the last bill” | Reads the current draft or the last saved receipt. |
| “Add credit Ravi, 150 rupees” | A standalone credit entry for Ravi. |
| “Record credit payment Ravi 50” | A repayment against Ravi’s existing balance. |
| “Add product turmeric, stock 10, price 40 rupees” | A product with an opening quantity and a unit selling price. |
| “Set stock of turmeric to 7” | An updated stock count. |
| “Show bills” or “Show credit” | Opens the corresponding records. |

Bills always need a cashier’s tap on **Save bill**. Other complete spoken commands can update the shop as before. Say “undo last” to reverse the most recent change in Talk. Cash, UPI, and card are recorded payment methods.

Recent chat stays in private app storage, with separate histories for the demo and your shop. To erase the active shop’s recent conversation, use **My Shop → Settings → Clear recent chat**.

## Shop insights and inventory

Open **Today → Shop insights** for a daily briefing, low stock, missed sales, a seven-day sales baseline, a budget-limited purchase plan, and a price what-if. You can ask Kadai for these in Talk. Try “Low stock and missed demand,” “Forecast for milk,” “Purchase plan under ₹500,” or “What if I sell 10 milk at ₹30?”

At least a week of shop records and sales on three distinct days are needed for a product estimate. Estimates use up to 28 days of recorded sales. The planner uses saved purchase costs, stock, recent drafts, and your budget. An order remains a local draft for the owner to review. A reported missed sale is a possible amount at saved prices, and the gross margin estimate uses the saved unit cost where available.

Add purchase costs, a low-stock threshold, and an optional spoken alias in **Products & stock**. **Add products from a list** reviews one product per line in the form `Name | Stock | Selling price | Optional purchase cost`. Save only after preview. **Batches & expiry** assigns expiry dates to existing stock and uses the earliest valid batches first when a cashier saves a bill. The owner can record a spoiled batch as waste. In **Missed demand**, use **Record a missed request** even when the item is absent from the catalog.

## Connect the conversational model

Open **My Shop → Settings** and choose **Connect OpenAI (ChatGPT)** or **Connect Google Gemini**. Paste the selected provider’s API key and tap **Verify and save**. The app sends a short test prompt directly to the selected service and encrypts its key with Android Keystore. Keep both keys connected if you want to switch using **Use OpenAI (ChatGPT)** or **Use Google Gemini**.

Google AI Studio authorization keys can be pasted into the Gemini field, including keys with a period in the prefix.

OpenAI uses [GPT-6.2 Sol](https://developers.openai.com/api/docs/guides/latest-model) with GPT-5 mini as a backup. Gemini uses [Gemini 3.8 Flash](https://aistudio.google.com/docs/models/gemini-3.8-flash) with Gemini 3.5 Flash-Lite as a backup. Model retries stay within the selected provider before any reply text is shown. Both providers use the same local stock, insights, and draft tools. Relevant results go directly to the provider you select. Bills still require cashier approval and common shop commands run locally.

Direct credential entry is intended for a personal preview on a device you control. For a shared customer deployment, follow [OpenAI's server-side API key guidance](https://developers.openai.com/api/reference/overview/#authentication).

The sample shop and common shop tasks are available without a key, Internet access, a separate server, or a PC. Open-ended model chat requires a working key and network. The microphone service may use the network. Shop records are local to this device. Supplier orders are drafts stored on the device.

## Connect the assistant voice

In **My Shop → Language & voice**, tap **Play the saved voice sample** to hear the supplied MP3. To use the same designed voice for new replies, save the voice in your ElevenLabs account and copy its Voice ID. Tap **Connect the ElevenLabs voice**, enter that ID and a key with Text to Speech access, then tap **Test a new voice reply**. Reply text goes to ElevenLabs for audio generation. The ElevenLabs key is encrypted separately from the OpenAI key. Android’s installed voice handles playback when no custom voice connection is available.

See [ElevenLabs Voice Design](https://elevenlabs.io/docs/eleven-creative/voices/voice-design) and the [Text to Speech API](https://elevenlabs.io/docs/api-reference/text-to-speech/convert).

Tap **Preview Tamil voice** in **Language & voice** to hear a conversational Tamil sample with the engine used for new replies. KadaiMind prefers Android Tamil (India) voices on the phone and uses ElevenLabs Multilingual v2 for Tamil when a custom voice is connected. The **Tamil Voice ID** option lets you use a native-Tamil ElevenLabs voice with your existing voice connection.

## Build from source

Use Android SDK 36 and Android Studio’s bundled JDK. From this directory on Windows:

```powershell
.\gradlew.bat :app:assembleDebug
```

The output is `app/build/outputs/apk/debug/app-debug.apk`.

```powershell
.\gradlew.bat :app:assembleDebugAndroidTest
adb install -r app/build/outputs/apk/debug/app-debug.apk
adb install -r app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
adb shell am instrument -w com.kadaimind.next.test/com.kadaimind.next.CounterChecks
```

The instrumentation checks cover local parsing in four languages, empty-shop questions, order routing, approval, duplicate prevention, undo, persistence, Gemini errors and tool calls using test responses, and the included audio sample.

The app uses Manrope under the SIL Open Font License. Its license is bundled with the font.
