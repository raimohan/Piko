package in.piko.voice;

import java.io.*;
import java.net.*;
import java.util.regex.Pattern;
import org.json.JSONObject;

/** No Groq credentials, local text or device IDs belong in this client. */
final class Releases {
  static final String API = "https://api.github.com/repos/raimohan/Piko/releases/latest";
  private static final String WEB = "https://github.com/raimohan/Piko/releases/tag/";
  private static final Pattern TAG =
      Pattern.compile("[vV]?[0-9]{1,8}\\.[0-9]{1,8}(?:\\.[0-9]{1,8})?");
  static final int MAX = 1024 * 1024;

  static boolean valid(String tag) {
    return tag != null && TAG.matcher(tag).matches();
  }

  static String display(String tag) {
    return valid(tag) ? tag.replaceFirst("^[vV]", "") : "";
  }

  static boolean newer(String tag, String local) {
    if (!valid(tag) || !valid(local)) return false;
    String[] a = display(tag).split("\\."), b = display(local).split("\\.");
    for (int i = 0; i < 3; i++) {
      int x = i < a.length ? Integer.parseInt(a[i]) : 0;
      int y = i < b.length ? Integer.parseInt(b[i]) : 0;
      if (x != y) return x > y;
    }
    return false;
  }

  static String link(String tag) {
    if (!valid(tag)) throw new IllegalArgumentException("Invalid version tag");
    return WEB + tag;
  }

  static String parse(String response) throws Exception {
    JSONObject obj = new JSONObject(response);
    if (obj.getBoolean("draft") || obj.getBoolean("prerelease")) return "";
    String tag = obj.getString("tag_name");
    if (!valid(tag)) throw new IOException("Unsupported release tag");
    return tag;
  }

  interface Open {
    HttpURLConnection open(URL url) throws IOException;
  }

  static String fetch(Open open) throws Exception {
    HttpURLConnection c = open.open(new URL(API));
    try {
      c.setConnectTimeout(5500);
      c.setReadTimeout(7000);
      c.setUseCaches(false);
      c.setInstanceFollowRedirects(false);
      c.setRequestProperty("Accept", "application/vnd.github+json");
      c.setRequestProperty("User-Agent", "Piko-Android");
      int status = c.getResponseCode();
      if (status == 404) return "";
      if (status != 200 || c.getContentLengthLong() > MAX) throw new IOException();
      try (InputStream in = c.getInputStream();
          ByteArrayOutputStream bytes = new ByteArrayOutputStream()) {
        byte[] buffer = new byte[4096];
        int n;
        while ((n = in.read(buffer)) != -1) {
          if (bytes.size() + n > MAX) throw new IOException();
          bytes.write(buffer, 0, n);
        }
        return parse(bytes.toString("UTF-8"));
      }
    } finally {
      c.disconnect();
    }
  }
}
