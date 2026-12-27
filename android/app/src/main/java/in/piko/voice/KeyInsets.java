package in.piko.voice;

import android.graphics.Insets;
import android.os.Build;
import android.view.View;
import android.view.ViewTreeObserver;
import android.view.WindowInsets;

/** Keeps the whole input surface clear of Android's buttons, gesture bar and cutouts. */
final class KeyInsets
    implements View.OnApplyWindowInsetsListener,
        View.OnAttachStateChangeListener,
        ViewTreeObserver.OnPreDrawListener {
  private final View board;
  private final int[] point = new int[2];
  private Insets edges = Insets.NONE;
  private int baseline;
  private boolean dirty = true;

  KeyInsets(View board) {
    this.board = board;
    board.setOnApplyWindowInsetsListener(this);
    board.addOnAttachStateChangeListener(this);
    board.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> dirty = true);
  }

  void start(int base) {
    baseline = base;
    dirty = true;
    WindowInsets root = board.getRootWindowInsets();
    if (root != null) edges = read(root);
    apply();
    board.requestApplyInsets();
  }

  @Override
  public void onViewAttachedToWindow(View v) {
    v.getViewTreeObserver().addOnPreDrawListener(this);
    dirty = true;
    v.requestApplyInsets();
  }

  @Override
  public void onViewDetachedFromWindow(View v) {
    if (v.getViewTreeObserver().isAlive()) v.getViewTreeObserver().removeOnPreDrawListener(this);
    edges = Insets.NONE;
  }

  static Insets read(WindowInsets insets) {
    Insets bars, gestures;
    if (Build.VERSION.SDK_INT >= 30) {
      int kinds = WindowInsets.Type.navigationBars() | WindowInsets.Type.displayCutout();
      bars = Insets.max(insets.getInsets(kinds), insets.getInsetsIgnoringVisibility(kinds));
      gestures =
          insets.getInsets(
              WindowInsets.Type.mandatorySystemGestures() | WindowInsets.Type.tappableElement());
    } else {
      bars = Insets.max(insets.getStableInsets(), insets.getSystemWindowInsets());
      gestures =
          Insets.max(insets.getMandatorySystemGestureInsets(), insets.getTappableElementInsets());
      android.view.DisplayCutout cut = insets.getDisplayCutout();
      if (cut != null)
        bars =
            Insets.max(
                bars,
                Insets.of(
                    cut.getSafeInsetLeft(), 0, cut.getSafeInsetRight(), cut.getSafeInsetBottom()));
    }
    // Horizontal back gestures should not shrink the alphabet rows.
    return Insets.of(bars.left, 0, bars.right, Math.max(bars.bottom, gestures.bottom));
  }

  @Override
  public WindowInsets onApplyWindowInsets(View v, WindowInsets incoming) {
    WindowInsets root = v.getRootWindowInsets();
    edges = read(incoming);
    if (root != null) edges = Insets.max(edges, read(root));
    dirty = true;
    apply();
    return incoming;
  }

  @Override
  public boolean onPreDraw() {
    if (!dirty) return true;
    dirty = false;
    // Some IME window parents consume all the dispatch. Recheck on first layout.
    WindowInsets raw = board.getRootWindowInsets();
    if (raw != null) edges = Insets.max(edges, read(raw));
    return !apply();
  }

  static Insets needed(Insets edges, int left, int right, int bottom, int base) {
    return Insets.of(
        Math.max(0, edges.left - left),
        0,
        Math.max(0, edges.right - right),
        base + Math.max(0, edges.bottom - bottom));
  }

  private boolean apply() {
    View root = board.getRootView();
    int left = 0, right = 0, bottom = 0;
    // Count only the intersection. Older IME windows may already have reserved some space.
    if (root != board
        && root.getWidth() > 0
        && root.getHeight() > 0
        && board.getHeight() > 0
        && board.getWidth() > 0) {
      board.getLocationInWindow(point);
      left = Math.max(0, point[0]);
      right = Math.max(0, root.getWidth() - left - board.getWidth());
      bottom = Math.max(0, root.getHeight() - point[1] - board.getHeight());
    }
    Insets pad = needed(edges, left, right, bottom, baseline);
    if (pad.left == board.getPaddingLeft()
        && pad.right == board.getPaddingRight()
        && pad.bottom == board.getPaddingBottom()) return false;
    board.setPadding(pad.left, 0, pad.right, pad.bottom);
    return true;
  }
}
