using System;
using System.Collections.Generic;
using System.IO;
using System.Text;
using NAudio.Wave;

namespace Piko
{
    // All recording buffers live in memory. Stop and cancel close the capture device.
    sealed class Recording : IDisposable
    {
        public const int Rate = 16000, Seconds = 180, Limit = Seconds * Rate * 2;
        readonly object gate = new object();
        readonly MemoryStream pcm = new MemoryStream();
        WaveInEvent device;
        bool ended;
        public volatile bool Failed;
        public volatile float Level;
        public int Millis
        {
            get
            {
                lock (gate)
                    return (int)pcm.Length / 32;
            }
        }
        public static string[] Devices()
        {
            var names = new List<string>();
            try
            {
                for (int i = 0; i < WaveInEvent.DeviceCount; i++)
                    names.Add(WaveInEvent.GetCapabilities(i).ProductName);
            }
            catch { }
            return names.ToArray();
        }
        public void Start(int index)
        {
            device = new WaveInEvent { DeviceNumber = index, WaveFormat = new WaveFormat(Rate, 16, 1), BufferMilliseconds = 40, NumberOfBuffers = 4 };
            device.DataAvailable += Data;
            device.RecordingStopped += (s, e) => { lock (gate) { if (!ended) Failed = true; } };
            device.StartRecording();
        }
        void Data(object sender, WaveInEventArgs e)
        {
            lock (gate)
            {
                if (ended)
                    return;
                int n = Math.Min(Limit - (int)pcm.Length, e.BytesRecorded);
                if (n < 2)
                    return;
                pcm.Write(e.Buffer, 0, n);
                double sum = 0;
                for (int i = 0; i + 1 < n; i += 2)
                {
                    double v = (short)(e.Buffer[i] | (e.Buffer[i + 1] << 8));
                    sum += v * v;
                }
                double rms = Math.Sqrt(sum / (n / 2)) / 32768;
                Level = (float)Math.Min(1, Math.Max(0, (Math.Log10(Math.Max(.0001, rms)) + 3.1) / 2.1));
            }
        }
        public byte[] Finish()
        {
            lock (gate)
            {
                ended = true;
                if (pcm.Length < Rate * .55)
                    throw new SpeechError("Try speaking for a little longer.");
                return Wave.Encode(pcm.GetBuffer(), (int)pcm.Length);
            }
        }
        public void Dispose()
        {
            lock (gate)
                ended = true;
            if (device != null)
            {
                device.DataAvailable -= Data;
                try
                {
                    device.StopRecording();
                }
                catch { }
                try
                {
                    device.Dispose();
                }
                catch { }
                device = null;
            }
            Array.Clear(pcm.GetBuffer(), 0, (int)pcm.Length);
            pcm.Dispose();
        }
    }
}
