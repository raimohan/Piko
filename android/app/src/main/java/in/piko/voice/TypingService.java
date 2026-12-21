package in.piko.voice;

import static android.text.InputType.*;

import android.accessibilityservice.*;
import android.accessibilityservice.InputMethod;
import android.content.Intent;
import android.os.*;
import android.text.*;
import android.view.accessibility.*;
import android.view.inputmethod.*;

public class TypingService extends AccessibilityService {
  static TypingService instance;
  final Handler main = new Handler(Looper.getMainLooper());
  final Runnable refresh = FloatService::refresh;

  @Override
  protected void onServiceConnected() {
    instance = this;
    FloatService.refresh();
  }

  @Override
  public void onInterrupt() {}

  @Override
  public void onAccessibilityEvent(AccessibilityEvent event) {
    if (!FloatService.running() || !Piko.app.auto() || Piko.app.visible) return;
    main.removeCallbacks(refresh);
    main.postDelayed(refresh, 115);
  }

  @Override
  public boolean onUnbind(Intent i) {
    main.removeCallbacksAndMessages(null);
    instance = null;
    FloatService.detached();
    return super.onUnbind(i);
  }

  @Override
  public void onDestroy() {
    if (instance == this) {
      instance = null;
      FloatService.detached();
    }
    super.onDestroy();
  }

  static boolean secret(int type) {
    int cls = type & TYPE_MASK_CLASS, v = type & TYPE_MASK_VARIATION;
    return (cls == TYPE_CLASS_NUMBER && v == TYPE_NUMBER_VARIATION_PASSWORD)
        || (cls == TYPE_CLASS_TEXT
            && (v == TYPE_TEXT_VARIATION_PASSWORD
                || v == TYPE_TEXT_VARIATION_WEB_PASSWORD
                || v == TYPE_TEXT_VARIATION_VISIBLE_PASSWORD));
  }

  static class Target {
    final AccessibilityNodeInfo node;
    final String pkg;
    final int window;

    Target(AccessibilityNodeInfo n) {
      node = n;
      pkg = String.valueOf(n.getPackageName());
      window = n.getWindowId();
    }

    void release() {
      node.recycle();
    }
  }

  Target field() {
    try {
      AccessibilityNodeInfo node = findFocus(AccessibilityNodeInfo.FOCUS_INPUT);
      if (node == null) return null;
      if (node.isPassword()
          || secret(node.getInputType())
          || !node.isEditable()
          || !node.isEnabled()
          || !node.isVisibleToUser()
          || getPackageName().contentEquals(String.valueOf(node.getPackageName()))
          || (Build.VERSION.SDK_INT >= 33 && Modern.sensitive(this))) {
        node.recycle();
        return null;
      }
      return new Target(node);
    } catch (RuntimeException ignore) {
      return null;
    }
  }

  boolean available() {
    Target t = field();
    if (t == null) return false;
    t.release();
    return true;
  }

  boolean insert(Target original, String result) {
    if (original == null || result.isEmpty()) return false;
    Target t = field();
    if (t == null) return false;
    try {
      if (t.window != original.window
          || !t.pkg.equals(original.pkg)
          || !t.node.equals(original.node)) return false;
      if (Build.VERSION.SDK_INT >= 33 && Modern.commit(this, t, result)) return true;
      // Android 10–12 and editors without an input connection. Refuse to replace
      // anything if selection bounds or the current value cannot be established.
      AccessibilityNodeInfo n = t.node;
      if (!n.refresh() || !n.isFocused() || n.isPassword() || secret(n.getInputType()))
        return false;
      CharSequence existing = n.getText();
      String current = n.isShowingHintText() || existing == null ? "" : existing.toString();
      int start = n.getTextSelectionStart(), end = n.getTextSelectionEnd();
      if (current.isEmpty() && start <= 0 && end <= 0) {
        start = 0;
        end = 0;
      }
      if (start < 0 || end < 0 || start > current.length() || end > current.length()) return false;
      int left = Math.min(start, end), right = Math.max(start, end);
      String pre = current.substring(0, left), post = current.substring(right);
      String middle = TextRules.spaced(pre, result, post);
      Bundle b = new Bundle();
      b.putCharSequence(
          AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, pre + middle + post);
      if (!n.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, b)) return false;
      int cursor = pre.length() + middle.length();
      b.clear();
      b.putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_START_INT, cursor);
      b.putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_END_INT, cursor);
      n.performAction(AccessibilityNodeInfo.ACTION_SET_SELECTION, b);
      return true;
    } catch (RuntimeException e) {
      return false;
    } finally {
      t.release();
    }
  }

  private static class Modern {
    static boolean sensitive(TypingService service) {
      if (Build.VERSION.SDK_INT < 33) return false;
      InputMethod method = service.getInputMethod();
      EditorInfo info = method == null ? null : method.getCurrentInputEditorInfo();
      return info != null && secret(info.inputType);
    }

    static boolean commit(TypingService service, Target target, String text) {
      if (Build.VERSION.SDK_INT < 33) return false;
      InputMethod method = service.getInputMethod();
      if (method == null || !method.getCurrentInputStarted()) return false;
      EditorInfo info = method.getCurrentInputEditorInfo();
      if (info == null || !target.pkg.equals(info.packageName) || secret(info.inputType))
        return false;
      InputMethod.AccessibilityInputConnection link = method.getCurrentInputConnection();
      if (link == null) return false;
      SurroundingText context = link.getSurroundingText(2, 2, 0);
      String insert = text;
      if (context != null) {
        String around = context.getText().toString();
        int start = Math.min(context.getSelectionStart(), context.getSelectionEnd());
        int end = Math.max(context.getSelectionStart(), context.getSelectionEnd());
        if (start >= 0 && end <= around.length())
          insert = TextRules.spaced(around.substring(0, start), text, around.substring(end));
      }
      link.commitText(insert, 1, null);
      return true;
    }
  }
}
