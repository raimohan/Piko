package in.piko.voice;

import static org.junit.Assert.*;
import static org.robolectric.Shadows.shadowOf;

import android.content.*;
import android.content.ClipboardManager;
import android.graphics.*;
import android.net.*;
import android.os.*;
import android.text.*;
import android.view.*;
import android.view.inputmethod.*;
import android.widget.*;
import java.io.*;
import java.time.Duration;
import java.util.*;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.android.controller.*;
import org.robolectric.annotation.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34, application = Piko.class, qualifiers = "w390dp-h844dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@LooperMode(LooperMode.Mode.PAUSED)
public class KeyboardTest {
  Piko app;
  MainActivity a;
  ActivityController<MainActivity> ac;
  MockConn ic;
  PikoBoard board;
  EditorInfo info;
  int TEXT = InputType.TYPE_CLASS_TEXT;

  static class MockConn extends BaseInputConnection {
    int action;
    Uri gif;
    String expectedType = "image/gif";

    MockConn(View target) {
      super(target, true);
    }

    public boolean performEditorAction(int code) {
      action = code;
      return true;
    }

    public boolean commitContent(InputContentInfo info, int flags, Bundle opts) {
      assertEquals(expectedType, info.getDescription().getMimeType(0));
      assertEquals(INPUT_CONTENT_GRANT_READ_URI_PERMISSION, flags);
      gif = info.getContentUri();
      return true;
    }

    String text() {
      return getEditable().toString();
    }
  }

  @Before
  public void prepare() {
    app = (Piko) RuntimeEnvironment.getApplication();
    app.prefs.edit().clear().putBoolean("updateCheck", false).apply();
    app.updates.open =
        url -> {
          throw new AssertionError("No update call in tests");
        };
    ac = Robolectric.buildActivity(MainActivity.class).setup();
    a = ac.get();
    idle();
    ic = new MockConn(a.root);
    info = new EditorInfo();
    info.packageName = "com.example.target";
    info.fieldId = 81;
    info.imeOptions = EditorInfo.IME_ACTION_SEARCH;
    info.inputType = TEXT;
    info.initialSelStart = info.initialSelEnd = 0;
    board = new PikoBoard(a, () -> ic, () -> {});
    board.begin(info, false);
    frameHost();
  }

  void frameHost() {
    a.root.addView(board, new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM));
    layout(780);
  }

  @After
  public void close() {
    board.finish();
    ac.pause().stop().destroy();
  }

  void idle() {
    shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(345));
  }

  void layout(int w) {
    board.measure(
        View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
        View.MeasureSpec.makeMeasureSpec(1640, View.MeasureSpec.AT_MOST));
    board.layout(0, 0, w, board.getMeasuredHeight());
  }

  File render(String name) throws IOException {
    File dir = new File(System.getProperty("piko.renderDir", "build/reports/piko"));
    if (!dir.isDirectory() && !dir.mkdirs()) throw new IOException("Missing output directory");
    return new File(dir, name + ".png");
  }

  void shot(String name, int width) throws Exception {
    idle();
    layout(width);
    int h = board.getHeight();
    assertTrue(h > 100);
    Bitmap b = Bitmap.createBitmap(width, h, Bitmap.Config.ARGB_8888);
    board.draw(new Canvas(b));
    try (FileOutputStream out = new FileOutputStream(render(name))) {
      b.compress(Bitmap.CompressFormat.PNG, 100, out);
    }
    b.recycle();
  }

  LetterPad.Key key(String v) {
    for (LetterPad.Key k : board.pad.keys) if (k.label.equals(v)) return k;
    throw new AssertionError("No key " + v);
  }

  void tap(String label) {
    key(label).performClick();
  }

  void type(String s) {
    for (int j = 0; j < s.length(); j++)
      tap(s.charAt(j) == ' ' ? "English" : s.substring(j, j + 1));
  }

  @Test
  public void typeAndCommit() throws Exception {
    shot("keyboard-light", 780);
    for (LetterPad.Key k : board.pad.keys) {
      assertTrue(k.getWidth() > 35);
      assertTrue(k.getHeight() >= 66);
    }
    type("teh ");
    assertEquals("the ", ic.text());
    tap("Delete");
    assertEquals("teh", ic.text());
    tap("English");
    type("best");
    tap("Search");
    assertEquals(EditorInfo.IME_ACTION_SEARCH, ic.action);
    assertEquals("the best", ic.text());
    tap("English");
    type("hel");
    assertNotNull(board.slots);
    shot("suggestions", 780);
    board.slots[0].performClick();
    assertTrue(ic.text(), ic.text().contains("hello"));
    tap("Shift");
    tap("P");
    type("iko");
    assertTrue(ic.text().endsWith("Piko"));
    tap("?123");
    tap("1");
    tap("ABC");
    assertTrue(ic.text().endsWith("1"));
    tap("Change language");
    tap("न");
    tap("म");
    tap("स");
    tap("्");
    tap("त");
    tap("े");
    assertTrue(ic.text().endsWith("नमस्ते"));
    shot("hindi", 780);
    tap("Change language");
    tap("English");
    tap("English");
    ic.commitText("👍🏽", 1);
    tap("Delete");
    assertFalse(ic.text().contains("👍"));
    app.prefs.edit().putInt("kbLook", 2).putInt("kbHue", 6).putBoolean("kbNumbers", true).apply();
    board.begin(info, false);
    shot("keyboard-amoled", 780);
    tap("7");
    assertTrue(ic.text().endsWith("7"));
  }

  @Test
  public void recordAndTarget() throws Exception {
    assertFalse(FloatService.running());
    board.owns = true;
    board.voiceConnection = ic;
    app.keysVoice.state = Session.State.RECORDING;
    board.update();
    assertNotNull(board.meter);
    for (int n = 0; n < 35; n++) board.level(.3f + (float) Math.sin(n * .5) * .26f, 2200);
    shot("voice", 780);
    app.keysVoice.state = Session.State.COMPLETE;
    app.keysVoice.result = new Piko.Entry("I’ll come today.", "", 1200, 0, 0);
    board.update();
    assertEquals("I’ll come today.", ic.text());
    assertEquals(Session.State.IDLE, app.session.state);
    assertNull(a.sheets.dialog);
    assertEquals(Session.State.IDLE, app.keysVoice.state);
    board.update();
    assertEquals("I’ll come today.", ic.text());
    board.owns = true;
    board.voiceConnection = ic;
    ic = new MockConn(a.root);
    app.keysVoice.state = Session.State.COMPLETE;
    app.keysVoice.result = new Piko.Entry("private reply", "", 500, 0, 0);
    board.update();
    assertEquals("", ic.text());
    board.owns = true;
    board.voiceConnection = ic;
    app.keysVoice.state = Session.State.RECORDING;
    board.finish();
    assertEquals(Session.State.IDLE, app.keysVoice.state);
  }

  @Test
  public void privacyAndInputs() throws Exception {
    for (int t :
        new int[] {
          TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD,
          TEXT | InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD,
          TEXT | InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD,
          InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_VARIATION_PASSWORD
        }) {
      info.inputType = t;
      board.begin(info, false);
      assertTrue(board.editor.secret);
      assertFalse(board.editor.suggestions());
      assertFalse(board.editor.voiceText("test"));
      board.speak();
      assertFalse(board.owns);
      board.open(PikoBoard.GIFS);
      assertEquals(0, board.panel);
    }
    info.inputType = InputType.TYPE_CLASS_NUMBER;
    board.begin(info, false);
    tap("9");
    tap("0");
    assertEquals("90", ic.text());
    shot("number", 640);
    info.inputType = TEXT | InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS;
    board.begin(info, false);
    tap("@");
    assertEquals("90@", ic.text());
    assertFalse(board.editor.suggestions());
    info.inputType = TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES;
    board.begin(info, false);
    tap("H");
    type("ello");
    tap("English");
    tap("English");
    assertTrue(ic.text(), ic.text().endsWith("Hello. "));
    board.open(PikoBoard.TOOLS);
    shot("tools", 780);
    board.typing(false);
    info.imeOptions = EditorInfo.IME_ACTION_SEND;
    board.begin(info, false);
    tap("Send");
    assertEquals(EditorInfo.IME_ACTION_SEND, ic.action);
  }

  @Test
  public void media() throws Exception {
    info.contentMimeTypes = new String[] {"image/*"};
    board.begin(info, false);
    board.open(PikoBoard.EMOJI);
    waitGrid();
    assertTrue(board.shelf.grid.getAdapter().getCount() > 50);
    board.shelf.grid.performItemClick(new View(a), 0, 0);
    assertEquals("😀", ic.text());
    board.open(PikoBoard.GIFS);
    waitGrid();
    assertTrue(board.shelf.grid.getAdapter().getCount() >= 50);
    layout(780);
    Thread.sleep(490);
    idle();
    shot("gifs", 780);
    board.gif(ReactionProvider.items(a).get(0));
    for (int n = 0; n < 60 && ic.gif == null; n++) {
      Thread.sleep(20);
      idle();
    }
    assertNotNull(ic.gif);
    assertEquals("in.piko.dictation.reactions", ic.gif.getAuthority());
    try (InputStream in = a.getContentResolver().openInputStream(ic.gif)) {
      assertEquals(71, in.read());
      assertEquals(73, in.read());
      assertEquals(70, in.read());
    }
    try {
      a.getContentResolver().openFileDescriptor(ic.gif, "w");
      fail("Write allowed");
    } catch (FileNotFoundException expected) {
    }
    try {
      a.getContentResolver()
          .openFileDescriptor(Uri.parse("content://in.piko.dictation.reactions/../../prefs"), "r");
      fail();
    } catch (FileNotFoundException expected) {
    }
    board.query = "laugh";
    board.open(PikoBoard.GIFS);
    waitGrid();
    assertTrue(board.shelf.grid.getCount() > 0 && board.shelf.grid.getCount() < 50);
  }

  void waitGrid() throws Exception {
    for (int i = 0; i < 40 && board.shelf.grid == null; i++) {
      Thread.sleep(30);
      idle();
    }
    assertNotNull(board.shelf.grid);
  }

  @Test
  public void setup() throws Exception {
    board.finish();
    a.root.removeView(board);
    a.top = 32;
    a.bottom = 18;
    a.showPage(0, false);
    AppearanceTest helper = new AppearanceTest();
    helper.frame(a.root, 780, 1688, "new-home");
    helper.click(a, "Piko Keyboard");
    assertEquals(5, a.page);
    helper.frame(a.root, 780, 1688, "keyboard-settings");
    helper.click(a, "AMOLED");
    helper.click(a, "Tall");
    assertEquals(2, app.prefs.getInt("kbHeight", -1));
    helper.frame(a.root, 780, 1688, "keyboard-custom");
    a.back();
    assertEquals(0, a.page);
    Intent svc = new Intent("android.view.InputMethod").setPackage(a.getPackageName());
    assertTrue(
        a.getPackageManager().queryIntentServices(svc, 0).stream()
            .anyMatch(
                x ->
                    x.serviceInfo.name.endsWith(".PikoKeyboard")
                        && "android.permission.BIND_INPUT_METHOD"
                            .equals(x.serviceInfo.permission)));
  }

  void touch(View k, int action, float x) {
    long t = SystemClock.uptimeMillis();
    MotionEvent event = MotionEvent.obtain(t, t, action, x, k.getHeight() / 2f, 0);
    k.dispatchTouchEvent(event);
    event.recycle();
  }

  @Test
  public void keysInMotion() throws Exception {
    View k = key("e");
    touch(k, 0, 30);
    assertEquals(View.VISIBLE, board.popup.getVisibility());
    touch(k, 1, 30);
    assertEquals("e", ic.text());
    assertEquals(View.GONE, board.popup.getVisibility());
    touch(k, 0, 30);
    touch(k, 3, 30);
    assertEquals("e", ic.text());
    k = key("q");
    touch(k, 0, 22);
    shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(398));
    touch(k, 1, 22);
    assertEquals("e1", ic.text());
    tap("English");
    type("piko");
    k = key("Delete");
    touch(k, 0, 55);
    touch(k, 2, -40);
    touch(k, 1, -40);
    assertEquals("e1 ", ic.text());
    tap("Change language");
    tap("Vowels");
    tap("आ");
    tap("प");
    assertTrue(ic.text(), ic.text().endsWith("आप"));
    board.open(PikoBoard.EMOJI);
    waitGrid();
    board.searchFor = PikoBoard.EMOJI;
    board.typing(false);
    type("love");
    tap("Show results");
    waitGrid();
    assertEquals("love", board.query);
    assertTrue(board.shelf.grid.getCount() > 0);
    assertEquals("e1 आप", ic.text());
    board.savedGifs();
    Intent gifIntent = shadowOf(a).getNextStartedActivity();
    assertTrue(gifIntent.getBooleanExtra("savedGifs", false));
    a.onNewIntent(gifIntent);
    idle();
    assertNotNull(a.sheets.dialog);
  }

  @Test
  @Config(sdk = {29, 35})
  public void androidKeyboardService() {
    ActivityController<KeyboardSettings> settings =
        Robolectric.buildActivity(KeyboardSettings.class).create();
    assertTrue(settings.get().isFinishing());
    assertEquals(
        KeyboardSettings.OPEN, shadowOf(settings.get()).getNextStartedActivity().getAction());
    settings.destroy();
    ServiceController<PikoKeyboard> controller =
        Robolectric.buildService(PikoKeyboard.class).create();
    PikoKeyboard service = controller.get();
    assertFalse(service.onEvaluateFullscreenMode());
    PikoBoard local = (PikoBoard) service.onCreateInputView();
    service.onStartInput(info, false);
    service.onStartInputView(info, false);
    assertTrue(local.attached);
    assertTrue(local.pad.keys.size() > 25);
    service.onFinishInputView(true);
    assertFalse(local.attached);
    service.onStartInputView(info, false);
    assertTrue(local.attached);
    service.onFinishInput();
    assertFalse(local.attached);
    controller.destroy();
  }

  static WindowInsets bars(int l, int r, int b) {
    Insets edge = Insets.of(l, 0, r, b);
    WindowInsets.Builder builder = new WindowInsets.Builder();
    if (Build.VERSION.SDK_INT >= 30) {
      builder.setInsets(WindowInsets.Type.navigationBars(), edge);
      builder.setInsetsIgnoringVisibility(WindowInsets.Type.navigationBars(), edge);
      builder.setVisible(WindowInsets.Type.navigationBars(), true);
      builder.setInsets(WindowInsets.Type.ime(), Insets.of(0, 0, 0, 809));
    } else builder.setStableInsets(edge).setSystemWindowInsets(edge);
    return builder.build();
  }

  @Test
  @Config(sdk = {29, 34, 35})
  public void safeLastRow() throws Exception {
    assertEquals(Insets.of(0, 0, 0, 108), KeyInsets.read(bars(0, 0, 108)));
    assertEquals(Insets.of(0, 0, 0, 14), KeyInsets.needed(Insets.of(0, 0, 0, 108), 0, 0, 108, 14));
    assertEquals(
        Insets.of(71, 0, 0, 62), KeyInsets.needed(Insets.of(77, 0, 40, 108), 6, 40, 60, 14));
    a.root.removeView(board);
    app.prefs.edit().putInt("kbLook", 2).putInt("kbHue", 8).apply();
    board = new PikoBoard(a, () -> ic, () -> {});
    board.keyInsets = new KeyInsets(board);
    board.begin(info, false);
    layout(924);
    int base = board.getHeight();
    for (int bottom : new int[] {108, 108, 55, 0, 128, 108}) {
      board.dispatchApplyWindowInsets(bars(0, 0, bottom));
      layout(924);
      assertEquals(base + bottom, board.getHeight());
      for (LetterPad.Key k : board.pad.keys) {
        LinearLayout line = (LinearLayout) k.getParent();
        int edge = board.area.getTop() + board.pad.getTop() + line.getTop() + k.getBottom();
        assertTrue("All keys above the system bar", edge <= board.getHeight() - bottom - 14);
      }
    }
    if (Build.VERSION.SDK_INT == 35) shot("safe-keys", 924);
    board.open(PikoBoard.CLIP);
    layout(924);
    assertEquals(base + 108, board.getHeight());
    assertEquals(122, board.getHeight() - board.area.getBottom());
    board.dispatchApplyWindowInsets(bars(55, 108, 0));
    layout(924);
    assertEquals(55, board.area.getLeft());
    assertEquals(924 - 108, board.area.getRight());
    assertEquals(base, board.getHeight());
    if (Build.VERSION.SDK_INT >= 30) {
      WindowInsets gestures =
          new WindowInsets.Builder()
              .setInsets(WindowInsets.Type.mandatorySystemGestures(), Insets.of(54, 20, 54, 41))
              .build();
      board.dispatchApplyWindowInsets(gestures);
      layout(924);
      assertEquals(41 + 14, board.getPaddingBottom());
      assertEquals(0, board.getPaddingLeft());
    }
  }

  public static final class Gallery extends ContentProvider {
    volatile int queries;
    volatile int limit = 3;

    private final File[] pictures = new File[3];

    public boolean onCreate() {
      String[] names = {"keyboard-custom", "new-home", "keyboard-settings"};
      for (int i = 0; i < names.length; i++) {
        String resource = "/keyboard/" + names[i] + ".png";
        pictures[i] = new File(getContext().getCacheDir(), names[i] + ".png");
        try (InputStream stream = Gallery.class.getResourceAsStream(resource)) {
          if (stream == null) throw new FileNotFoundException(resource);
          java.nio.file.Files.copy(
              stream, pictures[i].toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException error) {
          throw new AssertionError(error);
        }
      }
      return true;
    }

    public android.database.Cursor query(
        Uri uri, String[] columns, String where, String[] args, String sort) {
      queries++;
      android.database.MatrixCursor cursor = new android.database.MatrixCursor(Screenshots.COLUMNS);
      long now = System.currentTimeMillis() / 1000;
      for (int i = 1; i <= limit; i++)
        cursor.addRow(
            new Object[] {
              i,
              "Screenshot_" + i + ".png",
              "Pictures/Screenshots/",
              "Screenshots",
              now - 30 * i,
              "image/png"
            });
      cursor.addRow(
          new Object[] {91, "IMG_0111.png", "DCIM/Camera/", "Camera", now - 100, "image/png"});
      cursor.addRow(
          new Object[] {
            92,
            "Screenshot_OLD.png",
            "Pictures/Screenshots/",
            "Screenshots",
            now - 86405,
            "image/png"
          });
      return cursor;
    }

    public String getType(Uri uri) {
      return "image/png";
    }

    @Override
    public ParcelFileDescriptor openFile(Uri uri, String mode) throws FileNotFoundException {
      int i = (int) ContentUris.parseId(uri);
      return ParcelFileDescriptor.open(
          pictures[i % pictures.length], ParcelFileDescriptor.MODE_READ_ONLY);
    }

    public int delete(Uri u, String s, String[] a) {
      throw new UnsupportedOperationException();
    }

    public int update(Uri u, ContentValues val, String s, String[] a) {
      throw new UnsupportedOperationException();
    }

    public Uri insert(Uri u, ContentValues val) {
      throw new UnsupportedOperationException();
    }
  }

  void waitCount(ClipboardPanel panel, int count) throws Exception {
    for (int n = 0; n < 100 && panel.count != count; n++) {
      Thread.sleep(16);
      idle();
    }
    assertEquals(count, panel.count);
  }

  void enablePictures() {
    shadowOf(app).grantPermissions(Screenshots.requested());
    app.prefs.edit().putBoolean("kbScreenshots", true).apply();
    assertTrue(Screenshots.enabled(a));
    // First use of Robolectric’s native thumbnail reader must run on the test thread.
    Uri uri = ContentUris.withAppendedId(Screenshots.COLLECTION, 1);
    try {
      Bitmap sample =
          Screenshots.thumb(
              a, new Screenshots.Picture(uri, "image/png", 0), new CancellationSignal());
      assertTrue(sample.getWidth() > 0);
      assertTrue(sample.getHeight() > 0);
    } catch (IOException ex) {
      throw new AssertionError(ex);
    }
  }

  @Test
  public void screenshotPaste() throws Exception {
    Gallery gallery = Robolectric.setupContentProvider(Gallery.class, "media");
    enablePictures();
    ClipboardManager system = a.getSystemService(ClipboardManager.class);
    system.setPrimaryClip(ClipData.newPlainText("text", "See you in 10 minutes."));
    info.contentMimeTypes = new String[] {"image/*"};
    ic.expectedType = "image/png";
    board.begin(info, false);
    assertEquals(0, gallery.queries);
    board.open(PikoBoard.CLIP);
    ClipboardPanel clips = board.shelf.clipboard;
    waitCount(clips, 3);
    assertTrue(clips.watching);
    gallery.limit = 5;
    a.getContentResolver().notifyChange(Screenshots.COLLECTION, null);
    idle();
    waitCount(clips, 5);
    layout(780);
    Thread.sleep(450);
    idle();
    shot("screenshots", 780);
    assertEquals("See you in 10 minutes.", system.getPrimaryClip().getItemAt(0).getText());
    clips.strip.getChildAt(0).performClick();
    assertEquals("content://media/external/images/media/1", ic.gif.toString());
    assertEquals(0, board.panel);
    assertTrue(clips.closed);
    assertFalse(clips.watching);
    int calls = gallery.queries;
    a.getContentResolver().notifyChange(Screenshots.COLLECTION, null);
    idle();
    assertEquals(calls, gallery.queries);
    assertEquals("See you in 10 minutes.", system.getPrimaryClip().getItemAt(0).getText());
    board.open(PikoBoard.CLIP);
    clips = board.shelf.clipboard;
    waitCount(clips, 5);
    ((LinearLayout) clips.content.getChildAt(0)).getChildAt(0).performClick();
    assertEquals("See you in 10 minutes.", ic.text());
  }

  @Test
  public void screenshotControl() throws Exception {
    Gallery gallery = Robolectric.setupContentProvider(Gallery.class, "media");
    ClipboardManager cm = a.getSystemService(ClipboardManager.class);
    cm.clearPrimaryClip();
    board.open(PikoBoard.CLIP);
    idle();
    assertFalse(Screenshots.enabled(a));
    assertEquals(0, gallery.queries);
    shot("ask-screenshots", 780);
    board.screenAccess();
    Intent i = shadowOf(a).getNextStartedActivity();
    assertTrue(i.getBooleanExtra(Screenshots.SETUP, false));
    a.onNewIntent(i);
    idle();
    assertNotNull(a.sheets.dialog);
    a.sheets.dismiss();
    app.prefs.edit().putInt("kbLook", 2).putInt("kbHue", 8).apply();
    enablePictures();
    board.begin(info, false);
    board.open(PikoBoard.CLIP);
    ClipboardPanel clips = board.shelf.clipboard;
    waitCount(clips, 3);
    Thread.sleep(500);
    idle();
    shot("dark-clipboard", 780);
    clips.strip.getChildAt(0).performClick();
    assertNull(ic.gif);
    assertEquals(0, ic.text().length());
    View copy = new AppearanceTest().lookup(board, "Copy");
    assertNotNull(copy);
    copy.performClick();
    idle();
    assertTrue(cm.getPrimaryClip().getDescription().hasMimeType("image/*"));
    assertEquals(
        ContentUris.withAppendedId(Screenshots.COLLECTION, 1),
        cm.getPrimaryClip().getItemAt(0).getUri());
    board.typing(false);
    int count = gallery.queries;
    info.imeOptions = EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING;
    board.begin(info, false);
    board.open(PikoBoard.CLIP);
    idle();
    assertEquals(count, gallery.queries);
    assertNull(board.shelf.clipboard.strip);
    info.inputType = TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD;
    board.begin(info, false);
    board.open(PikoBoard.CLIP);
    assertEquals(PikoBoard.TYPE, board.panel);
    assertNull(board.shelf.clipboard);
  }

  @Test
  public void imageConversion() throws Exception {
    Gallery gallery = Robolectric.setupContentProvider(Gallery.class, "media");
    enablePictures();
    info.contentMimeTypes = new String[] {"image/jpeg"};
    ic.expectedType = "image/jpeg";
    board.begin(info, false);
    board.open(PikoBoard.CLIP);
    waitCount(board.shelf.clipboard, 3);
    board.shelf.clipboard.strip.getChildAt(0).performClick();
    for (int n = 0; n < 130 && ic.gif == null; n++) {
      Thread.sleep(20);
      idle();
    }
    assertNotNull(ic.gif);
    assertEquals("image/jpeg", a.getContentResolver().getType(ic.gif));
    try (InputStream in = a.getContentResolver().openInputStream(ic.gif)) {
      assertEquals(255, in.read());
      assertEquals(216, in.read());
    }
  }

  @Test
  public void screenshotFilter() {
    assertTrue(Screenshots.matches("IMG_201.jpg", "DCIM/Screenshots/", "Photos"));
    assertTrue(Screenshots.matches("Screen_Shot2026.webp", "DCIM/", "Photos"));
    assertTrue(Screenshots.matches("IMG_303.png", "Pictures/Screen captures/", "Photos"));
    assertFalse(Screenshots.matches("IMG_303.png", "Pictures/Camera/", "Photos"));
    assertFalse(Screenshots.matches("my screenshot collage.png", "Pictures/Camera/", "Photos"));
    assertFalse(Screenshots.supported("application/zip"));
    Gallery gallery = Robolectric.setupContentProvider(Gallery.class, "media");
    gallery.limit = 18;
    enablePictures();
    assertEquals(12, Screenshots.query(a, new CancellationSignal()).size());
    shadowOf(app).denyPermissions(android.Manifest.permission.READ_MEDIA_IMAGES);
    assertTrue(Screenshots.limited(a));
    shadowOf(app).denyPermissions(android.Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED);
    assertFalse(Screenshots.enabled(a));
    assertTrue(Screenshots.query(a, new CancellationSignal()).isEmpty());
  }
}
