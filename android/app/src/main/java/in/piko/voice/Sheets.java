package in.piko.voice;

import static android.view.ViewGroup.LayoutParams.*;
import static in.piko.voice.Ui.*;

import android.app.*;
import android.content.*;
import android.graphics.*;
import android.graphics.drawable.*;
import android.net.Uri;
import android.os.*;
import android.provider.Settings;
import android.text.*;
import android.view.*;
import android.view.inputmethod.*;
import android.widget.*;
import java.util.*;

final class Sheets {
  final MainActivity a;
  final Ui u;
  final Piko app;
  Dialog dialog;
  LinearLayout sheet;

  Sheets(MainActivity a) {
    this.a = a;
    u = a.u;
    app = a.app;
  }

  void dismiss() {
    Dialog old = dialog;
    dialog = null;
    if (old != null && old.isShowing()) old.dismiss();
  }

  void close(Runnable r) {
    dismiss();
    if (r != null) r.run();
  }

  void open(String title) {
    dismiss();
    Dialog d =
        new Dialog(
            a,
            u.dark
                ? android.R.style.Theme_Material_Dialog_NoActionBar
                : android.R.style.Theme_Material_Light_Dialog_NoActionBar);
    dialog = d;
    Window w = d.getWindow();
    w.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
    w.setGravity(Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
    w.getDecorView().setPadding(0, 0, 0, 0);
    w.setDimAmount(.36f);
    w.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
    w.setNavigationBarColor(u.card);
    d.setCanceledOnTouchOutside(true);
    ScrollView scroll = new ScrollView(a);
    scroll.setVerticalScrollBarEnabled(false);
    GradientDrawable skin = u.round(u.card, 0);
    float c = u.d(30);
    skin.setCornerRadii(new float[] {c, c, c, c, 0, 0, 0, 0});
    scroll.setBackground(skin);
    sheet = u.col();
    scroll.addView(sheet);
    u.pad(sheet, 22, 10, 22, Math.max(23, a.bottom + 12));
    LinearLayout grip = u.center();
    View handle = new View(a);
    handle.setBackground(u.round(u.dark ? 0xff454545 : 0xffdce0eb, 6));
    u.add(grip, handle, 40, 4);
    u.add(sheet, grip);
    u.gap(sheet, 9);
    LinearLayout header = u.row();
    u.add(header, u.title(title, 23), 0, WRAP_CONTENT, 1);
    u.add(header, u.iconButton(R.drawable.ic_close, "Close", u.sub, u.tile, this::dismiss), 43, 43);
    u.add(sheet, header);
    u.gap(sheet, 13);
    d.setContentView(scroll);
    d.setOnDismissListener(
        which -> {
          if (dialog == d) dialog = null;
        });
    d.show();
    int width = Math.min(a.getResources().getDisplayMetrics().widthPixels, u.d(538));
    w.setLayout(width, WRAP_CONTENT);
    if (Build.VERSION.SDK_INT >= 30)
      w.getInsetsController()
          .setSystemBarsAppearance(
              u.dark ? 0 : WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS,
              WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS);
    scroll.setTranslationY(u.d(72));
    scroll.setAlpha(.25f);
    scroll.animate().alpha(1).translationY(0).setInterpolator(EASE).setDuration(280).start();
  }

  void para(String s) {
    TextView t = u.txt(s, 15, u.sub);
    t.setLineSpacing(u.d(3), 1.1f);
    u.add(sheet, t);
    u.gap(sheet, 15);
  }

  void primary(String label, Runnable click) {
    u.gap(sheet, 7);
    u.add(sheet, u.button(label, u.primary, WHITE, click));
  }

  void link(String label, Runnable click) {
    u.gap(sheet, 5);
    u.add(sheet, u.button(label, 0, u.accent, click));
  }

  void remove(String label, Runnable click) {
    u.gap(sheet, 5);
    u.add(sheet, u.button(label, 0, u.warning, click));
  }

  void outside(Intent intent, boolean backToSetup) {
    try {
      if (backToSetup) {
        a.setupOnReturn = true;
        dismiss();
      }
      a.startActivity(intent);
    } catch (Exception e) {
      a.setupOnReturn = false;
      a.notice("Open Android Settings to continue.");
    }
  }

  void select(boolean lang) {
    open(lang ? "Language" : "Writing style");
    String[] labels = lang ? TextRules.LANGS : TextRules.STYLES;
    String[] hints =
        lang
            ? new String[] {
              "Recognize the language as you speak",
              "English spelling and punctuation",
              "हिन्दी में लिखें",
              "Hindi and English in Latin letters"
            }
            : new String[] {
              "Rewrite rough speech, fix grammar and keep your final choice",
              "Relaxed, everyday messages",
              "Polished, professional sentences",
              "Organize thoughts into bullet points",
              "Stay close to the original words"
            };
    int[] icons =
        lang
            ? new int[] {
              R.drawable.ic_language, R.drawable.ic_text, R.drawable.ic_words, R.drawable.ic_chat
            }
            : new int[] {
              R.drawable.ic_magic,
              R.drawable.ic_chat,
              R.drawable.ic_mail,
              R.drawable.ic_lists,
              R.drawable.ic_mic
            };
    for (int i = 0; i < labels.length; i++) {
      int idx = i;
      boolean checked = (lang ? app.lang() : app.style()) == i;
      LinearLayout row = u.item(icons[i], labels[i], hints[i]);
      if (checked) u.add(row, u.icon(R.drawable.ic_check, u.accent), 22, 22);
      row.setSelected(checked);
      u.press(
          row,
          checked ? u.soft : 0,
          21,
          () -> {
            app.prefs.edit().putInt(lang ? "lang" : "style", idx).apply();
            close(() -> a.showPage(a.page, false));
          });
      u.add(sheet, row);
      u.gap(sheet, 3);
    }
  }

  void key(boolean settings, Runnable next) {
    key(settings, next, false);
  }

  void key(boolean settings, Runnable next, boolean startRecording) {
    boolean exists = app.vault.has();
    open(exists ? "Groq key" : "Connect to Groq");
    dialog.getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
    para(
        "Piko sends your recording, transcript and dictionary spellings to Groq to turn speech into"
            + " text. Your key stays encrypted on this phone.");
    if (exists) para("A key is saved. Enter another one only if you want to replace it.");
    EditText key = u.edit(exists ? "New Groq API key" : "Paste your Groq API key", 240);
    key.setSingleLine(true);
    key.setInputType(
        InputType.TYPE_CLASS_TEXT
            | InputType.TYPE_TEXT_VARIATION_PASSWORD
            | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
    key.setTypeface(app.font);
    key.setImeOptions(EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING | EditorInfo.IME_ACTION_DONE);
    key.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS);
    u.add(sheet, key);
    TextView err = u.txt("", 14, u.warning);
    err.setVisibility(View.GONE);
    u.add(sheet, err);
    u.gap(sheet, 7);
    Dialog current = dialog;
    Runnable save =
        () -> {
          String value = key.getText().toString().trim();
          if (!value.matches("gsk_[A-Za-z0-9_-]{20,230}")) {
            err.setText(R.string.key_bad);
            err.setVisibility(View.VISIBLE);
            return;
          }
          if (!key.isEnabled()) return;
          key.setEnabled(false);
          err.setTextColor(u.sub);
          err.setText(R.string.key_saving);
          err.setVisibility(View.VISIBLE);
          app.session.worker.execute(
              () -> {
                try {
                  app.vault.put(value);
                  a.runOnUiThread(
                      () -> {
                        if (a.isDestroyed() || current != dialog) return;
                        key.getText().clear();
                        dismiss();
                        a.showPage(a.page, false);
                        if (next != null && a.active) next.run();
                        else a.notice("Groq key saved");
                      });
                } catch (Exception e) {
                  a.runOnUiThread(
                      () -> {
                        key.setEnabled(true);
                        err.setTextColor(u.warning);
                        err.setText(R.string.key_failed);
                      });
                }
              });
        };
    primary(
        exists
            ? "Replace key"
            : settings
                ? "Save key"
                : startRecording ? "Save and start dictation" : "Save and continue",
        save);
    key.setOnEditorActionListener(
        (v, id, event) -> {
          if (id == EditorInfo.IME_ACTION_DONE) save.run();
          return true;
        });
    link(
        "Get a key from Groq ↗",
        () ->
            outside(
                new Intent(Intent.ACTION_VIEW, Uri.parse("https://console.groq.com/keys")), false));
    if (exists)
      remove(
          "Remove saved key",
          () ->
              confirm(
                  "Remove key?",
                  "Dictation will be unavailable until you add a key.",
                  "Remove key",
                  () -> {
                    a.stopService(new Intent(a, FloatService.class));
                    app.session.reset();
                    app.vault.forget();
                    a.showPage(a.page, false);
                  }));
  }

  void permissions() {
    open("Microphone access");
    para("Piko records only when you tap its mic. Allow microphone access to start dictating.");
    primary(
        "Open app settings",
        () ->
            outside(
                new Intent(
                    Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.parse("package:" + a.getPackageName())),
                false));
    link("Maybe later", this::dismiss);
  }

  void floating() {
    open("Floating mic");
    boolean running = FloatService.running();
    if (running) {
      para(
          app.auto()
              ? "Piko appears beside the active text field. Tap the mic to speak, then tap the"
                  + " check mark to insert your words."
              : "Tap the mic, speak, then tap the check mark. Paste the copied text in the app of"
                  + " your choice.");
      para("Drag the bubble to reposition it. It hides while Piko is open and on the lock screen.");
      primary(
          "Turn off floating mic",
          () -> {
            a.stopService(new Intent(a, FloatService.class));
            dismiss();
            a.handler.postDelayed(() -> a.showPage(a.page, false), 280);
          });
      link("Change typing mode", this::mode);
      return;
    }
    modes();
  }

  void mode() {
    open("Typing mode");
    modes();
  }

  void modes() {
    boolean access = TypingService.instance != null;
    boolean draw = Settings.canDrawOverlays(a);
    para(
        "Use your existing keyboard. Drag Piko anywhere and tap to dictate for up to three"
            + " minutes.");
    LinearLayout r =
        u.choice(
            R.drawable.ic_cursor,
            "Insert at cursor",
            access ? "Accessibility enabled" : "Requires Android Accessibility",
            () -> configure(true));
    u.press(r, u.soft, 21, () -> configure(true));
    u.add(sheet, r);
    u.gap(sheet, 7);
    LinearLayout copy =
        u.choice(
            R.drawable.ic_copy,
            "Copy and paste",
            draw ? "Overlay permission enabled" : "Requires display over other apps",
            () -> configure(false));
    u.press(copy, u.tile, 21, () -> configure(false));
    u.add(sheet, copy);
    u.gap(sheet, 14);
    para(
        "Android keeps a mic notification while the bubble is on. You can turn it off there or in"
            + " Piko.");
  }

  void configure(boolean insert) {
    if (insert && TypingService.instance == null) {
      open("Insert at cursor");
      para(
          "With Accessibility, Piko can see the selected text field and insert your dictation when"
              + " you tap Done. It checks the field locally and skips detected passwords. Existing"
              + " field text is never sent to Groq.");
      para(
          "In Android Accessibility, choose Piko voice typing and turn it on. If your phone"
              + " restricts this permission, copy and paste mode is available.");
      primary(
          "Agree and open Accessibility",
          () -> outside(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS), true));
      link("Use copy and paste instead", () -> configure(false));
      return;
    }
    if (!insert && !Settings.canDrawOverlays(a)) {
      open("Copy and paste");
      para(
          "Allow Piko to display a small microphone over other apps. Your finished text is copied"
              + " to the clipboard for you to paste.");
      primary(
          "Allow floating mic",
          () ->
              outside(
                  new Intent(
                      Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                      Uri.parse("package:" + a.getPackageName())),
                  true));
      link("Go back", this::floating);
      return;
    }
    Runnable start =
        () -> {
          app.prefs.edit().putBoolean("insert", insert).apply();
          if (FloatService.running()) a.stopService(new Intent(a, FloatService.class));
          dismiss();
          a.handler.postDelayed(
              () -> {
                if (a.active) a.requestMic(true);
              },
              190);
        };
    if (!app.vault.has()) key(false, start);
    else start.run();
  }

  void word(String previous) {
    LinkedHashMap<String, String> words = app.dictionary();
    if (previous == null && words.size() >= 48) {
      a.notice("The dictionary holds 48 spellings. Remove one to add another.");
      return;
    }
    open(previous == null ? "Add a word" : "Edit spelling");
    para(
        "Teach Piko how to write a name or phrase. Groq receives these spellings with your"
            + " dictation.");
    u.add(sheet, u.txt("Write it as", 14, u.sub));
    u.gap(sheet, 7);
    EditText exact = u.edit("RaiTube", 65);
    exact.setSingleLine(true);
    u.add(sheet, exact);
    u.gap(sheet, 14);
    u.add(sheet, u.txt("What you say (optional)", 14, u.sub));
    u.gap(sheet, 7);
    EditText voice = u.edit("ray tube", 65);
    voice.setSingleLine(true);
    u.add(sheet, voice);
    u.gap(sheet, 14);
    if (previous != null) {
      exact.setText(words.get(previous));
      if (!previous.equals(words.get(previous))) voice.setText(previous);
    }
    primary(
        "Save spelling",
        () -> {
          String value = exact.getText().toString().trim(),
              spoken = voice.getText().toString().trim();
          if (value.isEmpty()) {
            exact.setError("Add a spelling");
            return;
          }
          if (spoken.isEmpty()) spoken = value;
          for (String k : words.keySet())
            if (!k.equals(previous) && spoken.equalsIgnoreCase(k)) {
              voice.setError("This phrase already has a spelling");
              return;
            }
          if (previous != null) words.remove(previous);
          words.put(spoken, value);
          app.writeWords(words);
          close(() -> a.showPage(2, false));
        });
    if (previous != null)
      remove(
          "Delete spelling",
          () -> {
            words.remove(previous);
            app.writeWords(words);
            close(() -> a.showPage(2, false));
          });
  }

  // Only arbitrate scrolling with the sheet. The editor itself still handles all taps.
  @android.annotation.SuppressLint("ClickableViewAccessibility")
  void entry(Piko.Entry e, String note) {
    boolean stored = false;
    for (Piko.Entry x : app.entries()) if (x.id == e.id) stored = true;
    final boolean saved = stored;
    open("Your dictation");
    if (!note.isEmpty()) para(note);
    EditText field = u.edit("", 18000);
    field.setInputType(
        InputType.TYPE_CLASS_TEXT
            | InputType.TYPE_TEXT_FLAG_MULTI_LINE
            | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
    field.setTypeface(app.font);
    field.setText(e.text);
    field.setMinLines(3);
    field.setMaxLines(9);
    field.setGravity(Gravity.TOP);
    field.setVerticalScrollBarEnabled(true);
    field.setFocusableInTouchMode(true);
    field.setOnTouchListener(
        (v, event) -> {
          if (v.canScrollVertically(1) || v.canScrollVertically(-1))
            v.getParent().requestDisallowInterceptTouchEvent(true);
          return false;
        });
    u.add(sheet, field);
    u.gap(sheet, 11);
    if (!e.raw.equals(e.text)) {
      boolean[] raw = {false};
      String[] edited = {e.text};
      TextView compare = u.txt("Show original speech", 14, u.accent);
      u.pad(compare, 6, 10);
      u.press(
          compare,
          0,
          18,
          () -> {
            if (!raw[0]) edited[0] = field.getText().toString();
            raw[0] = !raw[0];
            field.setText(raw[0] ? e.raw : edited[0]);
            compare.setText(raw[0] ? "Show cleaned text" : "Show original speech");
          });
      u.add(sheet, compare);
      u.gap(sheet, 5);
    }
    LinearLayout actions = u.row();
    u.add(
        actions,
        u.button(
            "Copy text",
            u.primary,
            WHITE,
            () -> {
              a.copy(field.getText().toString());
              dismiss();
            }),
        0,
        53,
        1);
    u.gap(actions, 10);
    u.add(
        actions,
        u.iconButton(
            R.drawable.ic_share,
            "Share text",
            u.ink,
            u.tile,
            () -> {
              Intent send =
                  new Intent(Intent.ACTION_SEND)
                      .setType("text/plain")
                      .putExtra(Intent.EXTRA_TEXT, field.getText().toString());
              outside(Intent.createChooser(send, "Share dictation"), false);
            }),
        51,
        51);
    if (saved) {
      u.gap(actions, 10);
      u.add(
          actions,
          u.iconButton(
              R.drawable.ic_trash,
              "Delete dictation",
              u.warning,
              u.tile,
              () ->
                  confirm(
                      "Delete dictation?",
                      "This entry will be removed from this phone.",
                      "Delete",
                      () -> {
                        app.change(e, true);
                        a.showPage(a.page, false);
                      })),
          51,
          51);
    }
    u.add(sheet, actions);
    if (saved)
      link(
          "Save edits",
          () -> {
            String s = field.getText().toString().trim();
            if (s.isEmpty()) {
              field.setError("Add some text");
              return;
            }
            e.text = s;
            app.change(e, false);
            close(() -> a.showPage(a.page, false));
          });
  }

  void confirm(String title, String explanation, String action, Runnable r) {
    open(title);
    para(explanation);
    primary(action, () -> close(r));
    link("Cancel", this::dismiss);
  }

  void clearHistory() {
    confirm(
        "Clear history?",
        "This permanently removes saved dictations from Piko on this phone.",
        "Clear history",
        () -> {
          app.prefs.edit().remove("history").apply();
          a.showPage(a.page, false);
        });
  }

  void discard() {
    confirm(
        "Discard dictation?",
        "The current recording and any pending result will be discarded.",
        "Discard",
        app.session::reset);
  }

  void failed() {
    Session s = app.session;
    open("Dictation paused");
    para(s.notice);
    if (s.canRetry) {
      para("You can retry this recording for two minutes.");
      primary("Retry", () -> close(s::retry));
      link("Discard", () -> close(s::reset));
    } else if (s.notice.contains("key"))
      primary(
          "Check Groq key",
          () -> {
            s.reset();
            key(true, null);
          });
    else primary("Got it", () -> close(s::reset));
    dialog.setOnDismissListener(
        d -> {
          if (dialog == d) dialog = null;
          if (s.state == Session.State.ERROR) s.reset();
        });
  }

  void privacy() {
    open("Privacy & permissions");
    para(
        "Piko Keyboard works without Accessibility. Typing suggestions and GIFs stay local. The"
            + " keyboard only reads the clipboard when you choose Paste. Password fields disable"
            + " voice and suggestions. Dictating sends your audio and dictionary to Groq.");
    para(
        "Automatic update checks contact GitHub every five minutes while Piko is open. You can turn"
            + " them off in Settings. Your recordings, dictionary and key stay out of these"
            + " requests.");
    para(
        "Groq processes the recording, transcript and dictionary over the internet. Your Groq API"
            + " quota applies. Piko has no account system, analytics or advertising.");
    para(
        "Piko clears temporary audio after transcription or cancellation. A failed upload can be"
            + " retried for two minutes. Saved text history and your dictionary stay in private app"
            + " storage. The key is encrypted with Android Keystore.");
    para(
        "Auto-insert uses Accessibility to check the focused field and insert text. In copy mode,"
            + " or if insertion fails, the dictation goes to the system clipboard. You control when"
            + " to share or send it.");
    link(
        "Android app permissions",
        () ->
            outside(
                new Intent(
                    Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.parse("package:" + a.getPackageName())),
                false));
    link(
        "Groq data controls ↗",
        () ->
            outside(
                new Intent(
                    Intent.ACTION_VIEW, Uri.parse("https://console.groq.com/docs/your-data")),
                false));
  }

  void help() {
    open("Using Piko");
    para(
        "For a full keyboard, open Piko Keyboard on Home. Enable it and choose it in Android. Hold"
            + " the spacebar to switch keyboards. The floating mic works independently.");
    para("1. Set your language and style under the mic. Pick Hinglish for Hindi in Latin letters.");
    para(
        "2. Tap to speak. Correct yourself out loud and tap Done. You can compare, edit, copy or"
            + " share the result.");
    para(
        "3. Turn on Floating mic to use Piko elsewhere. Tap a text box, then the wave button. Tap ✓"
            + " to finish or × to discard. Drag the bubble to move it.");
    para(
        "For names, add the correct spelling in Dictionary. If Piko hears “Shiv on” when you say"
            + " “Siobhan”, add “Shiv on” as the spoken alias.");
    para(
        "Type set in Plus Jakarta Sans. Adapted Hugeicons Free icons © 2025 Hugeicons, MIT"
            + " license.");
    link(
        "Icon license",
        () -> {
          try (java.io.InputStream in = a.getAssets().open("Hugeicons-LICENSE.txt");
              Scanner s = new Scanner(in, "UTF-8")) {
            open("Hugeicons");
            para(s.useDelimiter("\\A").next());
          } catch (Exception ignored) {
          }
        });
  }
}
