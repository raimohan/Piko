package in.piko.voice;

import static android.view.ViewGroup.LayoutParams.*;

import android.animation.*;
import android.graphics.*;
import android.view.*;
import android.view.animation.*;
import android.widget.*;

final class Art {
  static class Sky extends View {
    final Ui u;
    final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    final Path trail = new Path(), spark = new Path(), clouds = new Path();
    final DashPathEffect dashed = new DashPathEffect(new float[] {5, 6}, 0);
    Shader sky;
    final int sceneBase;
    final Path previewClip;

    public Sky(android.content.Context ctx) {
      this(new Ui(ctx));
    }

    Sky(Ui u) {
      this(u, false);
    }

    Sky(Ui u, boolean preview) {
      super(u.ctx);
      this.u = u;
      sceneBase = preview ? u.soft : u.bg;
      previewClip = preview ? new Path() : null;
      trail.moveTo(-20, 137);
      trail.cubicTo(52, 210, 121, 140, 83, 133);
      trail.cubicTo(50, 125, 64, 213, 153, 163);
      spark.moveTo(0, -1);
      spark.cubicTo(.14f, -.26f, .26f, -.14f, 1, 0);
      spark.cubicTo(.26f, .14f, .14f, .26f, 0, 1);
      spark.cubicTo(-.14f, .26f, -.26f, .14f, -1, 0);
      spark.cubicTo(-.26f, -.14f, -.14f, -.26f, 0, -1);
      clouds.moveTo(-2, 172);
      clouds.cubicTo(29, 164, 52, 188, 51, 208);
      clouds.cubicTo(85, 194, 112, 205, 125, 229);
      clouds.cubicTo(155, 214, 174, 223, 206, 232);
      clouds.cubicTo(231, 218, 254, 215, 279, 223);
      clouds.cubicTo(292, 192, 317, 187, 334, 192);
      clouds.cubicTo(336, 154, 368, 144, 394, 153);
      clouds.lineTo(394, 285);
      clouds.lineTo(-2, 285);
      clouds.close();
      sky =
          new LinearGradient(
              0,
              0,
              0,
              265,
              preview
                  ? new int[] {u.soft, Ui.blend(u.soft, u.accent, .18f), u.soft}
                  : u.dark
                      ? new int[] {Ui.BAR, Ui.blend(Ui.BAR, u.primary, .22f), Ui.BAR}
                      : new int[] {
                        Ui.blend(Ui.WHITE, u.primary, .075f),
                        Ui.blend(Ui.WHITE, u.primary, .19f),
                        u.bg
                      },
              new float[] {0, .6f, 1},
              Shader.TileMode.CLAMP);
    }

    void star(Canvas c, float x, float y, float s, int color) {
      c.save();
      c.translate(x, y);
      c.scale(s, s * 1.2f);
      p.setColor(color);
      c.drawPath(spark, p);
      c.restore();
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldW, int oldH) {
      super.onSizeChanged(w, h, oldW, oldH);
      if (previewClip != null) {
        previewClip.reset();
        previewClip.addRoundRect(0, 0, w, h, u.d(27), u.d(27), Path.Direction.CW);
      }
    }

    @Override
    protected void onDraw(Canvas c) {
      if (previewClip != null) c.clipPath(previewClip);
      c.scale(getWidth() / 390f, getHeight() / 280f);
      p.setStyle(Paint.Style.FILL);
      p.setShader(sky);
      c.drawRect(0, 0, 390, 280, p);
      p.setShader(null);
      p.setColor(u.dark ? 0x15ffffff : 0x7cffffff);
      c.save();
      c.translate(0, -13);
      c.drawPath(clouds, p);
      c.restore();
      p.setColor(sceneBase);
      c.drawPath(clouds, p);
      p.setStyle(Paint.Style.STROKE);
      p.setStrokeWidth(2.05f);
      p.setColor(u.tint);
      p.setPathEffect(dashed);
      p.setStrokeCap(Paint.Cap.ROUND);
      c.drawPath(trail, p);
      p.setStyle(Paint.Style.FILL);
      p.setPathEffect(null);
      star(c, 118, 101, 7, 0xffffffff);
      star(c, 292, previewClip == null ? 161 : 138, 10, 0xffffb43e);
      star(c, 302, 95, 5, 0xffffffff);
      star(c, 110, 76, 3.4f, 0xffffba42);
      star(c, 265, 200, 4.5f, u.tint);
    }
  }

  static class Singer extends FrameLayout {
    final ImageView logo;
    final Ui u;
    ValueAnimator floatAnim;
    boolean live;

    public Singer(android.content.Context ctx) {
      this(new Ui(ctx), 140);
    }

    Singer(Ui u, int h) {
      super(u.ctx);
      this.u = u;
      setClipChildren(false);
      logo = u.put(this, u.bird(), h, h, Gravity.CENTER, 0, 0);
      logo.setOnClickListener(
          v -> {
            Ui.buzz(v);
            hop();
          });
      logo.setContentDescription("Piko the songbird");
      logo.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_YES);
    }

    void hop() {
      logo.animate()
          .scaleX(1.13f)
          .scaleY(1.13f)
          .rotation(-12)
          .setDuration(160)
          .withEndAction(
              () ->
                  logo.animate()
                      .rotation(0)
                      .scaleX(1f)
                      .scaleY(1f)
                      .setDuration(525)
                      .setInterpolator(new OvershootInterpolator(2f))
                      .start())
          .start();
    }

    void pause() {
      if (floatAnim != null) {
        floatAnim.cancel();
        floatAnim = null;
      }
    }

    void resume() {
      if (floatAnim != null || !ValueAnimator.areAnimatorsEnabled() || !isAttachedToWindow())
        return;
      floatAnim = ValueAnimator.ofFloat(0, (float) Math.PI * 2);
      floatAnim.setDuration(4700);
      floatAnim.setInterpolator(new LinearInterpolator());
      floatAnim.setRepeatCount(ValueAnimator.INFINITE);
      floatAnim.addUpdateListener(
          a -> {
            float t = (float) a.getAnimatedValue();
            logo.setTranslationY((float) Math.sin(t) * u.d(live ? 7 : 4));
          });
      floatAnim.start();
    }

    @Override
    protected void onVisibilityChanged(View v, int visibility) {
      super.onVisibilityChanged(v, visibility);
      if (isShown()) resume();
      else pause();
    }

    @Override
    protected void onWindowVisibilityChanged(int visibility) {
      super.onWindowVisibilityChanged(visibility);
      if (visibility == VISIBLE) resume();
      else pause();
    }

    @Override
    protected void onDetachedFromWindow() {
      pause();
      super.onDetachedFromWindow();
    }
  }

  static final class RecordingBar {
    final Wave wave;
    final TextView clock;

    RecordingBar(Ui u, LinearLayout pill, Session session) {
      ImageView cancel = u.icon(R.drawable.ic_close, Ui.WHITE);
      ImageView done = u.icon(R.drawable.ic_check, Ui.BAR);
      u.pad(cancel, 12, 12);
      u.pad(done, 12, 12);
      if (session != null) {
        cancel.setContentDescription("Cancel");
        done.setContentDescription("Done");
        cancel.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_YES);
        done.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_YES);
        u.press(cancel, 0, 28, session::reset);
        u.press(done, Ui.WHITE, 28, session::finish);
      } else done.setBackground(u.round(Ui.WHITE, 28));
      u.add(pill, cancel, 44, 44);
      wave = u.add(pill, new Wave(u, Ui.WAVE), 0, 35, 1);
      u.gap(pill, 5);
      clock =
          u.add(
              pill,
              u.centerText(
                  session == null ? "0:02" : TextRules.time(session.elapsed()), 13, Ui.WHITE),
              44,
              40);
      u.fit(clock, 9, 13);
      u.add(pill, done, 43, 43);
      u.gap(pill, 5);
    }
  }

  static class Wave extends View {
    final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    final float[] levels = new float[39];
    float level;
    int progress;
    boolean spinning;

    public Wave(android.content.Context ctx) {
      this(new Ui(ctx), new Ui(ctx).accent);
    }

    Wave(Ui u, int color) {
      super(u.ctx);
      p.setColor(color);
      p.setStrokeCap(Paint.Cap.ROUND);
    }

    void sample(float v) {
      level = level * .48f + .52f * v;
      System.arraycopy(levels, 1, levels, 0, levels.length - 1);
      levels[levels.length - 1] = level;
      invalidate();
    }

    @Override
    protected void onDraw(Canvas c) {
      float mid = getHeight() * .5f;
      int n =
          Math.min(
              39, Math.max(5, (int) (getWidth() / getResources().getDisplayMetrics().density / 5)));
      float gap = getWidth() / (float) n;
      p.setStrokeWidth(gap * .59f);
      for (int i = 0; i < n; i++) {
        float v =
            spinning
                ? .24f
                    + .22f
                        * (float) Math.sin(.49 * i - android.os.SystemClock.uptimeMillis() * .008f)
                : levels[39 - n + i] * .88f;
        float h = Math.max(.02f, Math.min(.88f, v)) * mid, x = (i + .5f) * gap;
        c.drawLine(x, mid - h, x, mid + h, p);
      }
      if (spinning && isShown() && ValueAnimator.areAnimatorsEnabled()) postInvalidateOnAnimation();
    }
  }

  static final class SideWave extends View {
    final Ui u;
    final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    final int[] heights = {3, 6, 10, 5, 16, 27, 11, 21, 38, 26, 12, 22, 13, 7, 4};

    public SideWave(android.content.Context ctx) {
      this(new Ui(ctx), false);
    }

    SideWave(Ui u, boolean reverse) {
      super(u.ctx);
      this.u = u;
      p.setStrokeCap(Paint.Cap.ROUND);
      if (reverse) setScaleX(-1);
    }

    @Override
    protected void onDraw(Canvas c) {
      float step = getWidth() / 16f, mid = getHeight() * .5f;
      p.setStrokeWidth(Math.min(u.d(3), step * .55f));
      p.setColor(u.tint);
      for (int i = 0; i < heights.length; i++) {
        float h = Math.max(0, (heights[i] * u.density - p.getStrokeWidth()) / 2);
        c.drawLine((i + 1) * step, mid - h, (i + 1) * step, mid + h, p);
      }
    }
  }
}
