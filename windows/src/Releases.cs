using System;
using System.IO;
using System.Net;
using System.Net.Http;
using System.Text.RegularExpressions;
using System.Threading;
using System.Threading.Tasks;
using Newtonsoft.Json.Linq;

namespace Piko
{
    /// Only release metadata is read. No links from the JSON are opened.
    internal static class Releases
    {
        internal const string Api = "https://api.github.com/repos/raimohan/Piko/releases/latest";
        const string Web = "https://github.com/raimohan/Piko/releases/tag/";
        static readonly Regex Tag = new Regex(@"\A[vV]?[0-9]{1,8}\.[0-9]{1,8}(?:\.[0-9]{1,8})?\z", RegexOptions.CultureInvariant);
        static readonly HttpClient Client = new HttpClient(new HttpClientHandler { AllowAutoRedirect = false, UseCookies = false })
        {
            Timeout = TimeSpan.FromSeconds(10),
            MaxResponseContentBufferSize = 1024 * 1024
        };
        internal static string Display(string tag) => tag != null && Tag.IsMatch(tag) ? tag.TrimStart('v', 'V') : "";
        static Version Read(string tag)
        {
            string v = Display(tag);
            if (v == "")
                return null;
            return Version.Parse(v.Split('.').Length == 2 ? v + ".0" : v);
        }
        internal static bool Newer(string tag, string current)
        {
            var a = Read(tag);
            var b = Read(current);
            return a != null && b != null && a > b;
        }
        internal static string Link(string tag)
        {
            if (Display(tag) == "")
                throw new ArgumentException("Invalid release tag");
            return Web + tag;
        }
        internal static string Parse(string input)
        {
            var json = JObject.Parse(input);
            if ((bool)json["draft"] || (bool)json["prerelease"])
                return "";
            var tag = (string)json["tag_name"];
            if (Display(tag) == "")
                throw new InvalidDataException();
            return tag;
        }
        internal static async Task<string> Latest(CancellationToken cancel, HttpClient client = null)
        {
            using (var request = new HttpRequestMessage(HttpMethod.Get, Api))
            {
                request.Headers.UserAgent.ParseAdd("Piko-Windows");
                request.Headers.Accept.ParseAdd("application/vnd.github+json");
                using (var reply = await (client ?? Client).SendAsync(request, cancel).ConfigureAwait(false))
                {
                    if (reply.StatusCode == HttpStatusCode.NotFound)
                        return "";
                    if (reply.StatusCode != HttpStatusCode.OK)
                        throw new HttpRequestException();
                    var body = await reply.Content.ReadAsStringAsync().ConfigureAwait(false);
                    return Parse(body);
                }
            }
        }
    }
}
