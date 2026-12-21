using System;
using System.Text;
using System.Collections.Generic;
using System.IO;
using System.Linq;

namespace Piko
{
    sealed class Preferences
    {
        public int language, style, color, mode, shortcut;
        public int mic = -1;
        public bool updateCheck = true;
        public bool floating = false, paste = true, history = true, motion = true;
        public string micName = "";
        public int? posX, posY;
        public void Normalize()
        {
            language = Choice(language, 4);
            style = Choice(style, 5);
            color = Choice(color, 8);
            mode = Choice(mode, 3);
            shortcut = Choice(shortcut, 4);
        }
        public static int Choice(int v, int count) => (v >= 0 && v < count) ? v : 0;
    }
    sealed class Word
    {
        public string spoken, written;
        public Word(string spoken, string written)
        {
            this.spoken = spoken;
            this.written = written;
        }
    }
    sealed class Entry
    {
        public string id = Guid.NewGuid().ToString("N"), text, raw;
        public DateTime at = DateTime.UtcNow;
        public int seconds, style, language;
    }
    sealed class Profile
    {
        public string key = "";
        public string releaseTag = "";
        public Preferences settings = new Preferences();
        public List<Word> words = new List<Word>();
        public List<Entry> recent = new List<Entry>();
        public void Add(Entry item)
        {
            if (!settings.history)
                return;
            recent.Insert(0, item);
            if (recent.Count > 80)
                recent.RemoveRange(80, recent.Count - 80);
        }
        public bool Upsert(string old, string spoken, string written)
        {
            if (string.IsNullOrWhiteSpace(written) || written.Length > 80 || spoken.Length > 80 ||
                written.Any(char.IsControl) || spoken.Any(char.IsControl))
                return false;
            if (spoken == "")
                spoken = written;
            var existing = words.Find(w => string.Equals(w.spoken, old, StringComparison.OrdinalIgnoreCase));
            if (words.Any(w => w != existing && string.Equals(w.spoken, spoken, StringComparison.OrdinalIgnoreCase)))
                return false;
            if (existing != null)
            {
                existing.spoken = spoken;
                existing.written = written;
            }
            else if (words.Count < 100)
                words.Add(new Word(spoken, written));
            else
                return false;
            words.Sort((a, b) => StringComparer.CurrentCultureIgnoreCase.Compare(a.written, b.written));
            return true;
        }
    }
}
