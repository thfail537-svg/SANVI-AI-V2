package com.sanvi.ai;

import android.app.Service;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Intent;
import android.content.Context;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.IBinder;
import android.os.Handler;
import android.os.Looper;
import android.speech.SpeechRecognizer;
import android.speech.RecognizerIntent;
import android.speech.RecognitionListener;
import android.speech.tts.TextToSpeech;
import android.speech.tts.UtteranceProgressListener;

import java.util.ArrayList;
import java.util.Locale;

public class VoiceService extends Service {

    public static final String ACTION_STOP =
            "com.sanvi.ai.STOP_VOICE";

    private static final String CHANNEL = "sanvi_voice";
    private static final int NOTIFICATION_ID = 701;
    private static final String UTTERANCE_ID = "SANVI_BG_REPLY";

    private SpeechRecognizer recognizer;
    private Handler handler;
    private TextToSpeech tts;

    private boolean running = false;
    private boolean processingCommand = false;
    private boolean ttsReady = false;
    private boolean waitingForCommand = false;

    private final Runnable restartTask = () -> {
        if (running && !processingCommand) {
            startRecognition();
        }
    };

    private final Runnable commandTimeout = () -> {
        waitingForCommand = false;
        updateNotification("Command nahi mili. Hey SANVI boliye.");
    };

    @Override
    public void onCreate() {
        super.onCreate();

        handler = new Handler(Looper.getMainLooper());

        tts = new TextToSpeech(
                getApplicationContext(),
                status -> {
                    if (status == TextToSpeech.SUCCESS) {
                        int result = tts.setLanguage(
                                new Locale("hi", "IN"));

                        ttsReady =
                                result != TextToSpeech.LANG_MISSING_DATA
                                && result != TextToSpeech.LANG_NOT_SUPPORTED;

                        tts.setSpeechRate(0.95f);

                        tts.setOnUtteranceProgressListener(
                                new UtteranceProgressListener() {

                            @Override
                            public void onStart(String id) {}

                            @Override
                            public void onDone(String id) {
                                if (UTTERANCE_ID.equals(id)) {
                                    handler.post(() -> {
                                        processingCommand = false;
                                        updateNotification(
                                                "SANVI dobara sun rahi hai");
                                        scheduleRestart();
                                    });
                                }
                            }

                            @Override
                            public void onError(String id) {
                                if (UTTERANCE_ID.equals(id)) {
                                    handler.post(() -> {
                                        processingCommand = false;
                                        scheduleRestart();
                                    });
                                }
                            }
                        });
                    }
                });
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {

        if (intent != null &&
                ACTION_STOP.equals(intent.getAction())) {
            stopSelf();
            return START_NOT_STICKY;
        }

        createNotificationChannel();

        Notification notification = buildNotification(
                "SANVI wake phrase sun rahi hai");

        if (Build.VERSION.SDK_INT >= 29) {
            startForeground(
                    NOTIFICATION_ID,
                    notification,
                    android.content.pm.ServiceInfo
                            .FOREGROUND_SERVICE_TYPE_MICROPHONE);
        } else {
            startForeground(NOTIFICATION_ID, notification);
        }

        if (!running) {
            running = true;
            startRecognition();
        }

        return START_NOT_STICKY;
    }

    private void createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= 26) {
            NotificationChannel channel =
                    new NotificationChannel(
                            CHANNEL,
                            "SANVI Voice Assistant",
                            NotificationManager.IMPORTANCE_LOW);

            channel.setDescription(
                    "SANVI background voice listening");

            NotificationManager manager =
                    getSystemService(NotificationManager.class);

            manager.createNotificationChannel(channel);
        }
    }

    private Notification buildNotification(String message) {

        Intent open = new Intent(this, MainActivity.class);

        PendingIntent openPending = PendingIntent.getActivity(
                this, 1, open,
                PendingIntent.FLAG_UPDATE_CURRENT |
                PendingIntent.FLAG_IMMUTABLE);

        Intent stop = new Intent(this, VoiceService.class);
        stop.setAction(ACTION_STOP);

        PendingIntent stopPending = PendingIntent.getService(
                this, 2, stop,
                PendingIntent.FLAG_UPDATE_CURRENT |
                PendingIntent.FLAG_IMMUTABLE);

        Notification.Builder builder;

        if (Build.VERSION.SDK_INT >= 26) {
            builder = new Notification.Builder(this, CHANNEL);
        } else {
            builder = new Notification.Builder(this);
        }

        return builder
                .setSmallIcon(android.R.drawable.ic_btn_speak_now)
                .setContentTitle("SANVI AI")
                .setContentText(message)
                .setContentIntent(openPending)
                .setOngoing(true)
                .addAction(
                        android.R.drawable.ic_media_pause,
                        "STOP",
                        stopPending)
                .build();
    }

    private void updateNotification(String message) {
        NotificationManager manager =
                (NotificationManager)
                getSystemService(Context.NOTIFICATION_SERVICE);

        manager.notify(
                NOTIFICATION_ID,
                buildNotification(message));
    }

    private void startRecognition() {
        if (!running || processingCommand) return;

        try {
            if (!SpeechRecognizer.isRecognitionAvailable(this)) {
                updateNotification(
                        "Speech recognition available nahi hai");
                scheduleRestart();
                return;
            }

            if (recognizer != null) {
                try {
                    recognizer.cancel();
                    recognizer.destroy();
                } catch (Exception ignored) {}

                recognizer = null;
            }

            recognizer =
                    SpeechRecognizer.createSpeechRecognizer(this);

            recognizer.setRecognitionListener(
                    new RecognitionListener() {

                @Override
                public void onReadyForSpeech(Bundle params) {}

                @Override
                public void onBeginningOfSpeech() {}

                @Override
                public void onRmsChanged(float rmsdB) {}

                @Override
                public void onBufferReceived(byte[] buffer) {}

                @Override
                public void onEndOfSpeech() {}

                @Override
                public void onError(int error) {
                    scheduleRestart();
                }

                @Override
                public void onResults(Bundle results) {
                    ArrayList<String> list =
                            results.getStringArrayList(
                                    SpeechRecognizer.RESULTS_RECOGNITION);

                    if (list != null && !list.isEmpty()) {
                        handleSpeech(list.get(0));
                    }

                    scheduleRestart();
                }

                @Override
                public void onPartialResults(Bundle results) {}

                @Override
                public void onEvent(int eventType, Bundle params) {}
            });

            Intent speech = new Intent(
                    RecognizerIntent.ACTION_RECOGNIZE_SPEECH);

            speech.putExtra(
                    RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                    RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);

            speech.putExtra(
                    RecognizerIntent.EXTRA_LANGUAGE,
                    "hi-IN");

            speech.putExtra(
                    RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE,
                    "hi-IN");

            speech.putExtra(
                    RecognizerIntent.EXTRA_PARTIAL_RESULTS,
                    false);

            recognizer.startListening(speech);

        } catch (Exception e) {
            scheduleRestart();
        }
    }

    private void scheduleRestart() {
        if (handler != null && running && !processingCommand) {
            handler.removeCallbacks(restartTask);
            handler.postDelayed(restartTask, 900);
        }
    }

    private void handleSpeech(String spoken) {
        if (spoken == null || processingCommand) return;

        String text = spoken.toLowerCase(Locale.ROOT).trim();

        String command;

        if (waitingForCommand) {
            handler.removeCallbacks(commandTimeout);
            waitingForCommand = false;
            command = text;
        } else {
            boolean wake =
                    text.contains("hey sanvi") ||
                    text.contains("hello sanvi") ||
                    text.contains("hi sanvi") ||
                    text.contains("हे सैन्वी") ||
                    text.contains("हे सान्वी") ||
                    text.contains("हेलो सान्वी") ||
                    text.contains("हाय सान्वी") ||
                    text.contains("सन्वी");

            if (!wake) return;

            command = text
                    .replace("hey sanvi", "")
                    .replace("hello sanvi", "")
                    .replace("hi sanvi", "")
                    .replace("हे सैन्वी", "")
                    .replace("हे सान्वी", "")
                    .replace("हेलो सान्वी", "")
                    .replace("हाय सान्वी", "")
                    .replace("सन्वी", "")
                    .trim();
        }

        if (command.isEmpty()) {
            waitingForCommand = true;
            updateNotification(
                    "SANVI active hai. Ab apna sawal boliye.");

            handler.removeCallbacks(commandTimeout);
            handler.postDelayed(commandTimeout, 8000);
            return;
        }

        if (command.contains("youtube") ||
                command.contains("यूट्यूब") ||
                command.contains("yt ")) {

            String query = command
                    .replace("youtube", "")
                    .replace("यूट्यूब", "")
                    .replace("yt", "")
                    .replace("par", "")
                    .replace("पर", "")
                    .replace("search karo", "")
                    .replace("search", "")
                    .replace("खोजो", "")
                    .replace("ढूंढो", "")
                    .replace("चलाओ", "")
                    .replace("chalao", "")
                    .replace("play", "")
                    .replace("bajao", "")
                    .replace("बजाओ", "")
                    .trim();

            if (query.isEmpty()) query = "trending songs";

            try {
                Intent video = new Intent(
                        Intent.ACTION_VIEW,
                        Uri.parse(
                                "https://www.youtube.com/results?search_query="
                                + Uri.encode(query)));

                video.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                startActivity(video);

                updateNotification("YouTube search: " + query);

            } catch (Exception e) {
                updateNotification("YouTube open nahi hua");
            }

            return;
        }

        if (openInstalledApp(command)) return;

        askAI(command);
    }

    private void askAI(String command) {
        processingCommand = true;

        handler.removeCallbacks(restartTask);
        updateNotification("SANVI soch rahi hai...");

        new Thread(() -> {
            String answer;

            try {
                answer = SanviAIClient.ask(
                        getApplicationContext(),
                        command);
            } catch (Exception e) {
                answer = "Maaf kijiye, abhi jawab nahi mil pa raha hai.";
            }

            final String reply = answer;

            handler.post(() -> {
                if (!running) return;

                String safeReply = reply == null
                        ? ""
                        : reply.trim();

                if (safeReply.isEmpty()) {
                    safeReply =
                            "Maaf kijiye, mujhe jawab nahi mila.";
                }

                updateNotification(
                        safeReply.length() > 100
                                ? safeReply.substring(0, 100)
                                : safeReply);

                if (ttsReady && tts != null) {
                    int speechStatus = tts.speak(
                            safeReply,
                            TextToSpeech.QUEUE_FLUSH,
                            null,
                            UTTERANCE_ID);

                    if (speechStatus == TextToSpeech.ERROR) {
                        processingCommand = false;
                        updateNotification(
                                "Voice error. SANVI dobara sun rahi hai.");
                        scheduleRestart();
                    }
                } else {
                    processingCommand = false;
                    updateNotification(
                            "Jawab ready hai. Voice available nahi hai.");
                    scheduleRestart();
                }
            });
        }).start();
    }

    private String normalize(String value) {
        String text = value.toLowerCase(Locale.ROOT);

        text = text.replace("खोल दो", "")
                .replace("खोलो", "")
                .replace("खोल", "")
                .replace("open", "")
                .replace("please", "")
                .replace("kholo", "")
                .replace("khol do", "")
                .replace("khol", "")
                .replace("chalao", "")
                .replace("चलाओ", "")
                .replace("start", "")
                .replace("launch", "")
                .replace("app", "");

        return text.replaceAll("[^\\p{L}\\p{N}]", "").trim();
    }

    private boolean openInstalledApp(String command) {
        String wanted = normalize(command);

        if (wanted.length() < 3) return false;

        PackageManager pm = getPackageManager();

        Intent query = new Intent(Intent.ACTION_MAIN);
        query.addCategory(Intent.CATEGORY_LAUNCHER);

        for (ResolveInfo info : pm.queryIntentActivities(query, 0)) {
            String label = info.loadLabel(pm).toString();
            String app = normalize(label);

            String packageName =
                    info.activityInfo.packageName.toLowerCase(Locale.ROOT);

            boolean match = wanted.equals(app)
                    || (app.length() >= 4 && wanted.contains(app))
                    || (wanted.length() >= 5 && app.contains(wanted));

            if (wanted.contains("youtube") ||
                    wanted.contains("यूट्यूब")) {
                match = packageName.contains("youtube")
                        || app.contains("youtube");

            } else if (wanted.contains("whatsapp") ||
                    wanted.contains("व्हाट्सएप")) {
                match = packageName.contains("whatsapp")
                        || app.contains("whatsapp");

            } else if (wanted.contains("chrome") ||
                    wanted.contains("क्रोम")) {
                match = packageName.contains("chrome")
                        || app.contains("chrome");

            } else if (wanted.contains("camera") ||
                    wanted.contains("कैमरा")) {
                match = app.contains("camera")
                        || app.contains("कैमरा");

            } else if (wanted.contains("xm360")) {
                match = app.contains("xm360")
                        || packageName.contains("xm360");
            }

            if (match) {
                Intent launch =
                        pm.getLaunchIntentForPackage(packageName);

                if (launch != null) {
                    try {
                        launch.addFlags(
                                Intent.FLAG_ACTIVITY_NEW_TASK);

                        startActivity(launch);

                        updateNotification(
                                label + " open kar rahi hoon");

                        return true;

                    } catch (Exception e) {
                        updateNotification(
                                label + " open nahi hua");
                        return false;
                    }
                }
            }
        }

        return false;
    }

    @Override
    public void onDestroy() {
        running = false;
        processingCommand = false;

        if (handler != null) {
            handler.removeCallbacksAndMessages(null);
        }

        if (recognizer != null) {
            try {
                recognizer.cancel();
                recognizer.destroy();
            } catch (Exception ignored) {}

            recognizer = null;
        }

        if (tts != null) {
            try {
                tts.stop();
                tts.shutdown();
            } catch (Exception ignored) {}

            tts = null;
        }

        stopForeground(true);
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }
}
