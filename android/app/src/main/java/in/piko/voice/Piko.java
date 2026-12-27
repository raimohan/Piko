package in.piko.voice;

import android.app.Application;
import android.content.*;
import android.graphics.Typeface;
import android.os.*;
import java.io.*;
import java.util.*;
import org.json.*;

public class Piko extends Application {
  static Piko app;
  SharedPreferences prefs;
  Vault vault;
  UpdateWatcher updates;
  Typeface font;
  Session session, keysVoice;
  boolean visible;

  boolean auto() {
    return prefs.getBoolean("insert", true);
  }

  boolean history() {
    return prefs.getBoolean("remember", true);
  }

  int lang() {
    return prefs.getInt("lang", 0);
  }

  int style() {
    return prefs.getInt("style", 0);
  }

  @Override
  public void onCreate() {
    super.onCreate();
    app = this;
    prefs = getSharedPreferences("piko", MODE_PRIVATE);
    font = Typeface.create(getResources().getFont(R.font.jakarta), 500, false);
    vault = new Vault(this);
    File[] cached = getCacheDir().listFiles();
    if (cached != null)
      for (File file : cached) if (file.getName().startsWith("take-")) file.delete();
    session = new Session(this);
    keysVoice = new Session(this);
    updates = new UpdateWatcher(this);
  }

  LinkedHashMap<String, String> dictionary() {
    LinkedHashMap<String, String> result = new LinkedHashMap<>();
    try {
      JSONObject o = new JSONObject(prefs.getString("words", "{}"));
      Iterator<String> keys = o.keys();
      while (keys.hasNext()) {
        String key = keys.next();
        result.put(key, o.getString(key));
      }
    } catch (JSONException ignored) {
    }
    return result;
  }

  void writeWords(Map<String, String> m) {
    prefs.edit().putString("words", new JSONObject(m).toString()).apply();
  }

  ArrayList<Entry> entries() {
    ArrayList<Entry> values = new ArrayList<>();
    try {
      JSONArray data = new JSONArray(prefs.getString("history", "[]"));
      for (int i = 0; i < data.length(); i++) values.add(new Entry(data.getJSONObject(i)));
    } catch (JSONException ignored) {
    }
    return values;
  }

  void change(Entry item, boolean remove) {
    JSONArray data = new JSONArray();
    boolean exists = false;
    ArrayList<Entry> old = entries();
    for (Entry e : old)
      if (e.id == item.id) {
        exists = true;
        break;
      }
    if (!exists && !remove) data.put(item.json());
    for (Entry e : old) {
      if (data.length() >= 80) break;
      if (e.id == item.id) {
        if (!remove) data.put(item.json());
      } else data.put(e.json());
    }
    prefs.edit().putString("history", data.toString()).apply();
  }

  void copy(String text) {
    ClipboardManager cb = getSystemService(ClipboardManager.class);
    ClipData clip = ClipData.newPlainText("Piko", text);
    PersistableBundle b = new PersistableBundle();
    b.putBoolean("android.content.extra.IS_SENSITIVE", true);
    clip.getDescription().setExtras(b);
    cb.setPrimaryClip(clip);
  }

  static final class Entry {
    long id, duration;
    String text, raw;
    int lang, style;

    Entry(String text, String raw, long ms, int lang, int style) {
      id = System.currentTimeMillis();
      this.text = text;
      this.raw = raw;
      duration = ms;
      this.lang = lang;
      this.style = style;
    }

    Entry(JSONObject j) throws JSONException {
      id = j.getLong("id");
      duration = j.getLong("ms");
      text = j.getString("text");
      raw = j.optString("raw", text);
      lang = j.getInt("lang");
      style = j.getInt("style");
    }

    JSONObject json() {
      JSONObject j = new JSONObject();
      try {
        j.put("id", id).put("ms", duration).put("text", text).put("lang", lang).put("style", style);
        if (!raw.equals(text)) j.put("raw", raw);
      } catch (JSONException ignored) {
      }
      return j;
    }
  }
}
