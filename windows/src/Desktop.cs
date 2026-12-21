using System;
using System.Diagnostics;
using System.IO;
using System.Linq;
using System.Runtime.InteropServices;
using System.Threading;
using System.Threading.Tasks;
using System.Windows.Automation;
using System.Windows.Forms;

namespace Piko
{
    static class Native
    {
        [DllImport("user32.dll")] internal static extern IntPtr GetForegroundWindow();
        [DllImport("user32.dll")] internal static extern bool SetForegroundWindow(IntPtr win);
        [DllImport("user32.dll")] internal static extern bool RegisterHotKey(IntPtr win, int id, uint mod, uint key);
        [DllImport("user32.dll")] internal static extern bool UnregisterHotKey(IntPtr win, int id);
        [DllImport("user32.dll")] internal static extern short GetAsyncKeyState(int v);
        [DllImport("user32.dll")] internal static extern uint GetWindowThreadProcessId(IntPtr win, out uint pid);
        [DllImport("user32.dll")] internal static extern bool ReleaseCapture();
        [DllImport("user32.dll")] internal static extern IntPtr SendMessage(IntPtr win, int msg, IntPtr w, IntPtr l);
        [DllImport("user32.dll")] internal static extern bool GetGUIThreadInfo(uint thread, ref GUI state);
        [DllImport("user32.dll")] internal static extern uint GetClipboardSequenceNumber();
        [DllImport("user32.dll", SetLastError = true)] internal static extern uint SendInput(uint count, INPUT[] input, int size);
        [DllImport("dwmapi.dll")] internal static extern int DwmSetWindowAttribute(IntPtr win, int attr, ref int val, int size);
        [StructLayout(LayoutKind.Sequential)]
        internal struct GUI
        {
            public int cb, flags;
            public IntPtr active, focus, capture, owner, move, caret;
            public int left, top, right, bottom;
        }
        // Win64 INPUT includes the 32-byte MOUSEINPUT union, even when sending KEYBDINPUT.
        [StructLayout(LayoutKind.Explicit, Size = 40)]
        internal struct INPUT
        {
            [FieldOffset(0)] public uint type;
            [FieldOffset(8)] public ushort key;
            [FieldOffset(10)] public ushort scan;
            [FieldOffset(12)] public uint flags;
            public static INPUT Key(ushort v, bool up = false) => new INPUT { type = 1, key = v, flags = up ? 2u : 0u };
        }
        public static bool Bind(IntPtr h, int index)
        {
            uint[] mods = { 3, 6, 3, 5 };
            uint[] keys = { 32, 32, 0x50, 0x50 };
            return RegisterHotKey(h, 1, mods[index] | 0x4000, keys[index]);
        }
        public static bool AnyModifier()
        {
            foreach (int key in new[] { 0x10, 0x11, 0x12, 0x5B, 0x5C })
                if ((GetAsyncKeyState(key) & 0x8000) != 0)
                    return true;
            return false;
        }
        public static bool Ours(IntPtr hwnd)
        {
            GetWindowThreadProcessId(hwnd, out uint id);
            return id == (uint)Process.GetCurrentProcess().Id;
        }
        static string StartupFile => Path.Combine(Environment.GetFolderPath(Environment.SpecialFolder.Startup), "Piko.lnk");
        public static bool Startup
        {
            get => File.Exists(StartupFile);
            set
            {
                if (!value)
                {
                    File.Delete(StartupFile);
                    return;
                }
                dynamic shell = Activator.CreateInstance(Type.GetTypeFromProgID("WScript.Shell", true));
                dynamic link = null;
                try
                {
                    link = shell.CreateShortcut(StartupFile);
                    link.TargetPath = Application.ExecutablePath;
                    link.Arguments = "--tray";
                    link.WorkingDirectory = Application.StartupPath;
                    link.Description = "Run Piko in the Windows tray";
                    link.Save();
                }
                finally
                {
                    if (link != null)
                        Marshal.FinalReleaseComObject(link);
                    Marshal.FinalReleaseComObject(shell);
                }
            }
        }
    }
    // Capture only identity and editability metadata. No content is read from the other app.
    sealed class Destination
    {
        readonly IntPtr window, focus;
        readonly int[] identity;
        Destination(IntPtr window, IntPtr focus, int[] identity)
        {
            this.window = window;
            this.focus = focus;
            this.identity = identity;
        }
        static IntPtr CurrentFocus(IntPtr win)
        {
            if (win == IntPtr.Zero || Native.GetForegroundWindow() != win)
                return IntPtr.Zero;
            uint thread = Native.GetWindowThreadProcessId(win, out _);
            Native.GUI state = new Native.GUI { cb = Marshal.SizeOf(typeof(Native.GUI)) };
            return thread != 0 && Native.GetGUIThreadInfo(thread, ref state) ? state.focus : IntPtr.Zero;
        }
        static Destination Read(IntPtr win, IntPtr handle)
        {
            try
            {
                if (handle == IntPtr.Zero || CurrentFocus(win) != handle)
                    return null;
                var field = AutomationElement.FocusedElement;
                if (field == null || field.Current.IsPassword || !field.Current.IsEnabled || !field.Current.HasKeyboardFocus)
                    return null;
                var type = field.Current.ControlType;
                if (type != ControlType.Edit && type != ControlType.Document && type != ControlType.ComboBox)
                    return null;
                if (field.TryGetCurrentPattern(ValuePattern.Pattern, out object vp) && ((ValuePattern)vp).Current.IsReadOnly)
                    return null;
                int[] identity = field.GetRuntimeId();
                if (identity == null || identity.Length == 0 || CurrentFocus(win) != handle)
                    return null;
                return new Destination(win, handle, identity);
            }
            catch { return null; }
        }
        public static async Task<Destination> Capture(IntPtr win)
        {
            var handle = CurrentFocus(win);
            var read = Task.Run(() => Read(win, handle));
            return await Task.WhenAny(read, Task.Delay(850)) == read ? await read : null;
        }
        // A rich clipboard must stay untouched. A single line can instead be inserted with
        // Unicode packets. Never synthesize Return, Tab, shortcuts or control characters here.
        bool TypeSingleLine(string text, CancellationToken cancel)
        {
            if (text.Length < 1 || text.Length > 4096 || text.Any(char.IsControl))
                return false;
            var input = new Native.INPUT[text.Length * 2];
            for (int i = 0; i < text.Length; i++)
            {
                input[i * 2] = new Native.INPUT { type = 1, scan = text[i], flags = 4 };
                input[i * 2 + 1] = new Native.INPUT { type = 1, scan = text[i], flags = 6 };
            }
            if (cancel.IsCancellationRequested || CurrentFocus(window) != focus || Native.AnyModifier())
                return false;
            return Native.SendInput((uint)input.Length, input, Marshal.SizeOf(typeof(Native.INPUT))) == input.Length;
        }
        public async Task<bool> Paste(string text, CancellationToken cancel)
        {
            for (int n = 0; n < 16 && Native.AnyModifier(); n++)
                await Task.Delay(45, cancel);
            if (Native.AnyModifier() || CurrentFocus(window) != focus)
                return false;
            var again = await Capture(window);
            if (again == null || !again.identity.SequenceEqual(identity) || again.focus != focus)
                return false;
            cancel.ThrowIfCancellationRequested();
            string old = null;
            uint sequence = 0;
            bool changed = false;
            try
            {
                uint before = Native.GetClipboardSequenceNumber();
                var data = Clipboard.GetDataObject();
                // Leave files, bitmaps, HTML and other rich content alone.
                if (data != null)
                {
                    var formats = data.GetFormats(false);
                    if (formats.Any(f => f != DataFormats.Text && f != DataFormats.UnicodeText && f != DataFormats.OemText && f != DataFormats.Locale && f != DataFormats.StringFormat &&
                        f != "CanIncludeInClipboardHistory" && f != "CanUploadToCloudClipboard" && f != "ExcludeClipboardContentFromMonitorProcessing"))
                        return TypeSingleLine(text, cancel);
                    if (Clipboard.ContainsText())
                        old = Clipboard.GetText();
                    if (formats.Any(f => f == "CanIncludeInClipboardHistory" || f == "CanUploadToCloudClipboard" || f == "ExcludeClipboardContentFromMonitorProcessing"))
                        return TypeSingleLine(text, cancel);
                }
                if (before != Native.GetClipboardSequenceNumber() || CurrentFocus(window) != focus || Native.AnyModifier())
                    return false;
                var paste = new DataObject();
                paste.SetText(text, TextDataFormat.UnicodeText);
                paste.SetData("CanIncludeInClipboardHistory", false, new MemoryStream(new byte[4]));
                paste.SetData("CanUploadToCloudClipboard", false, new MemoryStream(new byte[4]));
                Clipboard.SetDataObject(paste, true, 2, 15);
                sequence = Native.GetClipboardSequenceNumber();
                changed = true;
                if (cancel.IsCancellationRequested || CurrentFocus(window) != focus || Native.AnyModifier())
                    return false;
                var events = new[] { Native.INPUT.Key(0x11), Native.INPUT.Key(0x56), Native.INPUT.Key(0x56, true), Native.INPUT.Key(0x11, true) };
                uint sent = Native.SendInput(4, events, Marshal.SizeOf(typeof(Native.INPUT)));
                if (sent > 0 && sent < 4)
                    Native.SendInput(2, new[] { events[2], events[3] }, Marshal.SizeOf(typeof(Native.INPUT)));
                if (sent != 4)
                    return false;
                await Task.Delay(420);
                return true;
            }
            catch { return false; }
            finally
            {
                if (changed && Native.GetClipboardSequenceNumber() == sequence)
                {
                    try
                    {
                        if (string.IsNullOrEmpty(old))
                            Clipboard.Clear();
                        else
                            Clipboard.SetText(old);
                    }
                    catch { }
                }
            }
        }
    }
}
