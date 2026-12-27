package in.piko.voice;

import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import org.json.JSONObject;

public final class NetworkCheck {
  static int count;

  static void ok(boolean b) {
    count++;
    if (!b) throw new AssertionError("Check #" + count);
  }

  static class Mock extends HttpURLConnection {
    final int code;
    final String reply;
    final ByteArrayOutputStream sent = new ByteArrayOutputStream();

    Mock(URL url, int code, String reply) {
      super(url);
      this.code = code;
      this.reply = reply;
    }

    @Override
    public InputStream getInputStream() {
      return new ByteArrayInputStream(reply.getBytes(StandardCharsets.UTF_8));
    }

    @Override
    public OutputStream getOutputStream() {
      return sent;
    }

    @Override
    public void connect() {}

    @Override
    public void disconnect() {}

    @Override
    public boolean usingProxy() {
      return false;
    }

    @Override
    public int getResponseCode() {
      return code;
    }

    String data() {
      return new String(sent.toByteArray(), StandardCharsets.UTF_8);
    }

    @Override
    public void setRequestProperty(String key, String s) {
      if (key.equals("Authorization")) ok(s.equals("Bearer unit-fixture"));
      super.setRequestProperty(key, s);
    }

    void verify() {
      ok(!getInstanceFollowRedirects());
      ok(url.getProtocol().equals("https"));
      ok(url.getHost().equals("api.groq.com"));
      ok(sent.size() == fixedContentLengthLong);
      ok("POST".equals(getRequestMethod()));
      ok(!data().contains("unit-fixture"));
    }
  }

  private static void revisions() throws Exception {
    String audio =
        "I'll come tomorrow. Okay, today I don't have time. Okay wait uh I can come today instead"
            + " of tomorrow.";
    ok(TextRules.needsExamples(audio, 0));
    ok(TextRules.needsExamples("Kal milte hain, nahi aaj.", 1));
    ok(TextRules.needsExamples("कल, रुको आज", 2));
    ok(TextRules.needsExamples("Ten, make that eleven", 3));
    ok(!TextRules.needsExamples("Use the waiting room.", 0));
    ok(!TextRules.needsExamples(audio, 4));
    for (int style = 0; style < 4; style++) {
      String prompt = TextRules.instructions(0, style);
      ok(prompt.contains("across several sentences"));
      ok(prompt.contains("obsolete conflicting reasons"));
      ok(prompt.contains("Preserve both plans"));
      ok(prompt.contains("preserve the uncertainty"));
    }
    ok(!TextRules.instructions(3, 4).contains("last definite choice"));
    List<Mock> sent = new ArrayList<>();
    Groq editing =
        new Groq(
            "unit-fixture",
            url -> {
              Mock m =
                  new Mock(
                      url, 200, "{\"choices\":[{\"message\":{\"content\":\"I’ll come today.\"}}]}");
              sent.add(m);
              return m;
            });
    ok(editing.format(audio, 1, 0, Collections.emptyMap()).equals("I’ll come today."));
    ok(sent.size() == 1);
    sent.get(0).verify();
    org.json.JSONArray ms = new JSONObject(sent.get(0).data()).getJSONArray("messages");
    ok(ms.length() == 8);
    ok(ms.getJSONObject(2).getString("role").equals("assistant"));
    ok(ms.getJSONObject(2).getString("content").contains("Thursday"));
    ok(!ms.getJSONObject(2).getString("content").contains("Friday"));
    ok(ms.getJSONObject(4).getString("content").contains("Maybe"));
    ok(
        new JSONObject(ms.getJSONObject(ms.length() - 1).getString("content"))
            .getString("speech")
            .equals(audio));
    ok(editing.format(audio, 1, 4, Collections.emptyMap()).equals(audio));
    ok(sent.size() == 1);
    editing.format("कल, रुको आज", 3, 3, Collections.emptyMap());
    ms = new JSONObject(sent.get(1).data()).getJSONArray("messages");
    ok(ms.getJSONObject(2).getString("content").startsWith("• Main aaj"));
    ok(ms.getJSONObject(4).getString("content").contains("shayad"));
    editing.format("कल, रुको आज", 3, 4, Collections.emptyMap());
    ms = new JSONObject(sent.get(2).data()).getJSONArray("messages");
    ok(ms.length() == 2);
  }

  private static void releasesAndNames() throws Exception {
    ok(Releases.newer("v1.10.0", "1.9.8"));
    ok(Releases.newer("2.0", "1.99.9"));
    for (String tag :
        new String[] {
          "1.2", "V1.2.0", "v1.0.9", "v2.0.1-alpha", "v3.0.0/evil", "000000000034.4", "", null
        }) ok(!Releases.newer(tag, "1.2.0"));
    try {
      Releases.link("3.0.0?url=elsewhere");
      throw new AssertionError("bad tag");
    } catch (IllegalArgumentException expected) {
    }
    String response =
        "{\"tag_name\":\"v1.10.0\",\"draft\":false,\"prerelease\":false,\"html_url\":\"https://example.org\"}";
    String tag =
        Releases.fetch(
            url -> {
              ok(
                  url.toString()
                      .equals("https://api.github.com/repos/raimohan/Piko/releases/latest"));
              return new Mock(url, 200, response) {
                @Override
                public int getResponseCode() {
                  ok("GET".equals(getRequestMethod()));
                  ok(getRequestProperty("Authorization") == null);
                  ok(!getInstanceFollowRedirects());
                  return 200;
                }
              };
            });
    ok(Releases.link(tag).equals("https://github.com/raimohan/Piko/releases/tag/v1.10.0"));
    ok(Releases.parse(response.replace("\"draft\":false", "\"draft\":true")).equals(""));
    ok(Releases.parse(response.replace("\"prerelease\":false", "\"prerelease\":true")).equals(""));
    ok(Releases.fetch(url -> new Mock(url, 404, "")).equals(""));
    for (int status : new int[] {302, 403, 429, 503}) {
      try {
        Releases.fetch(url -> new Mock(url, status, ""));
        throw new AssertionError();
      } catch (IOException expected) {
        ok(true);
      }
    }
    Map<String, String> d = new LinkedHashMap<>();
    d.put("Shriya", "Shriya");
    d.put("Nainish", "Nainish");
    d.put("दीपिका", "दीपिका");
    Map<String, String> found = SpellingHints.find("Shreeya met Nay neesh and दिपिका", d);
    ok("Shriya".equals(found.get("Shreeya")));
    ok("Nainish".equals(found.get("Nay neesh")));
    ok("दीपिका".equals(found.get("दिपिका")));
    ok(SpellingHints.find("Shriya sent 50 to Aman", d).isEmpty());
    List<Mock> calls = new ArrayList<>();
    Groq api =
        new Groq(
            "unit-fixture",
            url -> {
              Mock req =
                  new Mock(
                      url,
                      200,
                      "{\"choices\":[{\"finish_reason\":\"stop\",\"message\":{\"content\":\"Call"
                          + " Shriya.\"}}]}");
              calls.add(req);
              return req;
            });
    ok(api.format("call shreeya", 1, 0, d).equals("Call Shriya."));
    var submitted = new JSONObject(calls.get(0).data()).getJSONArray("messages");
    String prompt = submitted.getJSONObject(submitted.length() - 1).getString("content");
    ok(
        new JSONObject(prompt)
            .getJSONObject("pronunciationHints")
            .getString("shreeya")
            .equals("Shriya"));
    ok(api.format("call shreeya", 1, 4, d).equals("call shreeya"));
    d.put("Shreya", "Shreya");
    ok(SpellingHints.find("Shreeya", d).isEmpty());
  }

  private static void smartMode() throws Exception {
    Map<String, String> names = new LinkedHashMap<>();
    names.put("Anirudh", "Anirudh");
    ok("Anirudh".equals(SpellingHints.find("Call Aniradh", names).get("Aniradh")));
    ok(TextRules.replaceWords("Call Aniradh", names).equals("Call Aniradh"));
    names.put("Aniridh", "Aniridh");
    ok(SpellingHints.find("Call Aniradh", names).isEmpty());
    ok(!TextRules.needsRevision("Shayad main aaj aa sakun.", "Shayad main aaj aa sakun.", 0));
    String[][] cases = {
      {"I'll come tomorrow. Wait, I can come today instead.", "I’ll come today."},
      {"Main kal aaunga. Nahi ruko, main aaj aaunga.", "Main aaj aaunga."},
      {"मैं कल आऊँगी। रुको, आज आऊँगी।", "मैं आज आऊँगी।"},
      {"Meet at four, sorry five.", "Meet at five."},
      {
        "He don't know how to push to the get hub repository.",
        "He doesn’t know how to push to the GitHub repository."
      }
    };
    for (String[] pair : cases) {
      List<Mock> sent = new ArrayList<>();
      Groq editor =
          new Groq(
              "unit-fixture",
              url -> {
                String text = sent.isEmpty() ? pair[0] : pair[1];
                Mock r =
                    new Mock(
                        url,
                        200,
                        "{\"choices\":[{\"finish_reason\":\"stop\",\"message\":{\"content\":"
                            + JSONObject.quote(text)
                            + "}}]}");
                sent.add(r);
                return r;
              });
      ok(editor.format(pair[0], 0, 0, names).equals(pair[1]));
      ok(sent.size() == 2);
      ok(new JSONObject(sent.get(1).data()).getString("reasoning_effort").equals("medium"));
      ok(!TextRules.needsRevision(pair[0], pair[0], 4));
    }
    List<Mock> sent = new ArrayList<>();
    Groq backup =
        new Groq(
            "unit-fixture",
            url -> {
              Mock r =
                  new Mock(
                      url,
                      sent.isEmpty() ? 403 : 200,
                      "{\"choices\":[{\"finish_reason\":\"stop\",\"message\":{\"content\":\"Hello.\"}}]}");
              sent.add(r);
              return r;
            });
    ok(backup.format("Hello", 1, 0, names).equals("Hello."));
    ok(
        sent.size() == 2
            && new JSONObject(sent.get(1).data()).getString("model").equals("openai/gpt-oss-20b"));
    ok(new JSONObject(sent.get(0).data()).getString("reasoning_effort").equals("low"));
  }

  public static void main(String[] args) throws Exception {
    smartMode();
    releasesAndNames();
    revisions();
    Map<String, String> dict = new LinkedHashMap<>();
    dict.put("rai", "Rai");
    dict.put("rai tube", "RaiTube");
    dict.put("inr", "$5");
    dict.put("c++", "C plus plus");
    ok(
        TextRules.replaceWords("Rai tube in a train. rai, INR & C++!", dict)
            .equals("RaiTube in a train. Rai, $5 & C plus plus!"));
    ok(TextRules.spaced("hello", "there", "!").equals(" there"));
    ok(TextRules.spaced("a ", "word", "next").equals("word "));
    ok(TextRules.clean("ok", "<think>no</think>\nOk.").equals("Ok."));
    ok(TextRules.time(124050).equals("2:04"));
    File audio = File.createTempFile("piko-unit", ".m4a");
    try {
      try (FileOutputStream out = new FileOutputStream(audio)) {
        out.write("audio-bytes".getBytes(StandardCharsets.UTF_8));
      }
      List<Mock> requests = new ArrayList<>();
      Groq api =
          new Groq(
              "unit-fixture",
              url -> {
                Mock m =
                    new Mock(
                        url,
                        200,
                        url.getPath().endsWith("transcriptions")
                            ? "{\"text\":\"कल पाँच बजे\",\"segments\":[{\"no_speech_prob\":0.02}]}"
                            : "{\"choices\":[{\"finish_reason\":\"stop\",\"message\":{\"content\":\"Kal"
                                  + " paanch baje.\"}}]}");
                requests.add(m);
                return m;
              });
      String raw = api.listen(audio, 3, dict);
      ok(raw.equals("कल पाँच बजे"));
      Mock mic = requests.get(0);
      mic.verify();
      ok(mic.getURL().getPath().equals("/openai/v1/audio/transcriptions"));
      ok(mic.data().contains("whisper-large-v3-turbo"));
      ok(mic.data().contains("audio-bytes"));
      ok(mic.data().contains("name=\"language\"\r\n\r\nhi"));
      ok(mic.data().contains("RaiTube"));
      String boundary = mic.getRequestProperty("Content-Type").split("boundary=")[1];
      ok(
          mic.data().startsWith("--" + boundary + "\r\n")
              && mic.data().endsWith("--" + boundary + "--\r\n"));
      ok(api.format(raw, 3, 0, dict).equals("Kal paanch baje."));
      Mock chat = requests.get(1);
      chat.verify();
      ok(chat.getURL().getPath().equals("/openai/v1/chat/completions"));
      JSONObject payload = new JSONObject(chat.data());
      ok(payload.getString("model").equals("openai/gpt-oss-120b"));
      ok(!payload.getBoolean("include_reasoning"));
      ok(payload.getString("reasoning_effort").equals("medium"));
      ok(
          payload
              .getJSONArray("messages")
              .getJSONObject(payload.getJSONArray("messages").length() - 1)
              .getString("content")
              .contains(raw));
      ok(api.format("hi", 0, 4, dict).equals("hi") && requests.size() == 2);
      api.listen(audio, 0, dict);
      ok(!requests.get(2).data().contains("name=\"language\""));
      for (int status : new int[] {401, 403, 413, 422, 429, 503, 302}) {
        Groq bad = new Groq("unit-fixture", url -> new Mock(url, status, ""));
        try {
          bad.listen(audio, 1, dict);
          throw new AssertionError();
        } catch (Groq.Problem e) {
          ok(e.retry == (status == 429 || status == 503 || status == 302));
        }
      }
      Groq silent =
          new Groq(
              "unit-fixture",
              url ->
                  new Mock(
                      url,
                      200,
                      "{\"text\":\"Noise\",\"segments\":[{\"no_speech_prob\":0.99,\"avg_logprob\":-2.0}]}"));
      try {
        silent.listen(audio, 0, dict);
        throw new AssertionError();
      } catch (Groq.Problem e) {
        ok(!e.retry);
      }
      api.cancel();
      try {
        api.listen(audio, 0, dict);
        throw new AssertionError();
      } catch (InterruptedIOException e) {
        ok(requests.size() == 3);
      }
    } finally {
      audio.delete();
    }
    System.out.println("Passed " + count + " checks.");
  }
}
