#!/data/data/com.termux/files/usr/bin/bash
set -e

cd "$HOME/sanvi-ai-v2"

mkdir -p android/app/src/main/java/com/sanvi/ai
mkdir -p android/app/src/main/res/values
mkdir -p .github/workflows

# PROJECT GRADLE
cat > android/build.gradle.kts <<'EOF'
plugins {
    id("com.android.application") version "8.7.3" apply false
}
EOF

# APP GRADLE
cat > android/app/build.gradle.kts <<'EOF'
plugins {
    id("com.android.application")
}

android {
    namespace = "com.sanvi.ai"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.sanvi.ai"
        minSdk = 23
        targetSdk = 35
        versionCode = 2
        versionName = "2.0"
    }
}
EOF

# SETTINGS
cat > android/settings.gradle.kts <<'EOF'
pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
    }
}
rootProject.name = "SANVI"
include(":app")
EOF

# MANIFEST
cat > android/app/src/main/AndroidManifest.xml <<'EOF'
<manifest xmlns:android="http://schemas.android.com/apk/res/android">

    <uses-permission android:name="android.permission.INTERNET"/>
    <uses-permission android:name="android.permission.RECORD_AUDIO"/>

    <queries>
        <intent>
            <action android:name="android.intent.action.MAIN"/>
            <category android:name="android.intent.category.LAUNCHER"/>
        </intent>
    </queries>

    <application
        android:allowBackup="false"
        android:label="SANVI AI"
        android:theme="@style/AppTheme">

        <activity
            android:name=".MainActivity"
            android:exported="true">
            <intent-filter>
                <action android:name="android.intent.action.MAIN"/>
                <category android:name="android.intent.category.LAUNCHER"/>
            </intent-filter>
        </activity>

    </application>
</manifest>
EOF

# THEME
cat > android/app/src/main/res/values/styles.xml <<'EOF'
<resources>
    <style name="AppTheme" parent="@android:style/Theme.Material.NoActionBar">
        <item name="android:fontFamily">sans</item>
        <item name="android:windowLightStatusBar">false</item>
        <item name="android:statusBarColor">#09090D</item>
        <item name="android:navigationBarColor">#09090D</item>
        <item name="android:windowBackground">#09090D</item>
        <item name="android:colorAccent">#FF334F</item>
    </style>
</resources>
EOF

# MAIN ACTIVITY
cat > android/app/src/main/java/com/sanvi/ai/MainActivity.java <<'EOF'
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

    private SharedPreferences prefs;
    private TextToSpeech tts;
    private EditText messageInput;
    private EditText keyInput;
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

        keyInput = new EditText(this);
        keyInput.setSingleLine(true);
        keyInput.setTextColor(Color.WHITE);
        keyInput.setHintTextColor(Color.GRAY);
        keyInput.setHint("Gemini API Key");
        keyInput.setText(prefs.getString("api_key", ""));
        keyInput.setBackgroundColor(Color.rgb(35, 35, 43));
        root.addView(keyInput);

        Button saveKey = makeButton("SAVE API KEY");
        root.addView(saveKey);
        saveKey.setOnClickListener(v -> {
            String key = keyInput.getText().toString().trim();
            if (key.isEmpty()) {
                say("Pehle API key enter karein.");
            } else {
                prefs.edit().putString("api_key", key).apply();
                say("API key save ho gayi.");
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
        if (requestCode == AUDIO_PERMISSION && results.length > 0
                && results[0] == PackageManager.PERMISSION_GRANTED) {
            startVoice();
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

    private String normalize(String s) {
        return s.toLowerCase(Locale.ROOT)
                .replace(" ", "")
                .replace(" खोलो", "")
                .replace("open", "")
                .replace("kholo", "")
                .replace("खोलो", "")
                .replace("chalao", "")
                .replace("चलाओ", "")
                .trim();
    }

    private boolean tryOpenApp(String message) {
        String lower = message.toLowerCase(Locale.ROOT);
        boolean command = lower.contains("open ")
                || lower.contains(" खोल")
                || lower.contains("खोलो")
                || lower.contains("chalao")
                || lower.contains("चलाओ")
                || lower.startsWith("launch ");

        if (!command) return false;

        String wanted = normalize(lower);
        PackageManager pm = getPackageManager();
        Intent launcher = new Intent(Intent.ACTION_MAIN, null);
        launcher.addCategory(Intent.CATEGORY_LAUNCHER);

        for (ResolveInfo info : pm.queryIntentActivities(launcher, 0)) {
            String label = info.loadLabel(pm).toString();
            String app = normalize(label);

            if (!app.isEmpty() && (wanted.contains(app)
                    || app.contains(wanted))) {
                Intent launch = pm.getLaunchIntentForPackage(
                        info.activityInfo.packageName);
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

        appendChat("SANVI: Yeh app mujhe installed apps mein nahi mili.");
        say("Yeh app installed apps mein nahi mili.");
        return true;
    }

    private void sendMessage() {
        String message = messageInput.getText().toString().trim();
        if (message.isEmpty()) return;

        messageInput.setText("");

        if (tryOpenApp(message)) return;

        String key = prefs.getString("api_key", "");
        if (key.isEmpty()) {
            appendChat("SANVI: Pehle Gemini API key save karein.");
            say("Pehle API key save karein.");
            return;
        }

        appendChat("YOU: " + message);
        appendChat("SANVI: Soch rahi hoon...");

        new Thread(() -> {
            String answer = askAI(key, message);
            runOnUiThread(() -> {
                String old = chat.getText().toString();
                old = old.replace("SANVI: Soch rahi hoon...\n\n", "");
                chat.setText(old);
                appendChat("SANVI: " + answer);
                say(answer);
            });
        }).start();
    }

    private synchronized String askAI(String key, String message) {
        HttpURLConnection connection = null;
        try {
            JSONArray history = new JSONArray(
                    prefs.getString("conversation_history", "[]"));
            JSONArray contents = new JSONArray();

            int start = Math.max(0, history.length() - 18);
            for (int i = start; i < history.length(); i++) {
                contents.put(history.getJSONObject(i));
            }

            JSONObject userPart = new JSONObject();
            userPart.put("text", message);
            JSONArray userParts = new JSONArray();
            userParts.put(userPart);

            JSONObject userContent = new JSONObject();
            userContent.put("role", "user");
            userContent.put("parts", userParts);
            contents.put(userContent);

            JSONObject instructionPart = new JSONObject();
            instructionPart.put("text",
                    "Tumhara naam SANVI AI hai. Tum friendly intelligent " +
                    "female personal assistant ho. Hindi ya Hinglish mein " +
                    "natural aur helpful jawab do. Pichhli conversation " +
                    "ka context yaad rakho. Apne aap ko Gemini mat batao. " +
                    "Phone ke sensitive actions bina user ki permission " +
                    "ke karne ka daava mat karo.");

            JSONArray instructionParts = new JSONArray();
            instructionParts.put(instructionPart);
            JSONObject systemInstruction = new JSONObject();
            systemInstruction.put("parts", instructionParts);

            JSONObject body = new JSONObject();
            body.put("contents", contents);
            body.put("systemInstruction", systemInstruction);

            URL url = new URL(
              "https://generativelanguage.googleapis.com/v1beta/models/gemini-2.5-flash:generateContent?key="
              + java.net.URLEncoder.encode(key, "UTF-8"));

            connection = (HttpURLConnection) url.openConnection();
            connection.setRequestMethod("POST");
            connection.setConnectTimeout(20000);
            connection.setReadTimeout(30000);
            connection.setDoOutput(true);
            connection.setRequestProperty(
                    "Content-Type", "application/json");

            try (OutputStream out = connection.getOutputStream()) {
                out.write(body.toString().getBytes("UTF-8"));
            }

            int status = connection.getResponseCode();
            InputStream stream = status >= 200 && status < 300
                    ? connection.getInputStream()
                    : connection.getErrorStream();

            BufferedReader reader = new BufferedReader(
                    new InputStreamReader(stream, "UTF-8"));
            StringBuilder result = new StringBuilder();
            String line;
            while ((line = reader.readLine()) != null) {
                result.append(line);
            }
            reader.close();

            if (status < 200 || status >= 300) {
                return "API Error " + status + ": " + result;
            }

            JSONObject response = new JSONObject(result.toString());
            String answer = response.getJSONArray("candidates")
                    .getJSONObject(0)
                    .getJSONObject("content")
                    .getJSONArray("parts")
                    .getJSONObject(0)
                    .getString("text");

            JSONObject modelPart = new JSONObject();
            modelPart.put("text", answer);
            JSONArray modelParts = new JSONArray();
            modelParts.put(modelPart);

            JSONObject modelContent = new JSONObject();
            modelContent.put("role", "model");
            modelContent.put("parts", modelParts);

            JSONArray saved = new JSONArray();
            int keep = Math.max(0, history.length() - 16);
            for (int i = keep; i < history.length(); i++) {
                saved.put(history.getJSONObject(i));
            }
            saved.put(userContent);
            saved.put(modelContent);

            prefs.edit().putString(
                    "conversation_history", saved.toString()).apply();

            return answer;

        } catch (Exception e) {
            return "Connection Error: " + e.getMessage();
        } finally {
            if (connection != null) connection.disconnect();
        }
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
EOF

# GITHUB BUILD WORKFLOW
cat > .github/workflows/build.yml <<'EOF'
name: SANVI AI V2 APK Build

on:
  workflow_dispatch:
  push:
    branches: [main]

permissions:
  contents: read

jobs:
  build:
    runs-on: ubuntu-latest
    steps:
      - name: Checkout
        uses: actions/checkout@v4

      - name: Setup Java
        uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: '17'

      - name: Setup Android SDK
        uses: android-actions/setup-android@v3

      - name: Install Android SDK packages
        run: sdkmanager "platform-tools" "platforms;android-35" "build-tools;35.0.0"

      - name: Setup Gradle
        uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: '8.9'

      - name: Build APK
        run: gradle -p android assembleDebug

      - name: Upload APK
        uses: actions/upload-artifact@v4
        with:
          name: SANVI-AI-V2-APK
          path: android/app/build/outputs/apk/debug/app-debug.apk
EOF

cat > README.md <<'EOF'
# SANVI AI V2
Personal Android assistant prototype.

Features:
- Hindi/Hinglish AI chat
- Gemini API connection
- Local conversation history
- Hindi speech input and text-to-speech
- Installed app launcher
- GitHub Actions APK build

Sensitive device actions are not implemented in this foundation.
They must be added with explicit user approval and Android permissions.
EOF

echo "SANVI AI V2 FILES CREATED"
