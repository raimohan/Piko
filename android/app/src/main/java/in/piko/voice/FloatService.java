package in.piko.voice;

import static android.view.ViewGroup.LayoutParams.*;
import static android.view.WindowManager.LayoutParams.*;
import static in.piko.voice.Session.State.*;
import static in.piko.voice.Ui.*;

import android.animation.*;
import android.app.*;
import android.content.*;
import android.content.pm.*;
import android.content.res.Configuration;
import android.graphics.*;
import android.os.*;
import android.provider.Settings;
import android.view.*;
import android.view.animation.*;
import android.widget.*;

public class FloatService extends Service implements Session.Observer {
  static final String CHANNEL = "floating", STOP = "in.piko.voice.PAUSE";
  private static java.lang.ref.WeakReference<FloatService> active =
      new java.lang.ref.WeakReference<>(null);

  static boolean running() {
    return active.get() != null;
  }

  static void refresh() {
    FloatService s = active.get();
    if (s != null) s.visibility();
  }

  static void appearanceChanged() {
    FloatService s = active.get();
    if (s == null || s.ending || s.shell == null) return;
    s.u = new Ui(s.shell.getContext());
    // Updating a swatch must never restart an active recording or insert a result twice.
    if (!s.session.overlay) s.render();
  }

  static void detached() {
    FloatService s = active.get();
    if (s != null && s.automatic) s.stopSelf();
  }

  Piko app;
  Ui u;
  Session session;
  WindowManager wm;
  WindowManager.LayoutParams lp;
  FrameLayout shell;
  LinearLayout pill;
  Art.Wave wave;
  TextView clock;
  TypingService.Target target;
  final Handler main = new Handler(Looper.getMainLooper());
  float cx, cy;
  boolean automatic, added, ending, screenOff, registered;
  long second;
  int width, height, desired;
  final Runnable settle =
      () -> {
        if (session.overlay && !session.busy()) session.reset();
      };
  final BroadcastReceiver receiver =
      new BroadcastReceiver() {
        @Override
        public void onReceive(Context c, Intent i) {
          screenOff = Intent.ACTION_SCREEN_OFF.equals(i.getAction());
          if (screenOff && session.overlay) session.reset();
          visibility();
        }
      };

  @Override
  public IBinder onBind(Intent i) {
    return null;
  }

  @Override
  public int onStartCommand(Intent i, int flags, int id) {
    if (i != null && STOP.equals(i.getAction())) {
      stopSelf();
      return START_NOT_STICKY;
    }
    if (running()) return START_NOT_STICKY;
    app = Piko.app;
    session = app.session;
    automatic = app.auto();
    try {
      NotificationManager nm = getSystemService(NotificationManager.class);
      NotificationChannel ch =
          new NotificationChannel(CHANNEL, "Floating mic", NotificationManager.IMPORTANCE_LOW);
      ch.setShowBadge(false);
      nm.createNotificationChannel(ch);
      PendingIntent open =
          PendingIntent.getActivity(
              this,
              0,
              new Intent(this, MainActivity.class),
              PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
      PendingIntent stop =
          PendingIntent.getService(
              this,
              1,
              new Intent(this, FloatService.class).setAction(STOP),
              PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
      Notification note =
          new Notification.Builder(this, CHANNEL)
              .setSmallIcon(R.drawable.ic_mic)
              .setColor(Ui.COLORS[Ui.pref("themeColor", Ui.COLORS.length)])
              .setContentTitle("Piko floating mic")
              .setContentText(
                  automatic ? "Ready when you select a text field" : "Copy and paste mode is on")
              .setContentIntent(open)
              .setOngoing(true)
              .addAction(new Notification.Action.Builder(null, "Turn off", stop).build())
              .build();
      if (Build.VERSION.SDK_INT >= 30)
        startForeground(12, note, ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE);
      else startForeground(12, note);
      if (automatic && TypingService.instance == null
          || !automatic && !Settings.canDrawOverlays(this)) throw new IllegalStateException();
      Context owner = automatic ? TypingService.instance : this;
      wm = (WindowManager) owner.getSystemService(WINDOW_SERVICE);
      u = new Ui(owner);
      shell = new FrameLayout(owner);
      lp =
          new WindowManager.LayoutParams(
              u.d(64),
              u.d(64),
              automatic ? TYPE_ACCESSIBILITY_OVERLAY : TYPE_APPLICATION_OVERLAY,
              FLAG_NOT_FOCUSABLE
                  | FLAG_NOT_TOUCH_MODAL
                  | FLAG_LAYOUT_IN_SCREEN
                  | FLAG_HARDWARE_ACCELERATED,
              PixelFormat.TRANSLUCENT);
      lp.gravity = Gravity.TOP | Gravity.START;
      lp.setTitle("Piko floating mic");
      lp.softInputMode = SOFT_INPUT_ADJUST_NOTHING;
      IntentFilter f = new IntentFilter(Intent.ACTION_SCREEN_OFF);
      f.addAction(Intent.ACTION_USER_PRESENT);
      f.addAction(Intent.ACTION_SCREEN_ON);
      if (Build.VERSION.SDK_INT >= 33) registerReceiver(receiver, f, Context.RECEIVER_NOT_EXPORTED);
      else registerReceiver(receiver, f);
      registered = true;
      measures();
      active = new java.lang.ref.WeakReference<>(this);
      session.add(this);
      render();
      visibility();
      toast(
          automatic
              ? "Tap a text field in another app to use Piko."
              : "Piko will appear when you leave the app.");
    } catch (Exception e) {
      toast("Check microphone and floating mic permissions in Piko.");
      stopSelf();
    }
    return START_NOT_STICKY;
  }

  void measures() {
    width = getResources().getDisplayMetrics().widthPixels;
    height = getResources().getDisplayMetrics().heightPixels;
    if (Build.VERSION.SDK_INT >= 30) {
      Rect bounds = wm.getCurrentWindowMetrics().getBounds();
      width = bounds.width();
      height = bounds.height();
    }
    cx = app.prefs.getFloat("floatX", .90f) * width;
    cy = app.prefs.getFloat("floatY", .50f) * height;
  }

  @Override
  public void onConfigurationChanged(Configuration c) {
    super.onConfigurationChanged(c);
    if (active.get() == this) {
      u = new Ui(shell.getContext());
      measures();
      position();
    }
  }

  void toast(String s) {
    Toast.makeText(this, s, Toast.LENGTH_SHORT).show();
  }

  void visibility() {
    if (shell == null || ending) return;
    boolean locked = screenOff || getSystemService(KeyguardManager.class).isKeyguardLocked();
    boolean needed =
        !app.visible
            && !locked
            && (!automatic
                || session.overlay
                || (TypingService.instance != null && TypingService.instance.available()));
    try {
      if (needed && !added) {
        position();
        wm.addView(shell, lp);
        added = true;
        show(true);
      } else if (!needed && added) {
        wm.removeViewImmediate(shell);
        added = false;
      }
    } catch (RuntimeException ex) {
      ending = true;
      toast("Can’t show the mic. Check permissions in Piko.");
      stopSelf();
    }
  }

  void position() {
    int w = Math.min(u.d(desired + 12), width);
    lp.width = w;
    lp.height = u.d(64);
    int left = Math.max(0, Math.min(width - w, Math.round(cx - w / 2f)));
    lp.x =
        getResources().getConfiguration().getLayoutDirection() == View.LAYOUT_DIRECTION_RTL
            ? width - w - left
            : left;
    lp.y = Math.max(u.d(30), Math.min(height - u.d(106), Math.round(cy - lp.height * .5f)));
    if (added)
      try {
        wm.updateViewLayout(shell, lp);
      } catch (Exception ignored) {
      }
  }

  void show(boolean first) {
    if (pill == null) return;
    int left =
        getResources().getConfiguration().getLayoutDirection() == View.LAYOUT_DIRECTION_RTL
            ? width - lp.width - lp.x
            : lp.x;
    float pivot = Math.min(u.d(desired - 22), Math.max(u.d(22), cx - left - u.d(6)));
    pill.setPivotX(pivot);
    pill.setPivotY(u.d(26));
    pill.setAlpha(.32f);
    pill.setScaleX(first ? .7f : (desired > 90 ? .42f : .82f));
    pill.setScaleY(.91f);
    pill.animate()
        .alpha(1)
        .scaleX(1)
        .scaleY(1)
        .setInterpolator(new OvershootInterpolator(1.1f))
        .setDuration(225)
        .start();
  }

  void release() {
    if (target != null) {
      target.release();
      target = null;
    }
  }

  void startTake() {
    if (session.busy() || app.keysVoice.busy()) {
      toast("A dictation is already active.");
      return;
    }
    release();
    if (automatic) {
      target = TypingService.instance == null ? null : TypingService.instance.field();
      if (target == null) {
        toast("Select a text field first.");
        visibility();
        return;
      }
    }
    session.start(true);
  }

  @Override
  public void update() {
    if (ending) return;
    main.removeCallbacks(settle);
    if (!session.overlay) {
      release();
      render();
      visibility();
      return;
    }
    if (session.state == COMPLETE) {
      if (session.result == null) return;
      boolean ok =
          automatic
              && session.notice.isEmpty()
              && TypingService.instance != null
              && TypingService.instance.insert(target, session.result.text);
      if (!ok) {
        try {
          app.copy(session.result.text);
        } catch (RuntimeException e) {
          toast(app.history() ? "Open Piko History for your text." : "Clipboard unavailable.");
        }
      }
      release();
      if (!session.notice.isEmpty()) toast(session.notice);
      renderStatus(
          ok ? "Inserted" : automatic ? "Copied instead" : "Copied",
          ok ? R.drawable.ic_check : R.drawable.ic_copy);
      main.postDelayed(settle, 1250);
    } else {
      render();
      if (session.state == ERROR) {
        toast(session.notice);
        main.postDelayed(settle, session.canRetry ? 35000 : 3200);
      }
    }
    visibility();
  }

  void renderStatus(String message, int icon) {
    panel(automatic ? 180 : 144, BAR);
    u.add(pill, u.icon(icon, 0xffa9c1ff), 20, 20);
    u.gap(pill, 8);
    u.add(pill, u.centerText(message, 15, WHITE), WRAP_CONTENT, WRAP_CONTENT);
    pill.setOnClickListener(v -> session.reset());
    show(false);
  }

  void panel(int w, int color) {
    shell.removeAllViews();
    wave = null;
    clock = null;
    second = -1;
    desired = w;
    pill = u.row();
    pill.setGravity(Gravity.CENTER);
    pill.setElevation(u.d(4));
    pill.setBackground(u.round(color, 40));
    u.put(shell, pill, MATCH_PARENT, 52, Gravity.CENTER, 0, 0);
    FrameLayout.LayoutParams p = (FrameLayout.LayoutParams) pill.getLayoutParams();
    p.leftMargin = u.d(6);
    p.rightMargin = p.leftMargin;
    pill.setLayoutParams(p);
    position();
  }

  // Dragging uses raw window coordinates. A tap is delegated to View.performClick().
  @android.annotation.SuppressLint("ClickableViewAccessibility")
  void render() {
    boolean take = session.overlay;
    if (!take) {
      panel(52, u.primary);
      u.add(pill, u.icon(R.drawable.ic_audio, WHITE), 27, 27);
      pill.setContentDescription("Start Piko dictation. Drag to move.");
      pill.setOnClickListener(
          v -> {
            Ui.buzz(v);
            startTake();
          });
      pill.setOnTouchListener(
          new View.OnTouchListener() {
            float ox, oy, x, y;
            boolean moved;

            public boolean onTouch(View v, MotionEvent e) {
              switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                  ox = e.getRawX();
                  oy = e.getRawY();
                  x =
                      getResources().getConfiguration().getLayoutDirection()
                              == View.LAYOUT_DIRECTION_RTL
                          ? width - lp.x - lp.width * .5f
                          : lp.x + lp.width * .5f;
                  y = lp.y + lp.height * .5f;
                  moved = false;
                  v.animate().scaleX(.93f).scaleY(.93f).setDuration(95).start();
                  return true;
                case MotionEvent.ACTION_MOVE:
                  float dx = e.getRawX() - ox, dy = e.getRawY() - oy;
                  if (!moved
                      && Math.hypot(dx, dy)
                          > ViewConfiguration.get(v.getContext()).getScaledTouchSlop())
                    moved = true;
                  if (moved) {
                    cx = Math.max(u.d(32), Math.min(width - u.d(32), x + dx));
                    cy = Math.max(u.d(62), Math.min(height - u.d(74), y + dy));
                    position();
                  }
                  return true;
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                  v.animate().scaleX(1).scaleY(1).setDuration(150).start();
                  if (moved)
                    app.prefs
                        .edit()
                        .putFloat("floatX", cx / width)
                        .putFloat("floatY", cy / height)
                        .apply();
                  else if (e.getActionMasked() == MotionEvent.ACTION_UP) v.performClick();
                  return true;
                default:
                  return true;
              }
            }
          });
    } else if (session.state == RECORDING) {
      panel(226, BAR);
      Art.RecordingBar bar = new Art.RecordingBar(u, pill, session);
      wave = bar.wave;
      clock = bar.clock;
    } else if (session.state == ERROR) {
      panel(184, BAR);
      u.add(pill, u.iconButton(R.drawable.ic_close, "Discard", WHITE, 0, session::reset), 45, 45);
      boolean retry = session.canRetry;
      TextView msg = u.centerText(retry ? "Retry upload" : "Try again", 14, WHITE);
      u.press(
          msg,
          0,
          20,
          () -> {
            if (retry) session.retry();
            else startTake();
          });
      u.add(pill, msg, 0, 48, 1);
      u.gap(pill, 14);
    } else {
      panel(191, BAR);
      u.add(pill, u.iconButton(R.drawable.ic_close, "Cancel", WHITE, 0, session::reset), 44, 44);
      wave = u.add(pill, new Art.Wave(u, WAVE), 35, 40);
      wave.spinning = true;
      u.add(
          pill,
          u.centerText(session.state == LISTENING ? "Transcribing…" : "Polishing…", 13, WHITE),
          0,
          44,
          1);
      u.gap(pill, 9);
    }
    if (added) show(false);
  }

  @Override
  public void level(float v, long ms) {
    if (!session.overlay) return;
    if (wave != null) wave.sample(v);
    if (clock != null && ms / 1000 != second) {
      second = ms / 1000;
      clock.setText(TextRules.time(ms));
    }
  }

  @Override
  public void onDestroy() {
    ending = true;
    main.removeCallbacksAndMessages(null);
    if (registered) unregisterReceiver(receiver);
    if (this == active.get()) active.clear();
    if (session != null) {
      session.remove(this);
      if (session.overlay) session.reset();
    }
    if (added)
      try {
        wm.removeViewImmediate(shell);
      } catch (Exception ignored) {
      }
    release();
    stopForeground(STOP_FOREGROUND_REMOVE);
    super.onDestroy();
  }
}
