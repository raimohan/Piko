using System;
using System.Collections.Generic;
using System.Text.RegularExpressions;

namespace Piko
{
    // Only the model may act on a sound match, with the full sentence as context.
    static class SpellingHints
    {
        static readonly Regex WordPattern = new Regex(@"[\p{L}\p{M}]+");
        static readonly Regex Shape = new Regex(@"\A[\p{L}\p{M}]+(?: [\p{L}\p{M}]+)?\z");
        static readonly Regex Double = new Regex(@"([b-df-hj-np-tv-z])\1+");
        static string Key(string value)
        {
            string sound = value.Normalize().ToLowerInvariant().Replace(" ", "")
              .Replace("ph", "f").Replace("w", "v").Replace("ay", "ai")
              .Replace("aa", "a").Replace("ee", "i").Replace("ii", "i")
              .Replace("oo", "u").Replace("ey", "iy").Replace("ck", "k")
              .Replace("ी", "ि").Replace("ू", "ु").Replace("ष", "श");
            return Double.Replace(sound, "$1");
        }
        internal static Dictionary<string, string> Find(string raw, IEnumerable<Word> dictionary)
        {
            var exact = new HashSet<string>(StringComparer.OrdinalIgnoreCase);
            var index = new Dictionary<string, string>();
            var hints = new Dictionary<string, string>();
            foreach (var pair in dictionary)
            {
                foreach (string phrase in new[] { pair.spoken, pair.written })
                {
                    if (phrase.Length > 80 || !Shape.IsMatch(phrase))
                        continue;
                    exact.Add(phrase);
                    var key = Key(phrase);
                    if (key.Length < 5)
                        continue;
                    index[key] = !index.TryGetValue(key, out var known) || known == pair.written ? pair.written : "";
                }
            }
            if (index.Count == 0)
                return hints;
            bool Consider(string source)
            {
                if (source.Length > 80 || exact.Contains(source))
                    return false;
                if (!index.TryGetValue(Key(source), out string target) || target.Length == 0)
                    return false;
                hints[source] = target;
                return true;
            }
            int start = -1, end = -1;
            for (var word = WordPattern.Match(raw); word.Success && hints.Count < 12; word = word.NextMatch())
            {
                int next = word.Index + word.Length;
                if (start >= 0 && end + 1 == word.Index && raw[end] == ' ' && next - start <= 80 && Consider(raw.Substring(start, next - start)))
                {
                    start = -1;
                    continue;
                }
                Consider(word.Value);
                start = word.Index;
                end = next;
            }
            return hints;
        }
    }
}
