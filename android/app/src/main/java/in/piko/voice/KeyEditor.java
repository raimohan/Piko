package in.piko.voice;

import static android.text.InputType.*;
import static android.view.inputmethod.EditorInfo.*;

import android.icu.text.BreakIterator;
import android.os.SystemClock;
import android.text.TextUtils;
import android.view.KeyEvent;
import android.view.inputmethod.*;
import java.util.*;

final class KeyEditor {
  interface Connection {
    InputConnection current();
  }

  final Connection source;
  final EditorInfo info;
  final KeyStyle style;
  final boolean secret, privateMode, numeric, phone, email, url, plain, multiline, raw;
  final int action;
  final Map<String, String> saved;
  int shift, selA, selB;
  String word = "", lastFix = null, original = null;
  long lastSpace;
  boolean fresh = true;
  private long lastTyped;

  KeyEditor(Connection source, EditorInfo info, KeyStyle s) {
    this.source = source;
    this.info = info;
    style = s;
    int t = info.inputType, type = t & TYPE_MASK_CLASS, v = t & TYPE_MASK_VARIATION;
    raw = type == TYPE_NULL;
    secret = TypingService.secret(t);
    privateMode = secret || (info.imeOptions & IME_FLAG_NO_PERSONALIZED_LEARNING) != 0;
    numeric = type == TYPE_CLASS_NUMBER || type == TYPE_CLASS_PHONE || type == TYPE_CLASS_DATETIME;
    phone = type == TYPE_CLASS_PHONE;
    email =
        type == TYPE_CLASS_TEXT
            && (v == TYPE_TEXT_VARIATION_EMAIL_ADDRESS
                || v == TYPE_TEXT_VARIATION_WEB_EMAIL_ADDRESS);
    url = type == TYPE_CLASS_TEXT && v == TYPE_TEXT_VARIATION_URI;
    plain = !secret && !numeric && !email && !url && !raw;
    multiline = (t & TYPE_TEXT_FLAG_MULTI_LINE) != 0;
    int requested = info.imeOptions & IME_MASK_ACTION;
    action = (info.imeOptions & IME_FLAG_NO_ENTER_ACTION) != 0 ? IME_ACTION_NONE : requested;
    selA = info.initialSelStart;
    selB = info.initialSelEnd;
    saved = privateMode ? Collections.emptyMap() : Piko.app.dictionary();
    shift = 0;
    if (plain && style.caps) {
      if ((t & TYPE_TEXT_FLAG_CAP_CHARACTERS) != 0) shift = 2;
      else if (selA == 0
          && selB == 0
          && (t & (TYPE_TEXT_FLAG_CAP_SENTENCES | TYPE_TEXT_FLAG_CAP_WORDS)) != 0) shift = 1;
      else if (selA > 0 && (t & (TYPE_TEXT_FLAG_CAP_SENTENCES | TYPE_TEXT_FLAG_CAP_WORDS)) != 0) {
        String before = before(5);
        if (before.matches("(?s).*([.!?।] +|\\n)$")) shift = 1;
      }
    }
  }

  boolean suggestions() {
    return plain && style.suggest && (info.inputType & TYPE_TEXT_FLAG_NO_SUGGESTIONS) == 0;
  }

  void clear() {
    word = "";
    lastSpace = 0;
    lastFix = null;
    original = null;
    fresh = true;
  }

  void selectionChanged(int start, int end) {
    if (start != end
        || SystemClock.uptimeMillis() - lastTyped > 220 && (selA != start || selB != end)) clear();
    selA = start;
    selB = end;
  }

  String before(int n) {
    if (secret) return "";
    try {
      InputConnection ic = source.current();
      if (ic != null) {
        CharSequence t = ic.getTextBeforeCursor(n, 0);
        return t == null ? "" : t.toString();
      }
    } catch (RuntimeException ignored) {
    }
    return "";
  }

  boolean event(int code) {
    try {
      InputConnection ic = source.current();
      if (ic == null) return false;
      boolean down = ic.sendKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN, code));
      return ic.sendKeyEvent(new KeyEvent(KeyEvent.ACTION_UP, code)) || down;
    } catch (RuntimeException ex) {
      return false;
    }
  }

  boolean commit(String text) {
    try {
      InputConnection ic = source.current();
      if (ic == null) return false;
      lastTyped = SystemClock.uptimeMillis();
      if (raw && text.length() == 1) {
        KeyEvent[] ev =
            android.view.KeyCharacterMap.load(android.view.KeyCharacterMap.VIRTUAL_KEYBOARD)
                .getEvents(text.toCharArray());
        if (ev != null && ev.length > 0) {
          for (KeyEvent e : ev) ic.sendKeyEvent(e);
          return true;
        }
      }
      return ic.commitText(text, 1);
    } catch (RuntimeException ex) {
      return false;
    }
  }

  boolean replaceSuffix(String expected, String next) {
    if (secret || expected == null || expected.isEmpty()) return false;
    InputConnection ic = source.current();
    if (ic == null) return false;
    try {
      if (!TextUtils.isEmpty(ic.getSelectedText(0))) return false;
      String left = before(expected.length() + 1);
      if (!left.endsWith(expected)) return false;
      if (Character.isLetter(expected.charAt(0))
          && left.length() > expected.length()
          && Character.isLetterOrDigit(left.charAt(0))) return false;
      ic.beginBatchEdit();
      try {
        if (!ic.deleteSurroundingText(expected.length(), 0)) return false;
        if (!commit(next)) {
          commit(expected);
          return false;
        }
        return true;
      } finally {
        ic.endBatchEdit();
      }
    } catch (RuntimeException ignored) {
      return false;
    }
  }

  boolean voiceText(String value) {
    if (secret || value == null || value.trim().isEmpty()) return false;
    InputConnection ic = source.current();
    if (ic == null) return false;
    try {
      ic.finishComposingText();
      String text = value.trim();
      if (plain && TextUtils.isEmpty(ic.getSelectedText(0))) {
        String left = before(2);
        CharSequence right = ic.getTextAfterCursor(1, 0);
        if (!left.isEmpty()
            && Character.isLetterOrDigit(left.codePointBefore(left.length()))
            && Character.isLetterOrDigit(text.codePointAt(0))) text = " " + text;
        if (!TextUtils.isEmpty(right) && Character.isLetterOrDigit(right.charAt(0)))
          text = text + " ";
      }
      clear();
      return commit(text);
    } catch (RuntimeException e) {
      return false;
    }
  }

  void type(String text) {
    if (text.equals(" ")) {
      space();
      return;
    }
    if (!commit(text)) return;
    lastFix = null;
    original = null;
    lastSpace = 0;
    if (!secret
        && plain
        && text.length() == 1
        && (Character.isLetter(text.charAt(0)) || text.equals("'"))
        && word.length() < 35) word += text;
    else word = "";
    if (shift == 1 && Character.isLetter(text.codePointAt(0))) shift = 0;
    fresh = false;
  }

  void space() {
    long now = SystemClock.uptimeMillis();
    if (plain && style.period && lastSpace != 0 && now - lastSpace < 370) {
      String prefix = before(3);
      if (prefix.length() >= 2
          && prefix.endsWith(" ")
          && Character.isLetterOrDigit(prefix.charAt(prefix.length() - 2))
          && replaceSuffix(" ", ". ")) {
        clear();
        if (style.caps && shift != 2) shift = 1;
        return;
      }
    }
    String fix =
        plain
                && style.correct
                && (info.inputType & TYPE_TEXT_FLAG_NO_SUGGESTIONS) == 0
                && !word.isEmpty()
            ? KeyboardWords.fix(word, saved)
            : null;
    if (fix != null && !word.equals(fix) && replaceSuffix(word, fix + " ")) {
      original = word;
      lastFix = fix + " ";
    } else {
      lastFix = original = null;
      if (!commit(" ")) return;
    }
    if (plain && style.caps && shift != 2) {
      if ((info.inputType & TYPE_TEXT_FLAG_CAP_WORDS) != 0) shift = 1;
      else if (word.isEmpty() && before(3).matches("(?s).*[.?!।] $")) shift = 1;
    }
    word = "";
    lastSpace = now;
  }

  boolean choose(String replacement) {
    if (word.isEmpty()) return false;
    if (replaceSuffix(word, replacement + " ")) {
      clear();
      if (shift != 2) shift = 0;
      return true;
    }
    clear();
    return false;
  }

  static int tail(String s) {
    if (s.isEmpty()) return 0;
    int last = s.codePointBefore(s.length());
    if (last < 128 && !(last >= '0' && last <= '9')) return 1;
    BreakIterator b = BreakIterator.getCharacterInstance(Locale.ROOT);
    b.setText(s);
    b.last();
    return s.length() - Math.max(0, b.previous());
  }

  void delete(boolean whole) {
    if (secret || raw) {
      event(KeyEvent.KEYCODE_DEL);
      return;
    }
    if (!whole && lastFix != null && replaceSuffix(lastFix, original)) {
      String value = original;
      clear();
      word = value;
      return;
    }
    lastFix = null;
    original = null;
    lastSpace = 0;
    try {
      InputConnection ic = source.current();
      if (ic == null) return;
      if (!TextUtils.isEmpty(ic.getSelectedText(0))) {
        commit("");
        clear();
        return;
      }
      String prev = before(whole ? 160 : 56);
      int n = tail(prev);
      if (whole) {
        int at = prev.length();
        while (at > 0 && Character.isWhitespace(prev.charAt(at - 1))) at--;
        while (at > 0 && !Character.isWhitespace(prev.charAt(at - 1))) at--;
        n = prev.length() - at;
      }
      lastTyped = SystemClock.uptimeMillis();
      if (n <= 0 || !ic.deleteSurroundingText(n, 0)) event(KeyEvent.KEYCODE_DEL);
      word = n > 0 && n <= word.length() ? word.substring(0, word.length() - n) : "";
    } catch (RuntimeException ignored) {
      clear();
    }
  }

  void enter(boolean forceNewline) {
    clear();
    InputConnection ic = source.current();
    if (ic == null) return;
    try {
      if (!forceNewline) {
        if (info.actionLabel != null && info.actionId != 0 && ic.performEditorAction(info.actionId))
          return;
        if (action != IME_ACTION_NONE
            && action != IME_ACTION_UNSPECIFIED
            && ic.performEditorAction(action)) return;
      }
      if (multiline || forceNewline) {
        if (commit("\n")) {
          if (plain && style.caps && shift != 2) shift = 1;
          return;
        }
      }
      event(KeyEvent.KEYCODE_ENTER);
    } catch (RuntimeException ignored) {
    }
  }

  int actionIcon() {
    return switch (action) {
      case IME_ACTION_SEARCH -> R.drawable.ic_search;
      case IME_ACTION_SEND -> R.drawable.ic_sendkey;
      case IME_ACTION_NEXT, IME_ACTION_GO -> R.drawable.ic_enter;
      case IME_ACTION_DONE -> R.drawable.ic_check;
      case IME_ACTION_PREVIOUS -> R.drawable.ic_back;
      default -> R.drawable.ic_returnkey;
    };
  }

  String actionLabel() {
    if (info.actionLabel != null) return info.actionLabel.toString();
    return switch (action) {
      case IME_ACTION_SEARCH -> "Search";
      case IME_ACTION_SEND -> "Send";
      case IME_ACTION_NEXT -> "Next";
      case IME_ACTION_GO -> "Go";
      case IME_ACTION_DONE -> "Done";
      case IME_ACTION_PREVIOUS -> "Previous";
      default -> "Enter";
    };
  }
}
