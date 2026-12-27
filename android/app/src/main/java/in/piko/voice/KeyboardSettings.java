package in.piko.voice;

import static android.view.ViewGroup.LayoutParams.*;

import android.app.*;
import android.content.*;
import android.graphics.*;
import android.os.*;
import android.provider.Settings;
import android.view.*;
import android.view.inputmethod.*;
import android.widget.*;

public class KeyboardSettings extends Activity {
  static final String OPEN = "in.piko.voice.KEYBOARD";

  static Intent intent(Context c) {
    return new Intent(c, MainActivity.class)
        .setAction(OPEN)
        .addFlags(
            Intent.FLAG_ACTIVITY_NEW_TASK
                | Intent.FLAG_ACTIVITY_CLEAR_TOP
                | Intent.FLAG_ACTIVITY_SINGLE_TOP);
  }

  @Override
  protected void onCreate(Bundle state) {
    super.onCreate(state);
    startActivity(intent(this));
    finish();
  }

  static boolean enabled(Context c) {
    try {
      for (InputMethodInfo i :
          c.getSystemService(InputMethodManager.class).getEnabledInputMethodList())
        if (c.getPackageName().equals(i.getPackageName())
            && PikoKeyboard.class.getName().equals(i.getServiceName())) return true;
    } catch (RuntimeException ignored) {
    }
    return false;
  }

  static boolean chosen(Context c) {
    String s =
        Settings.Secure.getString(c.getContentResolver(), Settings.Secure.DEFAULT_INPUT_METHOD);
    return s != null && s.startsWith(c.getPackageName() + "/");
  }

  static String status(Context c) {
    return chosen(c)
        ? "Active  ·  Customise your keys"
        : enabled(c) ? "Enabled  ·  Select to start typing" : "Type, dictate, send emoji and GIFs";
  }

  static void picker(Context c) {
    c.getSystemService(InputMethodManager.class).showInputMethodPicker();
  }

  static final class Page {
    final MainActivity a;
    final Ui u;
    final Piko app;
    final KeyStyle s;
    final LinearLayout body;

    Page(MainActivity activity, LinearLayout stock) {
      a = activity;
      app = a.app;
      u = a.u;
      body = stock;
      s = new KeyStyle(u);
      LinearLayout header = u.add(body, u.row());
      u.add(header, u.iconButton(R.drawable.ic_back, "Back", u.ink, u.card, a::back), 44, 44);
      u.gap(header, 12);
      TextView title = u.add(header, u.title("Piko Keyboard", 27), 0, WRAP_CONTENT, 1);
      u.fit(title, 19, 27);
      u.gap(body, 18);
      Mini mini = new Mini(u, s);
      u.add(body, mini, MATCH_PARENT, s.numbers ? 184 : 164);
      u.gap(body, 14);
      boolean ready = enabled(a), current = chosen(a);
      if (!current) {
        u.add(
            body,
            u.button(
                ready ? "Choose Piko Keyboard" : "Enable Piko Keyboard",
                u.primary,
                Color.WHITE,
                ready ? this::pick : this::manage));
        u.gap(body, 10);
        u.add(
            body,
            u.centerText(
                ready
                    ? "Choose Piko Keyboard from the Android keyboard picker."
                    : "Turn on Piko in Android settings, then come back to choose it.",
                13,
                u.sub));
      } else {
        u.add(
            body,
            u.button(
                "Try the keyboard",
                u.primary,
                Color.WHITE,
                () -> {
                  a.sheets.open("Try the keyboard");
                  EditText e = u.edit("Type or tap the mic…", 5000);
                  e.setMinLines(2);
                  e.setGravity(Gravity.TOP | Gravity.START);
                  u.add(a.sheets.sheet, e);
                  a.sheets.primary("Done", a.sheets::dismiss);
                  e.requestFocus();
                  e.postDelayed(
                      () ->
                          a.getSystemService(InputMethodManager.class)
                              .showSoftInput(e, InputMethodManager.SHOW_IMPLICIT),
                      250);
                }));
      }
      u.gap(body, 14);
      if (ready) {
        item(
            R.drawable.ic_globe,
            current ? "Switch keyboard" : "Manage keyboards",
            current ? "Choose another keyboard at any time" : "Turn Piko on or off in Android",
            current ? this::pick : this::manage);
      }
      boolean has = app.vault.has(), granted = a.micAllowed();
      item(
          R.drawable.ic_mic,
          "Voice typing",
          !has
              ? "Connect Groq to use the mic"
              : !granted
                  ? "Allow microphone access"
                  : "Ready  ·  "
                      + TextRules.LANGS[app.lang()]
                      + "  ·  "
                      + TextRules.STYLES[app.style()],
          () -> {
            if (!has) a.sheets.key(false, this::permission);
            else if (!granted) permission();
            else a.sheets.select(true);
          });
      item(
          R.drawable.ic_style,
          "Voice writing style",
          TextRules.STYLES[app.style()],
          () -> a.sheets.select(false));
      item(
          R.drawable.ic_audio,
          "Floating mic",
          FloatService.running()
              ? "On  ·  Works alongside the keyboard"
              : "Off  ·  Optional, even with another keyboard",
          a.sheets::floating);
      section("Look and layout");
      options("Keyboard theme", "kbLook", KeyStyle.THEMES, s.mode);
      LinearLayout panel = u.add(body, u.col());
      panel.setBackground(u.round(u.card, 20));
      u.pad(panel, 10, 13);
      TextView hue =
          u.add(
              panel,
              u.txt(
                  "Accent  ·  " + (s.palette == 0 ? "Match Piko" : Ui.PALETTES[s.palette - 1]),
                  14,
                  u.ink));
      u.pad(hue, 5, 0, 5, 5);
      for (int r = 0; r < 2; r++) {
        LinearLayout row = u.add(panel, u.row());
        for (int k = 0; k < 5; k++) {
          int i = 5 * r + k;
          if (i > 8) {
            u.add(row, new Space(a), 0, 45, 1);
            continue;
          }
          FrameLayout cell = u.add(row, new FrameLayout(a), 0, 46, 1);
          int col = i == 0 ? u.primary : Ui.COLORS[i - 1];
          View dot = u.put(cell, new View(a), 32, 32, Gravity.CENTER, 0, 0);
          dot.setBackground(u.round(col, 17));
          if (i == 0)
            u.put(cell, u.icon(R.drawable.ic_palette, Color.WHITE), 18, 18, Gravity.CENTER, 0, 0);
          if (s.palette == i) {
            View mark = u.put(cell, new View(a), 40, 40, Gravity.CENTER, 0, 0);
            android.graphics.drawable.GradientDrawable ring = u.round(0, 22);
            ring.setStroke(u.d(1.6f), u.accent);
            mark.setBackground(ring);
            if (i > 0)
              u.put(cell, u.icon(R.drawable.ic_check, Color.WHITE), 19, 19, Gravity.CENTER, 0, 0);
          }
          cell.setContentDescription(i == 0 ? "Use Piko accent" : Ui.PALETTES[i - 1]);
          cell.setSelected(i == s.palette);
          u.press(cell, 0, 21, () -> set("kbHue", i));
        }
      }
      u.gap(body, 10);
      options("Key height", "kbHeight", KeyStyle.HEIGHTS, s.height);
      options("One-handed layout", "kbSide", KeyStyle.SIDES, s.side);
      toggle("kbNumbers", R.drawable.ic_keyboard, "Number row", s.numbers);
      toggle("kbKeys", R.drawable.ic_tools, "Key backgrounds", s.borders);
      toggle("kbHindi", R.drawable.ic_language, "Hindi layout", s.hindi);
      section("Typing");
      toggle("kbSuggest", R.drawable.ic_words, "Word suggestions", s.suggest);
      toggle("kbCorrect", R.drawable.ic_magic, "Fix common typos on space", s.correct);
      toggle("kbCaps", R.drawable.ic_text, "Auto-capitalise", s.caps);
      toggle("kbPeriod", R.drawable.ic_cursor, "Double space for a full stop", s.period);
      toggle("kbPreview", R.drawable.ic_search, "Key pop-ups", s.previews);
      toggle(
          "kbMotion",
          R.drawable.ic_style,
          "Key animations",
          app.prefs.getBoolean("kbMotion", true));
      toggle("kbHaptics", R.drawable.ic_haptic, "Haptic feedback", s.touch);
      toggle("kbSound", R.drawable.ic_sound, "Key sounds", s.sound);
      section("Clipboard");
      item(
          R.drawable.ic_screen,
          "Recent screenshots",
          Screenshots.status(a),
          () -> Screenshots.manage(a));
      section("GIFs");
      item(
          R.drawable.ic_gif,
          "My GIFs",
          ReactionProvider.files(a).size() + " saved  ·  Add or remove animations",
          this::manageGifs);
      toggle(
          "kbAnimateGIF",
          R.drawable.ic_audio,
          "Animate GIF previews",
          app.prefs.getBoolean("kbAnimateGIF", true));
      u.gap(body, 6);
      u.add(
          body,
          u.txt(
              "Slide on space to move the cursor. Hold it to switch keyboards. Hold a letter for"
                  + " more characters, or double-tap Shift for caps lock.",
              14,
              u.sub));
      u.gap(body, 14);
      u.add(
          body,
          u.txt(
              "Typing and suggestions stay on this device. Dictation uses Groq. Voice, GIFs and"
                  + " suggestions are off in password fields.",
              14,
              u.sub));
      u.gap(body, 16);
      item(
          R.drawable.ic_book,
          "Keyboard credits",
          null,
          () -> {
            a.sheets.open("Keyboard credits");
            a.sheets.para(
                "Emoji labels from Unicode Emoji 15.1. Your Android system draws each emoji.");
            a.sheets.link(
                "Unicode license",
                () -> {
                  try (java.io.InputStream in = a.getAssets().open("Unicode-LICENSE.txt");
                      java.util.Scanner reader = new java.util.Scanner(in, "UTF-8")) {
                    a.sheets.open("Unicode license");
                    a.sheets.para(reader.useDelimiter("\\A").next());
                  } catch (Exception ignored) {
                  }
                });
            a.sheets.para("Animated Noto Emoji © Google. Resized and re-encoded under CC BY 4.0.");
            a.sheets.link(
                "Animated Noto Emoji ↗",
                () -> link("https://googlefonts.github.io/noto-emoji-files/"));
            a.sheets.link(
                "Creative Commons BY 4.0 ↗",
                () -> link("https://creativecommons.org/licenses/by/4.0/"));
            a.sheets.para(
                "English suggestions use a filtered selection from David47k’s Top English"
                    + " Wordlists, based on Google Books Ngrams, with additional English and"
                    + " Hinglish words.");
            a.sheets.link(
                "Top English Wordlists ↗",
                () -> link("https://github.com/david47k/top-english-wordlists"));
            a.sheets.link(
                "Creative Commons BY 3.0 ↗",
                () -> link("https://creativecommons.org/licenses/by/3.0/"));
          });
      item(
          R.drawable.ic_update,
          "Reset keyboard settings",
          null,
          () ->
              a.sheets.confirm(
                  "Reset keyboard?",
                  "Restore default colours, layout and typing options. Your saved GIFs and words"
                      + " will stay.",
                  "Reset",
                  () -> {
                    SharedPreferences.Editor ed = app.prefs.edit();
                    for (String key : app.prefs.getAll().keySet())
                      if (key.startsWith("kb")) ed.remove(key);
                    ed.apply();
                    refresh();
                  }));
    }

    void link(String url) {
      a.sheets.outside(new Intent(Intent.ACTION_VIEW, android.net.Uri.parse(url)), false);
    }

    void pick() {
      picker(a);
      a.handler.postDelayed(
          () -> {
            if (a.active && a.page == MainActivity.KEYBOARD) refresh();
          },
          850);
    }

    void manage() {
      try {
        a.startActivity(new Intent(Settings.ACTION_INPUT_METHOD_SETTINGS));
      } catch (Exception e) {
        a.notice("Open Android settings → On-screen keyboard.");
      }
    }

    void permission() {
      if (!a.micAllowed())
        a.requestPermissions(
            new String[] {android.Manifest.permission.RECORD_AUDIO}, MainActivity.KEY_MIC);
      else refresh();
    }

    void refresh() {
      if (a.page == MainActivity.KEYBOARD && !a.isFinishing()) a.showPage(a.page, false);
    }

    void set(String k, int v) {
      app.prefs.edit().putInt(k, v).apply();
      refresh();
    }

    void section(String title) {
      u.gap(body, 13);
      u.add(body, u.title(title, 19));
      u.gap(body, 13);
    }

    void item(int icon, String title, String desc, Runnable click) {
      u.add(body, u.choice(icon, title, desc, click));
      u.gap(body, 8);
    }

    void options(String label, String pref, String[] names, int choice) {
      LinearLayout panel = u.add(body, u.col());
      panel.setBackground(u.round(u.card, 19));
      u.pad(panel, 12, 12);
      TextView head = u.add(panel, u.txt(label, 14, u.ink));
      u.pad(head, 4, 0, 4, 9);
      LinearLayout row = u.add(panel, u.row());
      for (int k = 0; k < names.length; k++) {
        int index = k;
        TextView t =
            u.add(row, u.centerText(names[k], 13, k == choice ? u.accent : u.sub), 0, 41, 1);
        u.fit(t, 10, 13);
        u.press(t, k == choice ? u.soft : 0, 15, () -> set(pref, index));
        t.setSelected(k == choice);
      }
      u.gap(body, 10);
    }

    void toggle(String key, int icon, String label, boolean value) {
      LinearLayout row = u.item(icon, label, null);
      Ui.Switch sw = u.add(row, new Ui.Switch(u, value), 47, 28);
      row.setContentDescription(label + (value ? ", on" : ", off"));
      u.press(
          row,
          u.card,
          18,
          () -> {
            boolean enabled = !app.prefs.getBoolean(key, value);
            app.prefs.edit().putBoolean(key, enabled).apply();
            sw.value(enabled);
            row.setContentDescription(label + (enabled ? ", on" : ", off"));
            if (key.equals("kbKeys") || key.equals("kbNumbers")) refresh();
          });
      u.add(body, row);
      u.gap(body, 8);
    }

    void manageGifs() {
      a.sheets.open("My GIFs");
      a.sheets.para(
          "Add an animated GIF up to 8 MB. Piko keeps a local copy. Tap a saved GIF below to remove"
              + " it.");
      a.sheets.primary(
          "Add a GIF",
          () ->
              a.sheets.close(
                  () -> {
                    try {
                      a.startActivityForResult(
                          new Intent(Intent.ACTION_OPEN_DOCUMENT)
                              .addCategory(Intent.CATEGORY_OPENABLE)
                              .setType("image/gif"),
                          MainActivity.PICK_GIF);
                    } catch (Exception e) {
                      a.notice("No file picker is available.");
                    }
                  }));
      for (java.io.File f : ReactionProvider.files(a)) {
        LinearLayout row = u.row();
        u.pad(row, 10, 5);
        ImageView im = u.add(row, new ImageView(a), 56, 56);
        im.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
        ReactionProvider.thumbnail(im, f);
        u.gap(row, 14);
        u.add(row, u.txt(ReactionProvider.label(f), 15, u.ink), 0, WRAP_CONTENT, 1);
        u.add(row, u.icon(R.drawable.ic_trash, u.warning), 22, 22);
        u.press(
            row,
            u.card,
            18,
            () ->
                a.sheets.confirm(
                    "Remove GIF?",
                    "Remove this copy from Piko. Your original file stays where it is.",
                    "Remove",
                    () -> {
                      ReactionProvider.remove(a, f);
                      refresh();
                    }));
        u.add(a.sheets.sheet, row);
        u.gap(a.sheets.sheet, 5);
      }
    }
  }

  static final class Mini extends View {
    final Ui u;
    final KeyStyle s;
    final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);

    Mini(Ui u, KeyStyle s) {
      super(u.ctx);
      this.u = u;
      this.s = s;
      p.setTypeface(Piko.app.font);
      p.setTextAlign(Paint.Align.CENTER);
      setContentDescription("Keyboard preview");
    }

    protected void onDraw(Canvas c) {
      float w = getWidth(), h = getHeight(), d = u.density;
      p.setColor(s.surface);
      c.drawRoundRect(0, 0, w, h, 23 * d, 23 * d, p);
      float size = s.side == 1 ? w : w * .81f, left = s.side == 2 ? w - size : 0;
      float gap = 2 * d, k = (size - 24 * d) / 10f, top = d * 13;
      String[] rows =
          s.numbers
              ? new String[] {"1234567890", "QWERTYUIOP", "ASDFGHJKL", "ZXCVBNM"}
              : new String[] {"QWERTYUIOP", "ASDFGHJKL", "ZXCVBNM"};
      float step = (h - 23 * d) / (rows.length + 1);
      p.setTextSize(11 * d);
      for (String row : rows) {
        float x = left + (size - k * row.length()) / 2;
        for (int i = 0; i < row.length(); i++) {
          p.setColor(s.key);
          if (s.borders)
            c.drawRoundRect(x + gap, top, k + x - gap, top + step - 2 * gap, 6 * d, 6 * d, p);
          p.setColor(s.ink);
          c.drawText(row.substring(i, i + 1), x + k / 2, top + step / 2 + 2 * d, p);
          x += k;
        }
        top += step;
      }
      float start = left + (size - 10 * k) / 2;
      p.setColor(s.aux);
      c.drawRoundRect(start, top, start + k * 2, top + step - 2 * gap, 11 * d, 11 * d, p);
      p.setColor(s.key);
      c.drawRoundRect(
          start + k * 2 + 3 * d, top, start + k * 8 - 3 * d, top + step - 2 * gap, 9 * d, 9 * d, p);
      p.setColor(s.action);
      c.drawRoundRect(start + k * 8, top, start + k * 10, top + step - 2 * gap, 11 * d, 11 * d, p);
      p.setColor(s.accent);
      c.drawText("?123", start + k, top + step / 2 + 2 * d, p);
      p.setColor(s.dim);
      c.drawText("English", start + k * 5, top + step / 2 + 2 * d, p);
      p.setColor(Color.WHITE);
      c.drawText("↵", start + k * 9, top + step / 2 + 2 * d, p);
    }
  }
}
