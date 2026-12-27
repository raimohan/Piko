package in.piko.voice;

import android.inputmethodservice.InputMethodService;
import android.os.*;
import android.view.View;
import android.view.Window;
import android.view.inputmethod.*;

public final class PikoKeyboard extends InputMethodService {
  private PikoBoard board;

  @Override
  public void onCreate() {
    super.onCreate();
    KeyboardWords.load(Piko.app);
  }

  @Override
  public boolean onEvaluateFullscreenMode() {
    return false;
  }

  @Override
  public View onCreateInputView() {
    if (board != null) board.finish();
    board = new PikoBoard(this, this::getCurrentInputConnection, () -> requestHideSelf(0));
    board.keyInsets = new KeyInsets(board);
    return board;
  }

  @Override
  public void onStartInput(EditorInfo attr, boolean restart) {
    if (board != null && !restart) board.finish();
    super.onStartInput(attr, restart);
  }

  @Override
  public void onStartInputView(EditorInfo info, boolean restarting) {
    super.onStartInputView(info, restarting);
    if (board == null) {
      View v = onCreateInputView();
      setInputView(v);
    }
    board.begin(info, restarting);
    try {
      Window w = getWindow().getWindow();
      w.setNavigationBarColor(board.style.surface);
      if (Build.VERSION.SDK_INT >= 30) {
        android.view.WindowInsetsController c = w.getInsetsController();
        if (c != null)
          c.setSystemBarsAppearance(
              board.style.dark
                  ? 0
                  : android.view.WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS,
              android.view.WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS);
      }
    } catch (RuntimeException ignored) {
    }
  }

  @Override
  public void onUpdateSelection(int a, int b, int start, int end, int cs, int ce) {
    super.onUpdateSelection(a, b, start, end, cs, ce);
    if (board != null && board.editor != null) {
      board.editor.selectionChanged(start, end);
      if (board.editor.word.isEmpty() && board.showingSuggestions) board.toolbar();
    }
  }

  @Override
  public void onFinishInputView(boolean finishingInput) {
    if (board != null) board.finish();
    super.onFinishInputView(finishingInput);
  }

  @Override
  public void onFinishInput() {
    if (board != null) board.finish();
    super.onFinishInput();
  }

  @Override
  public void onWindowHidden() {
    if (board != null) board.finish();
    super.onWindowHidden();
  }

  @Override
  public void onDestroy() {
    if (board != null) board.finish();
    board = null;
    super.onDestroy();
  }
}
