using System;
using System.IO;
using System.Linq;
using System.Drawing;
using System.Text.RegularExpressions;
using System.Windows.Forms;
using System.Threading.Tasks;
using Microsoft.Web.WebView2.Core;
using Microsoft.Web.WebView2.WinForms;
using Microsoft.Win32;
using Newtonsoft.Json;
using Newtonsoft.Json.Linq;

namespace Piko
{
    sealed partial class MainWindow : Form
    {
        const string AppUri = "https://piko.invalid/index.html";
        readonly Profile data;
        Preferences Pref => data.settings;
        readonly Overlay overlay;
        readonly WebView2 web = new WebView2();
        readonly NotifyIcon tray;
        readonly ContextMenuStrip menu = new ContextMenuStrip();
        readonly ToolStripMenuItem toggleMenu = new ToolStripMenuItem("Start dictation");
        readonly ToolStripMenuItem bubbleMenu = new ToolStripMenuItem("Floating mic");
        readonly ToolStripMenuItem lastMenu = new ToolStripMenuItem("Review latest text");
        bool ready, quitting, hotkey, focused, busySave, explained;
        string queued = "";
        string[] devices;
        public MainWindow(Profile profile, bool startHidden)
        {
            data = profile;
            devices = Recording.Devices();
            Text = "Piko";
            Icon = Icon.ExtractAssociatedIcon(Application.ExecutablePath);
            FormBorderStyle = FormBorderStyle.None;
            AutoScaleMode = AutoScaleMode.None;
            StartPosition = FormStartPosition.Manual;
            var bounds = Screen.PrimaryScreen.WorkingArea;
            float scale = 1;
            using (var g = Graphics.FromHwnd(IntPtr.Zero))
                scale = g.DpiX / 96f;
            int w = Math.Min(bounds.Width, (int)(1100 * scale)), h = Math.Min(bounds.Height, (int)(756 * scale));
            MinimumSize = new Size(Math.Min(w, (int)(710 * scale)), Math.Min(h, (int)(495 * scale)));
            Bounds = new Rectangle(bounds.X + (bounds.Width - w) / 2, bounds.Y + (bounds.Height - h) / 2, w, h);
            BackColor = Pref.mode == 2 ? Color.Black : Color.FromArgb(248, 249, 253);
            web.Dock = DockStyle.Fill;
            web.DefaultBackgroundColor = BackColor;
            Controls.Add(web);
            overlay = new Overlay(Pref);
            overlay.StartOrDone += () => Toggle(Native.GetForegroundWindow());
            overlay.CancelTake += Cancel;
            overlay.Review += () => { notice.Stop(); Open(problem.Length == 0 ? "result" : "home"); ShowIdle(); };
            overlay.Moved += Save;
            overlay.HideBubble += () => { Pref.floating = false; Changed(); };
            toggleMenu.Click += (s, e) => Toggle(Handle);
            bubbleMenu.Click += (s, e) => { Pref.floating = !Pref.floating; Changed(); };
            lastMenu.Click += (s, e) => Open("result");
            menu.Items.Add("Open Piko", null, (s, e) => Open());
            menu.Items.Add(toggleMenu);
            menu.Items.Add(lastMenu);
            menu.Items.Add(bubbleMenu);
            menu.Items.Add("Settings", null, (s, e) => Open("settings"));
            menu.Items.Add(new ToolStripSeparator());
            menu.Items.Add("Quit Piko", null, (s, e) => Quit());
            menu.Opening += (s, e) =>
            {
                toggleMenu.Text = phase == "recording" ? "Finish dictation" : "Start dictation";
                toggleMenu.Enabled = phase == "recording" || phase == "idle";
                bubbleMenu.Checked = Pref.floating;
                lastMenu.Enabled = last != null && phase == "idle";
            };
            tray = new NotifyIcon { Text = "Piko • Voice typing", Icon = Icon, ContextMenuStrip = menu, Visible = true };
            tray.MouseClick += (s, e) => { if (e.Button == MouseButtons.Left) Open(); };
            tray.BalloonTipClicked += (s, e) => Open();
            Shown += async (s, e) =>
            {
                hotkey = Native.Bind(Handle, Pref.shortcut);
                int corners = 2;
                Native.DwmSetWindowAttribute(Handle, 33, ref corners, sizeof(int));
                if (startHidden)
                    Hide();
                await Initialize();
                if (!quitting)
                    StartUpdates();
                ShowIdle();
            };
            Activated += (s, e) => { focused = true; ShowIdle(); };
            Deactivate += (s, e) => { focused = false; ShowIdle(); };
            Resize += (s, e) => { if (WindowState == FormWindowState.Minimized) focused = false; ShowIdle(); Post(new { type = "window", maximized = WindowState == FormWindowState.Maximized }); };
            FormClosing += ClosingWindow;
            SystemEvents.SessionSwitch += SessionChanged;
            InitSession();
        }
        async Task Initialize()
        {
            try
            {
                var env = await CoreWebView2Environment.CreateAsync(null, Path.Combine(Store.Folder, "Interface"));
                if (quitting)
                    return;
                await web.EnsureCoreWebView2Async(env);
                if (quitting)
                    return;
                var core = web.CoreWebView2;
                var options = core.Settings;
                options.AreDevToolsEnabled = false;
                options.IsStatusBarEnabled = false;
                options.AreDefaultContextMenusEnabled = false;
                options.IsZoomControlEnabled = false;
                options.AreHostObjectsAllowed = false;
                options.IsWebMessageEnabled = true;
                try
                {
                    options.IsGeneralAutofillEnabled = false;
                    options.IsPasswordAutosaveEnabled = false;
                    options.IsPinchZoomEnabled = false;
                }
                catch (NotImplementedException) { }
                core.SetVirtualHostNameToFolderMapping("piko.invalid", Path.Combine(Application.StartupPath, "UI"), CoreWebView2HostResourceAccessKind.DenyCors);
                core.NavigationStarting += (s, e) => { e.Cancel = !string.Equals(e.Uri, AppUri, StringComparison.OrdinalIgnoreCase); };
                core.NewWindowRequested += (s, e) => e.Handled = true;
                core.PermissionRequested += (s, e) => e.State = CoreWebView2PermissionState.Deny;
                core.DownloadStarting += (s, e) => e.Cancel = true;
                core.WebMessageReceived += MessageReceived;
                core.NavigationCompleted += (s, e) => { if (!e.IsSuccess && !quitting) MessageBox.Show("The interface couldn’t load. Check that Piko is installed completely and WebView2 is up to date.", "Piko"); };
                core.Navigate(AppUri);
            }
            catch (Exception)
            {
                if (!quitting)
                {
                    MessageBox.Show("Piko couldn’t load its interface. Check the WebView2 Runtime and access to your local application data folder.", "Piko", MessageBoxButtons.OK, MessageBoxIcon.Warning);
                    Quit();
                }
            }
        }
        void SessionChanged(object sender, SessionSwitchEventArgs e)
        {
            if (quitting || IsDisposed)
                return;
            if (InvokeRequired)
            {
                BeginInvoke((Action)(() => SessionChanged(sender, e)));
                return;
            }
            if (e.Reason == SessionSwitchReason.SessionLock)
            {
                Cancel();
                overlay.Hide();
            }
            if (e.Reason == SessionSwitchReason.SessionUnlock)
                ShowIdle();
        }
        public void Open(string page = "")
        {
            if (quitting)
                return;
            Show();
            if (WindowState == FormWindowState.Minimized)
                WindowState = FormWindowState.Normal;
            Activate();
            Native.SetForegroundWindow(Handle);
            if (page != "")
            {
                if (!ready)
                    queued = page;
                else
                    Post(new
                    {
                        type = "navigate",
                        page
                    });
            }
        }
        void ToTray()
        {
            Hide();
            focused = false;
            ShowIdle();
            if (!explained)
            {
                explained = true;
                tray.ShowBalloonTip(2100, "Piko is in the tray", "Click the bird to reopen Piko. Right-click it to quit.", ToolTipIcon.Info);
            }
        }
        void Quit()
        {
            quitting = true;
            Close();
        }
        void ClosingWindow(object sender, FormClosingEventArgs e)
        {
            if (!quitting && e.CloseReason == CloseReason.UserClosing)
            {
                e.Cancel = true;
                ToTray();
                return;
            }
            quitting = true;
            SystemEvents.SessionSwitch -= SessionChanged;
            EndUpdates();
            StopSession();
            Native.UnregisterHotKey(Handle, 1);
            Native.UnregisterHotKey(Handle, 2);
            tray.Visible = false;
            tray.Dispose();
            menu.Dispose();
            overlay.Dispose();
        }
        void Maximize()
        {
            MaximizedBounds = Screen.FromHandle(Handle).WorkingArea;
            WindowState = WindowState == FormWindowState.Maximized ? FormWindowState.Normal : FormWindowState.Maximized;
        }
        protected override void WndProc(ref Message m)
        {
            if (m.Msg == 0x0312)
            {
                if (m.WParam.ToInt32() == 1)
                    Toggle(Native.GetForegroundWindow());
                if (m.WParam.ToInt32() == 2)
                    Cancel();
                return;
            }
            base.WndProc(ref m);
        }
        void Save()
        {
            if (busySave)
                return;
            busySave = true;
            try
            {
                Store.Save(data);
            }
            catch { Toast("Couldn’t save on this PC. Check the free space and app permissions."); }
            finally { busySave = false; }
        }
        void Changed()
        {
            Save();
            Snapshot();
            ShowIdle();
        }
        void Post(object value)
        {
            if (ready && !quitting && !web.IsDisposed)
            {
                try
                {
                    web.CoreWebView2.PostWebMessageAsJson(JsonConvert.SerializeObject(value));
                }
                catch (InvalidOperationException) { }
                catch (System.Runtime.InteropServices.COMException) { }
            }
        }
        void Toast(string message) => Post(new { type = "toast", message });
        void Snapshot()
        {
            Post(new
            {
                type = "state",
                settings = Pref,
                updates = UpdateInfo(),
                recent = data.recent,
                words = data.words,
                hasKey = !string.IsNullOrEmpty(data.key),
                launch = Native.Startup,
                hotkey,
                devices,
                phase,
                problem,
                last,
                info,
                canRetry = clip != null && phase == "idle",
                maximized = WindowState == FormWindowState.Maximized
            });
        }
        void Change(string field, int n)
        {
            switch (field)
            {
                case "mode":
                    Pref.mode = Preferences.Choice(n, 3);
                    break;
                case "color":
                    Pref.color = Preferences.Choice(n, 8);
                    break;
                case "motion":
                    Pref.motion = n == 1;
                    break;
                case "history":
                    Pref.history = n == 1;
                    break;
                case "floating":
                    Pref.floating = n == 1;
                    break;
                case "paste":
                    Pref.paste = n == 1;
                    break;
                case "updateCheck":
                    UpdatePreference(n == 1);
                    break;
                case "launch":
                    Native.Startup = n == 1;
                    break;
                case "style":
                    Pref.style = Preferences.Choice(n, 5);
                    break;
                case "language":
                    Pref.language = Preferences.Choice(n, 4);
                    break;
                case "mic":
                    Pref.mic = n >= 0 && n < devices.Length ? n : -1;
                    Pref.micName = Pref.mic >= 0 ? devices[Pref.mic] : "";
                    break;
                case "shortcut":
                    n = Preferences.Choice(n, 4);
                    if (hotkey)
                        Native.UnregisterHotKey(Handle, 1);
                    hotkey = Native.Bind(Handle, n);
                    if (hotkey)
                        Pref.shortcut = n;
                    else
                    {
                        hotkey = Native.Bind(Handle, Pref.shortcut);
                        Toast("That shortcut is in use. Choose a different one.");
                    }
                    break;
                default:
                    return;
            }
            Changed();
        }
        void MessageReceived(object sender, CoreWebView2WebMessageReceivedEventArgs e)
        {
            if (quitting || e.Source != AppUri)
                return;
            try
            {
                string json = e.WebMessageAsJson;
                if (json.Length > 200000)
                    return;
                var msg = JObject.Parse(json);
                string cmd = (string)msg["cmd"] ?? "", val = (string)msg["value"] ?? "", id = (string)msg["id"] ?? "";
                switch (cmd)
                {
                    case "ready":
                        ready = true;
                        Snapshot();
                        if (queued != "")
                        {
                            Post(new
                            {
                                type = "navigate",
                                page = queued
                            });
                            queued = "";
                        }
                        break;
                    case "min":
                        WindowState = FormWindowState.Minimized;
                        break;
                    case "max":
                        Maximize();
                        break;
                    case "close":
                        ToTray();
                        break;
                    case "quit":
                        Quit();
                        break;
                    case "drag":
                        int ht = (int?)msg["hit"] ?? 2;
                        if ((ht == 2 || (ht >= 10 && ht <= 17)) && (Native.GetAsyncKeyState(1) & 0x8000) != 0)
                        {
                            BeginInvoke((Action)(() =>
                            {
                                if (quitting || (Native.GetAsyncKeyState(1) & 0x8000) == 0)
                                    return;
                                Native.ReleaseCapture();
                                Native.SendMessage(Handle, 0xA1, (IntPtr)ht, IntPtr.Zero);
                            }));
                        }
                        break;
                    case "toggle":
                        Toggle(Handle);
                        break;
                    case "cancel":
                        Cancel();
                        break;
                    case "retry":
                        Retry();
                        break;
                    case "dismiss":
                        problem = "";
                        ClearClip();
                        Snapshot();
                        break;
                    case "devices":
                        devices = Recording.Devices();
                        Snapshot();
                        break;
                    case "configure":
                        Change(id, (int)msg["value"]);
                        break;
                    case "connect":
                        val = val.Trim();
                        if (!Regex.IsMatch(val, @"^gsk_[A-Za-z0-9_-]{20,230}$"))
                        {
                            Toast("Paste the full Groq key starting with gsk_.");
                            return;
                        }
                        string old = data.key;
                        try
                        {
                            data.key = val;
                            Store.Save(data);
                        }
                        catch { data.key = old; Toast("Couldn’t securely save the key."); return; }
                        Snapshot();
                        Post(new
                        {
                            type = "connected"
                        });
                        break;
                    case "forget":
                        Cancel();
                        data.key = "";
                        Changed();
                        Toast("Key removed from this PC.");
                        break;
                    case "release":
                        OpenRelease();
                        break;
                    case "checkUpdates":
                        CheckUpdates(true);
                        break;
                    case "keys":
                        Program.Link("https://console.groq.com/keys");
                        break;
                    case "micPrivacy":
                        Program.Link("ms-settings:privacy-microphone");
                        break;
                    case "copy":
                        if (val.Trim().Length != 0)
                        {
                            Clipboard.SetText(val);
                            Toast("Copied to clipboard.");
                        }
                        break;
                    case "word":
                        if (!data.Upsert(id, ((string)msg["spoken"] ?? "").Trim(), val.Trim()))
                        {
                            Toast("Use a unique spoken phrase and a spelling up to 80 characters. Limit 100 words.");
                            return;
                        }
                        Changed();
                        Post(new
                        {
                            type = "wordSaved"
                        });
                        break;
                    case "removeWord":
                        data.words.RemoveAll(w => w.spoken == id);
                        Changed();
                        break;
                    case "saveEdit":
                        var item = data.recent.Find(v => v.id == id) ?? (last?.id == id ? last : null);
                        if (item != null && val.Trim() != "" && val.Length <= 40000)
                        {
                            item.text = val.Trim();
                            Changed();
                            Toast("Changes saved.");
                        }
                        break;
                    case "erase":
                        data.recent.RemoveAll(r => r.id == id);
                        if (last?.id == id)
                            last = null;
                        Changed();
                        break;
                    case "clear":
                        data.recent.Clear();
                        last = null;
                        Changed();
                        break;
                }
            }
            catch { Toast("Piko couldn’t complete that action. Please try again."); Snapshot(); }
        }
    }
}
