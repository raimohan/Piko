using System;
using System.Diagnostics;
using System.IO;
using System.Threading;
using System.Windows.Forms;
using Microsoft.Web.WebView2.Core;

namespace Piko
{
    static class Program
    {
        [STAThread]
        static void Main(string[] args)
        {
            Application.EnableVisualStyles();
            Application.SetCompatibleTextRenderingDefault(false);
            using (var mutex = new Mutex(true, @"Local\Piko.Voice.1", out bool first))
            using (var signal = new EventWaitHandle(false, EventResetMode.AutoReset, @"Local\Piko.Voice.Show.1"))
            {
                if (!first)
                {
                    signal.Set();
                    return;
                }
                try
                {
                    if (string.IsNullOrEmpty(CoreWebView2Environment.GetAvailableBrowserVersionString()))
                        throw new InvalidOperationException();
                }
                catch { RuntimePrompt(); return; }
                Profile data;
                try
                {
                    data = Store.Load();
                }
                catch { MessageBox.Show("Piko couldn’t open your encrypted data. Check the Windows account and permissions for " + Store.Folder + ". Your data hasn’t been overwritten.", "Piko", MessageBoxButtons.OK, MessageBoxIcon.Warning); return; }
                using (var form = new MainWindow(data, Array.IndexOf(args, "--tray") >= 0))
                {
                    var handle = form.Handle;
                    var wait = ThreadPool.RegisterWaitForSingleObject(signal, (o, t) =>
                    {
                        try
                        {
                            form.BeginInvoke((Action)(() => form.Open()));
                        }
                        catch (InvalidOperationException) { }
                    }, null, Timeout.Infinite, false);
                    Application.Run(form);
                    wait.Unregister(null);
                }
            }
        }
        internal static void RuntimePrompt()
        {
            if (MessageBox.Show("Piko needs Microsoft Edge WebView2 Runtime. Open Microsoft’s download page, install the Evergreen Runtime and launch Piko again?", "Piko", MessageBoxButtons.YesNo, MessageBoxIcon.Information) == DialogResult.Yes)
                Link("https://developer.microsoft.com/microsoft-edge/webview2/#download-section");
        }
        internal static void Link(string url)
        {
            try
            {
                Process.Start(new ProcessStartInfo(url) { UseShellExecute = true });
            }
            catch { MessageBox.Show("Open " + url + " in your browser.", "Piko"); }
        }
    }
}
