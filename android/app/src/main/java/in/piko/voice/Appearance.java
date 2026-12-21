package in.piko.voice;

import static android.view.ViewGroup.LayoutParams.*;
import static in.piko.voice.Ui.*;

import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.view.*;
import android.widget.*;

final class Appearance {
  static void show(MainActivity a, LinearLayout body) {
    Ui u = a.u;
    LinearLayout header = u.add(body, u.row());
    u.add(
        header,
        u.iconButton(
            R.drawable.ic_back, "Back to settings", u.ink, u.card, () -> a.showPage(3, true)),
        46,
        46);
    u.gap(header, 14);
    u.add(header, u.title("Themes", 28));
    u.gap(body, 20);
    preview(a, body);
    u.gap(body, 24);
    u.add(body, u.title("Appearance", 19));
    u.gap(body, 13);
    LinearLayout modes = u.add(body, u.row());
    for (int i = 0; i < MODES.length; i++) {
      int id = i;
      boolean chosen = id == u.mode;
      if (i > 0) u.gap(modes, 10);
      LinearLayout option = u.add(modes, u.center(), 0, WRAP_CONTENT, 1);
      u.pad(option, 2, 15, 2, 13);
      u.add(option, new ModeIcon(u, i, chosen), 30, 30);
      u.gap(option, 9);
      TextView label = u.add(option, u.centerText(MODES[i], 15, chosen ? u.accent : u.ink));
      u.fit(label, 11, 15);
      u.press(option, chosen ? u.soft : u.card, 20, () -> a.chooseAppearance(id, u.palette));
      if (chosen) {
        GradientDrawable edge = u.round(Color.TRANSPARENT, 20);
        edge.setStroke(u.d(1.6f), u.accent);
        option.setForeground(edge);
      }
      option.setContentDescription(MODES[i] + " theme");
      option.setSelected(chosen);
    }
    u.gap(body, 24);
    u.add(body, u.title("Accent colour", 19));
    u.gap(body, 13);
    LinearLayout swatches = u.add(body, u.col());
    swatches.setBackground(u.round(u.card, 24));
    u.pad(swatches, 5, 9);
    for (int start = 0; start < COLORS.length; start += 4) {
      LinearLayout row = u.add(swatches, u.row());
      for (int i = start; i < start + 4; i++) {
        int id = i;
        boolean chosen = id == u.palette;
        LinearLayout option = u.add(row, u.center(), 0, WRAP_CONTENT, 1);
        u.pad(option, 0, 7);
        FrameLayout ring = u.add(option, new FrameLayout(a), 48, 48);
        View disk = u.put(ring, new View(a), 36, 36, Gravity.CENTER, 0, 0);
        disk.setBackground(u.round(COLORS[i], 22));
        if (chosen) {
          GradientDrawable edge = u.round(Color.TRANSPARENT, 24);
          edge.setStroke(u.d(2), u.accent);
          ring.setBackground(edge);
          u.put(ring, u.icon(R.drawable.ic_check, WHITE), 22, 22, Gravity.CENTER, 0, 0);
        }
        u.gap(option, 4);
        TextView label = u.add(option, u.centerText(PALETTES[i], 13, chosen ? u.accent : u.sub));
        u.fit(label, 10, 13);
        u.press(option, 0, 17, () -> a.chooseAppearance(u.mode, id));
        option.setContentDescription(PALETTES[i] + " accent");
        option.setSelected(chosen);
      }
    }
    u.gap(body, 16);
    u.add(body, u.centerText("The recording bar stays black in every theme.", 13, u.sub));
  }

  // A non-interactive preview uses exactly the same waveform and layout as the overlay.
  static void preview(MainActivity a, LinearLayout body) {
    Ui u = a.u;
    FrameLayout canvas = u.add(body, new FrameLayout(a), MATCH_PARENT, 173);
    canvas.setBackground(u.round(u.soft, 27));

    canvas.setContentDescription("Preview of the recording bar");
    canvas.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_YES);
    FrameLayout art =
        u.put(canvas, new FrameLayout(a), MATCH_PARENT, MATCH_PARENT, Gravity.CENTER, 0, 0);
    art.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
    u.put(art, new Art.Sky(u, true), MATCH_PARENT, MATCH_PARENT, Gravity.CENTER, 0, 0);
    a.bird =
        u.put(art, new Art.Singer(u, 90), 104, 104, Gravity.TOP | Gravity.CENTER_HORIZONTAL, 0, 0);
    a.bird.logo.setOnClickListener(null);
    a.bird.logo.setClickable(false);
    LinearLayout pill =
        u.put(art, u.row(), 226, 52, Gravity.CENTER_HORIZONTAL | Gravity.BOTTOM, 0, 18);
    pill.setGravity(Gravity.CENTER);
    pill.setBackground(u.round(BAR, 40));
    pill.setElevation(u.d(4));
    Art.RecordingBar demo = new Art.RecordingBar(u, pill, null);
    demo.wave.spinning = true;
  }

  private static final class ModeIcon extends View {
    final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    final int mode;
    final Path crescent = new Path();

    ModeIcon(Ui u, int mode, boolean selected) {
      super(u.ctx);
      this.mode = mode;
      p.setColor(selected ? u.accent : u.ink);
      p.setStrokeCap(Paint.Cap.ROUND);
      p.setStrokeJoin(Paint.Join.ROUND);
      p.setStrokeWidth(2.15f);
      crescent.moveTo(21.6f, 13.6f);
      crescent.cubicTo(19.2f, 22.6f, 6.3f, 23.7f, 3.1f, 14.9f);
      crescent.cubicTo(.6f, 8.4f, 5.9f, 2.2f, 11.4f, 2.4f);
      crescent.cubicTo(8.2f, 8.8f, 14.2f, 16.5f, 21.6f, 13.6f);
      crescent.close();
    }

    @Override
    protected void onDraw(Canvas canvas) {
      canvas.scale(getWidth() / 24f, getHeight() / 24f);
      p.setStyle(Paint.Style.STROKE);
      if (mode == 0) {
        canvas.drawCircle(12, 12, 9.25f, p);
        p.setStyle(Paint.Style.FILL);
        canvas.drawArc(2.75f, 2.75f, 21.25f, 21.25f, 90, 180, true, p);
      } else if (mode == 1) {
        canvas.drawCircle(12, 12, 4.7f, p);
        for (int i = 0; i < 8; i++) {
          canvas.drawLine(12, 1.7f, 12, 3.7f, p);
          canvas.rotate(45, 12, 12);
        }
      } else canvas.drawPath(crescent, p);
    }
  }
}
