package in.piko.voice;

import static org.junit.Assert.*;
import static org.robolectric.Shadows.shadowOf;

import android.graphics.*;
import android.graphics.drawable.*;
import android.os.*;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.time.Duration;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.android.controller.*;
import org.robolectric.annotation.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34, application = Piko.class, qualifiers = "w390dp-h844dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@LooperMode(LooperMode.Mode.PAUSED)
public class AppearanceTest {
  @Before
  public void offline() {
    Piko app = (Piko) RuntimeEnvironment.getApplication();
    app.prefs.edit().putBoolean("updateCheck", false).apply();
    app.updates.open =
        url -> {
          throw new AssertionError("Unexpected network request");
        };
  }

  @Test
  public void releaseBanner() throws Exception {
    Piko app = (Piko) RuntimeEnvironment.getApplication();
    String[] current = app.updates.version.split("\\.");
    String tag = "v" + current[0] + "." + current[1] + "." + (Integer.parseInt(current[2]) + 1);
    app.prefs.edit().putString("releaseTag", tag).apply();
    ActivityController<MainActivity> ctl = Robolectric.buildActivity(MainActivity.class).setup();
    MainActivity a = ctl.get();
    idle();
    assertTrue(Releases.valid(app.updates.version));
    assertEquals("Piko", a.getTitle().toString());
    assertNotNull(lookup(a.root, "Update available"));
    a.top = 32;
    a.bottom = 20;
    a.showPage(0, false);
    frame(a.root, 780, 1688, "android-update");
    click(a, "Update available");
    android.content.Intent intent = shadowOf(a).getNextStartedActivity();
    assertEquals("https://github.com/raimohan/Piko/releases/tag/" + tag, intent.getDataString());
    a.showPage(3, false);
    assertNotNull(lookup(a.root, "Check for updates"));
    app.prefs.edit().putString("releaseTag", "v0.0.0").apply();
    a.renderUpdates();
    assertNull(lookup(a.root, "Update available"));
    ctl.pause().stop().destroy();
  }

  void idle() {
    shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(490));
  }

  void frame(View v, int w, int h, String name) throws Exception {
    idle();
    v.measure(
        View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
        View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY));
    v.layout(0, 0, w, h);
    Bitmap bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
    v.draw(new Canvas(bmp));
    File directory = new File(System.getProperty("piko.renderDir", "build/reports/piko"));
    if (!directory.isDirectory() && !directory.mkdirs())
      throw new IOException("Preview directory unavailable");
    try (FileOutputStream f = new FileOutputStream(new File(directory, name + ".png"))) {
      bmp.compress(Bitmap.CompressFormat.PNG, 100, f);
    }
    bmp.recycle();
  }

  View lookup(View v, String label) {
    if (label.equals(v.getContentDescription())
        || v instanceof TextView && label.equals(((TextView) v).getText().toString())) return v;
    if (v instanceof ViewGroup) {
      ViewGroup group = (ViewGroup) v;
      for (int i = 0; i < group.getChildCount(); i++) {
        View found = lookup(group.getChildAt(i), label);
        if (found != null) return found;
      }
    }
    return null;
  }

  void click(MainActivity a, String label) {
    View v = lookup(a.root, label);
    assertNotNull(label, v);
    while (!v.isClickable() && v.getParent() instanceof View) v = (View) v.getParent();
    assertTrue(label, v.performClick());
  }

  @Test
  public void dictionary() throws Exception {
    Piko app = (Piko) RuntimeEnvironment.getApplication();
    java.util.LinkedHashMap<String, String> words = new java.util.LinkedHashMap<>();
    words.put("pee ko", "Piko");
    words.put("Shriya", "Shriya");
    words.put("ray tube", "RaiTube");
    words.put("Shekhawati", "Shekhawati");
    words.put("grokk", "Groq");
    app.writeWords(words);
    ActivityController<MainActivity> ctl = Robolectric.buildActivity(MainActivity.class).setup();
    MainActivity a = ctl.get();
    idle();
    a.top = 32;
    a.bottom = 20;
    click(a, "Dictionary");
    assertEquals(2, a.page);
    assertNotNull(lookup(a.root, "Shriya"));
    assertNotNull(lookup(a.root, "When you say “ray tube”"));
    frame(a.root, 780, 1688, "android-dictionary");
    ctl.pause().stop().destroy();
  }

  @Test
  public void render() throws Exception {
    ActivityController<MainActivity> ctl = Robolectric.buildActivity(MainActivity.class).setup();
    MainActivity a = ctl.get();
    idle();
    a.top = 32;
    a.bottom = 20;
    a.showPage(0, false);
    frame(a.root, 780, 1688, "android-home");
    click(a, "Settings");
    assertEquals(3, a.page);
    click(a, "Themes");
    assertEquals(4, a.page);
    assertTrue(lookup(a.root, "System theme").isSelected());
    assertFalse(a.u.dark);
    frame(a.root, 780, 1688, "system");
    click(a, "Dark theme");
    assertTrue(a.u.dark);
    click(a, "Jade accent");
    assertEquals(5, a.u.palette);
    assertTrue(lookup(a.root, "Jade accent").isSelected());
    assertEquals(Color.BLACK, a.u.bg);
    frame(a.root, 780, 1688, "dark");
    click(a, "Light theme");
    assertFalse(a.u.dark);
    click(a, "Cherry accent");
    frame(a.root, 780, 1688, "light");
    for (int i = 0; i < 8; i++) {
      click(a, Ui.PALETTES[i] + " accent");
      assertEquals(i, a.u.palette);
      assertEquals(Ui.COLORS[i], a.u.primary);
      assertTrue(lookup(a.root, Ui.PALETTES[i] + " accent").isSelected());
    }
    click(a, "Violet accent");
    click(a, "Dark theme");
    frame(a.root, 780, 1688, "violet");
    a.back();
    assertEquals(3, a.page);
    frame(a.root, 780, 1688, "settings");
    a.back();
    assertEquals(0, a.page);
    frame(a.root, 780, 1688, "home");
    ctl.pause().stop().destroy();
    ctl = Robolectric.buildActivity(MainActivity.class).setup();
    a = ctl.get();
    assertEquals(2, a.u.mode);
    assertEquals(1, a.u.palette);
    assertTrue(a.u.dark);
    for (int i = 0; i < 5; i++) {
      a.showPage(i, false);
      assertEquals(i, a.page);
    }
    ctl.pause().stop().destroy();
  }

  @Test
  @Config(qualifiers = "w320dp-h640dp-night-xhdpi")
  public void smallAndSystem() throws Exception {
    ActivityController<MainActivity> ctl = Robolectric.buildActivity(MainActivity.class).setup();
    MainActivity a = ctl.get();
    idle();
    a.top = 24;
    a.bottom = 16;
    a.showPage(4, false);
    assertTrue(a.u.dark);
    frame(a.root, 640, 1280, "small");
    ScrollView scroll = (ScrollView) a.stage.getChildAt(0);
    scroll.scrollTo(0, 150);
    int offset = scroll.getScrollY();
    assertTrue(offset > 0);
    click(a, "Light theme");
    idle();
    assertFalse(a.u.dark);
    assertEquals(offset, a.stage.getChildAt(0).getScrollY());
    click(a, "System theme");
    assertTrue(a.u.dark);
    ctl.pause().stop().destroy();
  }

  @Test
  @Config(
      sdk = {29, 35},
      qualifiers = "w360dp-h780dp-xhdpi")
  public void olderAndCurrent() throws Exception {
    ActivityController<MainActivity> ctl = Robolectric.buildActivity(MainActivity.class).setup();
    MainActivity a = ctl.get();
    idle();
    click(a, "Settings");
    click(a, "Themes");
    click(a, "Dark theme");
    click(a, "Teal accent");
    idle();
    assertTrue(a.u.dark);
    assertEquals(6, a.u.palette);
    assertEquals(Color.BLACK, a.u.bg);
    click(a, "Light theme");
    assertFalse(a.u.dark);
    a.back();
    assertEquals(3, a.page);
    a.sheets.select(false);
    assertTrue(a.sheets.dialog.isShowing());
    a.sheets.dismiss();
    ctl.pause().stop().destroy();
  }

  @Test
  public void bar() throws Exception {
    Piko app = (Piko) RuntimeEnvironment.getApplication();
    app.prefs.edit().putBoolean("insert", false).apply();
    org.robolectric.shadows.ShadowSettings.setCanDrawOverlays(true);
    ServiceController<FloatService> ctl = Robolectric.buildService(FloatService.class).create();
    FloatService svc = ctl.get();
    app.visible = true;
    svc.onStartCommand(new android.content.Intent(app, FloatService.class), 0, 1);
    assertTrue(FloatService.running());
    app.visible = false;
    FloatService.refresh();
    assertTrue(svc.added);
    for (int i = 0; i < 8; i++) {
      app.prefs.edit().putInt("themeColor", i).putInt("themeMode", i % 3).apply();
      FloatService.appearanceChanged();
      assertEquals(
          Ui.COLORS[i], ((GradientDrawable) svc.pill.getBackground()).getColor().getDefaultColor());
      app.session.overlay = true;
      app.session.state = Session.State.RECORDING;
      app.session.refresh();
      for (int j = 0; j < 30; j++) svc.level(.18f + .18f * (float) Math.sin(j * 1.1), 2000);
      assertEquals("0:02", svc.clock.getText().toString());
      if (i == 0) frame(svc.shell, 476, 128, "bubble");
      assertEquals(
          0xff000000, ((GradientDrawable) svc.pill.getBackground()).getColor().getDefaultColor());
      assertEquals(0xffa8b9ff, svc.wave.p.getColor());
      Art.Wave before = svc.wave;
      FloatService.appearanceChanged();
      assertSame(before, svc.wave);
      for (Session.State state :
          new Session.State[] {
            Session.State.LISTENING, Session.State.EDITING, Session.State.ERROR
          }) {
        app.session.state = state;
        app.session.refresh();
        assertEquals(
            0xff000000, ((GradientDrawable) svc.pill.getBackground()).getColor().getDefaultColor());
      }
      app.session.reset();
    }
    ctl.destroy();
  }
}
