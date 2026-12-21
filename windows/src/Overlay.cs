using System;
using System.Drawing;
using System.Drawing.Drawing2D;
using System.Drawing.Imaging;
using System.Diagnostics;
using System.Linq;
using System.Runtime.InteropServices;
using System.Windows.Forms;

namespace Piko
{
    sealed class Overlay : Form
    {
        [StructLayout(LayoutKind.Sequential, Pack = 1)]
        struct Blend
        {
            public byte op, flags, alpha, format;
        }
        [DllImport("user32.dll")] static extern bool UpdateLayeredWindow(IntPtr h, IntPtr dest, ref Point at, ref Size size, IntPtr src, ref Point offset, int key, ref Blend b, int flags);
        [DllImport("user32.dll")] static extern IntPtr GetDC(IntPtr hwnd);
        [DllImport("user32.dll")] static extern int ReleaseDC(IntPtr hwnd, IntPtr dc);
        [DllImport("gdi32.dll")] static extern IntPtr CreateCompatibleDC(IntPtr dc);
        [DllImport("gdi32.dll")] static extern bool DeleteDC(IntPtr dc);
        [DllImport("gdi32.dll")] static extern IntPtr SelectObject(IntPtr dc, IntPtr obj);
        [DllImport("gdi32.dll")] static extern bool DeleteObject(IntPtr obj);
        public event Action StartOrDone, CancelTake, Review, Moved;
        public event Action HideBubble;
        readonly Preferences prefs;
        readonly Timer frames = new Timer { Interval = 16 };
        readonly Stopwatch time = Stopwatch.StartNew();
        static readonly int[] tones = { 0x3c4ff5, 0x7840d7, 0xc22d86, 0xcc334b, 0xb6520b, 0x117e55, 0x007a84, 0x505967 };
        static readonly Color WaveColor = Color.FromArgb(168, 185, 255);
        readonly float[] samples = new float[19];
        string state = "off", caption = "";
        int elapsed;
        long began;
        float initial = 52, current = 52, goal = 52;
        bool pressed, drag;
        Point anchor, down, origin;
        float D => DeviceDpi / 96f;
        public Overlay(Preferences pref)
        {
            prefs = pref;
            FormBorderStyle = FormBorderStyle.None;
            AutoScaleMode = AutoScaleMode.None;
            TopMost = true;
            ShowInTaskbar = false;
            StartPosition = FormStartPosition.Manual;
            Text = "Piko floating microphone";
            var rect = Screen.PrimaryScreen.WorkingArea;
            anchor = new Point(pref.posX ?? (rect.Left + rect.Width / 2), pref.posY ?? (rect.Bottom - 82));
            frames.Tick += (s, e) => Render();
        }
        protected override bool ShowWithoutActivation => true;
        protected override CreateParams CreateParams
        {
            get
            {
                var p = base.CreateParams;
                p.ExStyle |= 0x08000000 | 0x00080000 | 0x80;
                p.ExStyle &= ~0x40000;
                return p;
            }
        }
        protected override void WndProc(ref Message m)
        {
            if (m.Msg == 0x21)
            {
                m.Result = new IntPtr(3);
                return;
            }
            base.WndProc(ref m);
            if ((m.Msg == 0x02e0 || m.Msg == 0x007e) && Visible && !IsDisposed)
                BeginInvoke((Action)Render);
        }
        public void Mode(string next, string label = "")
        {
            if (IsDisposed)
                return;
            caption = label;
            if (next == "off")
            {
                frames.Stop();
                state = next;
                Hide();
                return;
            }
            bool fresh = state != next || !Visible;
            state = next;
            if (fresh)
            {
                initial = Visible ? current : 50;
                goal = next == "idle" ? 52 : next == "recording" ? 246 : next == "notice" ? 204 : 208;
                began = time.ElapsedMilliseconds;
                if (next == "recording")
                {
                    elapsed = 0;
                    Array.Clear(samples, 0, samples.Length);
                }
            }
            if (!Visible)
            {
                Location = anchor;
                Show();
            }
            Render();
            if (fresh && Motion || next == "recording" || next == "working")
                frames.Start();
        }
        public void Sample(float value, int ms)
        {
            elapsed = ms;
            Array.Copy(samples, 1, samples, 0, samples.Length - 1);
            samples[samples.Length - 1] = value * .58f + samples[samples.Length - 2] * .42f;
        }
        bool Motion => prefs.motion && SystemInformation.IsMenuAnimationEnabled;
        protected override void OnMouseDown(MouseEventArgs e)
        {
            if (e.Button == MouseButtons.Right && state == "idle")
            {
                HideBubble?.Invoke();
                return;
            }
            if (e.Button != MouseButtons.Left)
                return;
            Capture = true;
            pressed = true;
            drag = false;
            down = Cursor.Position;
            origin = anchor;
        }
        protected override void OnMouseMove(MouseEventArgs e)
        {
            if (!pressed)
                return;
            Point mouse = Cursor.Position;
            int dx = mouse.X - down.X, dy = mouse.Y - down.Y;
            if (!drag && Math.Abs(dx) + Math.Abs(dy) < 5 * D)
                return;
            drag = true;
            anchor = new Point(origin.X + dx, origin.Y + dy);
            Render();
        }
        protected override void OnMouseCaptureChanged(EventArgs e)
        {
            if (!Capture)
                pressed = false;
            base.OnMouseCaptureChanged(e);
        }
        protected override void OnMouseUp(MouseEventArgs e)
        {
            if (!pressed || e.Button != MouseButtons.Left)
                return;
            pressed = false;
            Capture = false;
            if (drag)
            {
                prefs.posX = anchor.X;
                prefs.posY = anchor.Y;
                Moved?.Invoke();
                return;
            }
            float x = e.X / D - 8;
            if (state == "idle")
                StartOrDone?.Invoke();
            else if (state == "notice")
                Review?.Invoke();
            else if (x < 48)
                CancelTake?.Invoke();
            else if (state == "recording" && x > current - 52)
                StartOrDone?.Invoke();
        }
        static GraphicsPath Round(float x, float y, float w, float h)
        {
            var path = new GraphicsPath();
            path.AddArc(x, y, h, h, 90, 180);
            path.AddArc(x + w - h, y, h, h, -90, 180);
            path.CloseFigure();
            return path;
        }
        void Render()
        {
            if (!Visible || state == "off" || IsDisposed)
                return;
            bool motion = Motion;
            float f = motion ? Math.Min(1, (time.ElapsedMilliseconds - began) / 235f) : 1;
            float t = 1 - (1 - f) * (1 - f) * (1 - f);
            current = Math.Max(52, initial + (goal - initial) * t);
            if (f >= 1 && state != "recording" && state != "working")
                frames.Stop();
            if (f >= 1)
                frames.Interval = state == "recording" || !motion ? 40 : 23;
            else
                frames.Interval = 16;
            var size = new Size((int)Math.Ceiling((current + 16) * D), (int)Math.Ceiling(70 * D));
            var bounds = Screen.FromPoint(anchor).WorkingArea;
            Point at = new Point(Math.Min(bounds.Right - size.Width, Math.Max(bounds.Left, anchor.X - size.Width / 2)),
                               Math.Min(bounds.Bottom - size.Height, Math.Max(bounds.Top, anchor.Y - size.Height / 2)));
            if (drag && Screen.AllScreens.Any(s => s.WorkingArea.Contains(Cursor.Position)))
                anchor = new Point(at.X + size.Width / 2, at.Y + size.Height / 2);
            using (var image = new Bitmap(size.Width, size.Height, PixelFormat.Format32bppPArgb))
            {
                using (var g = Graphics.FromImage(image))
                {
                    g.SmoothingMode = SmoothingMode.AntiAlias;
                    g.TextRenderingHint = System.Drawing.Text.TextRenderingHint.AntiAliasGridFit;
                    g.ScaleTransform(D, D);
                    g.TranslateTransform(8, 8);
                    for (int i = 6; i > 0; i--)
                    {
                        using (var path = Round(-i, 2 - i, current + i * 2, 52 + i * 2))
                        using (var shadow = new SolidBrush(Color.FromArgb(3 + (6 - i) * 2, 0, 0, 0)))
                            g.FillPath(shadow, path);
                    }
                    using (var path = Round(0, 0, current, 52))
                    using (var ink = new SolidBrush(state == "idle" ? Color.FromArgb(unchecked((int)0xff000000) | tones[prefs.color]) : Color.Black))
                    {
                        g.FillPath(ink, path);
                        g.SetClip(path);
                    }
                    using (var white = new Pen(Color.White, 2.45f) { StartCap = LineCap.Round, EndCap = LineCap.Round })
                    {
                        if (state == "idle" || current < 166)
                        {
                            for (int i = 0; i < 5; i++)
                            {
                                float h = new[] { 2.4f, 7, 11.5f, 7, 2.4f }[i];
                                float x = current / 2 + (i - 2) * 5;
                                g.DrawLine(white, x, 26 - h, x, 26 + h);
                            }
                        }
                        else if (state == "notice")
                        {
                            Write(g, caption, 4, current - 8, 14);
                        }
                        else
                        {
                            g.DrawLine(white, 17, 20, 29, 32);
                            g.DrawLine(white, 17, 32, 29, 20);
                            if (state == "recording")
                            {
                                using (var bars = new Pen(WaveColor, 3.3f) { StartCap = LineCap.Round, EndCap = LineCap.Round })
                                {
                                    for (int i = 0; i < samples.Length; i++)
                                    {
                                        float x = 48 + i * (current - 148) / (samples.Length - 1), h = .35f + samples[i] * 16;
                                        g.DrawLine(bars, x, 26 - h, x, 26 + h);
                                    }
                                }
                                Write(g, (elapsed / 60000) + ":" + ((elapsed / 1000) % 60).ToString("D2"), current - 94, 46, 14);
                                g.FillEllipse(Brushes.White, current - 47, 5, 42, 42);
                                using (var tick = new Pen(Color.Black, 2.6f) { StartCap = LineCap.Round, EndCap = LineCap.Round, LineJoin = LineJoin.Round })
                                {
                                    g.DrawLines(tick, new[] { new PointF(current - 33, 26), new PointF(current - 28, 31), new PointF(current - 19, 21) });
                                }
                            }
                            else
                            {
                                using (var bars = new Pen(WaveColor, 3.2f) { StartCap = LineCap.Round, EndCap = LineCap.Round })
                                {
                                    for (int i = 0; i < 6; i++)
                                    {
                                        float h = (float)(5 + 4 * Math.Sin(i * .92 - (motion ? time.ElapsedMilliseconds * .009 : 0)));
                                        g.DrawLine(bars, 48 + i * 5, 26 - h, 48 + i * 5, 26 + h);
                                    }
                                }
                                Write(g, caption, 78, current - 84, 14);
                            }
                        }
                    }
                }
                IntPtr screen = GetDC(IntPtr.Zero), mem = CreateCompatibleDC(screen);
                IntPtr bm = image.GetHbitmap(Color.FromArgb(0)), old = SelectObject(mem, bm);
                try
                {
                    var blend = new Blend { alpha = 255, format = 1 };
                    Point zero = Point.Empty;
                    UpdateLayeredWindow(Handle, screen, ref at, ref size, mem, ref zero, 0, ref blend, 2);
                }
                finally { SelectObject(mem, old); DeleteObject(bm); DeleteDC(mem); ReleaseDC(IntPtr.Zero, screen); }
            }
        }
        static void Write(Graphics g, string label, float x, float width, float size)
        {
            using (var font = new Font("Segoe UI", size, FontStyle.Bold, GraphicsUnit.Pixel))
            using (var align = new StringFormat { Alignment = StringAlignment.Center, LineAlignment = StringAlignment.Center, FormatFlags = StringFormatFlags.NoWrap, Trimming = StringTrimming.EllipsisCharacter })
                g.DrawString(label, font, Brushes.White, new RectangleF(x, 0, width, 51), align);
        }
        protected override void Dispose(bool disposing)
        {
            if (disposing)
                frames.Dispose();
            base.Dispose(disposing);
        }
    }
}
