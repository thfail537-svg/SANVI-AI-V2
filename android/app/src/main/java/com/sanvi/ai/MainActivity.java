package com.sanvi.ai;

import android.app.Activity;
import android.os.Bundle;
import android.Manifest;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.speech.RecognizerIntent;
import android.speech.tts.TextToSpeech;
import android.graphics.Color;
import android.view.Gravity;
import android.view.View;
import android.widget.*;
import org.json.JSONArray;
import org.json.JSONObject;
import java.net.URL;
import java.net.HttpURLConnection;
import java.io.*;
import java.util.Locale;
import java.util.ArrayList;

public class MainActivity extends Activity {

    private static final int VOICE_REQUEST = 102;
    private static final int AUDIO_PERMISSION = 101;
    private static final int BACKGROUND_AUDIO_PERMISSION = 103;
    private static final int NOTIFICATION_PERMISSION = 104;

    private SharedPreferences prefs;
    private TextToSpeech tts;
    private EditText messageInput;
    private EditText keyInput;
    private EditText openAiKeyInput;
    private TextView chat;
    private LinearLayout root;
    private boolean ttsReady = false;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);

        prefs = getSharedPreferences("SANVI", MODE_PRIVATE);
        buildUI();

        tts = new TextToSpeech(this, status -> {
            if (status == TextToSpeech.SUCCESS) {
                int result = tts.setLanguage(new Locale("hi", "IN"));
                ttsReady = result != TextToSpeech.LANG_MISSING_DATA
                        && result != TextToSpeech.LANG_NOT_SUPPORTED;
            }
        });

        chat.setText(prefs.getString("chat_display",
                "Namaste! Main SANVI AI hoon. Aapki personal assistant.\n"));
    }

    private void buildUI() {
        root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(20, 18, 20, 12);
        root.setBackgroundColor(Color.rgb(9, 9, 13));

        TextView title = new TextView(this);
        title.setText("SANVI AI");
        title.setTextColor(Color.rgb(255, 55, 80));
        title.setTextSize(30);
        title.setGravity(Gravity.CENTER);
        title.setPadding(0, 12, 0, 4);
        title.setTypeface(null, 1);
        root.addView(title);

        TextView subtitle = new TextView(this);
        subtitle.setText("YOUR PERSONAL AI ASSISTANT");
        subtitle.setTextColor(Color.LTGRAY);
        subtitle.setTextSize(11);
        subtitle.setGravity(Gravity.CENTER);
        subtitle.setPadding(0, 0, 0, 18);
        root.addView(subtitle);

        openAiKeyInput = new EditText(this);
        openAiKeyInput.setSingleLine(true);
        openAiKeyInput.setInputType(129);
        openAiKeyInput.setTextColor(Color.WHITE);
        openAiKeyInput.setHintTextColor(Color.GRAY);
        openAiKeyInput.setHint("OpenAI API Key (Primary)");
        openAiKeyInput.setText(prefs.getString("openai_api_key", ""));
        openAiKeyInput.setBackgroundColor(Color.rgb(35, 35, 43));
        root.addView(openAiKeyInput);

        Button saveOpenAiKey = makeButton("SAVE OPENAI KEY");
        root.addView(saveOpenAiKey);
        saveOpenAiKey.setOnClickListener(v -> {
            String key = openAiKeyInput.getText().toString().trim();
            if (key.isEmpty()) {
                say("OpenAI key enter karein.");
            } else {
                prefs.edit().putString("openai_api_key", key).apply();
                say("OpenAI key save ho gayi.");
            }
        });

        keyInput = new EditText(this);
        keyInput.setSingleLine(true);
        keyInput.setInputType(129);
        keyInput.setTextColor(Color.WHITE);
        keyInput.setHintTextColor(Color.GRAY);
        keyInput.setHint("Gemini API Key (Backup)");
        keyInput.setText(prefs.getString(
                "gemini_api_key", prefs.getString("api_key", "")));
        keyInput.setBackgroundColor(Color.rgb(35, 35, 43));
        root.addView(keyInput);

        Button saveKey = makeButton("SAVE GEMINI KEY");
        root.addView(saveKey);
        saveKey.setOnClickListener(v -> {
            String key = keyInput.getText().toString().trim();
            if (key.isEmpty()) {
                say("Gemini key enter karein.");
            } else {
                prefs.edit()
                        .putString("gemini_api_key", key)
                        .putString("api_key", key)
                        .apply();
                say("Gemini backup key save ho gayi.");
            }
        });

        ScrollView scroll = new ScrollView(this);
        chat = new TextView(this);
        chat.setTextColor(Color.WHITE);
        chat.setTextSize(16);
        chat.setPadding(12, 14, 12, 14);
        chat.setGravity(Gravity.BOTTOM);
        scroll.addView(chat);
        LinearLayout.LayoutParams scrollParams =
                new LinearLayout.LayoutParams(-1, 0, 1);
        scrollParams.setMargins(0, 14, 0, 12);
        root.addView(scroll, scrollParams);

        messageInput = new EditText(this);
        messageInput.setTextColor(Color.WHITE);
        messageInput.setHintTextColor(Color.GRAY);
        messageInput.setHint("SANVI se kuch bhi poochhein...");
        messageInput.setBackgroundColor(Color.rgb(35, 35, 43));
        root.addView(messageInput);

        Button send = makeButton("SEND MESSAGE");
        root.addView(send);
        send.setOnClickListener(v -> sendMessage());

        Button voice = makeButton("🎤  BOLKAR PUCHHEIN");
        root.addView(voice);
        voice.setOnClickListener(v -> startVoice());

        Button startBackground = makeButton("🎧 START HEY SANVI LISTENING");
        root.addView(startBackground);
        startBackground.setOnClickListener(v -> startBackgroundVoice());

        Button stopBackground = makeButton("■ STOP BACKGROUND LISTENING");
        root.addView(stopBackground);
        stopBackground.setOnClickListener(v -> {
            stopService(new Intent(this, VoiceService.class));
            say("Background listening band kar di.");
        });

        Button clear = makeButton("CLEAR CONVERSATION");
        root.addView(clear);
        clear.setOnClickListener(v -> {
            prefs.edit().remove("conversation_history")
                    .putString("chat_display", "").apply();
            chat.setText("");
            say("Conversation clear kar di.");
        });

        setContentView(root);
    }

    private void startBackgroundVoice() {
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO)
                != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(
                    new String[]{Manifest.permission.RECORD_AUDIO},
                    BACKGROUND_AUDIO_PERMISSION);
            return;
        }

        launchBackgroundVoiceService();
    }

    private void launchBackgroundVoiceService() {
        Intent service = new Intent(this, VoiceService.class);

        try {
            if (android.os.Build.VERSION.SDK_INT >= 26) {
                startForegroundService(service);
            } else {
                startService(service);
            }
            say("SANVI listening service shuru kar rahi hoon.");
        } catch (Exception e) {
            say("Background listening shuru nahi ho payi.");
        }
    }

    private Button makeButton(String text) {
        Button b = new Button(this);
        b.setText(text);
        b.setTextColor(Color.WHITE);
        b.setTextSize(13);
        b.setAllCaps(false);
        b.setBackgroundTintList(
                android.content.res.ColorStateList.valueOf(
                        Color.rgb(170, 25, 48)));
        LinearLayout.LayoutParams p =
                new LinearLayout.LayoutParams(-1, -2);
        p.setMargins(0, 5, 0, 5);
        b.setLayoutParams(p);
        return b;
    }

    private void appendChat(String text) {
        chat.append(text + "\n\n");
        prefs.edit().putString("chat_display",
                chat.getText().toString()).apply();
    }

    private void say(String text) {
        if (ttsReady && tts != null) {
            tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, "SANVI");
        }
    }

    private void startVoice() {
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO)
                != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(
                    new String[]{Manifest.permission.RECORD_AUDIO},
                    AUDIO_PERMISSION);
            return;
        }

        try {
            Intent intent = new Intent(
                    RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
            intent.putExtra(
                    RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                    RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
            intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE, "hi-IN");
            intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE,
                    "hi-IN");
            intent.putExtra(RecognizerIntent.EXTRA_PROMPT,
                    "SANVI ko bolkar command dein");
            startActivityForResult(intent, VOICE_REQUEST);
        } catch (Exception e) {
            say("Voice recognition abhi available nahi hai.");
        }
    }

    @Override
    public void onRequestPermissionsResult(
            int requestCode, String[] permissions, int[] results) {
        super.onRequestPermissionsResult(
                requestCode, permissions, results);

        if (results.length == 0 ||
                results[0] != PackageManager.PERMISSION_GRANTED) {
            return;
        }

        if (requestCode == AUDIO_PERMISSION) {
            startVoice();
        } else if (requestCode == BACKGROUND_AUDIO_PERMISSION) {
            launchBackgroundVoiceService();
        }
    }

    @Override
    protected void onActivityResult(
            int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);

        if (requestCode == VOICE_REQUEST
                && resultCode == RESULT_OK && data != null) {
            ArrayList<String> results = data.getStringArrayListExtra(
                    RecognizerIntent.EXTRA_RESULTS);
            if (results != null && !results.isEmpty()) {
                messageInput.setText(results.get(0));
                sendMessage();
            }
        }
    }

    private String normalize(String value) {
        String text = value.toLowerCase(Locale.ROOT);
        text = text.replace("खोल दो", "")
                .replace("खोलो", "")
                .replace("खोल", "")
                .replace("open", "")
                .replace("please", "")
                .replace("khol do", "")
                .replace("kholo", "")
                .replace("khol", "")
                .replace("chalao", "")
                .replace("चलाओ", "")
                .replace("start", "")
                .replace("launch", "")
                .replace("app", "");
        return text.replaceAll("[^\\p{L}\\p{N}]", "").trim();
    }

    private boolean tryYouTubeSearch(String message) {
        String lower = message.toLowerCase(Locale.ROOT);

        if (!(lower.contains("youtube") || lower.contains("यूट्यूब")
                || lower.contains("yt "))) return false;

        String query = lower
                .replace("youtube", "")
                .replace("यूट्यूब", "")
                .replace("yt", "")
                .replace("par", "")
                .replace("पर", "")
                .replace("search karo", "")
                .replace("search", "")
                .replace("खोजो", "")
                .replace("ढूंढो", "")
                .replace("play", "")
                .replace("chalao", "")
                .replace("चलाओ", "")
                .replace("bajao", "")
                .replace("बजाओ", "")
                .trim();

        if (query.isEmpty()) {
            appendChat("SANVI: YouTube par kya search karna hai?");
            say("YouTube par kya search karna hai?");
            return true;
        }

        try {
            Intent intent = new Intent(
                    Intent.ACTION_VIEW,
                    android.net.Uri.parse(
                            "https://www.youtube.com/results?search_query="
                                    + android.net.Uri.encode(query)));
            startActivity(intent);
            appendChat("SANVI: YouTube par " + query + " search kar rahi hoon.");
            say("YouTube par search kar rahi hoon.");
        } catch (Exception e) {
            appendChat("SANVI: YouTube search open nahi hua.");
            say("YouTube search open nahi hua.");
        }
        return true;
    }

    private boolean tryOpenApp(String message) {
        String wanted = normalize(message);
        if (wanted.length() < 3) return false;

        String lower = message.toLowerCase(Locale.ROOT);
        boolean command = lower.contains("open")
                || lower.contains("खोल")
                || lower.contains("khol")
                || lower.contains("chalao")
                || lower.contains("चलाओ")
                || lower.contains("start")
                || lower.contains("launch");

        if (!command) return false;

        PackageManager pm = getPackageManager();
        Intent launcher = new Intent(Intent.ACTION_MAIN, null);
        launcher.addCategory(Intent.CATEGORY_LAUNCHER);

        for (ResolveInfo info : pm.queryIntentActivities(launcher, 0)) {
            String label = info.loadLabel(pm).toString();
            String app = normalize(label);
            String packageName =
                    info.activityInfo.packageName.toLowerCase(Locale.ROOT);

            boolean match = wanted.equals(app)
                    || (app.length() >= 4 && wanted.contains(app))
                    || (wanted.length() >= 5 && app.contains(wanted));

            if (wanted.contains("youtube") || wanted.contains("यूट्यूब")) {
                match = packageName.contains("youtube");
            } else if (wanted.contains("whatsapp") || wanted.contains("व्हाट्सएप")) {
                match = packageName.contains("whatsapp");
            } else if (wanted.contains("chrome") || wanted.contains("क्रोम")) {
                match = packageName.contains("chrome");
            } else if (wanted.contains("camera") || wanted.contains("कैमरा")) {
                match = app.contains("camera") || app.contains("कैमरा");
            } else if (wanted.contains("xm360")) {
                match = packageName.contains("xm360") || app.contains("xm360");
            }

            if (match) {
                Intent launch = pm.getLaunchIntentForPackage(packageName);
                if (launch != null) {
                    try {
                        startActivity(launch);
                        appendChat("SANVI: " + label + " open kar rahi hoon.");
                        say(label + " open kar rahi hoon.");
                    } catch (Exception e) {
                        say("App open nahi ho paya.");
                    }
                    return true;
                }
            }
        }

        appendChat("SANVI: Yeh app installed apps mein nahi mili.");
        say("Yeh app installed apps mein nahi mili.");
        return true;
    }


    private void sendMessage() {
        String message = messageInput.getText().toString().trim();
        if (message.isEmpty()) return;

        messageInput.setText("");

        if (tryYouTubeSearch(message)) return;
        if (tryOpenApp(message)) return;

        String openAiKey = prefs.getString("openai_api_key", "");
        String geminiKey = prefs.getString(
                "gemini_api_key", prefs.getString("api_key", ""));

        if (openAiKey.isEmpty() && geminiKey.isEmpty()) {
            appendChat("SANVI: Pehle OpenAI ya Gemini API key save karein.");
            say("Pehle API key save karein.");
            return;
        }

        appendChat("YOU: " + message);
        appendChat("SANVI: Soch rahi hoon...");

        new Thread(() -> {
            String answer = SanviAIClient.ask(getApplicationContext(), message);

            runOnUiThread(() -> {
                String old = chat.getText().toString();
                old = old.replace("SANVI: Soch rahi hoon...\n\n", "");
                chat.setText(old);
                appendChat("SANVI: " + answer);
                say(answer);
            });
        }).start();
    }

    @Override
    protected void onDestroy() {
        if (tts != null) {
            tts.stop();
            tts.shutdown();
        }
        super.onDestroy();
    }
}
