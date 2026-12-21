using System;
using System.Text;
using System.Collections.Generic;
using System.IO;
using System.Linq;
using System.Security.Cryptography;
using Newtonsoft.Json;

namespace Piko
{
    // The entire local profile, including text and credentials, is protected per Windows user.
    static class Store
    {
        public static readonly string Folder = Path.Combine(Environment.GetFolderPath(Environment.SpecialFolder.LocalApplicationData), "Piko", "Voice");
        static readonly string FileName = Path.Combine(Folder, "profile.bin");
        public static Profile Load()
        {
            Directory.CreateDirectory(Folder);
            if (!File.Exists(FileName))
                return new Profile();
            byte[] payload = ProtectedData.Unprotect(File.ReadAllBytes(FileName), null, DataProtectionScope.CurrentUser);
            try
            {
                var p = JsonConvert.DeserializeObject<Profile>(Encoding.UTF8.GetString(payload));
                if (p == null || p.settings == null || p.words == null || p.recent == null)
                    throw new InvalidDataException();
                p.settings.Normalize();
                return p;
            }
            finally { Array.Clear(payload, 0, payload.Length); }
        }
        public static void Save(Profile p)
        {
            string temp = FileName + ".new";
            byte[] payload = Encoding.UTF8.GetBytes(JsonConvert.SerializeObject(p));
            try
            {
                File.WriteAllBytes(temp, ProtectedData.Protect(payload, null, DataProtectionScope.CurrentUser));
                if (File.Exists(FileName))
                    File.Replace(temp, FileName, null);
                else
                    File.Move(temp, FileName);
            }
            finally
            {
                Array.Clear(payload, 0, payload.Length);
                if (File.Exists(temp))
                    File.Delete(temp);
            }
        }
    }
}
