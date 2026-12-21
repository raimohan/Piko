using System;
using System.Diagnostics;
using System.Linq;
using System.Threading;
using System.Threading.Tasks;
using System.Windows.Forms;
using Timer = System.Windows.Forms.Timer;

namespace Piko
{
    sealed partial class MainWindow
    {
        readonly Timer meter = new Timer { Interval = 42 }, notice = new Timer { Interval = 3400 }, expire = new Timer { Interval = 60000 };
        string phase = "idle", problem = "", info = "";
        Entry last;
        byte[] clip;
        int seconds, language, style;
        Task<Destination> target;
        IntPtr window;
        bool external, insert;
        Recording recording;
        CancellationTokenSource operation;
        DateTime started;
        Groq service;
        void InitSession()
        {
            notice.Tick += (s, e) => { notice.Stop(); ShowIdle(); };
            expire.Tick += (s, e) => { ClearClip(); Snapshot(); };
            meter.Tick += (s, e) =>
            {
                if (recording == null || phase != "recording")
                    return;
                int ms = recording.Millis;
                if (recording.Failed || (ms == 0 && (DateTime.UtcNow - started).TotalSeconds > 4))
                {
                    Cancel();
                    Fail("Microphone stopped. Check the selected input and Windows microphone access.");
                    return;
                }
                if (ms >= Recording.Seconds * 1000 || (DateTime.UtcNow - started).TotalSeconds > Recording.Seconds + 2)
                {
                    Finish();
                    return;
                }
                float level = recording.Level;
                if (external || !focused)
                    overlay.Sample(level, ms);
                if (Visible && WindowState != FormWindowState.Minimized)
                    Post(new
                    {
                        type = "level",
                        ms,
                        level
                    });
            };
        }
        void ShowIdle()
        {
            if (quitting || notice.Enabled)
                return;
            if (phase == "idle")
                overlay.Mode(Pref.floating && !focused ? "idle" : "off");
            else if (phase == "recording")
                overlay.Mode(external || !focused ? "recording" : "off");
            else if (phase == "listening" || phase == "editing")
                overlay.Mode(external || !focused ? "working" : "off", phase == "listening" ? "Transcribing…" : "Polishing…");
        }
        void Announce(string msg, int ms = 3400)
        {
            notice.Stop();
            notice.Interval = ms;
            notice.Start();
            overlay.Mode("notice", msg);
        }
        void ClearClip()
        {
            expire.Stop();
            if (clip != null)
            {
                Array.Clear(clip, 0, clip.Length);
                clip = null;
            }
        }
        void Toggle(IntPtr front)
        {
            if (phase == "recording")
            {
                Finish();
                return;
            }
            if (phase != "idle" || quitting)
                return;
            if (string.IsNullOrEmpty(data.key))
            {
                Open("connect");
                return;
            }
            notice.Stop();
            ClearClip();
            problem = info = "";
            window = front;
            external = front != Handle && front != IntPtr.Zero && !Native.Ours(front);
            insert = external && Pref.paste;
            target = insert ? Destination.Capture(front) : Task.FromResult<Destination>(null);
            devices = Recording.Devices();
            int input = Pref.mic;
            if (input >= 0 && (input >= devices.Length || devices[input] != Pref.micName))
            {
                input = Array.IndexOf(devices, Pref.micName);
                if (input < 0)
                {
                    Fail("Selected mic unavailable. Choose another microphone in Settings.");
                    return;
                }
                Pref.mic = input;
            }
            if (devices.Length == 0)
            {
                Fail("No microphone found. Connect a mic and check Windows microphone access.");
                return;
            }
            try
            {
                recording = new Recording();
                recording.Start(input);
            }
            catch
            {
                recording?.Dispose();
                recording = null;
                Fail("Can’t open the microphone. Check Windows microphone access or choose another input.");
                return;
            }
            language = Pref.language;
            style = Pref.style;
            service = new Groq(data.key, language, style, data.words);
            started = DateTime.UtcNow;
            Native.RegisterHotKey(Handle, 2, 0x4000, 0x1B);
            phase = "recording";
            meter.Start();
            ShowIdle();
            Snapshot();
        }
        void Finish()
        {
            if (phase != "recording" || recording == null)
                return;
            meter.Stop();
            seconds = Math.Max(1, recording.Millis / 1000);
            string failure = "";
            try
            {
                clip = recording.Finish();
            }
            catch (SpeechError ex) { failure = ex.Message; }
            catch { failure = "Couldn’t finish this recording. Please try again."; }
            finally { recording.Dispose(); recording = null; }
            if (failure.Length > 0)
            {
                Fail(failure);
                return;
            }
            ProcessClip();
        }
        void Retry()
        {
            if (clip == null || phase != "idle")
                return;
            if (string.IsNullOrEmpty(data.key))
            {
                Open("connect");
                return;
            }
            expire.Stop();
            notice.Stop();
            // A retry always opens a review. Never paste to a possibly stale target.
            external = insert = false;
            target = null;
            service = new Groq(data.key, language, style, data.words);
            Native.RegisterHotKey(Handle, 2, 0x4000, 0x1B);
            ProcessClip();
        }
        async void ProcessClip()
        {
            var source = new CancellationTokenSource();
            var token = source.Token;
            operation = source;
            var network = service;
            try
            {
                problem = info = "";
                phase = "listening";
                ShowIdle();
                Snapshot();
                string raw = await network.Listen(clip, token);
                token.ThrowIfCancellationRequested();
                ClearClip();
                phase = "editing";
                ShowIdle();
                Post(new
                {
                    type = "phase",
                    phase
                });
                string edited;
                try
                {
                    edited = await network.Polish(raw, token);
                }
                catch (Exception) when (!token.IsCancellationRequested)
                {
                    edited = raw;
                    info = "Cleanup unavailable. Review the original transcript.";
                    insert = false;
                }
                token.ThrowIfCancellationRequested();
                Native.UnregisterHotKey(Handle, 2);
                var entry = new Entry { text = edited, raw = raw, seconds = seconds, language = language, style = style };
                bool pasted = false;
                if (insert && Pref.paste && target != null && Native.GetForegroundWindow() == window)
                {
                    var capture = await target;
                    token.ThrowIfCancellationRequested();
                    if (capture != null)
                    {
                        phase = "inserting";
                        overlay.Mode("notice", "Inserting…");
                        try
                        {
                            pasted = await capture.Paste(edited, token);
                        }
                        catch (Exception) when (!token.IsCancellationRequested) { pasted = false; }
                    }
                }
                token.ThrowIfCancellationRequested();
                if (external && !pasted && info == "")
                    info = "Ready to review. Use Copy to paste it where you want.";
                last = entry;
                data.Add(last);
                if (Pref.history)
                    Save();
                target = null;
                service = null;
                phase = "idle";
                Snapshot();
                if (external || !focused)
                {
                    Announce(pasted ? "Text sent  ·  Review" : "Click to review", pasted ? 2300 : 8500);
                    if (!pasted && !focused)
                        Post(new
                        {
                            type = "reviewReady"
                        });
                }
                else
                {
                    ShowIdle();
                    Post(new
                    {
                        type = "navigate",
                        page = "result"
                    });
                }
            }
            catch (OperationCanceledException)
            {
                if (!token.IsCancellationRequested)
                    Fail("Groq took too long to respond. Please retry.", true);
            }
            catch (SpeechError err)
            {
                if (!token.IsCancellationRequested)
                    Fail(err.Message, err.Retry);
            }
            catch
            {
                if (!token.IsCancellationRequested)
                    Fail("Can’t reach Groq. Check your connection and try again.", true);
            }
            finally { if (operation == source) operation = null; source.Dispose(); }
        }
        void Fail(string reason, bool retry = false)
        {
            Native.UnregisterHotKey(Handle, 2);
            phase = "idle";
            problem = reason;
            target = null;
            service = null;
            if (retry && clip != null)
            {
                expire.Stop();
                expire.Start();
            }
            else
                ClearClip();
            Snapshot();
            if (external || !focused)
                Announce("Open Piko for details", 7500);
            else
            {
                ShowIdle();
                Post(new
                {
                    type = "navigate",
                    page = "home"
                });
            }
        }
        void Cancel()
        {
            operation?.Cancel();
            operation = null;
            Native.UnregisterHotKey(Handle, 2);
            meter.Stop();
            notice.Stop();
            recording?.Dispose();
            recording = null;
            ClearClip();
            target = null;
            service = null;
            phase = "idle";
            problem = info = "";
            if (!quitting)
            {
                ShowIdle();
                Snapshot();
            }
        }
        void StopSession()
        {
            Cancel();
            meter.Dispose();
            notice.Dispose();
            expire.Dispose();
        }
    }
}
