package in.piko.voice;

import java.text.Normalizer;
import java.util.*;
import java.util.regex.*;

/** Build suggestions for the context pass. A sound match alone never edits the transcript. */
final class SpellingHints {
  private static final Pattern WORD = Pattern.compile("[\\p{L}\\p{M}]+");
  private static final Pattern SHAPE = Pattern.compile("[\\p{L}\\p{M}]+(?: [\\p{L}\\p{M}]+)?");
  private static final Pattern DOUBLE = Pattern.compile("([b-df-hj-np-tv-z])\\1+");
  private final Map<String, String> aliases = new HashMap<>();
  private final Set<String> exact = new HashSet<>();
  private final Map<String, String> hints = new LinkedHashMap<>();

  private static String key(String value) {
    String sound =
        Normalizer.normalize(value, Normalizer.Form.NFC).toLowerCase(Locale.ROOT).replace(" ", "");
    sound =
        sound
            .replace("ph", "f")
            .replace("w", "v")
            .replace("ay", "ai")
            .replace("aa", "a")
            .replace("ee", "i")
            .replace("ii", "i")
            .replace("oo", "u")
            .replace("ey", "iy")
            .replace("ck", "k")
            .replace("ी", "ि")
            .replace("ू", "ु")
            .replace("ष", "श");
    return DOUBLE.matcher(sound).replaceAll("$1");
  }

  private void index(String phrase, String written) {
    if (phrase.length() > 80 || !SHAPE.matcher(phrase).matches()) return;
    exact.add(phrase.toLowerCase(Locale.ROOT));
    String k = key(phrase);
    if (k.length() < 5) return;
    String existing = aliases.get(k);
    aliases.put(k, existing == null || existing.equals(written) ? written : "");
  }

  // One extra, missing or substituted internal sound in a long name is only a hint.
  private static boolean near(String a, String b) {
    int n = a.length(), m = b.length();
    if (Math.min(n, m) < 6
        || Math.abs(n - m) > 1
        || a.charAt(0) != b.charAt(0)
        || a.charAt(n - 1) != b.charAt(m - 1)) return false;
    int i = 0, k = 0, edits = 0;
    while (i < n && k < m) {
      if (a.charAt(i) == b.charAt(k)) {
        i++;
        k++;
        continue;
      }
      if (++edits > 1) return false;
      if (n >= m) i++;
      if (m >= n) k++;
    }
    return edits + (n - i) + (m - k) == 1;
  }

  private boolean consider(String source) {
    if (source.length() > 80 || exact.contains(source.toLowerCase(Locale.ROOT))) return false;
    String sound = key(source);
    String target = aliases.get(sound);
    if (target == null && !source.contains(" ") && sound.length() >= 6) {
      for (Map.Entry<String, String> option : aliases.entrySet()) {
        if (!near(sound, option.getKey())) continue;
        if (option.getValue().isEmpty() || (target != null && !target.equals(option.getValue())))
          return false;
        target = option.getValue();
      }
    }
    if (target == null || target.isEmpty()) return false;
    hints.put(source, target);
    return true;
  }

  static Map<String, String> find(String raw, Map<String, String> dictionary) {
    SpellingHints match = new SpellingHints();
    for (Map.Entry<String, String> word : dictionary.entrySet()) {
      match.index(word.getKey(), word.getValue());
      match.index(word.getValue(), word.getValue());
    }
    if (match.aliases.isEmpty()) return match.hints;
    Matcher words = WORD.matcher(raw);
    int start = -1, end = -1;
    while (words.find() && match.hints.size() < 12) {
      if (start >= 0
          && end + 1 == words.start()
          && raw.charAt(end) == ' '
          && words.end() - start <= 80
          && match.consider(raw.substring(start, words.end()))) {
        start = -1;
        continue;
      }
      match.consider(words.group());
      start = words.start();
      end = words.end();
    }
    return match.hints;
  }
}
