package in.piko.voice;

import static android.view.ViewGroup.LayoutParams.*;

import android.content.*;
import android.database.ContentObserver;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.*;
import android.text.TextUtils;
import android.view.*;
import android.view.inputmethod.*;
import android.widget.*;
import java.util.*;

final class ClipboardPanel {
  final PikoBoard board;
  final Context c;
  final Ui u;
  final KeyStyle s;
  final ClipboardManager system;
  final LinearLayout content;
  final Handler main = new Handler(Looper.getMainLooper());
  final ContentObserver observer;
  final ClipboardManager.OnPrimaryClipChangedListener changes;
  final Runnable reload = this::draw;
  CancellationSignal tasks = new CancellationSignal();
  boolean closed, watching, busy;
  LinearLayout strip;
  int count;

  ClipboardPanel(PikoBoard board) {
    this.board = board;
    c = board.getContext();
    u = board.u;
    s = board.style;
    system = c.getSystemService(ClipboardManager.class);
    content = u.col();
    u.pad(content, 11, 4);
    changes = this::schedule;
    observer =
        new ContentObserver(main) {
          @Override
          public void onChange(boolean selfChange) {
            schedule();
          }
        };
  }

  View view() {
    ScrollView sc = new ScrollView(c);
    sc.setVerticalScrollBarEnabled(false);
    sc.addView(content, new ScrollView.LayoutParams(MATCH_PARENT, WRAP_CONTENT));
    if (system != null)
      try {
        system.addPrimaryClipChangedListener(changes);
      } catch (RuntimeException ignored) {
      }
    draw();
    return sc;
  }

  boolean live() {
    return !closed
        && board.attached
        && board.panel == PikoBoard.CLIP
        && board.editor != null
        && !board.editor.secret;
  }

  void schedule() {
    if (!live()) return;
    main.removeCallbacks(reload);
    main.postDelayed(reload, 220);
  }

  void close() {
    closed = true;
    tasks.cancel();
    main.removeCallbacksAndMessages(null);
    if (watching)
      try {
        c.getContentResolver().unregisterContentObserver(observer);
      } catch (RuntimeException ignored) {
      }
    if (system != null)
      try {
        system.removePrimaryClipChangedListener(changes);
      } catch (RuntimeException ignored) {
      }
    watching = false;
  }

  void draw() {
    if (!live()) return;
    tasks.cancel();
    tasks = new CancellationSignal();
    content.removeAllViews();
    count = 0;
    current();
    if (board.editor.privateMode) {
      u.gap(content, 15);
      u.add(content, u.centerText("Screenshots are hidden in private fields.", 14, s.dim));
      return;
    }
    if (!Screenshots.enabled(c)) {
      u.gap(content, 9);
      LinearLayout card = u.add(content, u.row(), MATCH_PARENT, WRAP_CONTENT);
      u.pad(card, 13, 14);
      board.click(card, s.key, board::screenAccess);
      u.add(card, u.icon(R.drawable.ic_screen, s.accent), 25, 25);
      u.gap(card, 11);
      LinearLayout info = u.add(card, u.col(), 0, WRAP_CONTENT, 1);
      u.add(info, u.txt("Show recent screenshots", 15, s.ink));
      u.gap(info, 4);
      u.add(info, u.txt("See captures from the last 24 hours.", 12, s.dim));
      u.gap(card, 6);
      u.add(card, u.icon(R.drawable.ic_forward, s.accent), 20, 20);
      return;
    }
    if (!watching) {
      try {
        c.getContentResolver().registerContentObserver(Screenshots.COLLECTION, true, observer);
        watching = true;
      } catch (RuntimeException ignored) {
      }
    }
    LinearLayout label = u.add(content, u.row(), MATCH_PARENT, 39);
    u.pad(label, 5, 0);
    TextView title = u.add(label, u.txt("Recent screenshots", 14, s.ink), 0, WRAP_CONTENT, 1);
    u.fit(title, 11, 14);
    if (Screenshots.limited(c)) {
      TextView more = u.add(label, u.centerText("Select more", 13, s.accent), WRAP_CONTENT, 38);
      u.pad(more, 8, 1);
      board.click(more, 0, board::screenAccess);
    } else u.add(label, u.txt("Last 24h", 12, s.dim), WRAP_CONTENT, WRAP_CONTENT);
    int height = Math.max(80, Math.min(130, board.bodyHeight - 111));
    FrameLayout stage = u.add(content, new FrameLayout(c), MATCH_PARENT, height);
    TextView state =
        u.put(
            stage,
            u.centerText("Loading screenshots…", 13, s.dim),
            MATCH_PARENT,
            MATCH_PARENT,
            Gravity.CENTER,
            0,
            0);
    state.setBackground(u.round(s.key, 16));
    u.pad(state, 10, 4);
    HorizontalScrollView scroll =
        u.put(stage, new HorizontalScrollView(c), MATCH_PARENT, MATCH_PARENT, Gravity.START, 0, 0);
    scroll.setHorizontalScrollBarEnabled(false);
    strip = u.row();
    scroll.addView(strip, new HorizontalScrollView.LayoutParams(WRAP_CONTENT, MATCH_PARENT));
    final CancellationSignal job = tasks;
    ReactionProvider.worker.execute(
        () -> {
          if (job.isCanceled()) return;
          try {
            List<Screenshots.Picture> items = Screenshots.query(c, job);
            main.post(
                () -> {
                  if (!live() || job.isCanceled()) return;
                  if (items.isEmpty()) {
                    state.setText(
                        Screenshots.limited(c)
                            ? "No recent screenshots selected."
                            : "Screenshots you take will appear here for 24 hours.");
                    return;
                  }
                  state.setVisibility(View.GONE);
                  for (Screenshots.Picture pic : items) tile(pic, height);
                  count = items.size();
                });
          } catch (RuntimeException problem) {
            main.post(
                () -> {
                  if (live() && !job.isCanceled())
                    state.setText("Couldn’t load screenshots. Check photo access in settings.");
                });
          }
        });
  }

  void current() {
    ClipData clip = null;
    try {
      if (system != null) clip = system.getPrimaryClip();
    } catch (RuntimeException ignored) {
    }
    ClipData.Item item = clip == null || clip.getItemCount() == 0 ? null : clip.getItemAt(0);
    String text = item == null || item.getText() == null ? "" : item.getText().toString();
    Uri uri = item == null ? null : item.getUri();
    ClipDescription desc = clip == null ? null : clip.getDescription();
    boolean hidden =
        desc != null
            && desc.getExtras() != null
            && desc.getExtras().getBoolean("android.content.extra.IS_SENSITIVE", false);
    boolean image =
        uri != null
            && "content".equals(uri.getScheme())
            && desc != null
            && desc.hasMimeType("image/*");
    LinearLayout line = u.add(content, u.row(), MATCH_PARENT, 57);
    u.pad(line, 5, 2);
    if (text.isEmpty() && !image) {
      line.setBackground(u.round(s.key, 17));
      u.pad(line, 14, 0);
      u.add(line, u.icon(R.drawable.ic_clip, s.dim), 21, 21);
      u.gap(line, 10);
      u.add(line, u.txt("Your copied text will appear here.", 13, s.dim), 0, WRAP_CONTENT, 1);
      return;
    }
    LinearLayout preview = u.add(line, u.row(), 0, MATCH_PARENT, 1);
    u.pad(preview, 8, 3);
    Screenshots.Picture picture = null;
    if (image) {
      String type = "image/*";
      for (int i = 0; i < desc.getMimeTypeCount(); i++)
        if (desc.getMimeType(i).startsWith("image/")) {
          type = desc.getMimeType(i);
          break;
        }
      picture = new Screenshots.Picture(uri, type, 0);
      if (!hidden) {
        ImageView thumb = u.add(preview, new ImageView(c), 37, 43);
        thumb.setScaleType(ImageView.ScaleType.FIT_CENTER);
        load(thumb, picture);
      } else u.add(preview, u.icon(R.drawable.ic_privacy, s.dim), 21, 21);
    } else
      u.add(preview, u.icon(hidden ? R.drawable.ic_privacy : R.drawable.ic_clip, s.accent), 21, 21);
    u.gap(preview, 9);
    String label =
        hidden
            ? "Sensitive content"
            : image ? "Copied image" : text.substring(0, Math.min(text.length(), 380));
    TextView sample = u.add(preview, u.txt(label, 14, s.ink), 0, WRAP_CONTENT, 1);
    sample.setMaxLines(2);
    sample.setEllipsize(TextUtils.TruncateAt.END);
    u.gap(preview, 6);
    u.add(preview, u.txt("Paste", 13, s.accent), WRAP_CONTENT, WRAP_CONTENT);
    u.gap(preview, 3);
    final Screenshots.Picture active = picture;
    board.click(
        preview,
        0,
        () -> {
          if (active != null) insert(active);
          else if (board.editor.commit(text)) board.typing(true);
          else board.message("This field doesn’t accept text.");
        });
    ImageView clear = u.add(line, u.icon(R.drawable.ic_close, s.dim), 39, 41);
    u.pad(clear, 10, 10);
    clear.setContentDescription("Clear clipboard");
    clear.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_YES);
    board.click(
        clear,
        0,
        () -> {
          try {
            system.clearPrimaryClip();
            draw();
          } catch (RuntimeException ex) {
            board.message("Couldn’t clear the clipboard.");
          }
        });
    line.setBackground(u.round(s.key, 17));
  }

  void tile(Screenshots.Picture pic, int height) {
    int width = Math.max(69, Math.min(105, Math.round(height * .735f)));
    FrameLayout box = u.add(strip, new FrameLayout(c), width, MATCH_PARENT);
    u.gap(strip, 8);
    GradientDrawable surface = u.round(s.key, 14);
    surface.setStroke(Math.max(1, u.d(.65f)), s.border);
    box.setBackground(surface);
    box.setClipToOutline(true);
    ImageView im = u.put(box, new ImageView(c), MATCH_PARENT, MATCH_PARENT, Gravity.CENTER, 0, 0);
    im.setScaleType(ImageView.ScaleType.FIT_CENTER);
    u.pad(im, 3, 4);
    im.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
    TextView time =
        u.put(
            box,
            u.centerText(
                android.text.format.DateFormat.getTimeFormat(c)
                    .format(new Date(pic.seconds * 1000)),
                10,
                Color.WHITE),
            WRAP_CONTENT,
            19,
            Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL,
            0,
            0);
    FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) time.getLayoutParams();
    lp.bottomMargin = u.d(5);
    time.setBackground(u.round(0xc217171a, 9));
    u.pad(time, 6, 0);
    box.setContentDescription(
        "Paste screenshot from " + time.getText() + ". Hold for Copy and Share.");
    box.setForeground(
        new android.graphics.drawable.RippleDrawable(
            android.content.res.ColorStateList.valueOf(s.pressed), null, u.round(Color.WHITE, 14)));
    box.setFocusable(true);
    box.setOnClickListener(
        v -> {
          if (!live()) return;
          board.feedback(android.media.AudioManager.FX_KEY_CLICK);
          insert(pic);
        });
    box.setOnLongClickListener(
        v -> {
          if (live()) options(pic, false);
          return true;
        });
    load(im, pic);
  }

  void load(ImageView image, Screenshots.Picture pic) {
    CancellationSignal job = tasks;
    android.graphics.drawable.Drawable placeholder = c.getDrawable(R.drawable.ic_screen).mutate();
    placeholder.setTint(s.dim);
    image.setImageDrawable(placeholder);
    ReactionProvider.worker.execute(
        () -> {
          if (job.isCanceled()) return;
          try {
            Bitmap b = Screenshots.thumb(c, pic, job);
            main.post(
                () -> {
                  if (live() && !job.isCanceled()) image.setImageBitmap(b);
                });
          } catch (Exception ignored) {
          }
        });
  }

  static boolean accepts(EditorInfo field, String type) {
    if (field.contentMimeTypes == null || type == null || type.contains("*")) return false;
    for (String mime : field.contentMimeTypes)
      if (mime != null && ClipDescription.compareMimeTypes(type, mime)) return true;
    return false;
  }

  void insert(Screenshots.Picture pic) {
    if (!live() || busy) return;
    final InputConnection target = board.connection.current();
    if (target == null) {
      board.message("Choose a text field first.");
      return;
    }
    if (accepts(board.editor.info, pic.type)) {
      send(pic, target);
      return;
    }
    String type =
        accepts(board.editor.info, "image/png")
            ? "image/png"
            : accepts(board.editor.info, "image/jpeg") ? "image/jpeg" : null;
    if (type == null) {
      options(pic, true);
      return;
    }
    busy = true;
    board.message("Preparing image…");
    ReactionProvider.worker.execute(
        () -> {
          try {
            Screenshots.Picture copy = ReactionProvider.convert(c, pic, type);
            main.post(
                () -> {
                  if (!live()) return;
                  busy = false;
                  if (target != board.connection.current()) {
                    board.toolbar();
                    return;
                  }
                  send(copy, target);
                });
          } catch (Exception ex) {
            main.post(
                () -> {
                  if (live()) {
                    busy = false;
                    board.message("Image unavailable. Check photo access.");
                  }
                });
          }
        });
  }

  void send(Screenshots.Picture pic, InputConnection target) {
    if (!live() || target != board.connection.current()) return;
    try {
      ClipDescription desc = new ClipDescription("Piko image", new String[] {pic.type});
      target.finishComposingText();
      if (target.commitContent(
          new InputContentInfo(pic.uri, desc, null),
          InputConnection.INPUT_CONTENT_GRANT_READ_URI_PERMISSION,
          null)) {
        if (live()) board.typing(true);
        return;
      }
    } catch (RuntimeException ignored) {
    }
    if (live()) options(pic, true);
  }

  void options(Screenshots.Picture picture, boolean unsupported) {
    board.cleanTop();
    board.topText(unsupported ? "Can’t paste here" : "Image", s.dim, 2, null);
    board.topText(
        "Copy",
        s.accent,
        1,
        () -> {
          try {
            system.setPrimaryClip(
                new ClipData(
                    "Piko image", new String[] {picture.type}, new ClipData.Item(picture.uri)));
            board.message("Image copied");
          } catch (RuntimeException ex) {
            board.message("Couldn’t copy this image.");
          }
        });
    board.topText(
        "Share",
        s.accent,
        1,
        () -> {
          try {
            Intent send =
                new Intent(Intent.ACTION_SEND)
                    .setType(picture.type)
                    .putExtra(Intent.EXTRA_STREAM, picture.uri)
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            send.setClipData(
                new ClipData(
                    "Piko image", new String[] {picture.type}, new ClipData.Item(picture.uri)));
            c.startActivity(
                Intent.createChooser(send, "Share image")
                    .addFlags(
                        Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_GRANT_READ_URI_PERMISSION));
            board.toolbar();
          } catch (Exception ex) {
            board.message("Couldn’t share this image.");
          }
        });
    board.tool(R.drawable.ic_close, "Dismiss image actions", board::toolbar);
  }
}
