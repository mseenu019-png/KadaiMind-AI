package com.kadaimind.next;

import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.os.Bundle;
import android.speech.RecognitionListener;
import android.speech.RecognizerIntent;
import android.speech.SpeechRecognizer;

import java.util.ArrayList;

final class SpeechInput {
    enum Failure {
        NO_SPEECH, PERMISSION, SERVICE, LANGUAGE, NETWORK, AUDIO, BUSY;

        boolean canSwitchRecognizer() { return this == SERVICE || this == LANGUAGE || this == NETWORK; }

        static Failure fromError(int error) {
            return switch (error) {
                case SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> PERMISSION;
                case SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED, SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE -> LANGUAGE;
                case SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> NETWORK;
                case SpeechRecognizer.ERROR_AUDIO -> AUDIO;
                case SpeechRecognizer.ERROR_RECOGNIZER_BUSY, SpeechRecognizer.ERROR_TOO_MANY_REQUESTS -> BUSY;
                case SpeechRecognizer.ERROR_NO_MATCH, SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> NO_SPEECH;
                default -> SERVICE;
            };
        }
    }

    interface Callback {
        void partial(String text);
        void finalText(String text, float confidence);
        void level(float level);
        void waiting();
        void failed(Failure failure);
    }

    private final Context context;
    private SpeechRecognizer recognizer;
    private int generation;

    SpeechInput(Context context) { this.context = context; }

    void start(Language language, Callback output) {
        dispose();
        boolean onDevice = Build.VERSION.SDK_INT >= 31 && SpeechRecognizer.isOnDeviceRecognitionAvailable(context);
        if (SpeechRecognizer.isRecognitionAvailable(context)) {
            listen(language, output, false, onDevice);
        } else if (onDevice) {
            listen(language, output, true, false);
        } else output.failed(Failure.SERVICE);
    }

    private void listen(Language language, Callback output, boolean onDevice, boolean retryOnDevice) {
        int request = generation;
        try {
            recognizer = onDevice ? SpeechRecognizer.createOnDeviceSpeechRecognizer(context) :
                    SpeechRecognizer.createSpeechRecognizer(context);
            recognizer.setRecognitionListener(new RecognitionListener() {
                @Override public void onReadyForSpeech(Bundle params) { }
                @Override public void onBeginningOfSpeech() { }
                @Override public void onRmsChanged(float rmsdB) {
                    if (generation == request) output.level(rmsdB);
                }
                @Override public void onBufferReceived(byte[] buffer) { }
                @Override public void onEndOfSpeech() {
                    if (generation == request) output.waiting();
                }
                @Override public void onError(int error) {
                    if (generation != request) return;
                    handleFailure(language, output, Failure.fromError(error), retryOnDevice);
                }
                @Override public void onResults(Bundle results) {
                    if (generation != request) return;
                    String text = first(results);
                    dispose();
                    if (text.isEmpty()) output.failed(Failure.NO_SPEECH);
                    else {
                        float[] scores = results.getFloatArray(SpeechRecognizer.CONFIDENCE_SCORES);
                        output.finalText(text, scores == null || scores.length == 0 ? -1 : scores[0]);
                    }
                }
                @Override public void onPartialResults(Bundle partialResults) {
                    if (generation != request) return;
                    String text = first(partialResults);
                    if (!text.trim().isEmpty()) output.partial(text);
                }
                @Override public void onEvent(int eventType, Bundle params) { }
            });
            recognizer.startListening(request(language).putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true));
        } catch (SecurityException error) {
            handleFailure(language, output, Failure.PERMISSION, false);
        } catch (RuntimeException error) {
            handleFailure(language, output, Failure.SERVICE, retryOnDevice);
        }
    }

    private void handleFailure(Language language, Callback output, Failure failure, boolean retryOnDevice) {
        dispose();
        if (retryOnDevice && failure.canSwitchRecognizer()) listen(language, output, true, false);
        else output.failed(failure);
    }

    static Intent request(Language language) {
        return new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                .putExtra(RecognizerIntent.EXTRA_LANGUAGE, language.tag)
                .putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3);
    }

    void stop() {
        if (recognizer != null) recognizer.stopListening();
    }

    void dispose() {
        generation++;
        SpeechRecognizer closing = recognizer;
        recognizer = null;
        if (closing != null) closing.destroy();
    }

    private static String first(Bundle bundle) {
        if (bundle == null) return "";
        ArrayList<String> matches = bundle.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
        return matches == null || matches.isEmpty() ? "" : matches.get(0).trim();
    }
}
