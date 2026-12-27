package in.piko.voice;

import static android.view.ViewGroup.LayoutParams.*;
import static in.piko.voice.Session.State.*;
import static in.piko.voice.Ui.*;

import android.Manifest;
import android.app.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.graphics.*;
import android.os.*;
import android.text.*;
import android.text.style.*;
import android.view.*;
import android.view.animation.*;
import android.widget.*;
import java.text.SimpleDateFormat;
import java.util.*;

public class MainActivity extends Activity implements Session.Observer {
  static final int THEMES = 4, KEYBOARD = 5, KEY_MIC = 37, PICK_GIF = 38;
  int keyboardParent;
  boolean currentKeyboard;
  Ui u;
  Piko app;
  Session engine;
  Sheets sheets;
  FrameLayout root, stage, controls;
  LinearLayout nav, updateSlot, checkSlot;
  boolean active, forFloat, setupOnReturn, showSavedGifs, showScreenshotSetup;
  int page, top = 30, bottom = 16;
  Art.Singer bird;
  Art.Wave wave;
  TextView clock;
  ImageView gear;
  Ui.Switch bubbleSwitch;
  TextView bubbleSummary;
  Session.State last = IDLE;
  final Handler handler = new Handler(Looper.getMainLooper());
  private static final int MIC = 11, NOTIFY = 12;
  private long lastSecond = -1;

  @Override
  protected void onCreate(Bundle saved) {
    super.onCreate(saved);
    app = Piko.app;
    engine = app.session;
    u = new Ui(this);
    sheets = new Sheets(this);
    if (saved != null) {
      page = saved.getInt("page", 0);
      setupOnReturn = saved.getBoolean("setup");
      forFloat = saved.getBoolean("forFloat");
    }
    if (saved == null && KeyboardSettings.OPEN.equals(getIntent().getAction())) {
      page = KEYBOARD;
      showScreenshotSetup = getIntent().getBooleanExtra(Screenshots.SETUP, false);
      showSavedGifs = getIntent().getBooleanExtra("savedGifs", false);
    }
    Window win = getWindow();
    if (Build.VERSION.SDK_INT >= 30) win.setDecorFitsSystemWindows(false);
    win.setStatusBarColor(Color.TRANSPARENT);
    win.setNavigationBarColor(Color.TRANSPARENT);
    win.setNavigationBarContrastEnforced(false);
    win.getDecorView()
        .setSystemUiVisibility(
            View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                | View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                | (u.dark
                    ? 0
                    : View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR
                        | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR));
    root = new FrameLayout(this);
    root.setBackgroundColor(u.bg);
    setContentView(root);
    updateBars();
    LinearLayout wrap = u.col();
    u.put(root, wrap, MATCH_PARENT, MATCH_PARENT, Gravity.CENTER, 0, 0);
    stage = u.add(wrap, new FrameLayout(this), MATCH_PARENT, 0, 1);
    nav = u.add(wrap, u.row(), MATCH_PARENT, WRAP_CONTENT);
    root.setOnApplyWindowInsetsListener(
        (v, insets) -> {
          int t = insets.getSystemWindowInsetTop(), b = insets.getSystemWindowInsetBottom();
          if (Build.VERSION.SDK_INT >= 30) {
            Insets bars =
                insets.getInsets(
                    WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
            t = bars.top;
            b = bars.bottom;
            int keyboard = insets.getInsets(WindowInsets.Type.ime()).bottom;
            root.setPadding(bars.left, 0, bars.right, Math.max(0, keyboard - b));
          } else
            root.setPadding(
                insets.getSystemWindowInsetLeft(), 0, insets.getSystemWindowInsetRight(), 0);
          int newTop = Math.round(t / u.density);
          if (newTop != top) {
            top = newTop;
            if (stage.getChildCount() > 0) showPage(page, false);
          }
          bottom = Math.round(b / u.density);
          u.pad(nav, 14, 8, 14, bottom + 8);
          return insets;
        });
    if (engine.busy() && !engine.overlay) page = 0;
    showPage(page, false);
    if (Build.VERSION.SDK_INT >= 33)
      getOnBackInvokedDispatcher().registerOnBackInvokedCallback(0, this::back);
  }

  // Android 10–12 use Activity.onBackPressed. API 33+ registers a platform
  // OnBackInvokedCallback in onCreate so predictive gestures use the same back stack.
  @android.annotation.SuppressLint("GestureBackNavigation")
  @Override
  public void onBackPressed() {
    back();
  }

  @Override
  protected void onNewIntent(Intent intent) {
    super.onNewIntent(intent);
    if (KeyboardSettings.OPEN.equals(intent.getAction()) && !engine.busy()) {
      showScreenshotSetup = intent.getBooleanExtra(Screenshots.SETUP, false);
      showSavedGifs = intent.getBooleanExtra("savedGifs", false);
      sheets.dismiss();
      showPage(KEYBOARD, true);
    }
  }

  @Override
  public void onWindowFocusChanged(boolean focus) {
    super.onWindowFocusChanged(focus);
    if (focus
        && active
        && page == KEYBOARD
        && sheets.dialog == null
        && KeyboardSettings.chosen(this) != currentKeyboard) showPage(page, false);
  }

  @Override
  protected void onActivityResult(int request, int code, Intent data) {
    super.onActivityResult(request, code, data);
    if (request == PICK_GIF && code == RESULT_OK && data != null && data.getData() != null) {
      android.net.Uri uri = data.getData();
      ReactionProvider.worker.execute(
          () -> {
            String message = ReactionProvider.save(this, uri);
            runOnUiThread(
                () -> {
                  if (isFinishing() || isDestroyed()) return;
                  notice(message);
                  if (page == KEYBOARD) showPage(page, false);
                });
          });
    }
  }

  void back() {
    if (page == KEYBOARD) {
      showPage(keyboardParent, true);
      return;
    }
    if (engine.busy() && !engine.overlay) {
      sheets.discard();
      return;
    }
    if (page == THEMES) {
      showPage(3, true);
      return;
    }
    if (page != 0) {
      showPage(0, true);
      return;
    }
    moveTaskToBack(true);
  }

  @Override
  protected void onSaveInstanceState(Bundle b) {
    super.onSaveInstanceState(b);
    b.putInt("page", page);
    b.putBoolean("setup", setupOnReturn);
    b.putBoolean("forFloat", forFloat);
  }

  @Override
  protected void onStart() {
    super.onStart();
    app.visible = true;
    engine.add(this);
    FloatService.refresh();
  }

  @Override
  protected void onResume() {
    super.onResume();
    active = true;
    app.updates.attach(this::renderUpdates);
    refreshSwitch();
    if (setupOnReturn) {
      setupOnReturn = false;
      handler.postDelayed(
          () -> {
            if (active && !isFinishing()) sheets.floating();
          },
          360);
    } else if (engine.state == COMPLETE && !engine.overlay) update();
    else if (page == 0 && last != engine.state) update();
    else if (!engine.busy() && sheets.dialog == null) showPage(page, false);
  }

  @Override
  protected void onPause() {
    active = false;
    app.updates.detach();
    super.onPause();
  }

  @Override
  protected void onStop() {
    super.onStop();
    engine.remove(this);
    app.visible = false;
    if (!isChangingConfigurations() && engine.state == RECORDING && !engine.overlay) {
      engine.reset();
      last = IDLE;
    }
    FloatService.refresh();
  }

  @Override
  protected void onDestroy() {
    handler.removeCallbacksAndMessages(null);
    sheets.dismiss();
    super.onDestroy();
  }

  void notice(String msg) {
    Toast.makeText(this, msg, Toast.LENGTH_SHORT).show();
  }

  void chooseAppearance(int mode, int palette) {
    if (mode == u.mode && palette == u.palette) return;
    app.prefs.edit().putInt("themeMode", mode).putInt("themeColor", palette).apply();
    u = new Ui(this);
    sheets = new Sheets(this);
    root.setBackgroundColor(u.bg);
    updateBars();
    showPage(THEMES, false);
    View scroll = stage.getChildAt(0);
    scroll.setAlpha(.73f);
    scroll.animate().alpha(1).setDuration(170).setInterpolator(EASE).start();
    FloatService.appearanceChanged();
  }

  private void updateBars() {
    Window win = getWindow();
    win.setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(u.bg));
    int light = View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
    View decor = win.getDecorView();
    decor.setSystemUiVisibility((decor.getSystemUiVisibility() & ~light) | (u.dark ? 0 : light));
    if (Build.VERSION.SDK_INT >= 30 && win.getInsetsController() != null) {
      int mask =
          WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS
              | WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS;
      win.getInsetsController().setSystemBarsAppearance(u.dark ? 0 : mask, mask);
    }
  }

  void showPage(int index, boolean animate) {
    if (engine.busy() && !engine.overlay && index != 0) return;
    // Retain the ScrollView when applying a theme. Its offset and fling stay intact on short
    // screens.
    if (index == KEYBOARD && page != KEYBOARD) keyboardParent = page == 3 ? 3 : 0;
    boolean retain =
        (index == THEMES || index == KEYBOARD) && page == index && stage.getChildCount() > 0;
    int direction = index >= page ? 1 : -1;
    page = index;
    if (bird != null) bird.pause();
    bird = null;
    wave = null;
    controls = null;
    bubbleSwitch = null;
    updateSlot = checkSlot = null;
    clock = null;
    ScrollView scroll;
    LinearLayout body;
    if (retain) {
      scroll = (ScrollView) stage.getChildAt(0);
      body = (LinearLayout) scroll.getChildAt(0);
      body.removeAllViews();
    } else {
      stage.removeAllViews();
      scroll = new ScrollView(this);
      scroll.setVerticalScrollBarEnabled(false);
      scroll.setFillViewport(true);
      scroll.setOverScrollMode(View.OVER_SCROLL_IF_CONTENT_SCROLLS);
      u.put(stage, scroll, MATCH_PARENT, MATCH_PARENT, Gravity.CENTER, 0, 0);
      body = u.col();
      scroll.addView(body, new ScrollView.LayoutParams(MATCH_PARENT, WRAP_CONTENT));
    }
    if (index == 0) home(body);
    else {
      int inset = margin();
      u.pad(body, inset, top + 14, inset, 24);
      if (index == 1) history(body);
      else if (index == 2) dictionary(body);
      else if (index == THEMES) Appearance.show(this, body);
      else if (index == KEYBOARD) {
        currentKeyboard = KeyboardSettings.chosen(this);
        KeyboardSettings.Page settings = new KeyboardSettings.Page(this, body);
        if (showScreenshotSetup) {
          showScreenshotSetup = false;
          handler.post(
              () -> {
                if (active && page == KEYBOARD && !isFinishing() && sheets.dialog == null)
                  Screenshots.manage(this);
              });
        } else if (showSavedGifs) {
          showSavedGifs = false;
          handler.post(
              () -> {
                if (active && page == KEYBOARD && !isFinishing() && sheets.dialog == null)
                  settings.manageGifs();
              });
        }
      } else settings(body);
    }
    navigation();
    if (animate) {
      scroll.setAlpha(0);
      scroll.setTranslationX(u.d(23) * direction);
      scroll.animate().alpha(1).translationX(0).setDuration(260).setInterpolator(EASE).start();
    }
  }

  int margin() {
    return Math.max(20, (getResources().getConfiguration().screenWidthDp - 490) / 2);
  }

  void navigation() {
    nav.removeAllViews();
    nav.setBackgroundColor(u.card);
    u.pad(nav, 14, 8, 14, bottom + 8);
    if (engine.busy() && !engine.overlay) {
      nav.setVisibility(View.GONE);
      return;
    }
    nav.setVisibility(View.VISIBLE);
    int[] ids = {R.drawable.ic_home, R.drawable.ic_history, R.drawable.ic_book};
    String[] names = {"Home", "History", "Dictionary"};
    for (int i = 0; i < ids.length; i++) {
      int n = i;
      boolean here = i == page;
      LinearLayout tab = u.center();
      tab.setGravity(Gravity.CENTER);
      int color = here ? u.accent : u.sub;
      ImageView icon = u.icon(ids[i], color);
      u.pad(icon, 0, 5);
      if (here) icon.setBackground(u.round(u.soft, 20));
      u.add(tab, icon, 54, 32);
      u.gap(tab, 4);
      u.add(tab, u.centerText(names[i], 12, color));
      u.add(nav, tab, 0, 60, 1);
      u.press(
          tab,
          0,
          22,
          () -> {
            if (page != n) showPage(n, true);
          });
      tab.setSelected(here);
      tab.setContentDescription(names[i]);
    }
  }

  void home(LinearLayout body) {
    int w = getResources().getConfiguration().screenWidthDp;
    int h = getResources().getConfiguration().screenHeightDp;
    int sceneH = Math.max(182, Math.min(254, Math.round((h - top) * .298f)));
    if (w > 560) sceneH = 234;
    int mh = sceneH + top;
    FrameLayout sky = u.add(body, new FrameLayout(this), MATCH_PARENT, mh);
    u.put(sky, new Art.Sky(u), MATCH_PARENT, MATCH_PARENT, Gravity.CENTER, 0, 0);
    int size = Math.min(181, Math.min(sceneH - 36, Math.round(w * .49f)));
    bird =
        u.put(
            sky,
            new Art.Singer(u, size),
            size + 12,
            size + 12,
            Gravity.TOP | Gravity.CENTER_HORIZONTAL,
            0,
            Math.round((sceneH - size) / 2f) + top + 9);
    LinearLayout header = u.row();
    u.pad(header, margin() + 2, 0, margin(), 0);
    SpannableString mark = new SpannableString("Piko.");
    mark.setSpan(new ForegroundColorSpan(u.accent), 4, 5, 0);
    TextView name = u.title("", 31);
    name.setText(mark);
    name.setLetterSpacing(-.034f);
    u.add(header, name, WRAP_CONTENT, WRAP_CONTENT);
    u.push(header);
    gear =
        u.add(
            header,
            u.iconButton(
                R.drawable.ic_settings,
                "Settings",
                u.ink,
                u.dark ? 0xb8242424 : 0xbcffffff,
                () -> {
                  if (!engine.busy()) showPage(3, true);
                }),
            46,
            46);
    u.put(sky, header, MATCH_PARENT, 53, Gravity.TOP, 0, top + 6);
    controls = u.add(body, new FrameLayout(this), MATCH_PARENT, WRAP_CONTENT);
    controls.setClipChildren(false);
    controls.setClipToPadding(false);
    paintControls(false);
    LinearLayout content = u.add(body, u.col());
    u.pad(content, margin(), 9, margin(), 18);
    if (engine.busy() && !engine.overlay) content.setVisibility(View.GONE);
    updateSlot = u.add(content, u.col());
    renderUpdates();
    LinearLayout floatRow = u.item(R.drawable.ic_audio, "Floating mic", "Dictate in other apps");
    bubbleSummary = (TextView) ((LinearLayout) floatRow.getChildAt(2)).getChildAt(2);
    bubbleSwitch = u.add(floatRow, new Ui.Switch(u, FloatService.running()), 47, 28);
    u.press(
        floatRow,
        u.card,
        24,
        () -> {
          if (!engine.busy()) sheets.floating();
        });
    u.add(content, floatRow);
    u.gap(content, 9);
    u.add(
        content,
        u.choice(
            R.drawable.ic_keyboard,
            "Piko Keyboard",
            KeyboardSettings.status(this),
            () -> showPage(KEYBOARD, true)));
    refreshSwitch();
    u.gap(content, 21);
    ArrayList<Piko.Entry> items = app.entries();
    if (!items.isEmpty()) {
      LinearLayout hd = u.row();
      u.add(hd, u.title("Recent", 20), 0, 42, 1);
      TextView see = u.centerText("View all", 14, u.accent);
      u.pad(see, 6, 8);
      u.press(see, 0, 18, () -> showPage(1, true));
      u.add(hd, see, WRAP_CONTENT, 44);
      u.add(content, hd);
      u.gap(content, 7);
      for (int i = 0; i < Math.min(2, items.size()); i++) {
        u.add(content, entryRow(items.get(i)));
        u.gap(content, 10);
      }
    } else example(content);
  }

  void example(LinearLayout content) {
    LinearLayout heading = u.row();
    u.add(heading, u.title("Try an example", 19), 0, 38, 1);
    TextView swap = u.txt("Next", 14, u.accent);
    u.pad(swap, 12, 8);
    u.add(heading, swap, WRAP_CONTENT, 38);
    u.add(content, heading);
    u.gap(content, 7);
    LinearLayout card = u.col();
    u.pad(card, 17, 16);
    TextView before = u.txt("", 15, u.sub), after = u.txt("", 16, u.ink);
    LinearLayout first = u.row();
    u.add(first, u.icon(R.drawable.ic_mic, u.sub), 19, 19);
    u.gap(first, 12);
    u.add(first, before, 0, WRAP_CONTENT, 1);
    LinearLayout second = u.row();
    u.add(second, u.icon(R.drawable.ic_magic, u.accent), 19, 19);
    u.gap(second, 12);
    u.add(second, after, 0, WRAP_CONTENT, 1);
    u.add(card, first);
    u.gap(card, 14);
    u.add(card, second);
    String[][] samples = {
      {"Meet at ", "four, sorry, ", "five tomorrow", "Meet at five tomorrow."},
      {"Kal ", "umm… ", "call kar lena", "Kal call kar lena."},
      {"Send it on ", "Monday, no, ", "Tuesday", "Send it on Tuesday."},
      {"", "I’ll come tomorrow. Wait, ", "I can come today instead.", "I’ll come today."}
    };
    int[] idx = {app.lang() == 3 ? 1 : 0};
    Runnable draw =
        () -> {
          String[] a = samples[idx[0]];
          SpannableString s = new SpannableString(a[0] + a[1] + a[2]);
          s.setSpan(new StrikethroughSpan(), a[0].length(), a[0].length() + a[1].length(), 0);
          before.setText(s);
          after.setText(a[3]);
        };
    draw.run();
    Runnable cycle =
        () -> {
          idx[0] = (idx[0] + 1) % samples.length;
          draw.run();
          u.enter(first, 5, 0);
          u.enter(second, 7, 165);
          if (bird != null) bird.hop();
        };
    u.press(swap, 0, 20, cycle);
    u.press(card, u.card, 22, cycle);
    u.add(content, card);
  }

  void refreshSwitch() {
    if (bubbleSwitch == null) return;
    boolean enabled = FloatService.running();
    bubbleSwitch.value(enabled);
    ((View) bubbleSwitch.getParent())
        .setContentDescription("Floating mic, " + (enabled ? "on" : "off") + ". Tap for options.");
    bubbleSummary.setText(
        enabled
            ? (app.auto() ? "On when typing" : "On · Copy to clipboard")
            : "Dictate in other apps");
  }

  void paintControls(boolean animate) {
    if (controls == null) return;
    controls.removeAllViews();
    wave = null;
    clock = null;
    lastSecond = -1;
    LinearLayout box = u.center();
    int w = getResources().getConfiguration().screenWidthDp;
    boolean activeTake = engine.busy() && !engine.overlay;
    if (bird != null) bird.live = activeTake;
    if (gear != null) gear.setVisibility(activeTake ? View.INVISIBLE : View.VISIBLE);
    if (!activeTake) {
      LinearLayout row = u.row();
      row.setGravity(Gravity.CENTER);
      int btn = w < 355 ? 179 : 201;
      int waveWidth = Math.max(35, Math.min(94, (w - btn - 44) / 2));
      u.add(row, new Art.SideWave(u, false), waveWidth, 54);
      u.gap(row, 12);
      LinearLayout start = u.row();
      start.setGravity(Gravity.CENTER);
      u.add(start, u.icon(R.drawable.ic_mic, WHITE), 25, 25);
      u.gap(start, 10);
      TextView text = u.txt("Tap to speak", 18, WHITE);
      u.fit(text, 13, 18);
      u.add(start, text, WRAP_CONTENT, 40);
      u.press(start, u.primary, 40, this::talk);
      start.setElevation(u.d(3));
      u.add(row, start, btn, 63);
      u.gap(row, 12);
      u.add(row, new Art.SideWave(u, true), waveWidth, 54);
      u.add(box, row, MATCH_PARENT, 75);
      LinearLayout choices = u.row();
      choices.setGravity(Gravity.CENTER);
      u.gap(box, 3);
      u.add(
          choices,
          option(R.drawable.ic_language, TextRules.LANGS[app.lang()], () -> sheets.select(true)),
          WRAP_CONTENT,
          49);
      View divider = new View(this);
      divider.setBackgroundColor(u.dark ? 0xff404040 : 0xffd9dce8);
      u.add(choices, divider, 1, 18);
      u.add(
          choices,
          option(R.drawable.ic_style, TextRules.STYLES[app.style()], () -> sheets.select(false)),
          WRAP_CONTENT,
          49);
      u.add(box, choices);
      u.gap(box, 5);
    } else {
      boolean recording = engine.state == RECORDING;
      int spare =
          Math.max(
              0,
              Math.min(
                  288,
                  (int) (getResources().getConfiguration().screenHeightDp * .69f)
                      - top
                      - bottom
                      - 303));
      u.gap(box, spare / 5);
      TextView label =
          u.centerText(
              recording ? "Listening…" : engine.state == LISTENING ? "Transcribing…" : "Polishing…",
              27,
              u.ink);
      u.add(box, label);
      u.gap(box, 9);
      u.add(
          box,
          u.centerText(
              TextRules.LANGS[app.lang()] + "   ·   " + TextRules.STYLES[app.style()], 15, u.sub));
      u.gap(box, 18 + spare / 5);
      wave = u.add(box, new Art.Wave(u, u.accent), Math.min(279, w - 50), 75);
      wave.spinning = !recording;
      u.gap(box, 18);
      clock = u.centerText(TextRules.time(engine.elapsed()) + "  /  3:00", 16, u.sub);
      u.add(box, clock);
      u.gap(box, 24 + spare * 2 / 5);
      LinearLayout row = u.row();
      row.setGravity(Gravity.CENTER);
      u.add(
          row,
          u.iconButton(
              R.drawable.ic_close, "Discard dictation", u.ink, u.tile, () -> engine.reset()),
          58,
          58);
      if (recording) {
        u.gap(row, 12);
        u.add(row, u.button("Done", u.primary, WHITE, () -> engine.finish()), 182, 58);
      }
      u.add(box, row);
      u.gap(box, bottom + 21);
    }
    u.put(controls, box, MATCH_PARENT, WRAP_CONTENT, Gravity.TOP, 0, 0);
    if (animate) u.enter(box, 6, 0);
    ViewGroup parent = (ViewGroup) controls.getParent();
    if (parent != null && parent.getChildCount() > 2)
      parent.getChildAt(2).setVisibility(activeTake ? View.GONE : View.VISIBLE);
  }

  LinearLayout option(int icon, String label, Runnable r) {
    LinearLayout l = u.row();
    u.pad(l, getResources().getConfiguration().screenWidthDp < 365 ? 9 : 15, 0);
    u.add(l, u.icon(icon, u.sub), 18, 18);
    u.gap(l, 7);
    TextView text = u.txt(label, 15, u.ink);
    text.setMaxLines(1);
    text.setMaxWidth(
        u.d(Math.max(67, (getResources().getConfiguration().screenWidthDp - 161) / 2)));
    u.fit(text, 12, 15);
    u.add(l, text, WRAP_CONTENT, 35);
    u.gap(l, 5);
    u.add(l, u.icon(R.drawable.ic_down, u.sub), 14, 14);
    u.press(l, 0, 24, r);
    return l;
  }

  void talk() {
    if (engine.busy() || app.keysVoice.busy()) {
      notice("Finish the current recording first.");
      return;
    }
    if (!app.vault.has()) {
      sheets.key(false, () -> requestMic(false), true);
      return;
    }
    requestMic(false);
  }

  boolean micAllowed() {
    return checkSelfPermission(Manifest.permission.RECORD_AUDIO)
        == PackageManager.PERMISSION_GRANTED;
  }

  void requestMic(boolean floating) {
    forFloat = floating;
    if (!micAllowed()) {
      if (app.prefs.getBoolean("asked", false)
          && !shouldShowRequestPermissionRationale(Manifest.permission.RECORD_AUDIO)) {
        sheets.permissions();
        return;
      }
      app.prefs.edit().putBoolean("asked", true).apply();
      requestPermissions(new String[] {Manifest.permission.RECORD_AUDIO}, MIC);
    } else if (floating) startBubble();
    else engine.start(false);
  }

  void startBubble() {
    if (Build.VERSION.SDK_INT >= 33
        && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
            != PackageManager.PERMISSION_GRANTED
        && !app.prefs.getBoolean("notifications", false)) {
      app.prefs.edit().putBoolean("notifications", true).apply();
      requestPermissions(new String[] {Manifest.permission.POST_NOTIFICATIONS}, NOTIFY);
      return;
    }
    try {
      startForegroundService(new Intent(this, FloatService.class));
      handler.postDelayed(this::refreshSwitch, 400);
    } catch (Exception e) {
      notice("Reopen Piko to start the floating mic.");
    }
  }

  @Override
  public void onRequestPermissionsResult(int code, String[] permissions, int[] grants) {
    super.onRequestPermissionsResult(code, permissions, grants);
    if (code == Screenshots.REQUEST) {
      Screenshots.permissionResult(this);
      return;
    }
    if (code == KEY_MIC) {
      if (!micAllowed()) sheets.permissions();
      else {
        notice("Keyboard mic ready");
        if (page == KEYBOARD) showPage(page, false);
      }
      return;
    }
    if (code == MIC) {
      if (micAllowed())
        handler.postDelayed(
            () -> {
              if (!isFinishing() && active) requestMic(forFloat);
            },
            180);
      else sheets.permissions();
    } else if (code == NOTIFY)
      handler.postDelayed(
          () -> {
            if (active) startBubble();
          },
          180);
  }

  @Override
  public void level(float v, long ms) {
    if (wave != null) wave.sample(v);
    if (clock != null && ms / 1000 != lastSecond) {
      lastSecond = ms / 1000;
      clock.setText(TextRules.time(ms) + "  /  3:00");
    }
  }

  @Override
  public void update() {
    refreshSwitch();
    if (engine.overlay || isFinishing()) return;
    Session.State previous = last;
    last = engine.state;
    if (engine.state == COMPLETE && active) {
      Piko.Entry e = engine.result;
      String note = engine.notice;
      engine.reset();
      showPage(0, false);
      sheets.entry(e, note);
      return;
    }
    if (engine.state == ERROR && active) {
      paintControls(true);
      navigation();
      sheets.failed();
      return;
    }
    if (page == 0 && previous != last) {
      paintControls(true);
      navigation();
      if (engine.state == RECORDING && bird != null) bird.hop();
    }
  }

  private void pageHeading(
      LinearLayout body, String text, int action, String label, Runnable click) {
    LinearLayout bar = u.row();
    u.add(bar, u.title(text, 30), 0, 58, 1);
    if (action != 0) u.add(bar, u.iconButton(action, label, u.ink, u.card, click), 46, 46);
    u.add(body, bar);
    u.gap(body, 16);
  }

  void history(LinearLayout body) {
    ArrayList<Piko.Entry> list = app.entries();
    pageHeading(
        body,
        "History",
        list.isEmpty() ? 0 : R.drawable.ic_trash,
        "Clear history",
        sheets::clearHistory);
    if (list.isEmpty()) {
      empty(
          body,
          app.history() ? "No dictations yet" : "History is off",
          app.history()
              ? "Your recent dictations will appear here."
              : "You can turn it on in Settings.",
          app.history() ? "Start dictating" : "Settings",
          () -> {
            if (app.history()) {
              showPage(0, true);
              talk();
            } else showPage(3, true);
          });
      return;
    }
    EditText search = u.edit("Search dictations", 90);
    search.setSingleLine(true);
    search.setBackground(u.round(u.card, 20));
    android.graphics.drawable.Drawable lens = getDrawable(R.drawable.ic_search).mutate();
    lens.setTint(u.sub);
    lens.setBounds(0, 0, u.d(20), u.d(20));
    search.setCompoundDrawables(lens, null, null, null);
    search.setCompoundDrawablePadding(u.d(10));
    u.add(body, search);
    LinearLayout results = u.add(body, u.col());
    Runnable draw =
        () -> {
          results.removeAllViews();
          String query = search.getText().toString().trim().toLowerCase(Locale.ROOT);
          String day = "";
          for (Piko.Entry e : list) {
            if (!e.text.toLowerCase(Locale.ROOT).contains(query)) continue;
            String date =
                android.text.format.DateUtils.isToday(e.id)
                    ? "Today"
                    : new SimpleDateFormat("d MMM yyyy", Locale.getDefault()).format(e.id);
            if (!date.equals(day)) {
              u.gap(results, 18);
              u.add(results, u.txt(date, 14, u.sub));
              u.gap(results, 10);
              day = date;
            }
            u.add(results, entryRow(e));
            u.gap(results, 10);
          }
          if (results.getChildCount() == 0) {
            u.gap(results, 32);
            u.add(results, u.centerText("No matching dictations", 16, u.sub));
          }
        };
    search.addTextChangedListener(
        new TextWatcher() {
          public void beforeTextChanged(CharSequence s, int st, int c, int a) {}

          public void onTextChanged(CharSequence s, int st, int b, int c) {}

          public void afterTextChanged(Editable t) {
            draw.run();
          }
        });
    draw.run();
  }

  LinearLayout entryRow(Piko.Entry e) {
    LinearLayout l = u.row();
    u.pad(l, 17, 15, 7, 15);
    LinearLayout c = u.add(l, u.col(), 0, WRAP_CONTENT, 1);
    TextView text = u.txt(e.text, 16, u.ink);
    text.setMaxLines(3);
    text.setEllipsize(TextUtils.TruncateAt.END);
    u.add(c, text);
    u.gap(c, 8);
    String when = android.text.format.DateFormat.getTimeFormat(this).format(new Date(e.id));
    u.add(
        c,
        u.txt(
            when + "   ·   " + TextRules.time(e.duration) + "   ·   " + TextRules.STYLES[e.style],
            12,
            u.sub));
    u.add(
        l,
        u.iconButton(R.drawable.ic_copy, "Copy dictation", u.sub, 0, () -> copy(e.text)),
        46,
        46);
    u.press(l, u.card, 21, () -> sheets.entry(e, ""));
    return l;
  }

  void copy(String text) {
    app.copy(text);
    if (Build.VERSION.SDK_INT < 33) notice("Copied");
  }

  void empty(LinearLayout body, String title, String note, String label, Runnable click) {
    LinearLayout center = u.center();
    center.setGravity(Gravity.CENTER);
    u.add(body, center, MATCH_PARENT, WRAP_CONTENT, 1);
    u.add(center, new Art.Singer(u, 125), 149, 149);
    u.add(center, u.title(title, 22), WRAP_CONTENT, WRAP_CONTENT);
    u.gap(center, 10);
    u.add(center, u.centerText(note, 15, u.sub));
    u.gap(center, 22);
    u.add(center, u.button(label, u.primary, WHITE, click), 196, 52);
    u.gap(center, 66);
  }

  void dictionary(LinearLayout body) {
    pageHeading(body, "Dictionary", R.drawable.ic_add, "Add spelling", () -> sheets.word(null));
    Map<String, String> words = app.dictionary();
    if (words.isEmpty()) {
      empty(
          body,
          "Teach Piko your words",
          "Save names and tricky spellings. For example, turn “ray tube” into “RaiTube”.",
          "Add a word",
          () -> sheets.word(null));
      return;
    }
    u.add(body, u.txt("Preferred spellings are included with each dictation.", 14, u.sub));
    u.gap(body, 18);
    for (Map.Entry<String, String> w : words.entrySet()) {
      u.add(
          body,
          u.choice(
              R.drawable.ic_text,
              w.getValue(),
              w.getKey().equals(w.getValue())
                  ? "Preferred spelling"
                  : "When you say “" + w.getKey() + "”",
              () -> sheets.word(w.getKey())));
      u.gap(body, 9);
    }
  }

  void renderUpdates() {
    if (updateSlot == null) return;
    UpdateWatcher watcher = app.updates;
    String tag = watcher.available();
    updateSlot.removeAllViews();
    if (!tag.isEmpty()) {
      LinearLayout banner =
          u.choice(
              R.drawable.ic_update,
              "Update available",
              "Version " + Releases.display(tag) + " · View on GitHub",
              () -> {
                try {
                  startActivity(
                      new Intent(Intent.ACTION_VIEW, android.net.Uri.parse(Releases.link(tag))));
                } catch (Exception ex) {
                  notice("No browser could open GitHub.");
                }
              });
      u.add(updateSlot, banner);
      u.gap(updateSlot, 8);
    }
    if (checkSlot != null) {
      checkSlot.removeAllViews();
      u.add(
          checkSlot,
          u.choice(
              R.drawable.ic_update,
              "Check for updates",
              "Version " + watcher.version + " · " + watcher.status(),
              () -> watcher.check(true)));
    }
  }

  void settings(LinearLayout body) {
    LinearLayout bar = u.row();
    u.add(
        bar,
        u.iconButton(R.drawable.ic_back, "Back", u.ink, u.card, () -> showPage(0, true)),
        46,
        46);
    u.gap(bar, 14);
    u.add(bar, u.title("Settings", 28));
    u.add(body, bar);
    u.gap(body, 22);
    u.add(
        body,
        u.choice(
            R.drawable.ic_keyboard,
            "Piko Keyboard",
            KeyboardSettings.status(this),
            () -> showPage(KEYBOARD, true)));
    u.gap(body, 8);
    u.add(
        body,
        u.choice(
            R.drawable.ic_palette,
            "Themes",
            MODES[u.mode] + "  ·  " + PALETTES[u.palette],
            () -> showPage(THEMES, true)));
    u.gap(body, 8);
    u.add(
        body,
        u.choice(
            R.drawable.ic_language,
            "Language",
            TextRules.LANGS[app.lang()],
            () -> sheets.select(true)));
    u.gap(body, 8);
    u.add(
        body,
        u.choice(
            R.drawable.ic_style,
            "Writing style",
            TextRules.STYLES[app.style()],
            () -> sheets.select(false)));
    u.gap(body, 8);
    u.add(
        body,
        u.choice(
            R.drawable.ic_audio,
            "Floating mic",
            FloatService.running() ? "On" : "Off",
            sheets::floating));
    u.gap(body, 17);
    toggle(body, "haptics", R.drawable.ic_haptic, "Haptics", "Feel a tap on buttons");
    toggle(
        body,
        "remember",
        R.drawable.ic_history,
        "Save history",
        "Keep up to 80 dictations on this phone");
    if (!app.entries().isEmpty()) {
      u.add(body, u.choice(R.drawable.ic_trash, "Clear history", null, sheets::clearHistory));
      u.gap(body, 8);
    }
    u.gap(body, 9);
    u.add(
        body,
        u.choice(
            R.drawable.ic_key,
            "Groq key",
            app.vault.has() ? "Saved on this device" : "Set up dictation",
            () -> sheets.key(true, null)));
    u.gap(body, 8);
    updateSlot = u.add(body, u.col());
    checkSlot = u.add(body, u.col());
    renderUpdates();
    u.gap(body, 8);
    toggle(
        body,
        "updateCheck",
        R.drawable.ic_update,
        "Check automatically",
        "Check GitHub while Piko is open");
    u.add(body, u.choice(R.drawable.ic_privacy, "Privacy & permissions", null, sheets::privacy));
    u.gap(body, 8);
    u.add(body, u.choice(R.drawable.ic_help, "Using Piko", null, sheets::help));
    u.gap(body, 21);
    u.add(body, u.centerText("Piko  ·  Voice typing", 13, u.sub));
  }

  void toggle(LinearLayout body, String key, int icon, String title, String description) {
    LinearLayout row = u.item(icon, title, description);
    Ui.Switch s = u.add(row, new Ui.Switch(u, app.prefs.getBoolean(key, true)), 47, 28);
    u.press(
        row,
        u.card,
        20,
        () -> {
          boolean enabled = !app.prefs.getBoolean(key, true);
          app.prefs.edit().putBoolean(key, enabled).apply();
          s.value(enabled);
          if (key.equals("updateCheck")) app.updates.schedule();
          row.setContentDescription(title + (enabled ? ", on" : ", off"));
        });
    row.setContentDescription(title + (app.prefs.getBoolean(key, true) ? ", on" : ", off"));
    u.add(body, row);
    u.gap(body, 8);
  }
}
