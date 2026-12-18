package com.sanvi.ai;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;

public class SanviAIClient {

    private static final String PREFS = "SANVI";

    private static final String INSTRUCTIONS =
            "Tumhara naam SANVI AI hai. Tum friendly intelligent "
            + "female personal assistant ho. Hindi ya Hinglish mein "
            + "natural aur helpful jawab do. Apne aap ko Gemini mat batao. "
            + "Phone ke sensitive actions bina user ki permission ke "
            + "karne ka daava mat karo.";

    public static synchronized String ask(
            Context context, String message) {

        SharedPreferences prefs =
                context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);

        String openAiKey =
                prefs.getString("openai_api_key", "");

        String geminiKey =
                prefs.getString("gemini_api_key",
                        prefs.getString("api_key", ""));

        String openAiError = "";

        if (!openAiKey.isEmpty()) {
            try {
                String answer = askOpenAI(prefs, openAiKey, message);
                saveConversation(prefs, message, answer);
                return answer;
            } catch (Exception e) {
                openAiError = e.getMessage();
            }
        }

        if (!geminiKey.isEmpty()) {
            try {
                String answer = askGemini(prefs, geminiKey, message);
                saveConversation(prefs, message, answer);
                return answer + " Gemini Backup active hai.";
            } catch (Exception e) {
                return "OpenAI aur Gemini dono connect nahi hue. "
                        + "OpenAI: " + openAiError
                        + " | Gemini: " + e.getMessage();
            }
        }

        return "API key save nahi hai ya OpenAI connect nahi hua. "
                + openAiError;
    }

    private static String askOpenAI(
            SharedPreferences prefs, String key, String message)
            throws Exception {

        HttpURLConnection connection = null;

        try {
            JSONArray history = new JSONArray(
                    prefs.getString("conversation_history", "[]"));

            JSONArray input = new JSONArray();
            int start = Math.max(0, history.length() - 18);

            for (int i = start; i < history.length(); i++) {
                JSONObject old = history.getJSONObject(i);
                String role = old.optString("role", "");

                if (!role.equals("user") && !role.equals("model")
                        && !role.equals("assistant")) continue;

                JSONArray parts = old.optJSONArray("parts");
                if (parts == null || parts.length() == 0) continue;

                String oldText =
                        parts.getJSONObject(0).optString("text", "");
                if (oldText.isEmpty()) continue;

                JSONObject item = new JSONObject();
                item.put("role",
                        role.equals("model") ? "assistant" : role);
                item.put("content", oldText);
                input.put(item);
            }

            JSONObject current = new JSONObject();
            current.put("role", "user");
            current.put("content", message);
            input.put(current);

            JSONObject body = new JSONObject();
            body.put("model", "gpt-6-luna");
            body.put("instructions", INSTRUCTIONS);
            body.put("input", input);

            connection = (HttpURLConnection)
                    new URL("https://api.openai.com/v1/responses")
                            .openConnection();

            connection.setRequestMethod("POST");
            connection.setConnectTimeout(20000);
            connection.setReadTimeout(45000);
            connection.setDoOutput(true);
            connection.setRequestProperty(
                    "Content-Type", "application/json");
            connection.setRequestProperty(
                    "Authorization", "Bearer " + key);

            try (OutputStream out = connection.getOutputStream()) {
                out.write(body.toString().getBytes("UTF-8"));
            }

            int status = connection.getResponseCode();
            String result = readResponse(connection, status);

            if (status < 200 || status >= 300) {
                throw new Exception("OpenAI HTTP " + status);
            }

            JSONObject response = new JSONObject(result);
            JSONArray output = response.optJSONArray("output");

            if (output != null) {
                for (int i = 0; i < output.length(); i++) {
                    JSONObject item = output.getJSONObject(i);

                    if (!"message".equals(
                            item.optString("type"))) continue;

                    JSONArray content = item.optJSONArray("content");
                    if (content == null) continue;

                    for (int j = 0; j < content.length(); j++) {
                        JSONObject part = content.getJSONObject(j);

                        if ("output_text".equals(
                                part.optString("type"))) {
                            String answer =
                                    part.optString("text", "");
                            if (!answer.isEmpty()) return answer;
                        }
                    }
                }
            }

            throw new Exception("OpenAI response empty.");

        } finally {
            if (connection != null) connection.disconnect();
        }
    }

    private static String askGemini(
            SharedPreferences prefs, String key, String message)
            throws Exception {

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
            instructionPart.put("text", INSTRUCTIONS);

            JSONArray instructionParts = new JSONArray();
            instructionParts.put(instructionPart);

            JSONObject systemInstruction = new JSONObject();
            systemInstruction.put("parts", instructionParts);

            JSONObject body = new JSONObject();
            body.put("contents", contents);
            body.put("systemInstruction", systemInstruction);

            String encodedKey = URLEncoder.encode(key, "UTF-8");

            String endpoint =
                    "https://generativelanguage.googleapis.com/v1beta/"
                    + "models/gemini-2.5-flash:generateContent?key="
                    + encodedKey;

            connection = (HttpURLConnection)
                    new URL(endpoint).openConnection();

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
            String result = readResponse(connection, status);

            if (status < 200 || status >= 300) {
                throw new Exception("Gemini HTTP " + status);
            }

            JSONObject response = new JSONObject(result);
            JSONArray candidates = response.optJSONArray("candidates");

            if (candidates == null || candidates.length() == 0) {
                throw new Exception("Gemini response empty.");
            }

            return candidates.getJSONObject(0)
                    .getJSONObject("content")
                    .getJSONArray("parts")
                    .getJSONObject(0)
                    .getString("text");

        } finally {
            if (connection != null) connection.disconnect();
        }
    }

    private static String readResponse(
            HttpURLConnection connection, int status)
            throws Exception {

        InputStream stream = status >= 200 && status < 300
                ? connection.getInputStream()
                : connection.getErrorStream();

        if (stream == null) return "";

        StringBuilder result = new StringBuilder();

        try (BufferedReader reader = new BufferedReader(
                new InputStreamReader(stream, "UTF-8"))) {
            String line;
            while ((line = reader.readLine()) != null) {
                result.append(line);
            }
        }

        return result.toString();
    }

    private static void saveConversation(
            SharedPreferences prefs, String message, String answer) {

        try {
            JSONArray history = new JSONArray(
                    prefs.getString("conversation_history", "[]"));

            JSONArray saved = new JSONArray();
            int keep = Math.max(0, history.length() - 16);

            for (int i = keep; i < history.length(); i++) {
                saved.put(history.getJSONObject(i));
            }

            JSONObject userPart = new JSONObject();
            userPart.put("text", message);

            JSONArray userParts = new JSONArray();
            userParts.put(userPart);

            JSONObject userContent = new JSONObject();
            userContent.put("role", "user");
            userContent.put("parts", userParts);

            JSONObject modelPart = new JSONObject();
            modelPart.put("text", answer);

            JSONArray modelParts = new JSONArray();
            modelParts.put(modelPart);

            JSONObject modelContent = new JSONObject();
            modelContent.put("role", "model");
            modelContent.put("parts", modelParts);

            saved.put(userContent);
            saved.put(modelContent);

            prefs.edit().putString(
                    "conversation_history", saved.toString()).apply();

        } catch (Exception ignored) {
        }
    }
}
