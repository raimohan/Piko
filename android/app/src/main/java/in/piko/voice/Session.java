package in.piko.voice;

import android.media.*;
import android.os.*;
import java.io.*;
import java.util.*;
import java.util.concurrent.*;

final class Session {
  enum State {
    IDLE,
    RECORDING,
    LISTENING,
    EDITING,
    COMPLETE,
    ERROR
  }

  interface Observer {
    void update();

    default void level(float volume, long millis) {}
  }

  final Handler main = new Handler(Looper.getMainLooper());
  private final Piko app;
  private final Set<Observer> observers = new LinkedHashSet<>();
  final ExecutorService worker = Executors.newSingleThreadExecutor();
  private MediaRecorder recorder;
  private File audio;
  private long started, duration;
  private int generation, lang, style, peak;
  private Map<String, String> dict;
  private volatile Groq client;
  private volatile int ticket;
  private final int limitMs = 180000;
  State state = State.IDLE;
  boolean overlay, canRetry, allowHistory = true;
  String notice = "";
  Piko.Entry result;

  Session(Piko app) {
    this.app = app;
  }

  void add(Observer o) {
    observers.add(o);
  }

  void remove(Observer o) {
    observers.remove(o);
  }

  void refresh() {
    for (Observer o : new ArrayList<>(observers)) o.update();
  }

  boolean busy() {
    return state == State.RECORDING || state == State.LISTENING || state == State.EDITING;
  }

  long elapsed() {
    return state == State.RECORDING ? SystemClock.elapsedRealtime() - started : duration;
  }

  private void state(State value) {
    state = value;
    refresh();
  }

  private final Runnable expire =
      () -> {
        if (state == State.ERROR) reset();
      };
  private final Runnable meter =
      new Runnable() {
        @Override
        public void run() {
          if (state != State.RECORDING || recorder == null) return;
          int p = 0;
          try {
            p = recorder.getMaxAmplitude();
          } catch (RuntimeException ignored) {
          }
          peak = Math.max(p, peak);
          long ms = elapsed();
          float v = Math.min(1, (float) Math.sqrt(p / 13500f));
          for (Observer o : new ArrayList<>(observers)) o.level(v, ms);
          if (ms >= limitMs) finish();
          else main.postDelayed(this, 48);
        }
      };

  void start(boolean fromOverlay) {
    if (busy()) return;
    clear();
    overlay = fromOverlay;
    if (!app.vault.has()) {
      fail("Add your Groq key in Piko first.", false);
      return;
    }
    try {
      audio = File.createTempFile("take-", ".m4a", app.getCacheDir());
      lang = app.lang();
      style = app.style();
      dict = app.dictionary();
      recorder = Build.VERSION.SDK_INT >= 31 ? new MediaRecorder(app) : new MediaRecorder();
      recorder.setAudioSource(MediaRecorder.AudioSource.MIC);
      recorder.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4);
      recorder.setAudioEncoder(MediaRecorder.AudioEncoder.AAC);
      recorder.setAudioSamplingRate(44100);
      recorder.setAudioChannels(1);
      recorder.setAudioEncodingBitRate(64000);
      recorder.setOutputFile(audio.getAbsolutePath());
      recorder.setOnErrorListener(
          (m, x, y) -> {
            if (recorder == m) fail("Microphone interrupted. Please try again.", false);
          });
      recorder.prepare();
      recorder.start();
      started = SystemClock.elapsedRealtime();
      peak = 0;
      state(State.RECORDING);
      main.post(meter);
    } catch (Exception ex) {
      fail("Can’t use the microphone. Check permission or close other recorders.", false);
    }
  }

  void finish() {
    if (state != State.RECORDING) return;
    duration = elapsed();
    main.removeCallbacks(meter);
    try {
      recorder.stop();
    } catch (Exception e) {
      fail("Say a few more words, then tap Done.", false);
      return;
    }
    release();
    if (duration < 380 || audio.length() < 500) {
      fail("Say a few more words, then tap Done.", false);
      return;
    }
    if (peak < 55) {
      fail("No sound detected. Check your microphone.", false);
      return;
    }
    send();
  }

  void retry() {
    if (state == State.ERROR && canRetry && audio != null) send();
  }

  private void send() {
    main.removeCallbacks(expire);
    final int id = ++generation;
    ticket = id;
    final File take = audio;
    final int l = lang, s = style;
    final Map<String, String> spellings = dict;
    notice = "";
    canRetry = false;
    state(State.LISTENING);
    worker.execute(
        () -> {
          String key;
          try {
            key = app.vault.get();
            if (key.isEmpty()) throw new IOException();
          } catch (Exception e) {
            post(id, () -> fail("Open Settings and save a new Groq key.", false));
            return;
          }
          Groq request = new Groq(key);
          client = request;
          if (ticket != id) {
            client = null;
            return;
          }
          try {
            String raw = request.listen(take, l, spellings);
            if (ticket != id) return;
            post(
                id,
                () -> {
                  discard();
                  state(State.EDITING);
                });
            String fixed;
            try {
              fixed = request.format(raw, l, s, spellings);
            } catch (Exception e) {
              post(
                  id,
                  () ->
                      complete(
                          raw,
                          raw,
                          "Smart editing couldn’t verify this message. Review the original."));
              return;
            }
            post(id, () -> complete(fixed, raw, ""));
          } catch (Groq.Problem e) {
            post(id, () -> fail(e.getMessage(), e.retry));
          } catch (Exception e) {
            post(id, () -> fail("Couldn’t reach Groq. Check your internet and retry.", true));
          } finally {
            client = null;
          }
        });
  }

  private void post(int id, Runnable r) {
    main.post(
        () -> {
          if (id == generation) r.run();
        });
  }

  private void complete(String text, String raw, String message) {
    result = new Piko.Entry(text, raw, duration, lang, style);
    notice = message;
    if (allowHistory && app.history()) app.change(result, false);
    state(State.COMPLETE);
  }

  private void fail(String message, boolean retry) {
    main.removeCallbacks(meter);
    release();
    canRetry = retry && audio != null;
    if (!canRetry) discard();
    notice = message;
    state(State.ERROR);
    main.postDelayed(expire, canRetry ? 120000 : 10000);
  }

  private void release() {
    if (recorder != null) {
      try {
        recorder.release();
      } catch (Exception ignored) {
      }
      recorder = null;
    }
  }

  private void discard() {
    if (audio != null) {
      audio.delete();
      audio = null;
    }
  }

  private void clear() {
    main.removeCallbacks(meter);
    main.removeCallbacks(expire);
    ticket = ++generation;
    Groq c = client;
    if (c != null) c.cancel();
    release();
    discard();
    result = null;
    notice = "";
    canRetry = false;
    duration = 0;
  }

  void reset() {
    clear();
    overlay = false;
    state(State.IDLE);
  }
}
