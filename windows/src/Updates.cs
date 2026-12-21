using System;
using System.Threading;
using System.Windows.Forms;

namespace Piko
{
    sealed partial class MainWindow
    {
        readonly System.Windows.Forms.Timer updatesTimer = new System.Windows.Forms.Timer { Interval = 5 * 60 * 1000 };
        readonly CancellationTokenSource releaseCancel = new CancellationTokenSource();
        readonly string installed = typeof(MainWindow).Assembly.GetName().Version.ToString(3);
        string updateState = "Check GitHub for a newer version";
        bool checking;
        string Available => Releases.Newer(data.releaseTag, installed) ? data.releaseTag : "";
        object UpdateInfo() => new { version = installed, tag = Releases.Display(Available), status = updateState, checking };
        void StartUpdates()
        {
            updatesTimer.Tick += (s, e) => CheckUpdates(false);
            if (Pref.updateCheck)
            {
                updatesTimer.Start();
                CheckUpdates(false);
            }
        }
        void EndUpdates()
        {
            updatesTimer.Dispose();
            releaseCancel.Cancel();
            releaseCancel.Dispose();
        }
        void UpdatePreference(bool on)
        {
            Pref.updateCheck = on;
            if (on)
            {
                updatesTimer.Start();
                CheckUpdates(false);
            }
            else
                updatesTimer.Stop();
        }
        void OpenRelease()
        {
            if (Available != "")
                Program.Link(Releases.Link(Available));
        }
        async void CheckUpdates(bool manual)
        {
            if (quitting || checking || (!manual && !Pref.updateCheck))
                return;
            checking = true;
            updateState = "Checking GitHub…";
            Post(new
            {
                type = "updates",
                updates = UpdateInfo()
            });
            try
            {
                string tag = await Releases.Latest(releaseCancel.Token);
                if (quitting)
                    return;
                bool changed = tag != data.releaseTag;
                data.releaseTag = tag;
                updateState = Available != "" ? "New release on GitHub" : tag == "" ? "No stable release published" : "You’re up to date";
                if (changed)
                {
                    Save();
                    if (Available != "" && !focused && !manual)
                        tray.ShowBalloonTip(5000, "Piko update available", "Version " + Releases.Display(tag) + " is available. Open Piko to review the release.", ToolTipIcon.Info);
                }
            }
            catch (Exception)
            {
                updateState = "Couldn’t check GitHub. Click to retry.";
            }
            finally
            {
                checking = false;
                if (!quitting)
                    Post(new
                    {
                        type = "updates",
                        updates = UpdateInfo()
                    });
            }
        }
    }
}
