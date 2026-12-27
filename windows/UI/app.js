"use strict";
const $ = (q) => document.querySelector(q);
const bridge = window.chrome?.webview;
const send = (cmd, fields = {}) => bridge?.postMessage({ cmd, ...fields });
const escapeText = (value) =>
  String(value ?? "").replace(
    /[&<>"']/g,
    (c) => ({ "&": "&amp;", "<": "&lt;", ">": "&gt;", '"': "&quot;", "'": "&#39;" })[c],
  );
const icon = (name, size = 21) =>
  `<svg aria-hidden="true" class="icon" width="${size}" height="${size}" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-linejoin="round" stroke-linecap="round" stroke-width="2.02">${glyphs[name] || ""}</svg>`;
const palettes = ["Blue", "Violet", "Pink", "Cherry", "Amber", "Jade", "Teal", "Slate"];
const primary = [
  "#3c4ff5",
  "#7840d7",
  "#c22d86",
  "#cc334b",
  "#b6520b",
  "#117e55",
  "#007a84",
  "#505967",
];
const tints = [
  "#a9b7ff",
  "#d2afff",
  "#ffa9d8",
  "#ff9f9c",
  "#ffc082",
  "#74e3ae",
  "#81e0e7",
  "#c5cbd7",
];
const modes = ["System", "Light", "Dark"];
const languages = ["Auto", "English", "Hindi", "Hinglish"];
const styles = ["Smart", "Casual", "Formal", "List", "Verbatim"];
const hotkeys = ["Ctrl + Alt + Space", "Ctrl + Shift + Space", "Ctrl + Alt + P", "Alt + Shift + P"];
const examples = [
  ["", "I’ll come tomorrow. Wait, ", "I can come today instead.", "I’ll come today."],
  ["Let’s meet at ", "four, sorry, ", "five tomorrow.", "Let’s meet at five tomorrow."],
  ["Kal ", "umm, actually, ", "call kar lena.", "Kal call kar lena."],
  [
    "Please send the files to ",
    "Karan, no, ",
    "Aditi by noon.",
    "Please send the files to Aditi by noon.",
  ],
];
const night = matchMedia("(prefers-color-scheme: dark)");
const less = matchMedia("(prefers-reduced-motion: reduce)");
let s,
  p,
  page = "home",
  sample = 0,
  query = "",
  dialog = "",
  editId = "",
  active = null,
  toastTimeout,
  lastLevel = 0;
const icoButton = (action, name, label, size = 19) =>
  `<button type="button" class="ib" data-do="${action}" aria-label="${label}" title="${label}">${icon(name, size)}</button>`;
const switcher = (field, on, label) =>
  `<button class="toggle" role="switch" aria-label="${label}" aria-checked="${!!on}" data-do="flip:${field}"><i></i></button>`;
const formatTime = (ms) =>
  Math.floor(ms / 60000) + ":" + String(Math.floor(ms / 1000) % 60).padStart(2, "0");
const keycaps = () =>
  hotkeys[p.shortcut]
    .split(" + ")
    .map((k) => `<kbd>${k}</kbd>`)
    .join("<small>+</small>");
const cardsByDate = (entry) =>
  new Date(entry.at).toLocaleString(undefined, {
    day: "numeric",
    month: "short",
    hour: "numeric",
    minute: "2-digit",
  });
function theme() {
  const dark = p.mode === 2 || (p.mode === 0 && night.matches);
  document.body.classList.toggle("dark", dark);
  document.body.classList.toggle("still", !p.motion || less.matches);
  document.body.style.setProperty("--primary", primary[p.color]);
  document.body.style.setProperty("--accent", dark ? tints[p.color] : primary[p.color]);
  document.documentElement.style.colorScheme = dark ? "dark" : "light";
}
night.addEventListener("change", () => {
  if (p) theme();
});
less.addEventListener("change", () => {
  if (p) theme();
});
function caption() {
  $("#caption").innerHTML =
    icoButton("min", "min", "Minimize", 17) +
    icoButton("max", s?.maximized ? "restore" : "max", s?.maximized ? "Restore" : "Maximize", 15) +
    icoButton("close", "close", "Close to tray", 17);
  $("#resize").innerHTML = s?.maximized
    ? ""
    : [10, 11, 12, 13, 14, 15, 16, 17].map((hit) => `<b data-hit="${hit}"></b>`).join("");
}
caption();
function rail() {
  $("#rail").innerHTML =
    `<button class="brand" data-do="go:home" aria-label="Piko home"><img src="piko.png" draggable="false" alt=""><strong>Piko<span>.</span></strong></button>
    <nav>${[
      ["home", "Home"],
      ["history", "History"],
      ["book", "Dictionary"],
    ]
      .map(
        ([n, label]) =>
          `<button class="nav ${page === n ? "here" : ""}" data-do="go:${n}" title="${label}">${icon(n, 22)}<span>${label}</span></button>`,
      )
      .join("")}</nav>
    <div class="flexer"></div>
    ${s.phase !== "idle" && page !== "home" ? `<button class="nav live" data-do="go:home">${icon("audio")}<span>Dictating</span></button>` : ""}
    <div class="floatrow"><button class="nav" data-do="flip:floating" title="Show a draggable mic over other apps">${icon("audio", 22)}<span>Floating mic</span></button>${switcher("floating", p.floating, "Floating mic")}</div>
    <button class="nav ${page === "settings" || page === "themes" ? "here" : ""}" data-do="go:settings" title="Settings">${icon("settings", 22)}<span>Settings</span></button>`;
}
function sky() {
  const stars = [
    [20, 43, 14, "gold"],
    [34, 26, 15, "white"],
    [29, 58, 23, "white"],
    [62, 39, 11, "white"],
    [71, 54, 28, "gold"],
    [77, 26, 12, "white"],
    [66, 66, 12, "white"],
    [38, 69, 10, "gold"],
  ];
  return `<div class="sky" aria-hidden="true">
   <svg class="paths" viewBox="0 0 900 314" preserveAspectRatio="none">
    <path class="trail" d="M-50 132 C103 304 249 159 186 157 C117 154 185 282 367 174" fill="none" stroke-width="2.6" stroke-dasharray="6 8" stroke-linecap="round"/>
    <path class="cloud back" d="M-5 156 Q36 141 83 199 C125 186 169 218 188 255 Q247 212 318 267 C411 243 487 288 553 268 Q590 237 650 251 Q691 207 751 213 Q780 153 843 177 Q860 136 905 134 L905 330H-5Z"/>
    <path class="cloud front" d="M-5 173 Q41 165 73 221 C133 202 172 237 182 268 Q240 226 303 280 Q356 254 406 293 Q487 269 539 288 Q588 240 652 270 Q701 221 766 235 Q783 183 850 196 Q864 153 905 155 L905 330H-5Z"/>
   </svg>${stars.map(([x, y, d, col], i) => `<svg class="star ${col}" style="left:${x}%;top:${y}%;width:${d}px;animation-delay:-${i * 0.71}s" viewBox="0 0 26 32"><path fill="currentColor" d="M13 0C14.5 11 16 14 26 16C16 18 14 21 13 32C12 21 10 18 0 16C10 14 12 11 13 0Z"/></svg>`).join("")}
    <div class="mascot"><img draggable="false" src="piko.png" alt=""></div>
  </div>`;
}
const lines = (flipped = false) =>
  `<div class="sides ${flipped ? "flipped" : ""}">${[4, 8, 15, 10, 24, 33, 16, 25, 46, 27, 15, 28, 16, 10, 5].map((v, i) => `<i style="height:${v}px;animation-delay:-${i * 0.17}s"></i>`).join("")}</div>`;
function previewBar() {
  return `<div class="demo" aria-label="Recording bar preview">${icon("close", 19)}<div class="dots">${[3, 4, 6, 13, 22, 15, 8, 6, 12, 18, 24, 14, 6, 3, 5, 9, 6].map((n, i) => `<i style="--length:${n}px;animation-delay:-${i * 0.1}s"></i>`).join("")}</div><span>0:02</span><div class="ok">${icon("check", 19)}</div></div>`;
}
function controls() {
  if (s.phase === "idle") {
    return `<div class="recordbar">${lines()}<button class="record" data-do="toggle">${icon("mic", 25)}Start dictation</button>${lines(true)}</div>
      <div class="choosers"><button data-do="choose:language">${icon("language", 18)}${languages[p.language]}${icon("down", 14)}</button><em></em><button data-do="choose:style">${icon("style", 19)}${styles[p.style]}${icon("down", 14)}</button></div>
      ${s.hotkey ? `<button class="shortcut" data-do="choose:shortcut" title="Change shortcut">Press ${keycaps()} to dictate anywhere</button>` : '<button class="quiet" data-do="choose:shortcut">Shortcut unavailable. Choose a new one.</button>'}`;
  }
  const live = s.phase === "recording";
  return `<div class="livepanel">
     <div class="livecaption"><span class="red"></span>${live ? "Listening" : s.phase === "listening" ? "Transcribing…" : s.phase === "inserting" ? "Inserting…" : "Polishing…"} <span id="timer">${live ? formatTime(lastLevel) : ""}</span></div>
     <div class="levels ${live ? "" : "waiting"}">${Array.from({ length: 45 }, (_, i) => `<i style="animation-delay:-${i * 0.07}s"></i>`).join("")}</div>
     <div class="livectrl">${s.phase === "inserting" ? "" : '<button class="secondary" data-do="cancel">Cancel</button>'}${live ? `<button class="primary" data-do="toggle">${icon("check", 18)}Done</button>` : ""}</div>
    </div>`;
}
function exampleCard() {
  let a = examples[sample];
  return `<div class="sectionhead"><h2>Try an example</h2><div class="sampleNav"><span>${sample + 1} / ${examples.length}</span>${icoButton("prev", "back", "Previous example", 16)}${icoButton("next", "forward", "Next example", 16)}</div></div>
    <div class="example surface"><div class="pair"><span>${icon("mic", 18)}You say</span><p>${a[0]}<del>${a[1]}</del>${a[2]}</p></div>
    <div class="pair"><span>${icon("audio", 19)}Piko types</span><p>${a[3]}</p></div></div>`;
}
function recentRows(list) {
  return list
    .map(
      (item) =>
        `<article class="surface entry"><button class="entrymain" data-do="entry:${item.id}"><span>${escapeText(item.text)}</span><small>${escapeText(cardsByDate(item))} &nbsp;·&nbsp; ${formatTime(item.seconds * 1000)} &nbsp;·&nbsp; ${styles[item.style]}</small></button>${icoButton("copyEntry:" + item.id, "copy", "Copy text", 18)}${page === "history" ? icoButton("erase:" + item.id, "trash", "Delete dictation", 18) : ""}</article>`,
    )
    .join("");
}
function updateBanner() {
  const tag = s.updates?.tag;
  if (!tag || s.phase !== "idle") return "";
  return (
    '<button class="updateBanner" data-do="release">' +
    icon("download", 21) +
    "<span>Update available<small>Version " +
    escapeText(tag) +
    " · View on GitHub</small></span>" +
    icon("forward", 17) +
    "</button>"
  );
}
function updateSettings() {
  const u = s.updates;
  return (
    updateBanner() +
    setting(
      "download",
      "Check for updates",
      escapeText(u?.status || "Check GitHub for a newer version"),
      "checkUpdates",
      u?.version || "",
    ) +
    setting(
      "monitor",
      "Check automatically",
      "Check GitHub every five minutes while Piko is running.",
      "updateCheck",
      !!p.updateCheck,
    )
  );
}
function home() {
  return `<div class="home ${s.phase !== "idle" ? "recording" : ""}">${sky()}<div class="controls">${controls()}</div>
    <div id="updateHome">${updateBanner()}</div><section class="below">
    ${
      s.problem
        ? `<div class="surface problem"><div>${icon("help")}<p>${escapeText(s.problem)}</p>${icoButton("dismiss", "close", "Dismiss")}</div>
       <div>${s.canRetry ? '<button class="primary" data-do="retry">Retry upload</button>' : ""}<button class="secondary" data-do="${s.problem.includes("key") ? "connect" : "go:settings"}">${s.problem.includes("key") ? "Groq key" : "Settings"}</button></div></div>`
        : ""
    }
    ${s.phase === "idle" ? (s.recent.length || s.last ? `<div class="sectionhead"><h2>${s.recent.length ? "Recent" : "Latest dictation"}</h2>${s.recent.length ? `<button data-do="go:history" class="textbtn">View all ${icon("forward", 14)}</button>` : ""}</div>${recentRows(s.last ? [s.last, ...s.recent.filter((v) => v.id !== s.last.id)].slice(0, 2) : s.recent.slice(0, 2))}` : exampleCard()) : '<p class="note">Press Esc to discard. Recording stops automatically after three minutes.</p>'}
    </section></div>`;
}
function heading(label, side = "") {
  return `<div class="heading"><h1>${label}</h1>${side}</div>`;
}
const searchBox = (name) =>
  `<label class="find">${icon("search", 20)}<input id="search" aria-label="Search ${name}" spellcheck="false" placeholder="Search ${name}" value="${escapeText(query)}"></label>`;
function listed() {
  const h = page === "history";
  const matches = (h ? s.recent : s.words).filter((v) =>
    (h ? v.text + " " + v.raw : v.written + " " + v.spoken)
      .toLocaleLowerCase()
      .includes(query.trim().toLocaleLowerCase()),
  );
  if (matches.length === 0)
    return `<div class="empty"><div>${icon(h ? "history" : "book", 34)}</div><h2>${query ? "No matches" : h ? "No saved dictations yet" : "Your personal dictionary"}</h2><p>${query ? "Try another word." : h ? (p.history ? "Your recent dictations will appear here." : "History is off. You can turn it on in Settings.") : "Add a name and the spelling Piko hears, such as “Shiv on” for “Siobhan”."}</p>${!query ? `<button class="secondary" data-do="${h ? (p.history ? "go:home" : "go:settings") : "addWord"}">${h ? (p.history ? "Go to Home" : "Open Settings") : "Add a word"}</button>` : ""}</div>`;
  if (h) return recentRows(matches);
  return matches
    .map(
      (w) =>
        `<div class="entry surface"><button class="entrymain" data-do="word:${s.words.indexOf(w)}"><span>${escapeText(w.written)}</span><small>${w.spoken === w.written ? "Preferred spelling" : "When you say “" + escapeText(w.spoken) + "”"}</small></button>${icoButton("word:" + s.words.indexOf(w), "edit", "Edit word")}${icoButton("deleteWord:" + s.words.indexOf(w), "trash", "Remove word")}</div>`,
    )
    .join("");
}
function collection() {
  const h = page === "history";
  return `<div class="content">${heading(h ? "History" : "Dictionary", h ? (s.recent.length ? '<button class="textbtn" data-do="clear">Clear history</button>' : "") : `<button class="primary" data-do="addWord">${icon("add", 17)}Add word</button>`)}
  <p class="desc">${h ? "Up to 80 dictations, saved on this PC." : "Teach Piko how to spell the words you use."}</p>
  ${(h ? s.recent : s.words).length ? searchBox(h ? "dictations" : "words") : ""}
  <div id="list">${listed()}</div></div>`;
}
function setting(glyph, title, detail, field, val) {
  const toggle = typeof val === "boolean";
  const action = toggle ? "flip:" + field : field;
  return `<button class="setting" data-do="${action}" ${toggle ? 'role="switch" aria-checked="' + val + '"' : ""}><i>${icon(glyph, 20)}</i><div><b>${title}</b>${detail ? `<small>${detail}</small>` : ""}</div>${toggle ? `<span class="toggle" aria-checked="${val}"><i></i></span>` : `<span class="value">${escapeText(val)}</span>${icon("forward", 16)}`}</button>`;
}
function settings() {
  return `<div class="content settings">${heading("Settings")}
    <section class="surface">
    ${setting("palette", "Themes", "Appearance and accent colour", "go:themes", modes[p.mode] + " · " + palettes[p.color])}
    ${setting("key", "Groq key", s.hasKey ? "Encrypted for your Windows account" : "Connect once to start dictating", "connect", s.hasKey ? "Manage" : "Set up")}
    </section>
    <h2>Dictation</h2><section class="surface">
    ${setting("keyboard", "Keyboard shortcut", s.hotkey ? "Start or finish in any app" : "Shortcut is in use. Choose another.", "choose:shortcut", hotkeys[p.shortcut])}
    ${setting("mic", "Microphone", "", "choose:mic", p.mic === -1 ? "System default" : p.micName)}
    ${setting("language", "Language", "", "choose:language", languages[p.language])}
    ${setting("style", "Writing style", "", "choose:style", styles[p.style])}
    ${setting("cursor", "Paste at cursor", "Insert into the same supported text field after dictation.", "paste", p.paste)}
    ${setting("audio", "Floating mic", "Show a draggable mic when Piko is in the background.", "floating", p.floating)}
    </section>
    <h2>Updates</h2><section id="updateSettings" class="surface">${updateSettings()}</section>
    <h2>General</h2><section class="surface">
    ${setting("monitor", "Launch at sign-in", "Start quietly in the system tray.", "launch", s.launch)}
    ${setting("history", "Save history", "Keep up to 80 dictations on this PC.", "history", p.history)}
    ${setting("haptic", "Animations", "Follow Windows reduced motion preferences.", "motion", p.motion)}
    ${setting("privacy", "Privacy & permissions", "", "privacy", "")}
    ${setting("help", "Using Piko", "", "help", "")}
    </section>
    <div class="footer"><span>Piko for Windows · ${escapeText(s.updates?.version || "")}</span><button class="textbtn" data-do="quit">${icon("exit", 17)} Quit Piko</button></div>
  </div>`;
}
function themes() {
  return `<div class="content themes">
    <div class="heading"><h1>${icoButton("go:settings", "back", "Back to settings", 19)}Themes</h1></div>
    <div class="themedemo">${sky()}${previewBar()}</div>
    <h2>Appearance</h2><div class="modes">${modes.map((m, i) => `<button class="surface mode" aria-pressed="${i === p.mode}" data-do="pick:mode:${i}">${icon(["monitor", "sun", "moon"][i], 24)}${m}</button>`).join("")}</div>
    <h2>Accent colour</h2><div class="surface swatches">${palettes.map((label, i) => `<button class="swatch" aria-pressed="${p.color === i}" data-do="pick:color:${i}"><i style="background:${primary[i]}">${i === p.color ? icon("check", 19) : ""}</i>${label}</button>`).join("")}</div>
    <p class="note">The recording bar stays black in every theme.</p></div>`;
}
function render(reset = false) {
  if (!s) return;
  theme();
  rail();
  caption();
  let host = $("#page"),
    offset = reset ? 0 : host.scrollTop;
  host.classList.toggle("inner", page !== "home");
  host.innerHTML =
    page === "home"
      ? home()
      : page === "settings"
        ? settings()
        : page === "themes"
          ? themes()
          : collection();
  host.scrollTop = offset;
  if (reset && p.motion && !less.matches)
    host.firstElementChild.animate(
      [
        { opacity: 0.25, transform: "translateY(7px)" },
        { opacity: 1, transform: "translateY(0)" },
      ],
      { duration: 245, easing: "cubic-bezier(.18,.82,.2,1)" },
    );
}
function go(name) {
  closePopup();
  $("#snack").classList.remove("show");
  if (name === "result") {
    if (s.last) showResult(s.last);
    else go("home");
    return;
  }
  if (name === "connect") {
    connect();
    return;
  }
  page = name;
  query = "";
  render(true);
}
function closePopup() {
  const layer = $("#layer");
  if (layer.querySelector("#snack")) document.body.append($("#snack"));
  layer.querySelector("dialog")?.close();
  layer.innerHTML = "";
  dialog = "";
  editId = "";
  active = null;
}
function popup(title, content, kind = "simple") {
  closePopup();
  dialog = kind;
  $("#layer").innerHTML =
    `<dialog aria-labelledby="dialogtitle" class="${kind}"><div class="d-head"><h2 id="dialogtitle">${title}</h2>${icoButton("back", "close", "Close dialog", 18)}</div>${content}</dialog>`;
  const d = $("dialog");
  d.showModal();
  d.addEventListener("cancel", (e) => {
    e.preventDefault();
    closePopup();
  });
  d.addEventListener("click", (e) => {
    if (e.target === d) {
      const r = d.getBoundingClientRect();
      if (e.clientX < r.left || e.clientX > r.right || e.clientY < r.top || e.clientY > r.bottom)
        closePopup();
    }
  });
  const field = d.querySelector("input");
  if (field) field.focus();
  else d.querySelector("[aria-pressed=true]")?.focus();
}
function choose(id) {
  const options = {
    language: [
      "Language",
      languages,
      [
        "Recognize automatically",
        "Write in English",
        "हिन्दी में लिखें",
        "Hindi and English in Latin letters",
      ],
    ],
    style: [
      "Writing style",
      styles,
      [
        "Rewrite rough speech, fix grammar and keep your final choice",
        "Relaxed, everyday messages",
        "Professional sentences",
        "One bullet for each point",
        "Keep the words you said",
      ],
    ],
    shortcut: ["Keyboard shortcut", hotkeys, []],
    mic: ["Microphone", ["System default", ...s.devices], []],
  }[id];
  const [name, items, hints] = options;
  const start = id === "mic" ? -1 : 0;
  popup(
    name,
    `<div class="options">${items.map((title, i) => `<button class="choice" aria-pressed="${p[id] === i + start}" data-do="pick:${id}:${i + start}"><div>${escapeText(title)}${hints[i] ? `<small>${escapeText(hints[i])}</small>` : ""}</div>${p[id] === i + start ? icon("check", 20) : ""}</button>`).join("")}</div>
  ${id === "mic" ? '<div class="foot"><button class="textbtn" data-do="devices">Refresh devices</button><button class="textbtn" data-do="micPrivacy">Microphone access</button></div>' : ""}`,
    "choose",
  );
  editId = id;
}
function connect() {
  popup(
    s.hasKey ? "Manage Groq key" : "Connect to Groq",
    `<p>Piko sends audio, transcripts and dictionary spellings to Groq for processing. Your key is encrypted for your Windows account.</p>
    ${s.hasKey ? "<p>A key is saved. Enter a new one to replace it.</p>" : ""}
    <form id="auth" autocomplete="off"><label class="field">Groq API key<input type="password" name="secret" autocomplete="new-password" placeholder="Paste your key here" maxlength="240" required spellcheck="false"></label>
    <button type="button" class="textbtn" data-do="keys">Get a key from Groq ${icon("arrow", 16)}</button>
    <div class="foot">${s.hasKey ? '<button type="button" class="danger" data-do="forget">Remove key</button>' : '<button type="button" class="secondary" data-do="back">Later</button>'}
    <button class="primary" type="submit">Save key</button></div></form>`,
    "key",
  );
}
function word(index) {
  let w = s.words[index];
  popup(
    w ? "Edit word" : "Add a word",
    `<form id="addword" autocomplete="off">
    <label class="field">Preferred spelling<input name="written" required maxlength="80" placeholder="e.g. Piko" value="${escapeText(w?.written)}"></label>
    <label class="field">When you say <small>Optional</small><input name="spoken" maxlength="80" placeholder="e.g. pee ko" value="${escapeText(w?.spoken !== w?.written ? w?.spoken : "")}"></label>
    <div class="foot"><button type="button" class="secondary" data-do="back">Cancel</button><button class="primary" type="submit">Save word</button></div></form>`,
    "word",
  );
  editId = w?.spoken || "";
}
function showResult(item) {
  if (!item) return;
  popup(
    "Dictation",
    `<div class="meta">${escapeText(cardsByDate(item))} &nbsp;·&nbsp; ${formatTime(item.seconds * 1000)} &nbsp;·&nbsp; ${languages[item.language]} &nbsp;·&nbsp; ${styles[item.style]}</div>
  ${item.id === s.last?.id && s.info ? `<p class="resultinfo">${escapeText(s.info)}</p>` : ""}
  <div class="tabs"><button data-do="final" aria-pressed="true">Final text</button><button data-do="original" aria-pressed="false">Original</button></div>
  <textarea id="result" aria-label="Final dictation" maxlength="40000" dir="auto" spellcheck="true"></textarea>
  <div id="raw" dir="auto" hidden></div><div class="foot"><button class="secondary" data-do="saveEdit">Save changes</button>
  <button class="primary" data-do="copy">${icon("copy", 17)}Copy</button></div>`,
    "result",
  );
  active = item;
  $("#result").value = item.text;
  $("#raw").textContent = item.raw;
}
function confirmAction(title, text, action, label) {
  popup(
    title,
    `<p>${escapeText(text)}</p><div class="foot"><button class="secondary" data-do="back">Cancel</button><button class="primary redbtn" data-do="confirm:${action}">${label}</button></div>`,
  );
}
function toast(message) {
  const t = $("#snack");
  if (!t) return;
  (document.querySelector("dialog") || document.body).append(t);
  t.textContent = message;
  t.classList.add("show");
  clearTimeout(toastTimeout);
  toastTimeout = setTimeout(() => {
    t.classList.remove("show");
    document.body.append(t);
  }, 3000);
}
function level(value, ms) {
  lastLevel = ms;
  const row = $(".levels");
  if (!row || s.phase !== "recording") return;
  $("#timer").textContent = formatTime(ms);
  row.firstElementChild.style.height = Math.max(4, value * 40 + 3) + "px";
  row.append(row.firstElementChild);
}
bridge?.addEventListener("message", (ev) => {
  const m = ev.data;
  switch (m.type) {
    case "state": {
      const before = s?.phase;
      s = m;
      p = s.settings;
      if (s.phase === "recording" && before !== "recording") {
        lastLevel = 0;
        closePopup();
      }
      render();
      if (dialog === "choose" && editId === "mic") choose("mic");
      break;
    }
    case "updates":
      if (!s) break;
      s.updates = m.updates;
      if ($("#updateHome")) $("#updateHome").innerHTML = updateBanner();
      if ($("#updateSettings")) $("#updateSettings").innerHTML = updateSettings();
      break;
    case "phase":
      s.phase = m.phase;
      render();
      break;
    case "level":
      level(m.level, m.ms);
      break;
    case "navigate":
      go(m.page);
      break;
    case "window":
      if (s) {
        s.maximized = m.maximized;
        caption();
      }
      break;
    case "toast":
      toast(m.message);
      break;
    case "connected":
      closePopup();
      toast("Key saved. You can start dictating.");
      break;
    case "wordSaved":
      closePopup();
      query = "";
      render();
      toast("Word saved.");
      break;
    case "reviewReady":
      if (page !== "home") go("home");
      break;
  }
});
function act(command) {
  const [cmd, id, extra] = command.split(":");
  switch (cmd) {
    case "go":
      go(id);
      break;
    case "back":
      closePopup();
      break;
    case "flip":
      send("configure", { id, value: (id === "launch" ? s.launch : p[id]) ? 0 : 1 });
      break;
    case "choose":
      choose(id);
      if (id === "mic") send("devices");
      break;
    case "pick":
      closePopup();
      send("configure", { id, value: Number(extra) });
      break;
    case "prev":
    case "next":
      if (s.problem) send("dismiss");
      sample = (sample + examples.length + (cmd === "next" ? 1 : -1)) % examples.length;
      $(".below").innerHTML = exampleCard();
      break;
    case "connect":
      connect();
      break;
    case "forget":
      confirmAction(
        "Remove this key?",
        "You’ll need to enter a key again to dictate.",
        "forget",
        "Remove",
      );
      break;
    case "entry":
      showResult(s.recent.find((v) => v.id === id) || s.last);
      break;
    case "copyEntry":
      send("copy", { value: (s.recent.find((v) => v.id === id) || s.last).text });
      break;
    case "final":
    case "original": {
      let raw = cmd === "original";
      $("#result").hidden = raw;
      $("#raw").hidden = !raw;
      $("[data-do=saveEdit]").style.visibility = raw ? "hidden" : "visible";
      $("[data-do=original]").setAttribute("aria-pressed", raw);
      $("[data-do=final]").setAttribute("aria-pressed", !raw);
      break;
    }
    case "saveEdit":
      if ($("#result").value.trim()) {
        send("saveEdit", { id: active.id, value: $("#result").value });
        closePopup();
      }
      break;
    case "copy":
      send("copy", { value: $("#raw").hidden ? $("#result").value : active.raw });
      break;
    case "erase":
      confirmAction(
        "Delete dictation?",
        "This removes the original and edited text.",
        "erase:" + id,
        "Delete",
      );
      break;
    case "clear":
      confirmAction(
        "Clear history?",
        "This permanently removes all saved dictations on this PC.",
        "clear",
        "Clear history",
      );
      break;
    case "addWord":
      word(-1);
      break;
    case "word":
      word(Number(id));
      break;
    case "deleteWord":
      confirmAction(
        "Remove word?",
        s.words[id].written + " will be removed from your dictionary.",
        "removeWord:" + id,
        "Remove",
      );
      break;
    case "confirm":
      send(id, { id: id === "removeWord" ? s.words[extra].spoken : extra });
      closePopup();
      break;
    case "privacy":
      popup(
        "Privacy & permissions",
        '<p>If enabled, update checks contact GitHub for public release metadata. Audio, dictations and personal spellings are sent directly to Groq. Piko never uploads text from other apps. Recording starts only when you ask.</p><p>Clips stay in memory until transcription, cancellation or a short retry timeout. Your key, dictionary and saved texts are encrypted for this Windows account.</p><p>Auto-paste checks the original field is still focused. It uses the clipboard or types a single line directly when the clipboard contains rich content. It skips detected password fields. Copy manually if needed.</p><button class="textbtn" data-do="micPrivacy">Windows microphone access</button>',
      );
      break;
    case "help":
      popup(
        "Using Piko",
        `<p>Set your Groq key once. Use Smart for grammar, names and changes of mind. Click Start dictation to dictate here, or place the cursor in another app and press ${hotkeys[p.shortcut]}.</p><p>Press the shortcut again to finish. Press Esc to cancel. To change a plan as you speak, say “wait” or “actually” and give your final choice. Use Verbatim to keep your words.</p><p>Enable Floating mic to use Piko with your mouse. Drag to move it. Right-click the mic to hide it.</p><p>Closing the window keeps Piko in the system tray. Right-click its tray icon and choose Quit Piko to exit.</p>`,
      );
      break;
    default:
      send(cmd);
  }
}
document.addEventListener("click", (e) => {
  const btn = e.target.closest("[data-do]");
  if (btn && !btn.disabled) act(btn.dataset.do);
});
document.addEventListener("submit", (e) => {
  e.preventDefault();
  const form = e.target;
  if (form.id === "auth") {
    const f = form.elements.secret;
    send("connect", { value: f.value.trim() });
    f.value = "";
  }
  if (form.id === "addword")
    send("word", {
      id: editId,
      value: form.elements.written.value.trim(),
      spoken: form.elements.spoken.value.trim(),
    });
});
document.addEventListener("input", (e) => {
  if (e.target.id === "search") {
    query = e.target.value;
    $("#list").innerHTML = listed();
  }
});
document.addEventListener("keydown", (e) => {
  if (e.key === "Escape" && !dialog && s) {
    if (s.phase !== "idle") send("cancel");
    else if (page !== "home") go(page === "themes" ? "settings" : "home");
  }
});
document.addEventListener("pointerdown", (e) => {
  if (e.button !== 0) return;
  if (e.target.dataset.hit) send("drag", { hit: Number(e.target.dataset.hit) });
  if (e.target.id === "drag") {
    send("drag", { hit: 2 });
  }
});
$("#drag").addEventListener("dblclick", () => send("max"));
send("ready");
