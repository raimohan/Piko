package in.piko.voice;

import android.content.*;
import android.database.*;
import android.graphics.*;
import android.graphics.drawable.*;
import android.net.Uri;
import android.os.*;
import android.provider.OpenableColumns;
import android.widget.ImageView;
import java.io.*;
import java.util.*;
import java.util.concurrent.*;

// Only individual GIFs explicitly picked by the user receive a one-item URI.
public final class ReactionProvider extends ContentProvider {
  static final String AUTH = "in.piko.dictation.reactions";
  static final ExecutorService worker = Executors.newFixedThreadPool(2);
  static final String FORMAT = "image/gif";

  static final class Item {
    final String id, group, keywords;
    final File source;

    Item(String line) {
      String[] parts = line.split("\\|");
      id = parts[0];
      group = parts[1];
      keywords = parts[2];
      source = null;
    }

    Item(File file) {
      id = file.getName();
      group = "Mine";
      keywords = label(file);
      source = file;
    }
  }

  static File dir(Context c) {
    return new File(c.getFilesDir(), "my_gifs");
  }

  static List<File> files(Context c) {
    File[] all = dir(c).listFiles((d, n) -> n.matches("[a-f0-9]{32}_.{1,55}\\.gif"));
    if (all == null) return Collections.emptyList();
    Arrays.sort(all, (a, b) -> Long.compare(b.lastModified(), a.lastModified()));
    return Arrays.asList(all);
  }

  static String label(File f) {
    return f.getName().substring(33, f.getName().length() - 4);
  }

  static void remove(Context c, File f) {
    if (f.getParentFile().equals(dir(c))) f.delete();
  }

  static ArrayList<Item> items(Context c) {
    ArrayList<Item> result = new ArrayList<>();
    for (File f : files(c)) result.add(new Item(f));
    try (BufferedReader r =
        new BufferedReader(new InputStreamReader(c.getAssets().open("reactions.txt"), "UTF-8"))) {
      for (String line; (line = r.readLine()) != null; )
        if (!line.isEmpty()) result.add(new Item(line));
    } catch (IOException ignored) {
    }
    return result;
  }

  static String id() {
    return UUID.randomUUID().toString().replace("-", "");
  }

  static void copy(InputStream data, File f) throws IOException {
    try (InputStream in = data;
        OutputStream out = new BufferedOutputStream(new FileOutputStream(f))) {
      if (in == null) throw new IOException();
      byte[] buf = new byte[16384];
      int count = 0;
      for (int n; (n = in.read(buf)) != -1; ) {
        count += n;
        if (count > 8388608) throw new IOException("Too large");
        out.write(buf, 0, n);
      }
    }
  }

  static String save(Context c, Uri uri) {
    if (!ContentResolver.SCHEME_CONTENT.equals(uri.getScheme()) || AUTH.equals(uri.getAuthority()))
      return "Choose a GIF from your files.";
    if (files(c).size() >= 30) return "Remove a saved GIF first. Piko keeps up to 30.";
    File temp = null;
    try {
      ContentResolver resolver = c.getContentResolver();
      String name = "My GIF";
      try (Cursor cur =
          resolver.query(uri, new String[] {OpenableColumns.DISPLAY_NAME}, null, null, null)) {
        if (cur != null && cur.moveToFirst() && cur.getString(0) != null)
          name =
              cur.getString(0)
                  .replaceFirst("(?i)\\.gif$", "")
                  .replaceAll("[^\\p{L}\\p{M}\\p{N} _-]", " ")
                  .trim();
      } catch (Exception ignored) {
      }
      if (name.isEmpty()) name = "My GIF";
      if (name.length() > 45) name = name.substring(0, 45);
      dir(c).mkdirs();
      temp = File.createTempFile("new", ".part", dir(c));
      copy(resolver.openInputStream(uri), temp);
      try (FileInputStream input = new FileInputStream(temp)) {
        byte[] header = new byte[6];
        if (input.read(header) != 6 || !new String(header, "US-ASCII").matches("GIF8[79]a"))
          return "Choose a GIF file.";
      }
      BitmapFactory.Options opts = new BitmapFactory.Options();
      opts.inJustDecodeBounds = true;
      BitmapFactory.decodeFile(temp.getPath(), opts);
      if (opts.outWidth < 1 || opts.outHeight < 1 || opts.outWidth > 2048 || opts.outHeight > 2048)
        return "Use a GIF up to 2048 × 2048.";
      Drawable frame =
          ImageDecoder.decodeDrawable(
              ImageDecoder.createSource(temp),
              (d, i, s) ->
                  d.setTargetSampleSize(
                      Math.max(1, Math.max(opts.outHeight, opts.outWidth) / 128)));
      if (!(frame instanceof AnimatedImageDrawable)) return "Choose an animated GIF.";
      if (!temp.renameTo(new File(dir(c), id() + "_" + name + ".gif"))) throw new IOException();
      return "Saved to GIFs · Mine";
    } catch (Exception e) {
      return "Couldn’t add that GIF. Choose an animation under 8 MB.";
    } finally {
      if (temp != null) temp.delete();
    }
  }

  static void thumbnail(ImageView v, File f) {
    load(v, new Item(f), false);
  }

  static void stop(ImageView image) {
    Drawable old = image.getDrawable();
    if (old instanceof AnimatedImageDrawable) ((AnimatedImageDrawable) old).stop();
    image.setTag(null);
    image.setImageDrawable(null);
  }

  static void load(ImageView view, Item item, boolean play) {
    stop(view);
    view.setTag(item);
    worker.execute(
        () -> {
          if (view.getTag() != item) return;
          try {
            ImageDecoder.Source src =
                item.source == null
                    ? ImageDecoder.createSource(
                        Piko.app.getAssets(), "reactions/" + item.id + ".gif")
                    : ImageDecoder.createSource(item.source);
            ImageDecoder.OnHeaderDecodedListener scale =
                (decoder, info, s) -> {
                  android.util.Size sz = info.getSize();
                  int max = Math.max(sz.getWidth(), sz.getHeight());
                  if (max > 192)
                    decoder.setTargetSize(
                        Math.max(1, sz.getWidth() * 192 / max),
                        Math.max(1, sz.getHeight() * 192 / max));
                };
            Drawable image =
                play
                    ? ImageDecoder.decodeDrawable(src, scale)
                    : new BitmapDrawable(
                        Piko.app.getResources(), ImageDecoder.decodeBitmap(src, scale));
            Piko.app.session.main.post(
                () -> {
                  if (view.getTag() != item) return;
                  view.setImageDrawable(image);
                  if (image instanceof AnimatedImageDrawable && view.isAttachedToWindow())
                    ((AnimatedImageDrawable) image).start();
                });
          } catch (Exception ignored) {
          }
        });
  }

  static File sent(Context c) {
    return new File(c.getCacheDir(), "reactions");
  }

  static File tempFolder(Context c) {
    File folder = sent(c);
    folder.mkdirs();
    File[] old = folder.listFiles();
    if (old != null)
      for (File f : old) if (System.currentTimeMillis() - f.lastModified() > 86400000L) f.delete();
    return folder;
  }

  // Match the receiving editor's MIME type only when it can't take the original image.
  static Screenshots.Picture convert(Context c, Screenshots.Picture original, String mime)
      throws IOException {
    boolean png = "image/png".equals(mime);
    if (!png && !"image/jpeg".equals(mime)) throw new IOException();
    File out = new File(tempFolder(c), id() + (png ? ".png" : ".jpg"));
    Bitmap image =
        ImageDecoder.decodeBitmap(
            ImageDecoder.createSource(c.getContentResolver(), original.uri),
            (decoder, info, source) -> {
              decoder.setAllocator(ImageDecoder.ALLOCATOR_SOFTWARE);
              int w = info.getSize().getWidth(), h = info.getSize().getHeight();
              double ratio =
                  Math.max(Math.max(w, h) / 8192.0, Math.sqrt((double) w * h / 6000000.0));
              if (ratio > 1)
                decoder.setTargetSize(
                    Math.max(1, (int) (w / ratio)), Math.max(1, (int) (h / ratio)));
            });
    boolean written = false;
    try {
      try (OutputStream stream = new BufferedOutputStream(new FileOutputStream(out))) {
        if (!image.compress(
            png ? Bitmap.CompressFormat.PNG : Bitmap.CompressFormat.JPEG, 95, stream))
          throw new IOException();
      }
      written = true;
    } finally {
      image.recycle();
      if (!written) out.delete();
    }
    Uri uri = new Uri.Builder().scheme("content").authority(AUTH).appendPath(out.getName()).build();
    return new Screenshots.Picture(uri, mime, original.seconds);
  }

  static Uri share(Context c, Item item) throws IOException {
    File folder = tempFolder(c);
    File f = new File(folder, id() + ".gif");
    copy(
        item.source != null
            ? new FileInputStream(item.source)
            : c.getAssets().open("reactions/" + item.id + ".gif"),
        f);
    return new Uri.Builder().scheme("content").authority(AUTH).appendPath(f.getName()).build();
  }

  private File file(Uri u) {
    if (!AUTH.equals(u.getAuthority())
        || u.getPathSegments().size() != 1
        || !u.getLastPathSegment().matches("[a-f0-9]{32}\\.(gif|png|jpg)")) return null;
    File f = new File(sent(getContext()), u.getLastPathSegment());
    return f.isFile() ? f : null;
  }

  @Override
  public boolean onCreate() {
    return true;
  }

  @Override
  public String getType(Uri u) {
    String name = u.getLastPathSegment();
    if (name == null) return null;
    if (name.endsWith(".png")) return "image/png";
    if (name.endsWith(".jpg")) return "image/jpeg";
    return name.endsWith(".gif") ? FORMAT : null;
  }

  @Override
  public ParcelFileDescriptor openFile(Uri u, String mode) throws FileNotFoundException {
    File f = file(u);
    if (f == null || !"r".equals(mode)) throw new FileNotFoundException();
    return ParcelFileDescriptor.open(f, ParcelFileDescriptor.MODE_READ_ONLY);
  }

  @Override
  public Cursor query(Uri u, String[] projection, String sel, String[] args, String sort) {
    String[] columns =
        projection == null
            ? new String[] {OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE}
            : projection;
    MatrixCursor cursor = new MatrixCursor(columns);
    File f = file(u);
    if (f != null) {
      MatrixCursor.RowBuilder r = cursor.newRow();
      for (String col : columns)
        if (OpenableColumns.DISPLAY_NAME.equals(col)) r.add("Piko" + f.getName().substring(32));
        else if (OpenableColumns.SIZE.equals(col)) r.add(f.length());
        else r.add(null);
    }
    return cursor;
  }

  @Override
  public Uri insert(Uri u, ContentValues v) {
    throw new UnsupportedOperationException();
  }

  @Override
  public int update(Uri u, ContentValues v, String s, String[] a) {
    throw new UnsupportedOperationException();
  }

  @Override
  public int delete(Uri u, String s, String[] a) {
    throw new UnsupportedOperationException();
  }
}
