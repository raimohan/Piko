package in.piko.voice;

import android.content.SharedPreferences;
import android.os.*;
import java.net.HttpURLConnection;

/** One check per interval. A foreground activity owns the visible update row. */
final class UpdateWatcher {
  static final long PERIOD = 5 * 60 * 1000L;
  private final Handler ui = new Handler(Looper.getMainLooper());
  private final SharedPreferences prefs;
  private final String installed;
  private Runnable listener;
  Releases.Open open = url -> (HttpURLConnection) url.openConnection();
  private long attempted = -PERIOD;
  private boolean busy;
  private String message = "Check GitHub for a newer version";
  final String version;

  UpdateWatcher(Piko app) {
    prefs = app.prefs;
    String local = "";
    try {
      local = app.getPackageManager().getPackageInfo(app.getPackageName(), 0).versionName;
    } catch (Exception ignored) {
    }
    installed = local;
    version = Releases.valid(installed) ? installed : "development";
  }

  String available() {
    String cached = prefs.getString("releaseTag", "");
    return Releases.newer(cached, installed) ? cached : "";
  }

  String status() {
    return busy ? "Checking GitHub…" : message;
  }

  boolean auto() {
    return prefs.getBoolean("updateCheck", true);
  }

  void attach(Runnable display) {
    listener = display;
    display.run();
    schedule();
  }

  void detach() {
    listener = null;
    ui.removeCallbacks(tick);
  }

  void schedule() {
    ui.removeCallbacks(tick);
    if (listener != null && auto())
      ui.postDelayed(tick, Math.max(0, PERIOD - (SystemClock.elapsedRealtime() - attempted)));
  }

  private final Runnable tick = () -> check(false);

  void check(boolean manual) {
    if (busy || (!manual && !auto())) return;
    attempted = SystemClock.elapsedRealtime();
    busy = true;
    if (listener != null) listener.run();
    new Thread(
            () -> {
              String tag = null;
              try {
                tag = Releases.fetch(open);
              } catch (Exception ignored) {
              }
              final String result = tag;
              ui.post(
                  () -> {
                    busy = false;
                    if (result == null) message = "Couldn’t check GitHub. Tap to retry.";
                    else {
                      prefs.edit().putString("releaseTag", result).apply();
                      message =
                          !available().isEmpty()
                              ? "Update available on GitHub"
                              : result.isEmpty()
                                  ? "No stable release published"
                                  : "You’re up to date";
                    }
                    if (listener != null) listener.run();
                    schedule();
                  });
            },
            "piko-updates")
        .start();
  }
}
