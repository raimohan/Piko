package in.piko.voice;

import java.io.*;
import java.util.*;

final class KeyboardWords {
  static volatile KeyboardWords data;
  private static boolean started;

  static synchronized void load(Piko app) {
    if (started) return;
    started = true;
    ReactionProvider.worker.execute(
        () -> {
          KeyboardWords fresh = new KeyboardWords();
          try (BufferedReader in =
              new BufferedReader(
                  new InputStreamReader(app.getAssets().open("suggestions.txt"), "UTF-8"))) {
            for (String w; (w = in.readLine()) != null; ) fresh.index(w);
          } catch (Exception ignored) {
          }
          data = fresh;
        });
  }

  private final HashMap<String, List<String>> buckets = new HashMap<>();
  private final HashSet<String> valid = new HashSet<>();

  private void index(String w) {
    if (w.length() < 2) return;
    valid.add(w);
    buckets.computeIfAbsent(w.substring(0, 2), k -> new ArrayList<>()).add(w);
    List<String> start = buckets.computeIfAbsent(w.substring(0, 1), k -> new ArrayList<>());
    if (start.size() < 12) start.add(w);
  }

  static String matchCase(String word, String source) {
    if (source.length() == 0 || word.length() == 0 || !Character.isUpperCase(source.charAt(0)))
      return word;
    if (source.length() > 1 && source.equals(source.toUpperCase(Locale.ROOT)))
      return word.toUpperCase(Locale.ROOT);
    return Character.toUpperCase(word.charAt(0)) + word.substring(1);
  }

  static String fix(String word, Map<String, String> saved) {
    String low = word.toLowerCase(Locale.ROOT);
    if (saved.containsKey(low)
        || saved.containsKey(word)
        || word.length() > 1 && word.equals(word.toUpperCase(Locale.ROOT))) return null;
    String better =
        switch (low) {
          case "teh", "hte" -> "the";
          case "thsi", "tihs" -> "this";
          case "thta", "taht" -> "that";
          case "adn", "nad" -> "and";
          case "dont" -> "don’t";
          case "didnt" -> "didn’t";
          case "isnt" -> "isn’t";
          case "doesnt" -> "doesn’t";
          case "wasnt" -> "wasn’t";
          case "wouldnt" -> "wouldn’t";
          case "shouldnt" -> "shouldn’t";
          case "couldnt" -> "couldn’t";
          case "youre" -> "you’re";
          case "theyre" -> "they’re";
          case "youve" -> "you’ve";
          case "im" -> "I’m";
          case "ive" -> "I’ve";
          case "i" -> "I";
          case "recieve" -> "receive";
          case "beleive" -> "believe";
          case "becuase", "beacuse", "becouse" -> "because";
          case "tommorow", "tomorow", "tomorroww", "tommorrow" -> "tomorrow";
          case "grammer", "grameer" -> "grammar";
          case "pleasw", "plese", "pelase" -> "please";
          case "realy" -> "really";
          case "hwo" -> "how";
          case "whats" -> "what’s";
          case "whta", "waht" -> "what";
          case "thnks", "thansk" -> "thanks";
          case "yuo" -> "you";
          case "welocme" -> "welcome";
          case "woudl" -> "would";
          case "shoudl" -> "should";
          case "coudl" -> "could";
          case "firend" -> "friend";
          case "alot" -> "a lot";
          case "untill" -> "until";
          case "definately" -> "definitely";
          case "accomodate" -> "accommodate";
          case "seperate" -> "separate";
          case "mssage", "mesage" -> "message";
          case "sucess" -> "success";
          default -> null;
        };
    if (better == null
        && word.length() >= 5
        && word.length() <= 16
        && data != null
        && !data.valid.contains(low)) {
      char[] ch = low.toCharArray();
      for (int i = 1; i < ch.length; i++) {
        char a = ch[i - 1];
        ch[i - 1] = ch[i];
        ch[i] = a;
        String candidate = new String(ch);
        if (data.valid.contains(candidate)) {
          if (better != null && !better.equals(candidate)) return null;
          better = candidate;
        }
        ch[i] = ch[i - 1];
        ch[i - 1] = a;
      }
    }
    return better == null ? null : matchCase(better, word);
  }

  static List<String> predict(String word, Map<String, String> saved) {
    LinkedHashSet<String> results = new LinkedHashSet<>();
    if (word.isEmpty()) return new ArrayList<>();
    String low = word.toLowerCase(Locale.ROOT);
    String corrected = fix(word, saved);
    if (corrected != null && !corrected.equals(word)) results.add(corrected);
    for (Map.Entry<String, String> e : saved.entrySet()) {
      if (e.getValue().toLowerCase(Locale.ROOT).startsWith(low)
          || e.getKey().toLowerCase(Locale.ROOT).equals(low)) results.add(e.getValue());
      if (results.size() >= 3) break;
    }
    if (data != null) {
      List<String> group = data.buckets.get(low.substring(0, Math.min(low.length(), 2)));
      if (group != null)
        for (String w : group) {
          if (results.size() >= 3) break;
          if (w.startsWith(low) && w.length() > low.length()) results.add(matchCase(w, word));
        }
    }
    if (results.size() < 3
        && word.length() >= 4
        && word.length() <= 17
        && data != null
        && !data.valid.contains(low)) {
      for (int i = low.length() - 1; i >= 0 && results.size() < 3; i--) {
        String test = low.substring(0, i) + low.substring(i + 1);
        if (data.valid.contains(test)) results.add(matchCase(test, word));
      }
    }
    return new ArrayList<>(results);
  }
}
