package in.piko.voice;

import android.content.*;
import android.content.res.Configuration;
import android.graphics.Color;

final class KeyStyle {
  static final String[] THEMES = {"App", "Light", "AMOLED", "System"};
  static final String[] HEIGHTS = {"Short", "Regular", "Tall"};
  static final String[] SIDES = {"Left", "Full", "Right"};
  final int surface,
      key,
      aux,
      ink,
      dim,
      accent,
      action,
      pressed,
      border,
      height,
      side,
      mode,
      palette,
      step;
  final boolean dark,
      numbers,
      borders,
      touch,
      sound,
      previews,
      motion,
      correct,
      suggest,
      caps,
      period,
      hindi,
      autoplay;

  KeyStyle(Ui u) {
    SharedPreferences p = Piko.app.prefs;
    mode = Ui.pref("kbLook", 4);
    boolean system =
        (u.ctx.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK)
            == Configuration.UI_MODE_NIGHT_YES;
    dark = mode == 0 ? u.dark : (mode == 2 || mode == 3 && system);
    palette = Ui.pref("kbHue", Ui.COLORS.length + 1);
    int idx = palette == 0 ? u.palette : palette - 1;
    action = Ui.COLORS[idx];
    accent = dark ? Ui.LIGHTS[idx] : action;
    ink = dark ? Color.WHITE : 0xff171827;
    dim = dark ? 0xffb8b8bf : 0xff606475;
    surface = dark ? 0xff000000 : Ui.blend(0xffeff0f3, action, .045f);
    key = dark ? 0xff202023 : Color.WHITE;
    border = dark ? 0xff303034 : Ui.blend(surface, Ui.INK, .13f);
    aux = dark ? Ui.blend(0xff222225, action, .24f) : Ui.blend(Color.WHITE, action, .143f);
    pressed = Ui.blend(key, accent, .32f);
    height = Math.min(2, Math.max(0, p.getInt("kbHeight", 1)));
    side = Math.min(2, Math.max(0, p.getInt("kbSide", 1)));
    numbers = p.getBoolean("kbNumbers", false);
    borders = p.getBoolean("kbKeys", true);
    touch = p.getBoolean("kbHaptics", true);
    sound = p.getBoolean("kbSound", false);
    previews = p.getBoolean("kbPreview", true);
    motion =
        p.getBoolean("kbMotion", true) && android.animation.ValueAnimator.areAnimatorsEnabled();
    correct = p.getBoolean("kbCorrect", true);
    suggest = p.getBoolean("kbSuggest", true);
    caps = p.getBoolean("kbCaps", true);
    period = p.getBoolean("kbPeriod", true);
    hindi = p.getBoolean("kbHindi", true);
    autoplay =
        p.getBoolean("kbAnimateGIF", true) && android.animation.ValueAnimator.areAnimatorsEnabled();
    int h = u.ctx.getResources().getConfiguration().screenHeightDp;
    boolean land =
        u.ctx.getResources().getConfiguration().orientation == Configuration.ORIENTATION_LANDSCAPE;
    step =
        land
            ? Math.min(43, Math.max(31, (int) (h * .113f)) + 5 * (height - 1))
            : Math.min(58, Math.max(45, Math.round(h * .071f))) + 7 * (height - 1);
  }
}
