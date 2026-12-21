using System;
using System.IO;
using System.Text;
namespace Piko
{
    static class Wave
    {
        public static byte[] Encode(byte[] bytes, int length)
        {
            if (length < 0 || length > bytes.Length || (length & 1) != 0)
                throw new ArgumentException();
            var data = new byte[44 + length];
            using (var writer = new BinaryWriter(new MemoryStream(data), Encoding.ASCII))
            {
                writer.Write(Encoding.ASCII.GetBytes("RIFF"));
                writer.Write(36 + length);
                writer.Write(Encoding.ASCII.GetBytes("WAVEfmt "));
                writer.Write(16);
                writer.Write((short)1);
                writer.Write((short)1);
                writer.Write(16000);
                writer.Write(32000);
                writer.Write((short)2);
                writer.Write((short)16);
                writer.Write(Encoding.ASCII.GetBytes("data"));
                writer.Write(length);
                writer.Write(bytes, 0, length);
            }
            return data;
        }
    }
}
