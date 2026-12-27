package in.piko.voice;

import static android.view.ViewGroup.LayoutParams.*;
import static in.piko.voice.Session.State.*;

import android.Manifest;
import android.content.*;
import android.content.pm.PackageManager;
import android.graphics.*;
import android.graphics.drawable.*;
import android.media.AudioManager;
import android.net.Uri;
import android.os.*;
import android.view.*;
import android.view.inputmethod.*;
import android.widget.*;
import java.util.*;

final class PikoBoard extends LinearLayout implements Session.Observer {
  static final int TYPE = 0, EMOJI = 1, GIFS = 2, TOOLS = 3, CLIP = 4;
  final Piko app = Piko.app;
  final Session voice = app.keysVoice;
  final KeyEditor.Connection connection;
  final Runnable hide;
  final Handler main = new Handler(Looper.getMainLooper());
  final LinearLayout top;
  final FrameLayout area;
  final Ui u;
  final AudioManager audio;
  KeyStyle style;
  KeyInsets keyInsets;
  KeyEditor editor;
  LetterPad pad;
  MediaShelf shelf;
  int panel, searchFor, epoch, bodyHeight, barHeight;
  String query = "";
  boolean attached, owns, showingSuggestions, gifPending, showHindi, oneHand;
  TextView[] slots;
  Art.RecordingBar meter;
  InputConnection voiceConnection;
  TextView popup;
  final Runnable restore =
      () -> {
        if (attached && !owns) toolbar();
      };

  PikoBoard(Context ctx, KeyEditor.Connection connection, Runnable hide) {
    super(ctx);
    this.connection = connection;
    this.hide = hide;
    u = new Ui(ctx);
    style = new KeyStyle(u);
    audio = ctx.getSystemService(AudioManager.class);
    setOrientation(VERTICAL);
    setLayoutDirection(LAYOUT_DIRECTION_LTR);
    setClipChildren(false);
    setClipToPadding(false);
    setBackgroundColor(style.surface);
    top = u.add(this, u.row(), MATCH_PARENT, 52);
    area = u.add(this, new FrameLayout(ctx), MATCH_PARENT, 224);
    area.setClipChildren(false);
    area.setClipToPadding(false);
    KeyboardWords.load(app);
  }

  void begin(EditorInfo field, boolean restart) {
    if (field == null) field = new EditorInfo();
    if (restart
        && attached
        && owns
        && editor != null
        && Objects.equals(field.packageName, editor.info.packageName)
        && field.fieldId == editor.info.fieldId
        && field.inputType == editor.info.inputType
        && connection.current() == voiceConnection) return;
    finish();
    style = new KeyStyle(new Ui(getContext()));
    setBackgroundColor(style.surface);
    epoch++;
    attached = true;
    voice.add(this);
    editor = new KeyEditor(connection, field, style);
    showHindi = style.hindi && app.prefs.getBoolean("kbHindiNow", false) && editor.plain;
    boolean landscape =
        getResources().getConfiguration().orientation
            == android.content.res.Configuration.ORIENTATION_LANDSCAPE;
    oneHand = style.side != 1 && !landscape;
    int usable = getResources().getConfiguration().screenHeightDp;
    barHeight = landscape ? 44 : 52;
    int extra =
        (style.numbers && !editor.numeric && !landscape) ? Math.round(style.step * .79f) : 0;
    bodyHeight = style.step * 4 + extra;
    if (usable > 0)
      bodyHeight =
          Math.min(
              bodyHeight,
              Math.max(120, Math.round(usable * (landscape ? .59f : .55f)) - barHeight));
    int bottom = u.d(landscape ? 3 : 7);
    if (keyInsets == null) setPadding(0, 0, 0, bottom);
    else keyInsets.start(bottom);
    top.getLayoutParams().height = u.d(barHeight);
    area.getLayoutParams().height = u.d(bodyHeight);
    shelf = new MediaShelf(this);
    typing(false);
  }

  void finish() {
    epoch++;
    attached = false;
    voice.remove(this);
    main.removeCallbacksAndMessages(null);
    if (owns) {
      owns = false;
      voice.reset();
    }
    if (pad != null) pad.cancel();
    if (shelf != null) shelf.stop();
    area.removeAllViews();
    top.removeAllViews();
    if (editor != null) editor.clear();
    voiceConnection = null;
    meter = null;
    pad = null;
    popup = null;
    editor = null;
    slots = null;
    shelf = null;
    query = "";
    searchFor = 0;
    gifPending = false;
    panel = TYPE;
  }

  @Override
  protected void onDetachedFromWindow() {
    finish();
    super.onDetachedFromWindow();
  }

  void feedback(int key) {
    if (style.touch) performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
    if (style.sound && audio != null) audio.playSoundEffect(key, .38f);
  }

  void animateIn(View x) {
    if (!style.motion) return;
    x.setAlpha(.18f);
    x.setTranslationY(u.d(7));
    x.animate().alpha(1).translationY(0).setDuration(155).setInterpolator(Ui.EASE).start();
  }

  void resetArea() {
    if (pad != null) pad.cancel();
    if (shelf != null) shelf.stop();
    area.removeAllViews();
    pad = null;
    popup = null;
  }

  void typing(boolean animate) {
    if (!attached) return;
    resetArea();
    panel = TYPE;
    pad = new LetterPad(this);
    FrameLayout.LayoutParams l = new FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT);
    if (oneHand) {
      if (style.side == 0) l.rightMargin = u.d(55);
      else l.leftMargin = u.d(55);
    }
    area.addView(pad, l);
    if (oneHand)
      u.put(
          area,
          u.iconButton(
              R.drawable.ic_keyboard,
              "Full width",
              style.accent,
              style.aux,
              () -> {
                oneHand = false;
                app.prefs.edit().putInt("kbSide", 1).apply();
                typing(true);
              }),
          42,
          42,
          (style.side == 0 ? Gravity.END : Gravity.START) | Gravity.CENTER_VERTICAL,
          5,
          0);
    popup = u.put(area, u.centerText("", 27, style.ink), 52, 60, Gravity.TOP | Gravity.START, 0, 0);
    popup.setVisibility(GONE);
    popup.setElevation(u.d(5));
    popup.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
    toolbar();
    if (animate) animateIn(pad);
  }

  void preview(View v, String text) {
    if (popup == null || !style.previews || editor.secret) return;
    popup.setText(text);
    popup.setBackground(u.round(style.pressed, 17));
    int[] start = new int[2], pos = new int[2];
    area.getLocationInWindow(start);
    v.getLocationInWindow(pos);
    popup.setX(
        Math.max(
            u.d(2),
            Math.min(area.getWidth() - u.d(54), pos[0] - start[0] + v.getWidth() / 2f - u.d(26))));
    popup.setY(Math.max(-u.d(barHeight - 1), pos[1] - start[1] - u.d(55)));
    popup.animate().cancel();
    popup.setVisibility(VISIBLE);
    popup.setAlpha(1);
    if (style.motion) {
      popup.setScaleY(.84f);
      popup.animate().scaleY(1f).setDuration(72).setInterpolator(Ui.EASE).start();
    }
  }

  void dismissPreview() {
    if (popup != null) {
      popup.animate().cancel();
      popup.setVisibility(GONE);
    }
  }

  void tool(int icon, String label, Runnable run) {
    ImageView v = u.icon(icon, style.ink);
    u.pad(v, 9, 10);
    v.setContentDescription(label);
    v.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_YES);
    click(v, 0, run);
    u.add(top, v, 0, 42, 1);
  }

  void click(View v, int color, Runnable run) {
    v.setBackground(
        new RippleDrawable(
            android.content.res.ColorStateList.valueOf(style.pressed),
            color == 0 ? null : u.round(color, 20),
            u.round(Color.WHITE, 20)));
    v.setOnClickListener(
        x -> {
          if (!attached) return;
          feedback(AudioManager.FX_KEY_CLICK);
          run.run();
        });
    v.setFocusable(true);
  }

  TextView topText(String text, int color, float weight, Runnable run) {
    TextView t = u.centerText(text, 14, color);
    u.fit(t, 10, 14);
    if (run != null) click(t, 0, run);
    u.add(top, t, 0, 41, weight);
    return t;
  }

  void mic() {
    int size = barHeight < 48 ? 38 : 42;
    ImageView v = u.icon(R.drawable.ic_mic, Color.WHITE);
    u.pad(v, 9, 9);
    v.setContentDescription("Voice typing");
    v.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_YES);
    click(v, style.action, this::speak);
    u.add(top, v, size, size);
  }

  void alternates(String values, int pos) {
    cleanTop();
    u.pad(top, 15, 0);
    for (int k = 0; k < values.length(); k++) {
      TextView item =
          topText(values.substring(k, k + 1), k == pos ? Color.WHITE : style.ink, 1, null);
      if (k == pos) item.setBackground(u.round(style.action, 13));
    }
  }

  void cleanTop() {
    main.removeCallbacks(restore);
    top.removeAllViews();
    slots = null;
    meter = null;
    showingSuggestions = false;
    u.pad(top, 8, 0);
    top.setGravity(Gravity.CENTER_VERTICAL);
  }

  void toolbar() {
    if (!attached || owns) return;
    cleanTop();
    if (searchFor != 0) {
      tool(R.drawable.ic_back, "Cancel search", () -> endSearch(true));
      TextView t =
          topText(
              query.isEmpty() ? "Search " + (searchFor == EMOJI ? "emoji" : "GIFs") : query,
              style.ink,
              4,
              null);
      t.setTag("query");
      tool(R.drawable.ic_search, "Show results", () -> endSearch(false));
      return;
    }
    if (panel != TYPE) {
      tool(
          R.drawable.ic_keyboard,
          "Back to keyboard",
          () -> {
            query = "";
            typing(true);
          });
      String title =
          switch (panel) {
            case EMOJI -> "Emoji";
            case GIFS -> "GIFs";
            case CLIP -> "Clipboard";
            default -> "Tools";
          };
      topText(query.isEmpty() ? title : query, style.ink, 3, null);
      if (panel == GIFS || panel == EMOJI) {
        if (!query.isEmpty())
          tool(
              R.drawable.ic_close,
              "Clear search",
              () -> {
                query = "";
                open(panel);
              });
        tool(
            R.drawable.ic_search,
            "Search " + title,
            () -> {
              searchFor = panel;
              query = "";
              typing(true);
            });
      }
      if (panel == EMOJI) tool(R.drawable.ic_delete, "Delete", () -> editor.delete(false));
      else if (panel == GIFS) tool(R.drawable.ic_add, "Manage saved GIFs", this::savedGifs);
      else if (panel == CLIP)
        tool(R.drawable.ic_settings, "Screenshot settings", this::screenAccess);
      else tool(R.drawable.ic_settings, "Keyboard settings", this::settings);
      return;
    }
    if (editor.secret) {
      tool(R.drawable.ic_globe, "Switch keyboard", () -> KeyboardSettings.picker(getContext()));
      topText("Private typing", style.dim, 4, null);
      tool(R.drawable.ic_down, "Hide keyboard", hide);
      return;
    }
    tool(R.drawable.ic_tools, "Tools", () -> open(TOOLS));
    tool(R.drawable.ic_emoji, "Emoji", () -> open(EMOJI));
    tool(R.drawable.ic_gif, "GIFs", () -> open(GIFS));
    tool(R.drawable.ic_clip, "Clipboard", () -> open(CLIP));
    tool(R.drawable.ic_settings, "Keyboard settings", this::settings);
    u.gap(top, 4);
    if (editor.numeric) tool(R.drawable.ic_down, "Hide keyboard", hide);
    else mic();
  }

  void suggestions() {
    if (!attached || panel != TYPE || owns) return;
    if (searchFor != 0) {
      TextView q = top.findViewWithTag("query");
      if (q != null)
        q.setText(query.isEmpty() ? "Search " + (searchFor == EMOJI ? "emoji" : "GIFs") : query);
      return;
    }
    if (!editor.suggestions() || editor.word.isEmpty()) {
      if (showingSuggestions || main.hasCallbacks(restore)) toolbar();
      return;
    }
    List<String> choices = KeyboardWords.predict(editor.word, editor.saved);
    if (choices.isEmpty()) {
      if (showingSuggestions || main.hasCallbacks(restore)) toolbar();
      return;
    }
    if (!showingSuggestions) {
      cleanTop();
      showingSuggestions = true;
      ImageView v = u.icon(R.drawable.ic_tools, style.accent);
      v.setContentDescription("Show tools");
      v.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_YES);
      u.pad(v, 10, 10);
      click(v, style.aux, this::toolbar);
      u.add(top, v, 38, 38);
      slots = new TextView[3];
      for (int i = 0; i < 3; i++) {
        TextView slot = slots[i] = topText("", i == 0 ? style.accent : style.ink, 1, null);
        click(
            slot,
            0,
            () -> {
              if (slot.length() > 0) {
                editor.choose(slot.getText().toString());
                toolbar();
                if (pad != null) pad.refresh();
              }
            });
      }
      mic();
    }
    for (int i = 0; i < 3; i++) slots[i].setText(i < choices.size() ? choices.get(i) : "");
  }

  void open(int which) {
    if (!attached || editor.secret || owns) return;
    resetArea();
    panel = which;
    editor.clear();
    toolbar();
    View content = shelf.view(which);
    area.addView(content, new FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT));
    animateIn(content);
  }

  void endSearch(boolean clear) {
    int target = searchFor;
    searchFor = 0;
    if (clear) query = "";
    open(target);
  }

  void type(String letter) {
    if (searchFor != 0) {
      if (query.length() < 36) query += letter;
      suggestions();
      return;
    }
    editor.type(letter);
    suggestions();
  }

  void delete(boolean whole) {
    if (searchFor != 0) {
      if (!query.isEmpty())
        query = whole ? "" : query.substring(0, query.offsetByCodePoints(query.length(), -1));
    } else editor.delete(whole);
    suggestions();
  }

  void message(String msg) {
    if (!attached) return;
    cleanTop();
    TextView text = u.centerText(msg, 13, style.ink);
    text.setMaxLines(2);
    text.setEllipsize(android.text.TextUtils.TruncateAt.END);
    u.add(top, text, 0, MATCH_PARENT, 1);
    tool(R.drawable.ic_close, "Dismiss", this::toolbar);
    main.postDelayed(restore, 3700);
  }

  void screenAccess() {
    if (!attached) return;
    try {
      getContext()
          .startActivity(KeyboardSettings.intent(getContext()).putExtra(Screenshots.SETUP, true));
    } catch (Exception e) {
      message("Open Piko → Piko Keyboard → Recent screenshots.");
    }
  }

  void savedGifs() {
    if (!attached) return;
    try {
      getContext().startActivity(KeyboardSettings.intent(getContext()).putExtra("savedGifs", true));
    } catch (Exception e) {
      message("Open Piko → Piko Keyboard → My GIFs.");
    }
  }

  void settings() {
    if (!attached) return;
    try {
      getContext().startActivity(KeyboardSettings.intent(getContext()));
    } catch (Exception e) {
      message("Open Piko → Piko Keyboard.");
    }
  }

  void speak() {
    if (!attached || editor.secret || editor.numeric || owns) return;
    if (!app.vault.has()
        || getContext().checkSelfPermission(Manifest.permission.RECORD_AUDIO)
            != PackageManager.PERMISSION_GRANTED) {
      cleanTop();
      topText(
          app.vault.has() ? "Allow microphone in Piko" : "Set up voice in Piko",
          style.accent,
          4,
          this::settings);
      tool(R.drawable.ic_forward, "Voice setup", this::settings);
      main.postDelayed(restore, 5400);
      return;
    }
    if (app.session.busy() || voice.busy()) {
      message("Another recording is active.");
      return;
    }
    voiceConnection = connection.current();
    if (voiceConnection == null) {
      message("Select a text box first.");
      return;
    }
    owns = true;
    editor.clear();
    voice.allowHistory = !editor.privateMode;
    voice.start(false);
  }

  @Override
  public void update() {
    if (!attached || !owns) return;
    cleanTop();
    if (voice.state == RECORDING) {
      LinearLayout pill = u.add(top, u.row(), 0, Math.min(48, barHeight), 1);
      pill.setBackground(u.round(Color.BLACK, 28));
      meter = new Art.RecordingBar(u, pill, voice);
      animateIn(pill);
    } else if (voice.state == LISTENING || voice.state == EDITING) {
      tool(R.drawable.ic_close, "Cancel dictation", voice::reset);
      Art.Wave wave = new Art.Wave(u, style.accent);
      wave.spinning = true;
      u.add(top, wave, 0, 28, 2);
      topText(voice.state == LISTENING ? "Transcribing…" : "Polishing…", style.ink, 2, null);
    } else if (voice.state == COMPLETE) {
      String text = voice.result.text;
      boolean same =
          voiceConnection != null && voiceConnection == connection.current() && !editor.secret;
      boolean ok = same && editor.voiceText(text);
      String note = voice.notice;
      owns = false;
      voiceConnection = null;
      voice.reset();
      if (!ok) {
        cleanTop();
        topText(
            "Insert dictation here",
            style.accent,
            4,
            () -> {
              if (editor.voiceText(text)) toolbar();
              else message("This field refused typing.");
            });
        tool(R.drawable.ic_close, "Dismiss dictation", this::toolbar);
      } else if (!note.isEmpty()) message("Inserted the original. Check the wording.");
      else toolbar();
    } else if (voice.state == ERROR) {
      TextView t = u.centerText(voice.notice, 12, style.ink);
      t.setMaxLines(2);
      t.setEllipsize(android.text.TextUtils.TruncateAt.END);
      u.add(top, t, 0, MATCH_PARENT, 4);
      if (voice.canRetry) topText("Retry", style.accent, 1, voice::retry);
      tool(R.drawable.ic_close, "Dismiss error", voice::reset);
    } else {
      owns = false;
      voiceConnection = null;
      toolbar();
    }
  }

  @Override
  public void level(float volume, long ms) {
    if (meter != null) {
      meter.wave.sample(volume);
      meter.clock.setText(TextRules.time(ms));
    }
  }

  void gif(ReactionProvider.Item item) {
    if (gifPending || !attached || editor.secret) return;
    final int id = epoch;
    final InputConnection target = connection.current();
    if (target == null) return;
    gifPending = true;
    ReactionProvider.worker.execute(
        () -> {
          try {
            Uri uri = ReactionProvider.share(getContext(), item);
            main.post(
                () -> {
                  if (!attached || id != epoch) return;
                  gifPending = false;
                  if (panel != GIFS || target != connection.current() || editor.secret) return;
                  ClipDescription desc =
                      new ClipDescription("Piko GIF", new String[] {"image/gif"});
                  boolean accepts = false;
                  if (editor.info.contentMimeTypes != null)
                    for (String mime : editor.info.contentMimeTypes)
                      if (mime != null && ClipDescription.compareMimeTypes("image/gif", mime))
                        accepts = true;
                  if (accepts) {
                    try {
                      target.finishComposingText();
                      if (target.commitContent(
                          new InputContentInfo(uri, desc, null),
                          InputConnection.INPUT_CONTENT_GRANT_READ_URI_PERMISSION,
                          null)) {
                        query = "";
                        typing(true);
                        return;
                      }
                    } catch (RuntimeException ignored) {
                    }
                  }
                  cleanTop();
                  topText(
                      "GIFs unsupported · Share instead",
                      style.accent,
                      5,
                      () -> {
                        try {
                          Intent send =
                              new Intent(Intent.ACTION_SEND)
                                  .setType("image/gif")
                                  .putExtra(Intent.EXTRA_STREAM, uri)
                                  .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                          send.setClipData(new ClipData(desc, new ClipData.Item(uri)));
                          getContext()
                              .startActivity(
                                  Intent.createChooser(send, "Share GIF")
                                      .addFlags(
                                          Intent.FLAG_ACTIVITY_NEW_TASK
                                              | Intent.FLAG_GRANT_READ_URI_PERMISSION));
                          toolbar();
                        } catch (Exception ex) {
                          message("No app can share this GIF.");
                        }
                      });
                  tool(R.drawable.ic_close, "Cancel sharing", this::toolbar);
                });
          } catch (Exception e) {
            main.post(
                () -> {
                  if (attached && epoch == id) {
                    gifPending = false;
                    message("Couldn’t prepare that GIF.");
                  }
                });
          }
        });
  }
}
