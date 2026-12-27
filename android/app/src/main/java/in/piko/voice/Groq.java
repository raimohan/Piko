package in.piko.voice;

import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import org.json.*;

final class Groq {
  static final String HOST = "https://api.groq.com/openai/v1/";
  static final String ASR = "whisper-large-v3-turbo",
      EDITOR = "openai/gpt-oss-120b",
      BACKUP = "openai/gpt-oss-20b";
  private final String key;
  private volatile HttpURLConnection live;
  private volatile boolean cancelled;

  interface Connections {
    HttpURLConnection open(URL url) throws IOException;
  }

  private final Connections connections;

  Groq(String key) {
    this(key, url -> (HttpURLConnection) url.openConnection());
  }

  Groq(String key, Connections connections) {
    this.key = key;
    this.connections = connections;
  }

  static final class Problem extends IOException {
    final boolean retry;

    Problem(String message, boolean retry) {
      super(message);
      this.retry = retry;
    }
  }

  void cancel() {
    cancelled = true;
    HttpURLConnection c = live;
    if (c != null) new Thread(c::disconnect, "piko-close").start();
  }

  private void check() throws IOException {
    if (cancelled || Thread.currentThread().isInterrupted()) throw new InterruptedIOException();
  }

  private static final class EditorUnavailable extends IOException {}

  private JSONObject call(String path, String mime, byte[] prefix, File file, byte[] suffix)
      throws Exception {
    check();
    HttpURLConnection c = connections.open(new URL(HOST + path));
    live = c;
    try {
      c.setInstanceFollowRedirects(false);
      c.setUseCaches(false);
      c.setConnectTimeout(12000);
      c.setReadTimeout(35000);
      c.setRequestMethod("POST");
      c.setRequestProperty("Authorization", "Bearer " + key);
      c.setRequestProperty("Content-Type", mime);
      c.setRequestProperty("Accept", "application/json");
      c.setDoOutput(true);
      c.setFixedLengthStreamingMode(
          prefix.length + (file == null ? 0 : file.length()) + suffix.length);
      check();
      try (OutputStream out = new BufferedOutputStream(c.getOutputStream())) {
        out.write(prefix);
        if (file != null)
          try (InputStream in = new FileInputStream(file)) {
            byte[] buf = new byte[16384];
            int n;
            while ((n = in.read(buf)) != -1) {
              check();
              out.write(buf, 0, n);
            }
          }
        out.write(suffix);
      }
      int code = c.getResponseCode();
      if (path.equals("chat/completions")
          && (code == 400 || code == 403 || code == 404 || code == 413 || code == 422 || code == 429
              || code >= 500)) throw new EditorUnavailable();
      if (code == 401 || code == 403)
        throw new Problem("Check your Groq key and model access in Settings.", false);
      if (code == 429)
        throw new Problem("Groq’s limit was reached. Wait a moment and retry.", true);
      if (code == 413) throw new Problem("That recording is too long. Try a shorter one.", false);
      if (code == 400 || code == 422)
        throw new Problem("Groq couldn’t process that recording. Try again.", false);
      if (code < 200 || code >= 300)
        throw new Problem("Groq is unavailable (" + code + "). Try again shortly.", true);
      try (InputStream in = new BufferedInputStream(c.getInputStream());
          ByteArrayOutputStream result = new ByteArrayOutputStream()) {
        byte[] buf = new byte[8192];
        int n;
        while ((n = in.read(buf)) != -1) {
          check();
          if (result.size() + n > 1500000) throw new IOException();
          result.write(buf, 0, n);
        }
        return new JSONObject(result.toString("UTF-8"));
      }
    } finally {
      live = null;
      c.disconnect();
    }
  }

  private static byte[] bytes(String s) {
    return s.getBytes(StandardCharsets.UTF_8);
  }

  String listen(File file, int lang, Map<String, String> dict) throws Exception {
    String boundary = "Piko" + UUID.randomUUID().toString().replace("-", "");
    Map<String, String> parts = new LinkedHashMap<>();
    parts.put("model", ASR);
    parts.put("response_format", "verbose_json");
    parts.put("temperature", "0");
    if (TextRules.language(lang) != null) parts.put("language", TextRules.language(lang));
    StringBuilder terms = new StringBuilder();
    for (String s : dict.values()) {
      if (terms.length() + s.length() > 160) break;
      if (terms.length() > 0) terms.append(", ");
      terms.append(s);
    }
    if (terms.length() > 0) parts.put("prompt", terms.toString());
    StringBuilder sb = new StringBuilder();
    for (Map.Entry<String, String> field : parts.entrySet()) {
      sb.append("--")
          .append(boundary)
          .append("\r\nContent-Disposition: form-data; name=\"")
          .append(field.getKey())
          .append("\"\r\n\r\n")
          .append(field.getValue())
          .append("\r\n");
    }
    sb.append("--")
        .append(boundary)
        .append(
            "\r\n"
                + "Content-Disposition: form-data; name=\"file\"; filename=\"speech.m4a\"\r\n"
                + "Content-Type: audio/mp4\r\n\r\n");
    JSONObject result =
        call(
            "audio/transcriptions",
            "multipart/form-data; boundary=" + boundary,
            bytes(sb.toString()),
            file,
            bytes("\r\n--" + boundary + "--\r\n"));
    String text = result.getString("text").trim();
    JSONArray segments = result.optJSONArray("segments");
    boolean silent = segments != null && segments.length() > 0;
    if (segments != null)
      for (int i = 0; i < segments.length(); i++) {
        JSONObject s = segments.getJSONObject(i);
        if (s.optDouble("no_speech_prob", 0) < 0.85 || s.optDouble("avg_logprob", -2) > -0.4)
          silent = false;
      }
    if (silent || text.isEmpty())
      throw new Problem("No speech detected. Move closer and try again.", false);
    return text;
  }

  private static JSONObject message(String role, String text) throws JSONException {
    return new JSONObject().put("role", role).put("content", text);
  }

  private static JSONObject speech(String raw, Map<String, String> words, boolean suggest)
      throws JSONException {
    return message(
        "user",
        new JSONObject()
            .put("speech", raw)
            .put("spellings", new JSONObject(words))
            .put(
                "pronunciationHints",
                suggest ? new JSONObject(SpellingHints.find(raw, words)) : null)
            .toString());
  }

  private static void example(JSONArray messages, int style, String spoken, String revised)
      throws JSONException {
    messages.put(speech(spoken, Collections.emptyMap(), false));
    messages.put(message("assistant", style == 3 ? "• " + revised : revised));
  }

  String format(String raw, int lang, int style, Map<String, String> words) throws Exception {
    if (style == 4 && lang != 3) return TextRules.replaceWords(raw, words);
    boolean backup = false;
    for (int pass = 0; pass < 2; pass++) {
      check();
      String instructions = TextRules.instructions(lang, style);
      if (pass == 1 && style != 4)
        instructions +=
            " Recheck the correction carefully. Resolve the final choice and fix grammar. Keep"
                + " uncertainty and unrelated details. Return the intended message only.";
      JSONArray messages = new JSONArray().put(message("system", instructions));
      if (TextRules.needsExamples(raw, style)) {
        if (lang == 0 || lang == 1) {
          example(
              messages,
              style,
              "I'll bring the files Friday. I'm busy Thursday. Wait, actually, I can do Thursday"
                  + " instead of Friday.",
              style == 2
                  ? "I will bring the files on Thursday."
                  : "I’ll bring the files on Thursday.");
          example(
              messages,
              style,
              "Meet at four, sorry five, at the library. Maybe we could also meet tomorrow.",
              "Meet at five at the library. Maybe we could also meet tomorrow.");
        }
        if (lang == 0 || lang == 2 || lang == 3) {
          example(
              messages,
              style,
              "मैं कल शाम को आऊँगी। आज टाइम नहीं है। रुको, मैं आज ही आऊँगी, कल की जगह।",
              lang == 3 ? "Main aaj shaam ko aaungi." : "मैं आज शाम को आऊँगी।");
          if (lang == 3 || lang == 2)
            example(
                messages,
                style,
                "रोहन आज आएगा। मैं कल आऊँगा, शायद आज भी आ सकूँ।",
                lang == 3
                    ? "Rohan aaj aayega. Main kal aaunga, shayad aaj bhi aa sakun."
                    : "रोहन आज आएगा। मैं कल आऊँगा, शायद आज भी आ सकूँ।");
        }
      }
      if (style != 4) {
        if (lang < 2 && style != 3)
          example(
              messages,
              style,
              "He don't know how to push the changes to the get hub repository.",
              "He doesn’t know how to push the changes to the GitHub repository.");
        if ((lang == 0 || lang == 3) && style != 3) {
          example(
              messages,
              style,
              "Main kal aaunga, aaj time nahi hai. Nahi ruko, main aaj hi aa sakta hoon kal ki"
                  + " jagah.",
              "Main aaj hi aa sakta hoon.");
          example(
              messages,
              style,
              "Yaar woh jo file hai na budget waali woh matlab Neha ko bhej dena aaj please.",
              "Yaar, aaj budget wali file Neha ko bhej dena, please.");
        }
        if (lang == 2 && style != 3)
          example(
              messages,
              style,
              "वो जो रिपोर्ट है ना उसे मतलब आज नेहा को भेज देना प्लीज़।",
              "आज नेहा को रिपोर्ट भेज देना, प्लीज़।");
      }
      messages.put(speech(raw, words, style != 4 && !words.isEmpty()));
      JSONObject payload =
          new JSONObject()
              .put("model", backup ? BACKUP : EDITOR)
              .put("messages", messages)
              .put("temperature", 0.15)
              .put(
                  "reasoning_effort",
                  pass > 0 || TextRules.careful(raw, lang, style) ? "medium" : "low")
              .put("include_reasoning", false)
              .put("max_completion_tokens", 4096);
      try {
        JSONObject r =
            call(
                "chat/completions",
                "application/json",
                bytes(payload.toString()),
                null,
                new byte[0]);
        JSONObject choice = r.getJSONArray("choices").getJSONObject(0);
        Object value = choice.getJSONObject("message").opt("content");
        String output = value instanceof String ? ((String) value).trim() : "";
        if (!"stop".equals(choice.optString("finish_reason", "stop"))
            || output.isEmpty()
            || output.contains("<think>")
            || output.startsWith("```")
            || output.length() > Math.max(130, 4 * raw.length())) {
          backup = true;
          continue;
        }
        if (TextRules.needsRevision(raw, output, style)) continue;
        return TextRules.replaceWords(output, words);
      } catch (EditorUnavailable | JSONException failure) {
        backup = true;
      }
    }
    throw new IOException("No reliable edit");
  }
}
