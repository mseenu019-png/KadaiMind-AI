package com.kadaimind.next;

import android.media.AudioAttributes;
import android.media.MediaPlayer;
import android.net.ConnectivityManager;
import android.net.NetworkCapabilities;
import android.os.Handler;
import android.os.Looper;
import android.speech.tts.TextToSpeech;
import android.speech.tts.UtteranceProgressListener;
import android.speech.tts.Voice;

import org.json.JSONObject;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.Comparator;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.regex.Pattern;

final class AssistantVoice {
    private static final int MAX_AUDIO = 2_000_000;
    private static final Pattern VOICE_ID = Pattern.compile("[A-Za-z0-9_-]{10,80}");
    private static final Pattern RUPEE_AMOUNT = Pattern.compile(
            "₹[\\p{Zs}]*([0-9௦-௯]+(?:,[0-9௦-௯]+)*(?:\\.[0-9௦-௯]+)?)");
    private final MainActivity app;
    private final KeyVault vault;
    private final ExecutorService work = Executors.newFixedThreadPool(2);
    private final Handler main = new Handler(Looper.getMainLooper());
    private final TextToSpeech device;
    private volatile boolean deviceReady;
    private MediaPlayer playing;
    private File audioFile;
    private Request pending;
    private boolean previewing;
    private long revision;
    private Runnable completed;
    private DeviceSpeech utterance;

    private record DeviceSpeech(String id, Language language, String offlineRetry) { }

    private static final class Request {
        volatile HttpURLConnection connection;
        volatile boolean cancelled;

        void cancel() {
            cancelled = true;
            HttpURLConnection active = connection;
            if (active != null) active.disconnect();
        }
    }

    AssistantVoice(MainActivity app) {
        this.app = app;
        vault = new KeyVault(app.prefs, "voice", "kadaimind_eleven_private_key");
        device = new TextToSpeech(app, status -> deviceReady = status == TextToSpeech.SUCCESS);
        device.setOnUtteranceProgressListener(new UtteranceProgressListener() {
            @Override public void onStart(String id) { }
            @Override public void onDone(String id) {
                main.post(() -> { if (currentUtterance(id)) ended(); });
            }
            @Override public void onError(String id) {
                main.post(() -> { if (currentUtterance(id)) deviceError(); });
            }
        });
    }

    String voiceId() { return app.prefs.getString("voice_id", ""); }

    String tamilVoiceId() { return app.prefs.getString("voice_tamil_id", ""); }

    boolean saveTamilVoice(String id) {
        if (!id.isEmpty() && !VOICE_ID.matcher(id).matches()) return false;
        stop();
        return app.prefs.edit().putString("voice_tamil_id", id).commit();
    }

    boolean configured() { return !voiceId().isEmpty() && vault.connected(); }

    String state() {
        return configured() ? app.prefs.getString("voice_state", "voiceConfigured") : "voiceDevice";
    }

    boolean save(String id, String key) {
        if (!VOICE_ID.matcher(id).matches() || !KeyVault.valid(key) || !vault.save(key)) return false;
        stop();
        return app.prefs.edit().putString("voice_id", id).putString("voice_state", "voiceConfigured").commit();
    }

    void disconnect() {
        stop();
        vault.remove();
        app.prefs.edit().remove("voice_id").remove("voice_tamil_id").remove("voice_state").apply();
    }

    void sample() {
        boolean stopPreview = previewing;
        stop();
        if (stopPreview) return;
        try {
            MediaPlayer sample = MediaPlayer.create(app, R.raw.kadai_voice);
            if (sample == null) { app.toast(app.t("voiceSampleError")); return; }
            playing = sample;
            previewing = true;
            sample.setOnCompletionListener(player -> { if (playing == player) release(); });
            sample.setOnErrorListener((player, what, extra) -> {
                if (playing == player) {
                    release();
                    app.toast(app.t("voiceSampleError"));
                }
                return true;
            });
            sample.start();
        } catch (RuntimeException error) {
            release();
            app.toast(app.t("voiceSampleError"));
        }
    }

    void speak(String text, Language language, boolean test) {
        speak(text, language, test, null);
    }

    void speak(String text, Language language, boolean test, Runnable onDone) {
        stop();
        completed = onDone;
        if (!configured()) {
            speakOnPhone(text, language);
            return;
        }
        if (test) app.toast(app.t("voiceGenerating"));
        long token = revision;
        String tamilId = tamilVoiceId();
        String id = language == Language.TA && !tamilId.isEmpty() ? tamilId : voiceId();
        var request = new Request();
        pending = request;
        work.execute(() -> {
            File result = null;
            try {
                String key = vault.read();
                if (key.isEmpty()) throw new IOException("Voice key unavailable");
                result = File.createTempFile("kadai-reply-", ".mp3", app.getCacheDir());
                fetch(request, id, key, text, language, result);
                File downloaded = result;
                main.post(() -> {
                    if (token != revision) { downloaded.delete(); return; }
                    pending = null;
                    play(downloaded, text, language, token, test);
                });
            } catch (Exception error) {
                if (result != null) result.delete();
                main.post(() -> {
                    if (token == revision) fallback(text, language, test);
                });
            }
        });
    }

    private void fetch(Request request, String id, String key, String text, Language language,
                       File output) throws Exception {
        String endpoint = "https://api.elevenlabs.io/v1/text-to-speech/" + id + "?output_format=mp3_44100_128";
        HttpURLConnection connection = (HttpURLConnection) new URL(endpoint).openConnection();
        request.connection = connection;
        try {
            if (request.cancelled) throw new IOException("Cancelled");
            connection.setRequestMethod("POST");
            connection.setConnectTimeout(3000);
            connection.setReadTimeout(5500);
            connection.setInstanceFollowRedirects(false);
            connection.setRequestProperty("xi-api-key", key);
            connection.setRequestProperty("Content-Type", "application/json");
            connection.setRequestProperty("Accept", "audio/mpeg");
            connection.setDoOutput(true);
            byte[] payload = voiceRequest(text, language).toString().getBytes(StandardCharsets.UTF_8);
            connection.setFixedLengthStreamingMode(payload.length);
            try (var stream = connection.getOutputStream()) { stream.write(payload); }
            if (connection.getResponseCode() != 200) throw new IOException("Voice service failed");
            try (var input = connection.getInputStream(); var file = new FileOutputStream(output)) {
                byte[] bytes = new byte[8192];
                int total = 0;
                for (int count; (count = input.read(bytes)) != -1; ) {
                    if (request.cancelled || (total += count) > MAX_AUDIO) throw new IOException("Voice response stopped");
                    file.write(bytes, 0, count);
                }
                if (total == 0) throw new IOException("Empty voice response");
            }
        } finally {
            connection.disconnect();
            request.connection = null;
        }
    }

    static JSONObject voiceRequest(String text, Language language) {
        String model = switch (language) {
            case TA -> "eleven_multilingual_v2";
            case TE -> "eleven_v3";
            default -> "eleven_flash_v2_5";
        };
        return ShopStore.obj("text", speechText(text, language), "model_id", model,
                "language_code", language.locale().getLanguage());
    }

    private static String speechText(String text, Language language) {
        return language == Language.TA ? RUPEE_AMOUNT.matcher(text).replaceAll("$1 ரூபாய்") : text;
    }

    private void play(File file, String text, Language language, long token, boolean test) {
        audioFile = file;
        try {
            MediaPlayer player = new MediaPlayer();
            playing = player;
            player.setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build());
            player.setDataSource(file.getAbsolutePath());
            player.setOnPreparedListener(active -> {
                if (revision != token) return;
                active.start();
                boolean newState = !state().equals("voiceVerified");
                app.prefs.edit().putString("voice_state", "voiceVerified").apply();
                if (test || newState) app.refreshSettings("language");
            });
            player.setOnCompletionListener(active -> {
                if (playing == active) { release(); ended(); }
            });
            player.setOnErrorListener((active, what, extra) -> {
                if (revision == token) fallback(text, language, test);
                return true;
            });
            player.prepareAsync();
        } catch (Exception error) {
            fallback(text, language, test);
        }
    }

    private void fallback(String text, Language language, boolean test) {
        release();
        pending = null;
        boolean firstFailure = !state().equals("voiceFallback");
        app.prefs.edit().putString("voice_state", "voiceFallback").apply();
        if (test || firstFailure) app.toast(app.t("voiceFallback"));
        if (test) app.refreshSettings("language");
        speakOnPhone(text, language);
    }

    private void speakOnPhone(String text, Language language) {
        if (language == Language.TA) {
            if (deviceReady && speakTamilOnPhone(speechText(text, language), online())) return;
            app.toast(app.t("voiceTamilUnavailable"));
            ended();
        } else if (deviceReady && device.setLanguage(language.locale()) >= TextToSpeech.LANG_AVAILABLE) {
            device.setSpeechRate(1.0f);
            startDeviceSpeech(text, language, null);
        } else {
            app.toast(app.t("ttsIssue"));
            ended();
        }
    }

    private boolean online() {
        ConnectivityManager network = app.getSystemService(ConnectivityManager.class);
        NetworkCapabilities capabilities = network == null ? null : network.getNetworkCapabilities(network.getActiveNetwork());
        return capabilities != null && capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED);
    }

    static Voice preferredTamilVoice(Set<Voice> voices, boolean online) {
        if (voices == null) return null;
        Comparator<Voice> preference = Comparator.comparing((Voice voice) -> !voice.getLocale().getCountry().equals("IN"))
                .thenComparing(Comparator.comparingInt(Voice::getQuality).reversed())
                .thenComparing(Voice::isNetworkConnectionRequired)
                .thenComparingInt(Voice::getLatency)
                .thenComparing(Voice::getName);
        return voices.stream()
                .filter(voice -> voice.getLocale().getLanguage().equals("ta"))
                .filter(voice -> online || !voice.isNetworkConnectionRequired())
                .filter(voice -> !voice.getFeatures().contains(TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED))
                .min(preference).orElse(null);
    }

    private boolean speakTamilOnPhone(String text, boolean online) {
        Voice preferred = preferredTamilVoice(device.getVoices(), online);
        if (preferred == null || device.setVoice(preferred) != TextToSpeech.SUCCESS) {
            if (device.setLanguage(Language.TA.locale()) < TextToSpeech.LANG_AVAILABLE) return false;
            preferred = device.getVoice();
            if (preferred == null || !preferred.getLocale().getLanguage().equals("ta")
                    || (!online && preferred.isNetworkConnectionRequired())) return false;
        }
        device.setSpeechRate(0.94f);
        startDeviceSpeech(text, Language.TA, online && preferred.isNetworkConnectionRequired() ? text : null);
        return true;
    }

    private void startDeviceSpeech(String text, Language language, String offlineRetry) {
        utterance = new DeviceSpeech(UUID.randomUUID().toString(), language, offlineRetry);
        if (device.speak(text, TextToSpeech.QUEUE_FLUSH, null, utterance.id()) == TextToSpeech.ERROR) deviceError();
    }

    private boolean currentUtterance(String id) {
        return utterance != null && utterance.id().equals(id);
    }

    private void deviceError() {
        DeviceSpeech failed = utterance;
        if (failed.offlineRetry() != null && speakTamilOnPhone(failed.offlineRetry(), false)) return;
        if (failed.language() == Language.TA) app.toast(app.t("voiceTamilUnavailable"));
        ended();
    }

    private void ended() {
        Runnable next = completed;
        completed = null;
        utterance = null;
        if (next != null) next.run();
    }

    void stop() {
        revision++;
        completed = null;
        utterance = null;
        release();
        device.stop();
        if (pending != null) {
            Request active = pending;
            pending = null;
            work.execute(active::cancel);
        }
    }

    private void release() {
        if (playing != null) playing.release();
        if (audioFile != null) audioFile.delete();
        previewing = false;
        playing = null;
        audioFile = null;
    }

    void close() {
        stop();
        device.shutdown();
        work.shutdown();
    }
}
