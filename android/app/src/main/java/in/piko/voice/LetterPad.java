package in.piko.voice;

import static android.view.ViewGroup.LayoutParams.*;

import android.graphics.*;
import android.graphics.drawable.*;
import android.media.AudioManager;
import android.os.*;
import android.view.*;
import android.widget.*;
import java.util.*;

final class LetterPad extends LinearLayout {
  static final int CHAR = 0,
      SHIFT = 1,
      DEL = 2,
      SPACE = 3,
      ENTER = 4,
      SYMS = 5,
      SWAP = 6,
      LANG = 7,
      EMOJI = 8,
      EXTRA = 9;
  final PikoBoard board;
  final KeyEditor e;
  final KeyStyle style;
  final Ui u;
  final ArrayList<Key> keys = new ArrayList<>();
  int layer, renderedShift = -1;
  long shiftAt;

  LetterPad(PikoBoard b) {
    super(b.getContext());
    board = b;
    e = b.editor;
    style = b.style;
    u = b.u;
    setOrientation(VERTICAL);
    setPadding(u.d(3), 0, u.d(3), 0);
    build();
  }

  void cancel() {
    for (Key k : keys) k.release();
  }

  void refresh() {
    if (renderedShift == e.shift) return;
    renderedShift = e.shift;
    for (Key k : keys) k.update();
  }

  LinearLayout row(float weight) {
    LinearLayout r = u.row();
    r.setMotionEventSplittingEnabled(true);
    u.add(this, r, MATCH_PARENT, 0, weight);
    return r;
  }

  void spacer(LinearLayout line, float size) {
    u.add(line, new Space(getContext()), 0, MATCH_PARENT, size);
  }

  Key key(LinearLayout line, String text, int key, int icon, float width) {
    Key k = new Key(text, key, icon);
    u.add(line, k, 0, MATCH_PARENT, width);
    keys.add(k);
    return k;
  }

  Key letter(LinearLayout line, String text) {
    return key(line, text, CHAR, 0, 1);
  }

  void line(LinearLayout row, String chars) {
    chars.codePoints().forEach(cp -> letter(row, new String(Character.toChars(cp))));
  }

  boolean searching() {
    return board.searchFor != 0;
  }

  boolean hi() {
    return board.showHindi && !searching();
  }

  boolean qwerty() {
    return layer == 0 && !hi();
  }

  void build() {
    cancel();
    removeAllViews();
    keys.clear();
    boolean numberRow =
        style.numbers
            && getResources().getConfiguration().orientation
                != android.content.res.Configuration.ORIENTATION_LANDSCAPE;
    if (e.numeric && !searching()) {
      numberPad();
      return;
    }
    if (numberRow && !hi() && layer == 0) line(row(.78f), "1234567890");
    if (layer > 0) {
      line(row(1), layer == 1 ? "1234567890" : "~`|•√π÷×{}");
      line(row(1), layer == 1 ? "@#$₹&-+()!" : "£€¥¢°^=<>%");
      LinearLayout symbols = row(1);
      key(symbols, layer == 1 ? "=\\<" : "123", SWAP, 0, 1.6f);
      line(symbols, layer == 1 ? "*\"':;/?" : "_\\[]©®™");
      key(symbols, "Delete", DEL, R.drawable.ic_delete, 1.6f);
    } else if (hi()) {
      line(row(1), e.shift == 0 ? "ािीुूेैोौंः" : "अआइईउऊएऐओऔऋ");
      line(row(1), e.shift == 0 ? "कखगघचछजझटठ" : "ङञणषशसहँः॥");
      if (e.shift == 0) line(row(1), "डढतथदधनपफबभ");
      else {
        LinearLayout variants = row(1);
        for (String item :
            new String[] {"क्ष", "त्र", "ज्ञ", "श्र", "ड़", "ढ़", "फ़", "ज़", "ख़", "क़"})
          letter(variants, item);
      }
      LinearLayout last = row(1);
      key(last, "Vowels", SHIFT, R.drawable.ic_shift, 1.32f);
      line(last, e.shift == 0 ? "मयरलवशसह्" : "ऋृँॉ़षळॐ्");
      key(last, "Delete", DEL, R.drawable.ic_delete, 1.32f);
    } else {
      LinearLayout q = row(1);
      String letters = "qwertyuiop";
      for (int i = 0; i < 10; i++) {
        Key k = letter(q, letters.substring(i, i + 1));
        if (!numberRow) {
          k.hint = "1234567890".substring(i, i + 1);
          k.update();
        }
      }
      LinearLayout a = row(1);
      spacer(a, .5f);
      line(a, "asdfghjkl");
      spacer(a, .5f);
      LinearLayout z = row(1);
      key(z, "Shift", SHIFT, R.drawable.ic_shift, 1.5f);
      line(z, "zxcvbnm");
      key(z, "Delete", DEL, R.drawable.ic_delete, 1.5f);
    }
    LinearLayout base = row(1);
    key(base, layer == 0 ? "?123" : hi() ? "कखग" : "ABC", SYMS, 0, 1.45f);
    letter(base, e.url && !searching() ? "/" : e.email && !searching() ? "@" : ",");
    if (!e.secret) {
      if (style.hindi && !e.email && !e.url && !searching())
        key(base, "Change language", LANG, R.drawable.ic_globe, 1);
      else key(base, "Emoji", EMOJI, R.drawable.ic_emoji, 1);
    }
    key(base, hi() ? "हिन्दी" : "English", SPACE, 0, e.secret ? 5f : 4f);
    letter(base, hi() && layer == 0 ? "।" : ".");
    key(
        base,
        searching() ? "Show results" : e.actionLabel(),
        ENTER,
        searching() ? R.drawable.ic_search : e.actionIcon(),
        1.55f);
    refresh();
  }

  void numberPad() {
    for (int i = 0; i < 3; i++) {
      LinearLayout r = row(1);
      for (int j = 1; j < 4; j++) letter(r, String.valueOf(i * 3 + j));
      if (i == 0) key(r, "Delete", DEL, R.drawable.ic_delete, 1);
      else if (i == 1) letter(r, "-");
      else letter(r, e.phone ? "+" : ",");
    }
    LinearLayout bottom = row(1);
    letter(bottom, e.phone ? "*" : ".");
    letter(bottom, "0");
    letter(bottom, e.phone ? "#" : "+");
    key(bottom, e.actionLabel(), ENTER, e.actionIcon(), 1);
  }

  void activate(Key key, boolean held) {
    if (board.editor != e || board.owns || !board.attached) return;
    switch (key.kind) {
      case CHAR -> {
        String value =
            held && !key.alts.isEmpty() ? key.alts.substring(key.altAt, key.altAt + 1) : key.label;
        boolean back = hi() && layer == 0 && e.shift == 1;
        board.type(value);
        if (back) {
          e.shift = 0;
          build();
          return;
        }
      }
      case SHIFT -> {
        long t = SystemClock.uptimeMillis();
        if (hi()) e.shift = e.shift == 0 ? 1 : 0;
        else if (held || e.shift == 1 && t - shiftAt < 330) e.shift = 2;
        else e.shift = e.shift == 0 ? 1 : 0;
        shiftAt = t;
        if (hi()) {
          build();
          return;
        }
      }
      case DEL -> board.delete(held);
      case SPACE -> {
        if (held) KeyboardSettings.picker(getContext());
        else {
          board.type(" ");
          if (layer != 0) {
            layer = 0;
            build();
            return;
          }
        }
      }
      case ENTER -> {
        if (searching()) {
          board.endSearch(false);
          return;
        } else {
          e.enter(held);
          board.suggestions();
        }
      }
      case SYMS -> {
        layer = layer == 0 ? 1 : 0;
        build();
        return;
      }
      case SWAP -> {
        layer = 3 - layer;
        build();
        return;
      }
      case LANG -> {
        if (held) {
          KeyboardSettings.picker(getContext());
          return;
        }
        board.showHindi = !board.showHindi;
        e.shift = 0;
        e.clear();
        layer = 0;
        board.app.prefs.edit().putBoolean("kbHindiNow", board.showHindi).apply();
        board.toolbar();
        build();
        return;
      }
      case EMOJI -> {
        if (searching()) {
          board.endSearch(true);
          return;
        }
        board.open(PikoBoard.EMOJI);
        return;
      }
    }
    refresh();
  }

  String alternate(String key) {
    return switch (key) {
      case "a" -> "áàâäãåæ";
      case "e" -> "éèêë";
      case "i" -> "íìîï";
      case "o" -> "óòôöõø";
      case "u" -> "úùûü";
      case "n" -> "ñń";
      case "s" -> "ßś";
      case "c" -> "çć";
      case "y" -> "ýÿ";
      case "." -> "?!…:;";
      case "," -> "?!'\"";
      case "-" -> "–—_";
      case "$" -> "₹£€¥";
      case "ा" -> "आ";
      case "ि" -> "इ";
      case "ी" -> "ई";
      case "ु" -> "उ";
      case "ू" -> "ऊ";
      case "े" -> "ए";
      case "ै" -> "ऐ";
      case "ो" -> "ओ";
      case "ौ" -> "औ";
      case "ं" -> "ँ";
      case "।" -> ".?!";
      case "र" -> "ृॄ";
      default -> "";
    };
  }

  final class Key extends View {
    final int kind;
    final String value;
    final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    final Drawable icon;
    String hint = "", label = "", alts = "";
    float intensity, downX, lastX;
    long lastFrame;
    boolean pressed, held, slide, repeat;
    int altAt, repeats;
    final Runnable longTask = () -> hold();
    final Runnable pulse =
        new Runnable() {
          public void run() {
            if (!pressed || board.owns || board.editor != e) return;
            board.delete(false);
            repeat = true;
            repeats++;
            postDelayed(this, Math.max(34, 86 - repeats * 5));
          }
        };

    Key(String text, int kind, int iconId) {
      super(LetterPad.this.getContext());
      value = text;
      this.kind = kind;
      icon = iconId != 0 ? getContext().getDrawable(iconId).mutate() : null;
      p.setTypeface(board.app.font);
      p.setTextAlign(Paint.Align.CENTER);
      setClickable(true);
      setFocusable(true);
      setLongClickable(true);
      update();
    }

    void update() {
      String next = value;
      if (kind == CHAR && e.shift != 0 && qwerty()) next = value.toUpperCase(Locale.ROOT);
      if (!label.equals(next)) {
        label = next;
        setContentDescription(kind == SPACE ? "Space, hold to switch keyboard" : label);
      }
      if (kind == CHAR) {
        alts = hint + alternate(value);
        if (e.shift != 0 && qwerty() && !value.equals("s")) alts = alts.toUpperCase(Locale.ROOT);
      }
      if (icon != null)
        icon.setTint(
            kind == ENTER ? Color.WHITE : kind == SHIFT && e.shift != 0 ? style.accent : style.ink);
      invalidate();
    }

    @Override
    public CharSequence getAccessibilityClassName() {
      return "android.widget.Button";
    }

    @Override
    public boolean performClick() {
      super.performClick();
      activate(this, false);
      return true;
    }

    @Override
    public boolean performLongClick() {
      activate(this, true);
      return true;
    }

    void release() {
      removeCallbacks(longTask);
      removeCallbacks(pulse);
      pressed = false;
      held = false;
      slide = false;
      repeat = false;
      repeats = 0;
      invalidate();
    }

    void hold() {
      if (!pressed || slide || board.owns || board.editor != e) return;
      if (kind == DEL) {
        pulse.run();
        return;
      }
      if (kind == CHAR && alts.isEmpty()) return;
      if (kind == SPACE || kind == LANG) {
        held = true;
        KeyboardSettings.picker(getContext());
        return;
      }
      held = true;
      altAt = 0;
      if (kind == CHAR) {
        board.preview(this, alts.substring(0, 1));
        if (alts.length() > 1 && !e.secret) board.alternates(alts, 0);
      }
      if (style.touch) performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
    }

    @Override
    public boolean onTouchEvent(MotionEvent ev) {
      if (board.owns || board.editor != e) return true;
      int a = ev.getActionMasked();
      float x = ev.getX();
      if (a == MotionEvent.ACTION_DOWN) {
        release();
        pressed = true;
        downX = lastX = x;
        altAt = 0;
        board.feedback(
            kind == DEL
                ? AudioManager.FX_KEYPRESS_DELETE
                : kind == SPACE
                    ? AudioManager.FX_KEYPRESS_SPACEBAR
                    : kind == ENTER
                        ? AudioManager.FX_KEYPRESS_RETURN
                        : AudioManager.FX_KEYPRESS_STANDARD);
        if (kind == CHAR) board.preview(this, label);
        postDelayed(longTask, kind == DEL ? 345 : kind == SPACE ? 460 : 360);
        invalidate();
        return true;
      }
      if (!pressed) return true;
      if (a == MotionEvent.ACTION_MOVE) {
        if (kind == SPACE && !held && !searching() && Math.abs(x - lastX) > u.d(slide ? 10 : 15)) {
          removeCallbacks(longTask);
          slide = true;
          int dir = x > lastX ? 1 : -1;
          int steps = Math.min(6, Math.max(1, (int) (Math.abs(x - lastX) / u.d(11))));
          for (int i = 0; i < steps; i++)
            e.event(dir > 0 ? KeyEvent.KEYCODE_DPAD_RIGHT : KeyEvent.KEYCODE_DPAD_LEFT);
          e.clear();
          board.suggestions();
          lastX = x;
          invalidate();
        } else if (kind == DEL && !repeat && !slide && downX - x > u.d(34)) {
          removeCallbacks(longTask);
          slide = true;
          board.delete(true);
        } else if (held && kind == CHAR && alts.length() > 1) {
          int n = Math.min(alts.length() - 1, (int) (Math.abs(x - downX) / u.d(23)));
          if (n != altAt) {
            altAt = n;
            board.preview(this, alts.substring(n, n + 1));
            if (!e.secret) board.alternates(alts, n);
          }
        }
      } else if (a == MotionEvent.ACTION_CANCEL || a == MotionEvent.ACTION_UP) {
        boolean longPress = held,
            done = repeat || slide || (held && (kind == SPACE || kind == LANG));
        boolean options = held && kind == CHAR && alts.length() > 1 && !e.secret;
        board.dismissPreview();
        release();
        if (options) board.toolbar();
        if (a == MotionEvent.ACTION_UP
            && !done
            && ev.getY() > -u.d(95)
            && ev.getY() < getHeight() + u.d(70)) {
          if (longPress) performLongClick();
          else performClick();
        }
      }
      return true;
    }

    @Override
    protected void onDraw(Canvas c) {
      float w = getWidth(), h = getHeight(), target = pressed ? 1 : 0;
      if (style.motion && Math.abs(intensity - target) > .02f) {
        long now = SystemClock.uptimeMillis();
        float dt = Math.max(8, Math.min(36, now - lastFrame));
        lastFrame = now;
        intensity += (target - intensity) * Math.min(1, dt / (pressed ? 25f : 47f));
        postInvalidateOnAnimation();
      } else intensity = target;
      float xGap = (w < u.d(31) ? 1.5f : 2.5f) * u.density + intensity * u.density;
      float yGap = (h < u.d(48) ? 2 : 3) * u.density + intensity * u.density;
      float r =
          (kind == ENTER || kind == SYMS || kind == SHIFT || kind == DEL || kind == SWAP)
              ? h * .46f
              : u.d(kind == SPACE ? 13 : 9);
      int bg = kind == ENTER ? style.action : kind == CHAR || kind == SPACE ? style.key : style.aux;
      boolean drawn = style.borders || kind != CHAR;
      if (drawn || intensity > .01f) {
        if (drawn && style.borders && kind != ENTER) {
          p.setColor(style.border);
          c.drawRoundRect(xGap, yGap + u.density, w - xGap, h - yGap + u.density, r, r, p);
        }
        p.setColor(
            Ui.blend(
                drawn ? bg : style.surface,
                kind == ENTER ? style.accent : style.pressed,
                intensity * .85f));
        c.drawRoundRect(xGap, yGap, w - xGap, h - yGap, r, r, p);
      }
      if (icon != null) {
        int b = (int) Math.min(u.d(kind == ENTER ? 23 : 22), Math.min(w * .58f, h * .56f)) / 2;
        int cx = (int) w / 2, cy = (int) h / 2;
        icon.setBounds(cx - b, cy - b, cx + b, cy + b);
        icon.draw(c);
        if (kind == SHIFT && e.shift == 2) {
          p.setColor(style.accent);
          c.drawRoundRect(cx - b, cy + b + 2, cx + b, cy + b + u.d(2), 2, 2, p);
        }
        return;
      }
      boolean isLetter = kind == CHAR;
      p.setColor(kind == SPACE ? style.dim : style.ink);
      p.setTextSize(
          Math.min(
              u.d(isLetter ? (hi() ? 20 : e.numeric ? 24 : 21) : kind == SPACE ? 13 : 14),
              h * .54f));
      String render = kind == SPACE && slide ? "←     →" : label;
      if (p.measureText(render) > w * .84f)
        p.setTextSize(p.getTextSize() * w * .84f / p.measureText(render));
      c.drawText(
          render, w / 2, h / 2 - (p.ascent() + p.descent()) / 2 + (hint.isEmpty() ? 0 : u.d(2)), p);
      if (!hint.isEmpty() && h >= u.d(40)) {
        p.setColor(style.dim);
        p.setTextSize(u.d(9));
        c.drawText(hint, w - xGap - u.d(8), yGap + u.d(11), p);
      }
    }
  }
}
