package in.piko.voice;

import static android.view.ViewGroup.LayoutParams.*;

import android.animation.*;
import android.content.*;
import android.content.res.*;
import android.graphics.*;
import android.graphics.drawable.*;
import android.os.*;
import android.text.*;
import android.util.*;
import android.view.*;
import android.view.animation.*;
import android.widget.*;

final class Ui {
  final Context ctx;
  final boolean dark;
  final float density;
  final int ink, sub, bg, card, tile, accent, soft, tint, warning, primary, mode, palette;
  static final int BAR = 0xff000000, WAVE = 0xffa8b9ff;
  static final String[] MODES = {"System", "Light", "Dark"};
  static final String[] PALETTES = {
    "Blue", "Violet", "Pink", "Cherry", "Amber", "Jade", "Teal", "Slate"
  };
  static final int[] COLORS = {
    0xff3c4ff5, 0xff7840d7, 0xffc22d86, 0xffcc334b, 0xffb6520b, 0xff117e55, 0xff007a84, 0xff505967
  };
  static final int[] LIGHTS = {
    0xffa9b7ff, 0xffd2afff, 0xffffa9d8, 0xffff9f9c, 0xffffc082, 0xff74e3ae, 0xff81e0e7, 0xffc5cbd7
  };

  static int blend(int a, int b, float f) {
    return Color.rgb(
        Math.round(Color.red(a) * (1 - f) + Color.red(b) * f),
        Math.round(Color.green(a) * (1 - f) + Color.green(b) * f),
        Math.round(Color.blue(a) * (1 - f) + Color.blue(b) * f));
  }

  static int pref(String key, int limit) {
    int value = Piko.app.prefs.getInt(key, 0);
    return value >= 0 && value < limit ? value : 0;
  }

  static final int INK = 0xff15172a, WHITE = Color.WHITE;
  static final android.view.animation.Interpolator EASE = new PathInterpolator(.2f, .8f, .2f, 1);

  Ui(Context c) {
    ctx = c;
    density = c.getResources().getDisplayMetrics().density;
    mode = pref("themeMode", MODES.length);
    palette = pref("themeColor", COLORS.length);
    boolean night =
        (c.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK)
            == Configuration.UI_MODE_NIGHT_YES;
    dark = mode == 2 || (mode == 0 && night);
    primary = COLORS[palette];
    ink = dark ? 0xfffafafa : INK;
    sub = dark ? 0xffbdbdbd : 0xff616574;
    bg = dark ? BAR : blend(0xfffbfbfc, primary, .024f);
    card = dark ? 0xff161616 : WHITE;
    tile = dark ? 0xff282828 : blend(0xfff5f5f6, primary, .04f);
    accent = dark ? LIGHTS[palette] : blend(primary, BAR, .075f);
    soft = dark ? blend(card, primary, .28f) : blend(WHITE, primary, .102f);
    tint = dark ? blend(BAR, LIGHTS[palette], .55f) : blend(WHITE, primary, .43f);
    warning = dark ? 0xffffaea6 : 0xffba3f36;
  }

  int d(float v) {
    return Math.round(v * density);
  }

  int dim(int x) {
    return x < 0 ? x : d(x);
  }

  GradientDrawable round(int color, float radius) {
    GradientDrawable g = new GradientDrawable();
    g.setColor(color);
    g.setCornerRadius(d(radius));
    return g;
  }

  void pad(View v, int h, int y) {
    v.setPadding(d(h), d(y), d(h), d(y));
  }

  void pad(View v, int l, int t, int r, int b) {
    v.setPadding(d(l), d(t), d(r), d(b));
  }

  LinearLayout col() {
    LinearLayout l = new LinearLayout(ctx);
    l.setOrientation(LinearLayout.VERTICAL);
    return l;
  }

  LinearLayout row() {
    LinearLayout l = new LinearLayout(ctx);
    l.setGravity(Gravity.CENTER_VERTICAL);
    return l;
  }

  LinearLayout center() {
    LinearLayout l = col();
    l.setGravity(Gravity.CENTER_HORIZONTAL);
    return l;
  }

  <V extends View> V add(LinearLayout parent, V v, int w, int h, float weight) {
    parent.addView(v, new LinearLayout.LayoutParams(dim(w), dim(h), weight));
    return v;
  }

  <V extends View> V add(LinearLayout parent, V v, int w, int h) {
    return add(parent, v, w, h, 0);
  }

  <V extends View> V add(LinearLayout parent, V v) {
    return add(parent, v, MATCH_PARENT, WRAP_CONTENT);
  }

  <V extends View> V put(FrameLayout f, V v, int w, int h, int gravity, int marginX, int marginY) {
    FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(dim(w), dim(h), gravity);
    if ((gravity & Gravity.RELATIVE_HORIZONTAL_GRAVITY_MASK) == Gravity.END)
      lp.setMarginEnd(d(marginX));
    else lp.setMarginStart(d(marginX));
    if ((gravity & Gravity.VERTICAL_GRAVITY_MASK) == Gravity.BOTTOM) lp.bottomMargin = d(marginY);
    else lp.topMargin = d(marginY);
    f.addView(v, lp);
    return v;
  }

  void gap(LinearLayout l, int size) {
    boolean col = l.getOrientation() == LinearLayout.VERTICAL;
    add(l, new Space(ctx), col ? 1 : size, col ? size : 1);
  }

  void push(LinearLayout l) {
    boolean col = l.getOrientation() == LinearLayout.VERTICAL;
    add(l, new Space(ctx), col ? 1 : 0, col ? 0 : 1, 1);
  }

  TextView txt(String copy, float size, int color) {
    TextView t = new TextView(ctx);
    t.setTypeface(Piko.app.font);
    t.setTextColor(color);
    t.setIncludeFontPadding(false);
    t.setTextSize(TypedValue.COMPLEX_UNIT_SP, size);
    t.setText(copy);
    t.setLetterSpacing(size >= 25 ? -.025f : size >= 16 ? -.015f : 0f);
    t.setLineSpacing(d(1), 1.1f);
    t.setGravity(Gravity.CENTER_VERTICAL);
    return t;
  }

  TextView title(String copy, int size) {
    TextView v = txt(copy, size, ink);
    v.getPaint().setFakeBoldText(true);
    v.setLetterSpacing(-.012f);
    return v;
  }

  TextView centerText(String copy, float size, int color) {
    TextView t = txt(copy, size, color);
    t.setGravity(Gravity.CENTER);
    return t;
  }

  void fit(TextView t, int min, int max) {
    t.setMaxLines(1);
    t.setEllipsize(TextUtils.TruncateAt.END);
    t.setAutoSizeTextTypeUniformWithConfiguration(min, max, 1, TypedValue.COMPLEX_UNIT_SP);
  }

  ImageView icon(int id, int color) {
    ImageView im = new ImageView(ctx);
    im.setImageResource(id);
    im.setScaleType(ImageView.ScaleType.FIT_CENTER);
    im.setImageTintList(ColorStateList.valueOf(color));
    im.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
    return im;
  }

  ImageView bird() {
    ImageView im = new ImageView(ctx);
    im.setImageResource(R.drawable.piko);
    im.setScaleType(ImageView.ScaleType.FIT_CENTER);
    im.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
    return im;
  }

  void press(View v, int fill, int radius, Runnable click) {
    v.setBackground(
        new RippleDrawable(
            ColorStateList.valueOf(
                fill == primary || fill == BAR || fill == INK
                    ? 0x39ffffff
                    : (accent & 0xffffff) | 0x22000000),
            fill == 0 ? null : round(fill, radius),
            round(WHITE, radius)));
    v.setOnClickListener(
        view -> {
          buzz(view);
          click.run();
        });
    v.setFocusable(true);
    StateListAnimator anim = new StateListAnimator();
    anim.addState(
        new int[] {android.R.attr.state_pressed},
        ObjectAnimator.ofPropertyValuesHolder(
                v,
                PropertyValuesHolder.ofFloat("scaleX", .966f),
                PropertyValuesHolder.ofFloat("scaleY", .966f))
            .setDuration(80));
    ObjectAnimator up =
        ObjectAnimator.ofPropertyValuesHolder(
            v,
            PropertyValuesHolder.ofFloat("scaleX", 1f),
            PropertyValuesHolder.ofFloat("scaleY", 1f));
    up.setInterpolator(new OvershootInterpolator(1.4f));
    up.setDuration(235);
    anim.addState(new int[0], up);
    v.setStateListAnimator(anim);
  }

  static void buzz(View v) {
    if (Piko.app.prefs.getBoolean("haptics", true))
      v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
  }

  ImageView iconButton(int id, String label, int color, int fill, Runnable click) {
    ImageView im = icon(id, color);
    pad(im, 12, 12);
    im.setContentDescription(label);
    im.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_YES);
    press(im, fill, 28, click);
    return im;
  }

  TextView button(String label, int fill, int text, Runnable click) {
    TextView t = centerText(label, 16, text);
    pad(t, 12, 12);
    t.setMinHeight(d(52));
    press(t, fill, 28, click);
    return t;
  }

  LinearLayout item(int image, String label, String desc) {
    LinearLayout row = row();
    row.setMinimumHeight(d(desc == null ? 59 : 76));
    pad(row, 16, 12);
    ImageView icon = icon(image, accent);
    icon.setBackground(round(soft, 14));
    pad(icon, 9, 9);
    add(row, icon, 40, 40);
    gap(row, 13);
    LinearLayout info = col();
    add(row, info, 0, WRAP_CONTENT, 1);
    TextView t = txt(label, 16, ink);
    add(info, t);
    if (desc != null) {
      gap(info, 4);
      add(info, txt(desc, 13, sub));
    }
    gap(row, 6);
    return row;
  }

  LinearLayout choice(int icon, String label, String desc, Runnable click) {
    LinearLayout l = item(icon, label, desc);
    add(l, icon(R.drawable.ic_forward, sub), 18, 18);
    press(l, card, 20, click);
    return l;
  }

  EditText edit(String hint, int length) {
    EditText e = new EditText(ctx);
    e.setTypeface(Piko.app.font);
    e.setTextSize(16);
    e.setHint(hint);
    e.setTextColor(ink);
    e.setHintTextColor(sub);
    e.setMinimumHeight(d(54));
    e.setFilters(new InputFilter[] {new InputFilter.LengthFilter(length)});
    e.setBackground(round(tile, 17));
    pad(e, 16, 13);
    e.setCursorVisible(true);
    e.setHighlightColor((accent & 0xffffff) | 0x66000000);
    if (e.getTextCursorDrawable() != null) e.getTextCursorDrawable().mutate().setTint(accent);
    if (e.getTextSelectHandle() != null) e.getTextSelectHandle().mutate().setTint(accent);
    if (e.getTextSelectHandleLeft() != null) e.getTextSelectHandleLeft().mutate().setTint(accent);
    if (e.getTextSelectHandleRight() != null) e.getTextSelectHandleRight().mutate().setTint(accent);
    e.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS);
    e.setSaveEnabled(false);
    return e;
  }

  void enter(View v, int dy, int delay) {
    v.setAlpha(0);
    v.setTranslationY(d(dy));
    v.animate()
        .alpha(1)
        .translationY(0)
        .setStartDelay(delay)
        .setDuration(330)
        .setInterpolator(EASE)
        .start();
  }

  static final class Switch extends View {
    final Ui u;
    float val;
    ValueAnimator anim;
    final ArgbEvaluator colors = new ArgbEvaluator();
    final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);

    public Switch(Context ctx) {
      this(new Ui(ctx), false);
    }

    Switch(Ui u, boolean on) {
      super(u.ctx);
      this.u = u;
      val = on ? 1 : 0;
      setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
    }

    void value(boolean on) {
      if (anim != null) anim.cancel();
      anim = ValueAnimator.ofFloat(val, on ? 1 : 0).setDuration(230);
      anim.setInterpolator(EASE);
      anim.addUpdateListener(
          a -> {
            val = (float) a.getAnimatedValue();
            invalidate();
          });
      anim.start();
    }

    @Override
    protected void onDraw(Canvas c) {
      float h = getHeight() / 2f;
      p.setColor((int) colors.evaluate(val, u.dark ? 0xff464646 : 0xffd7dbe8, u.primary));
      c.drawRoundRect(0, 0, getWidth(), 2 * h, h, h, p);
      p.setColor(WHITE);
      c.drawCircle(h + val * (getWidth() - 2 * h), h, h - u.d(3), p);
    }
  }
}
