package in.piko.voice;

import static android.view.ViewGroup.LayoutParams.*;

import android.content.*;
import android.graphics.*;
import android.graphics.drawable.*;
import android.view.*;
import android.view.inputmethod.*;
import android.widget.*;
import java.io.*;
import java.util.*;

final class MediaShelf {
  final PikoBoard board;
  final Piko app;
  final KeyStyle s;
  final Ui u;
  final Context c;
  int generation;
  GridView grid;
  ClipboardPanel clipboard;
  static volatile List<Symbol> emoji;

  static final class Symbol {
    final String glyph, group, name;

    Symbol(String line) {
      String[] parts = line.split("\\|", 3);
      glyph = parts[0];
      group = parts[1];
      name = parts[2];
    }
  }

  MediaShelf(PikoBoard board) {
    this.board = board;
    app = board.app;
    s = board.style;
    u = board.u;
    c = board.getContext();
  }

  void stop() {
    generation++;
    if (clipboard != null) {
      clipboard.close();
      clipboard = null;
    }
    if (grid != null) {
      for (int i = 0; i < grid.getChildCount(); i++) {
        View child = grid.getChildAt(i);
        if (child instanceof ImageView) ReactionProvider.stop((ImageView) child);
      }
      grid.setAdapter(null);
      grid = null;
    }
  }

  View view(int panel) {
    if (panel == PikoBoard.CLIP) {
      clipboard = new ClipboardPanel(board);
      return clipboard.view();
    }
    if (panel == PikoBoard.TOOLS) return tools();
    boolean gifs = panel == PikoBoard.GIFS;
    int token = generation;
    LinearLayout holder = u.col();
    u.add(
        holder,
        u.centerText(gifs ? "Loading GIFs…" : "Loading emoji…", 14, s.dim),
        MATCH_PARENT,
        MATCH_PARENT);
    ReactionProvider.worker.execute(
        () -> {
          if (!gifs && emoji == null) {
            ArrayList<Symbol> all = new ArrayList<>();
            try (BufferedReader reader =
                new BufferedReader(
                    new InputStreamReader(app.getAssets().open("emoji.txt"), "UTF-8"))) {
              for (String line; (line = reader.readLine()) != null; ) all.add(new Symbol(line));
            } catch (Exception ignored) {
            }
            emoji = all;
          }
          List<ReactionProvider.Item> files = gifs ? ReactionProvider.items(app) : null;
          board.main.post(
              () -> {
                if (token != generation || !board.attached) return;
                holder.removeAllViews();
                build(holder, files);
              });
        });
    return holder;
  }

  ImageView tile() {
    ImageView image = new ImageView(c);
    image.addOnAttachStateChangeListener(
        new View.OnAttachStateChangeListener() {
          public void onViewAttachedToWindow(View v) {
            if (image.getDrawable() instanceof AnimatedImageDrawable)
              ((AnimatedImageDrawable) image.getDrawable()).start();
          }

          public void onViewDetachedFromWindow(View v) {
            if (image.getDrawable() instanceof AnimatedImageDrawable)
              ((AnimatedImageDrawable) image.getDrawable()).stop();
          }
        });
    return image;
  }

  void build(LinearLayout out, List<ReactionProvider.Item> files) {
    boolean gifs = files != null;
    String[] categories =
        gifs
            ? new String[] {"All", "Mine", "Laugh", "Love", "Hey", "Yay", "Mood"}
            : new String[] {
              "Faces", "Recent", "People", "Nature", "Food", "Travel", "Fun", "Things", "Symbols",
              "Flags"
            };
    HorizontalScrollView scroll = new HorizontalScrollView(c);
    scroll.setHorizontalScrollBarEnabled(false);
    LinearLayout tabs = u.row();
    u.pad(tabs, 7, 0);
    scroll.addView(tabs);
    String query = board.query.trim().toLowerCase(Locale.ROOT);
    if (query.isEmpty()) u.add(out, scroll, MATCH_PARENT, 39);
    FrameLayout content = u.add(out, new FrameLayout(c), MATCH_PARENT, 0, 1);
    TextView empty =
        u.put(
            content,
            u.centerText("Nothing matched. Try another word.", 14, s.dim),
            MATCH_PARENT,
            MATCH_PARENT,
            Gravity.CENTER,
            0,
            0);
    grid = u.put(content, new GridView(c), MATCH_PARENT, MATCH_PARENT, Gravity.CENTER, 0, 0);
    grid.setNumColumns(GridView.AUTO_FIT);
    grid.setColumnWidth(u.d(gifs ? 93 : 44));
    grid.setVerticalScrollBarEnabled(false);
    grid.setStretchMode(GridView.STRETCH_COLUMN_WIDTH);
    grid.setVerticalSpacing(u.d(4));
    grid.setHorizontalSpacing(u.d(4));
    u.pad(grid, 6, 4);
    grid.setSelector(android.R.color.transparent);
    grid.setEmptyView(empty);
    grid.setRecyclerListener(
        v -> {
          if (v instanceof ImageView) ReactionProvider.stop((ImageView) v);
        });
    for (int j = 0; j < categories.length; j++) {
      String category = categories[j];
      TextView tab = u.centerText(category, 13, s.ink);
      u.pad(tab, 12, 3);
      u.add(tabs, tab, WRAP_CONTENT, 33);
      u.gap(tabs, 3);
      Runnable change =
          () -> {
            for (int k = 0; k < tabs.getChildCount(); k++) {
              View view = tabs.getChildAt(k);
              if (view instanceof TextView) {
                view.setBackground(view == tab ? u.round(s.aux, 16) : null);
                ((TextView) view).setTextColor(view == tab ? s.accent : s.dim);
                view.setSelected(view == tab);
              }
            }
            if (grid == null) return;
            ArrayList<Symbol> list = new ArrayList<>();
            ArrayList<ReactionProvider.Item> media = new ArrayList<>();
            empty.setText("Nothing matched. Try another word.");
            empty.setOnClickListener(null);
            empty.setClickable(false);
            if (gifs) {
              for (ReactionProvider.Item item : files) {
                if (!query.isEmpty()
                    ? (item.group + " " + item.keywords).toLowerCase(Locale.ROOT).contains(query)
                    : category.equals("All") || item.group.equals(category)) media.add(item);
              }
              if (category.equals("Mine") && query.isEmpty()) {
                empty.setText("Add your own GIFs in Piko → My GIFs");
                empty.setOnClickListener(v -> board.savedGifs());
              }
            } else if (query.isEmpty() && category.equals("Recent")) {
              String saved = board.editor.privateMode ? "" : app.prefs.getString("kbRecent", "");
              for (String glyph : saved.split(" "))
                if (!glyph.isEmpty()) list.add(new Symbol(glyph + "|Recent|" + glyph));
              empty.setText(
                  board.editor.privateMode
                      ? "Recents are off in this field."
                      : "Your recent emoji will appear here.");
            } else {
              for (Symbol symbol : emoji) {
                if (query.isEmpty()
                    ? symbol.group.equals(category)
                    : symbol.name.toLowerCase(Locale.ROOT).contains(query)
                        || symbol.glyph.equals(query)) list.add(symbol);
              }
            }
            grid.setAdapter(
                new BaseAdapter() {
                  public int getCount() {
                    return gifs ? media.size() : list.size();
                  }

                  public Object getItem(int i) {
                    return gifs ? media.get(i) : list.get(i);
                  }

                  public long getItemId(int i) {
                    return i;
                  }

                  public View getView(int pos, View v, ViewGroup parent) {
                    if (gifs) {
                      ReactionProvider.Item item = media.get(pos);
                      ImageView im = v instanceof ImageView ? (ImageView) v : tile();
                      im.setScaleType(ImageView.ScaleType.FIT_CENTER);
                      im.setBackground(u.round(s.key, 15));
                      u.pad(im, 6, 6);
                      im.setLayoutParams(new AbsListView.LayoutParams(MATCH_PARENT, u.d(91)));
                      im.setContentDescription(item.keywords);
                      if (im.getTag() != item) ReactionProvider.load(im, item, s.autoplay);
                      return im;
                    }
                    Symbol symbol = list.get(pos);
                    TextView t = v instanceof TextView ? (TextView) v : u.centerText("", 25, s.ink);
                    t.setTypeface(Typeface.DEFAULT);
                    t.setSingleLine();
                    t.setText(symbol.glyph);
                    t.setContentDescription(symbol.name);
                    t.setLayoutParams(new AbsListView.LayoutParams(MATCH_PARENT, u.d(45)));
                    return t;
                  }
                });
            grid.setOnItemClickListener(
                (parent, cell, index, id) -> {
                  if (!board.attached || board.editor == null) return;
                  board.feedback(android.media.AudioManager.FX_KEY_CLICK);
                  if (gifs) {
                    board.gif(media.get(index));
                    return;
                  }
                  String glyph = list.get(index).glyph;
                  if (board.editor.commit(glyph) && !board.editor.privateMode) {
                    LinkedHashSet<String> recent = new LinkedHashSet<>();
                    recent.add(glyph);
                    for (String old : app.prefs.getString("kbRecent", "").split(" "))
                      if (!old.isEmpty() && recent.size() < 36) recent.add(old);
                    app.prefs.edit().putString("kbRecent", String.join(" ", recent)).apply();
                  }
                });
            grid.setSelection(0);
          };
      tab.setOnClickListener(v -> change.run());
      if (j == 0) change.run();
    }
  }

  void small(LinearLayout row, String label, Runnable r) {
    TextView v = u.centerText(label, 14, s.accent);
    u.fit(v, 10, 14);
    board.click(v, s.aux, r);
    u.add(row, v, 0, 42, 1);
    u.gap(row, 4);
  }

  void edit(int command) {
    InputConnection ic = board.connection.current();
    if (ic != null) ic.performContextMenuAction(command);
    board.editor.clear();
  }

  void move(int key) {
    board.editor.event(key);
    board.editor.clear();
  }

  View tools() {
    ScrollView sc = new ScrollView(c);
    LinearLayout col = u.col();
    u.pad(col, 6, 4);
    sc.addView(col);
    LinearLayout one = u.add(col, u.row());
    small(one, "Select all", () -> edit(android.R.id.selectAll));
    small(one, "Copy", () -> edit(android.R.id.copy));
    small(one, "Cut", () -> edit(android.R.id.cut));
    small(one, "Paste", () -> board.open(PikoBoard.CLIP));
    u.gap(col, 6);
    LinearLayout two = u.add(col, u.row());
    small(two, "←", () -> move(KeyEvent.KEYCODE_DPAD_LEFT));
    small(two, "↑", () -> move(KeyEvent.KEYCODE_DPAD_UP));
    small(two, "↓", () -> move(KeyEvent.KEYCODE_DPAD_DOWN));
    small(two, "→", () -> move(KeyEvent.KEYCODE_DPAD_RIGHT));
    u.gap(col, 6);
    LinearLayout three = u.add(col, u.row());
    small(three, "Undo", () -> edit(android.R.id.undo));
    small(three, "Redo", () -> edit(android.R.id.redo));
    small(three, "Start", () -> move(KeyEvent.KEYCODE_MOVE_HOME));
    small(three, "End", () -> move(KeyEvent.KEYCODE_MOVE_END));
    u.gap(col, 6);
    LinearLayout four = u.add(col, u.row());
    small(four, "Switch keyboard", () -> KeyboardSettings.picker(c));
    small(four, "Hide", board.hide);
    small(four, "Customise", board::settings);
    return sc;
  }
}
