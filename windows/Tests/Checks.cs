using System;
using System.Text;
using System.Collections.Generic;
using System.Linq;
using System.Threading;
using System.Threading.Tasks;
using System.Net;
using System.Net.Http;
using Newtonsoft.Json.Linq;

namespace Piko
{
    class Checks
    {
        static int count;
        static void Check(bool condition, string name)
        {
            if (!condition)
                throw new Exception(name);
            count++;
        }
        sealed class Mock : HttpMessageHandler
        {
            public string Content, Path;
            public HttpStatusCode Code = HttpStatusCode.OK;
            public int calls;
            public string Reply;
            public Queue<HttpResponseMessage> Sequence = new Queue<HttpResponseMessage>();
            protected override async Task<HttpResponseMessage> SendAsync(HttpRequestMessage msg, CancellationToken ct)
            {
                ct.ThrowIfCancellationRequested();
                Check(msg.Method == HttpMethod.Post, "POST");
                Check(msg.RequestUri.Host == "api.groq.com" && msg.RequestUri.Scheme == "https", "endpoint");
                Check(msg.Headers.Authorization.ToString() == "Bearer unit-fixture", "authorization");
                Content = Encoding.UTF8.GetString(await msg.Content.ReadAsByteArrayAsync());
                Check(!Content.Contains("unit-fixture"), "no key in payload");
                calls++;
                Path = msg.RequestUri.AbsolutePath;
                if (Sequence.Count>0) return Sequence.Dequeue();
                return new HttpResponseMessage(Code) { Content = new StringContent(Reply) };
            }
        }
        sealed class ReleasesMock : HttpMessageHandler
        {
            public int Status = 200;
            public string Body = "{\"tag_name\":\"v1.10.0\",\"draft\":false,\"prerelease\":false,\"html_url\":\"https://example.org\"}";
            protected override Task<HttpResponseMessage> SendAsync(HttpRequestMessage req, CancellationToken cancel)
            {
                Check(req.RequestUri.AbsoluteUri == "https://api.github.com/repos/raimohan/Piko/releases/latest", "repository");
                Check(req.Method == HttpMethod.Get && req.Headers.Authorization == null && req.Content == null, "public request");
                return Task.FromResult(new HttpResponseMessage((HttpStatusCode)Status) { Content = new StringContent(Body) });
            }
        }
        static async Task CheckReleases()
        {
            Check(Releases.Newer("v1.10.0", "1.9.8"), "minor version");
            Check(Releases.Newer("2.0", "1.99.9"), "major version");
            foreach (string tag in new[] { "1.2", "V1.2.0", "v1.0.9", "v2.0.1-alpha", "v3.0.0/evil", "000000000034.4", "", null })
                Check(!Releases.Newer(tag, "1.2.0"), "skip invalid tag");
            var wire = new ReleasesMock();
            using var http = new HttpClient(wire);
            var version = await Releases.Latest(CancellationToken.None, http);
            Check(Releases.Link(version) == "https://github.com/raimohan/Piko/releases/tag/v1.10.0", "ignore remote URL");
            Check(Releases.Parse(wire.Body.Replace("\"draft\":false", "\"draft\":true")) == "", "draft");
            Check(Releases.Parse(wire.Body.Replace("\"prerelease\":false", "\"prerelease\":true")) == "", "prerelease");
            wire.Status = 404;
            Check(await Releases.Latest(CancellationToken.None, http) == "", "empty repo");
            foreach (int status in new[] { 302, 403, 429, 503 })
            {
                wire.Status = status;
                try
                {
                    await Releases.Latest(CancellationToken.None, http);
                    throw new Exception("accepted invalid response");
                }
                catch (HttpRequestException) { Check(true, "failure"); }
            }
            var words = new[] { new Word("Shriya", "Shriya"), new Word("Nainish", "Nainish"), new Word("दीपिका", "दीपिका") };
            var found = SpellingHints.Find("Shreeya met Nay neesh and दिपिका", words);
            Check(found["Shreeya"] == "Shriya" && found["Nay neesh"] == "Nainish" && found["दिपिका"] == "दीपिका", "name suggestions");
            Check(!SpellingHints.Find("Shriya sent 50 to Aman", words).Any(), "no invented names");
            Check(!SpellingHints.Find("Shreeya", words.Append(new Word("Shreya", "Shreya"))).Any(), "ambiguous");
            var doc = new Groq("unit-fixture", 1, 0, words, http).Request("call shreeya");
            Check((string)JObject.Parse((string)doc["messages"].Last["content"])["pronunciationHints"]["shreeya"] == "Shriya", "model hint");
            Check(await new Groq("unit-fixture", 0, 4, words, http).Polish("call shreeya", CancellationToken.None) == "call shreeya", "no automatic replacement");
        }
        static async Task Main()
        {
            await CheckReleases();
            var profile = new Profile();
            Check(profile.Upsert("", "rai", "Rai"), "add");
            Check(!profile.Upsert("", "RAI", "Other"), "no case collision");
            Check(profile.Upsert("", "rai tube", "RaiTube"), "phrase");
            Check(profile.Upsert("", "inr", "$5"), "literal");
            Check(profile.Upsert("", "c++", "C plus plus"), "symbol");
            Check(!profile.Upsert("", "", ""), "empty");
            Check(profile.Upsert("rai", "rai", "Rai"), "edit");
            for (int n = 0; n < 85; n++)
                profile.Add(new Entry { text = n.ToString() });
            Check(profile.recent.Count == 80 && profile.recent.Last().text == "5", "history limit");
            profile.settings.history = false;
            profile.Add(new Entry { text = "private" });
            Check(profile.recent.First().text == "84", "history off");
            var wave = Wave.Encode(new byte[32000], 32000);
            Check(wave.Length == 32044 && BitConverter.ToInt32(wave, 4) == 32036, "wav length");
            Check(Encoding.ASCII.GetString(wave, 0, 4) == "RIFF" && Encoding.ASCII.GetString(wave, 8, 4) == "WAVE", "wave");
            Check(BitConverter.ToInt32(wave, 24) == 16000 && BitConverter.ToInt16(wave, 22) == 1 && BitConverter.ToInt16(wave, 34) == 16, "16k mono");
            Check(BitConverter.ToInt32(wave, 40) == 32000, "PCM length");
            var wire = new Mock();
            var http = new HttpClient(wire);
            var t = CancellationToken.None;
            var api = new Groq("unit-fixture", 0, 0, profile.words, http);
            Check(api.Spell("Rai tube train. rai, INR & C++!").Equals("RaiTube train. Rai, $5 & C plus plus!"), "spell");
            var raw = "I'll come tomorrow. Today I don't have time. Wait, I can come today instead of tomorrow.";
            wire.Reply = new JObject { { "text", raw } }.ToString();
            Check(await api.Listen(wave, t) == raw, "listen");
            Check(wire.Path == "/openai/v1/audio/transcriptions" && wire.Content.Contains(Groq.Ear), "transcription path");
            Check(wire.Content.Contains("dictation.wav") && wire.Content.Contains("audio/wav") && wire.Content.Contains("RaiTube"), "multipart");
            Check(!wire.Content.Contains("language"), "auto");
            wire.Reply = "{\"choices\":[{\"finish_reason\":\"stop\",\"message\":{\"content\":\"I’ll come today.\"}}]}";
            Check((await api.Polish(raw, t)) == "I’ll come today.", "final");
            Check(wire.Path == "/openai/v1/chat/completions", "completion path");
            var obj = JObject.Parse(wire.Content);
            Check((string)obj["model"] == Groq.Editor && (string)obj["reasoning_effort"] == "medium" && !(bool)obj["include_reasoning"], "model");
            Check(JObject.Parse((string)obj["messages"].Last["content"])["speech"].ToString() == raw, "complete input");
            Check(obj["messages"].Count() > 2 && obj["messages"].Any(m => ((string)m["content"]).Contains("Maybe")), "repair examples");
            for (int l = 0; l < 4; l++)
                for (int i = 0; i < 4; i++)
                {
                    var text = Groq.Rules(l, i);
                    Check(text.Contains("entire dictation") && text.Contains("last definite choice") && text.Contains("uncertain alternatives"), "correction");
                }
            HttpResponseMessage Edited(string content) =>
                new HttpResponseMessage(HttpStatusCode.OK){Content = new StringContent(
                    new JObject{{"choices",new JArray(new JObject{{"finish_reason","stop"},{"message",new JObject{{"content",content}}}})}}.ToString())};
            var names = new List<Word>{new Word("Anirudh","Anirudh")};
            Check(SpellingHints.Find("Meet Aniradh",names)["Aniradh"]=="Anirudh","nearby spelling");
            names.Add(new Word("Aniridh","Aniridh"));
            Check(!SpellingHints.Find("Meet Aniradh",names).Any(),"skip ambiguous spelling");
            Check(!Groq.NeedsRevision("Shayad main aaj aa sakun.","Shayad main aaj aa sakun.",0),"tentative plans");
            foreach (var pair in new[] {
                (raw, "I’ll come today."),
                ("Main kal aaunga. Nahi ruko, main aaj aaunga.","Main aaj aaunga."),
                ("मैं कल आऊँगी। रुको, आज आऊँगी।","मैं आज आऊँगी।"),
                ("Meet at four, sorry five.","Meet at five."),
                ("He don't know how to push to the get hub repository.","He doesn’t know how to push to the GitHub repository.")
            }) {
                int first=wire.calls;
                wire.Sequence.Enqueue(Edited(pair.Item1));
                wire.Sequence.Enqueue(Edited(pair.Item2));
                Check(await api.Polish(pair.Item1,t)==pair.Item2,"second pass");
                Check(wire.calls==first+2 && (string)JObject.Parse(wire.Content)["reasoning_effort"]=="medium","bounded retry");
                Check(!Groq.NeedsRevision(pair.Item1,pair.Item1,4),"verbatim no correction");
            }
            wire.Sequence.Enqueue(new HttpResponseMessage(HttpStatusCode.Forbidden));
            wire.Sequence.Enqueue(Edited("Hello."));
            Check(await api.Polish("Hello",t)=="Hello." && (string)JObject.Parse(wire.Content)["model"]=="openai/gpt-oss-20b","fallback");
            Check((string)api.Request("Hello")["reasoning_effort"]=="low","fast simple edit");
            int prior = wire.calls;
            Check((await new Groq("unit-fixture", 1, 4, profile.words, http).Polish(raw, t)) == raw && prior == wire.calls, "verbatim bypass");
            var hi = new Groq("unit-fixture", 3, 1, profile.words, http);
            Check(hi.Request("कल, रुको आज").ToString().Contains("Main aaj"), "Hinglish examples");
            wire.Reply = "{\"text\":\"noise\",\"segments\":[{\"no_speech_prob\":0.93,\"avg_logprob\":-2}]}";
            try
            {
                await hi.Listen(wave, t);
                Check(false, "silence");
            }
            catch (SpeechError e) { Check(!e.Retry, "reject silence"); }
            Check(wire.Content.Contains("language") && wire.Content.Contains("\r\nhi\r\n"), "Hindi input");
            foreach (int status in new[] { 401, 403, 413, 429, 503 })
            {
                wire.Code = (HttpStatusCode)status;
                try
                {
                    await api.Listen(wave, t);
                    Check(false, "expected failure");
                }
                catch (SpeechError e) { Check(e.Retry == (status == 429 || status == 503), "retry policy"); }
            }
            try
            {
                await api.Listen(wave, new CancellationToken(true));
                Check(false, "cancel");
            }
            catch (OperationCanceledException) { Check(true, "cancelled"); }
            Console.WriteLine(count + " checks passed without a network request.");
        }
    }
}
