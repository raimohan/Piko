package in.piko.voice;

import static android.Manifest.permission.*;
import static android.provider.MediaStore.MediaColumns.*;

import android.content.*;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.graphics.*;
import android.net.Uri;
import android.os.*;
import android.provider.MediaStore;
import android.provider.Settings;
import android.util.Size;
import java.io.*;
import java.util.*;
import java.util.concurrent.TimeUnit;

/** The clipboard asks for local screenshots only while its panel is open. */
final class Screenshots {
  static final String PREF = "kbScreenshots";
  static final String SETUP = "openScreenAccess";
  static final int REQUEST = 42, MAX = 12;
  static final long WINDOW = TimeUnit.DAYS.toSeconds(1);
  static final Uri COLLECTION = MediaStore.Images.Media.EXTERNAL_CONTENT_URI;
  static final String[] COLUMNS = {
    _ID, DISPLAY_NAME, RELATIVE_PATH, BUCKET_DISPLAY_NAME, DATE_ADDED, MIME_TYPE
  };
  static final String ORDER = DATE_ADDED + " DESC, " + _ID + " DESC";
  static final String FILTER =
      DATE_ADDED
          + " >= ? AND "
          + IS_PENDING
          + " = 0 AND ("
          + RELATIVE_PATH
          + " LIKE ? OR "
          + DISPLAY_NAME
          + " LIKE ? OR "
          + BUCKET_DISPLAY_NAME
          + " LIKE ? OR "
          + RELATIVE_PATH
          + " LIKE ? OR "
          + DISPLAY_NAME
          + " LIKE ? OR "
          + BUCKET_DISPLAY_NAME
          + " LIKE ? OR "
          + RELATIVE_PATH
          + " LIKE ? OR "
          + DISPLAY_NAME
          + " LIKE ? OR "
          + BUCKET_DISPLAY_NAME
          + " LIKE ?)";

  static String[] args(long now) {
    String s = "%screen%shot%", c = "%screen%capture%", h = "%स्क्रीनशॉट%";
    return new String[] {Long.toString(now - WINDOW), s, s, s, c, c, c, h, h, h};
  }

  static final class Picture {
    final Uri uri;
    final String type;
    final long seconds;

    Picture(Uri uri, String type, long seconds) {
      this.uri = uri;
      this.type = type;
      this.seconds = seconds;
    }
  }

  static boolean full(Context c) {
    return c.checkSelfPermission(
            Build.VERSION.SDK_INT >= 33 ? READ_MEDIA_IMAGES : READ_EXTERNAL_STORAGE)
        == PackageManager.PERMISSION_GRANTED;
  }

  static boolean limited(Context c) {
    return Build.VERSION.SDK_INT >= 34
        && !full(c)
        && c.checkSelfPermission(READ_MEDIA_VISUAL_USER_SELECTED)
            == PackageManager.PERMISSION_GRANTED;
  }

  static boolean allowed(Context c) {
    return full(c) || limited(c);
  }

  static boolean enabled(Context c) {
    return Piko.app.prefs.getBoolean(PREF, false) && allowed(c);
  }

  static String status(Context c) {
    if (!enabled(c)) return "Off · Show recent captures in Clipboard";
    return limited(c) ? "Selected photos · Last 24 hours" : "On · Last 24 hours";
  }

  static String[] requested() {
    if (Build.VERSION.SDK_INT >= 34)
      return new String[] {READ_MEDIA_IMAGES, READ_MEDIA_VISUAL_USER_SELECTED};
    return new String[] {Build.VERSION.SDK_INT >= 33 ? READ_MEDIA_IMAGES : READ_EXTERNAL_STORAGE};
  }

  static void update(MainActivity a, boolean enable) {
    a.app.prefs.edit().putBoolean(PREF, enable).apply();
    if (a.page == MainActivity.KEYBOARD) a.showPage(a.page, false);
  }

  static void permissionResult(MainActivity a) {
    boolean ok = allowed(a);
    update(a, ok);
    if (ok) a.notice(limited(a) ? "Selected screenshots enabled" : "Screenshots enabled");
    else a.notice("Photo access is off. You can change it in Settings.");
  }

  static void manage(MainActivity a) {
    Sheets sheet = a.sheets;
    sheet.open("Recent screenshots");
    sheet.para(
        "See up to 12 screenshots from the past 24 hours in Piko Keyboard → Clipboard. Tap one to"
            + " paste it or hold for Copy and Share.");
    sheet.para(
        "Piko checks for screenshots only while Clipboard is open. They stay on your phone until"
            + " you choose where to share them.");
    if (Build.VERSION.SDK_INT >= 34)
      sheet.para(
          "Allow all photos for new screenshots to appear automatically, or choose individual"
              + " screenshots to share with Piko.");
    else sheet.para("Allow access to photos to see new screenshots automatically.");
    boolean on = enabled(a);
    Runnable request = () -> sheet.close(() -> a.requestPermissions(requested(), REQUEST));
    if (!on)
      sheet.primary(
          allowed(a) ? "Turn on" : "Allow photo access",
          allowed(a) ? () -> sheet.close(() -> update(a, true)) : request);
    else if (limited(a)) sheet.primary("Choose more photos", request);
    if (on) sheet.link("Turn off screenshots", () -> sheet.close(() -> update(a, false)));
    sheet.link(
        "Android app settings",
        () ->
            sheet.close(
                () ->
                    sheet.outside(
                        new Intent(
                            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                            Uri.parse("package:" + a.getPackageName())),
                        false)));
  }

  static boolean named(String input) {
    if (input == null || input.isEmpty()) return false;
    String name = input.toLowerCase(Locale.ROOT).replaceAll("[ _.-]", "");
    return name.startsWith("screenshot")
        || name.startsWith("screencapture")
        || name.startsWith("स्क्रीनशॉट");
  }

  static boolean matches(String file, String path, String bucket) {
    if (named(file) || named(bucket)) return true;
    if (path != null) for (String part : path.split("/")) if (named(part)) return true;
    return false;
  }

  static boolean supported(String m) {
    return "image/png".equals(m)
        || "image/jpeg".equals(m)
        || "image/webp".equals(m)
        || "image/heif".equals(m)
        || "image/heic".equals(m)
        || "image/avif".equals(m);
  }

  static List<Picture> scan(Cursor c, long now, CancellationSignal cancel) {
    List<Picture> out = new ArrayList<>();
    if (c == null) return out;
    while (out.size() < MAX && c.moveToNext()) {
      cancel.throwIfCanceled();
      long time = c.getLong(4);
      if (time < now - WINDOW || time > now + 120 || !supported(c.getString(5))) continue;
      if (!matches(c.getString(1), c.getString(2), c.getString(3))) continue;
      out.add(
          new Picture(ContentUris.withAppendedId(COLLECTION, c.getLong(0)), c.getString(5), time));
    }
    return out;
  }

  static List<Picture> query(Context context, CancellationSignal cancel) {
    if (!enabled(context)) return Collections.emptyList();
    long now = System.currentTimeMillis() / 1000;
    try (Cursor c =
        context.getContentResolver().query(COLLECTION, COLUMNS, FILTER, args(now), ORDER, cancel)) {
      return scan(c, now, cancel);
    }
  }

  static Bitmap thumb(Context c, Picture pic, CancellationSignal cancel) throws IOException {
    ContentResolver resolver = c.getContentResolver();
    cancel.throwIfCanceled();
    try {
      Bitmap b = resolver.loadThumbnail(pic.uri, new Size(224, 268), cancel);
      if (b != null) return b;
    } catch (IOException | UnsupportedOperationException ignored) {
    }
    cancel.throwIfCanceled();
    return ImageDecoder.decodeBitmap(
        ImageDecoder.createSource(resolver, pic.uri),
        (decoder, info, source) -> {
          int h = info.getSize().getHeight(), w = info.getSize().getWidth();
          if (Math.max(h, w) > 300)
            decoder.setTargetSampleSize(Math.max(1, (Math.max(h, w) + 299) / 300));
        });
  }
}
