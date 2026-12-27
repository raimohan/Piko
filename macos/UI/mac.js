"use strict";
// Credentials stay in the native Keychain client. The web view has no network access.
(() => {
  const native = (op, fields = {}) => window.webkit.messageHandlers.piko.postMessage({ op, ...fields });
  let notify = () => {},
    job = null,
    serial = 0,
    savedTag = "",
    ready = false;
  const emit = (type, fields = {}) => notify({ data: { type, ...fields } });
  const toast = (message) => emit("toast", { message });
  const go = (page) => emit("navigate", { page });
  const settings = {
    mode: 0,
    color: 0,
    shortcut: 0,
    language: 0,
    style: 0,
    paste: true,
    floating: false,
    motion: true,
    history: true,
    updateCheck: true,
  };
  const limits = { mode: 3, color: 8, shortcut: 4, language: 4, style: 5 };
  const model = {
    settings,
    phase: "idle",
    words: [],
    recent: [],
    last: null,
    problem: "",
    info: "",
    trusted: false,
    hotkey: false,
    hasKey: false,
    canRetry: false,
    updates: { version: "", tag: "", checking: false, status: "Check GitHub for updates" },
  };
  function renderMac() {
    emit("state", model);
  }
  function apply(key, value) {
    if (!Object.hasOwn(settings, key)) return;
    if (key in limits) {
      if (Number.isInteger(value) && value >= 0 && value < limits[key]) settings[key] = value;
    } else settings[key] = !!value;
  }
  function save() {
    native("save", {
      profile: {
        cursorSetup: 1,
        settings,
        words: model.words,
        recent: model.recent,
        releaseTag: savedTag,
      },
    });
  }
  function check() {
    if (model.updates.checking) return;
    model.updates.checking = true;
    model.updates.status = "Checking GitHub…";
    emit("updates", { updates: model.updates });
    native("check");
  }
  function updateTag() {
    const u = model.updates;
    u.tag = Dictation.newer(savedTag, u.version) ? savedTag.replace(/^[vV]/, "") : "";
  }
  function boot(event) {
    if (ready) return;
    const profile = event.profile || {};
    for (const [k, v] of Object.entries(profile.settings || {})) apply(k, v);
    // Earlier builds saved "off" even when the user had never chosen a mode.
    if (profile.cursorSetup !== 1) settings.paste = true;
    if (Array.isArray(profile.words))
      model.words = profile.words
        .filter(
          (w) =>
            w &&
            typeof w.written === "string" &&
            typeof w.spoken === "string" &&
            w.written.length <= 80 &&
            w.spoken.length <= 80 &&
            w.written &&
            w.spoken,
        )
        .slice(0, 100);
    if (Array.isArray(profile.recent))
      model.recent = profile.recent
        .filter(
          (e) =>
            e &&
            /^[a-zA-Z0-9-]{1,60}$/.test(e.id) &&
            typeof e.text === "string" &&
            typeof e.raw === "string",
        )
        .slice(0, 80);
    model.hasKey = !!event.hasKey;
    model.trusted = !!event.trusted;
    model.updates.version = event.version;
    savedTag = Dictation.parseVersion(profile.releaseTag) ? profile.releaseTag : "";
    updateTag();
    ready = true;
    native("preferences", { settings });
    renderMac();
    if (settings.updateCheck) check();
  }
  function word(m) {
    const written = m.value.trim(),
      spoken = m.spoken.trim() || written;
    if (
      !written ||
      spoken.length > 80 ||
      written.length > 80 ||
      /[\u0000-\u001f\u007f]/u.test(spoken + written)
    )
      return toast("Enter a word or short phrase under 81 characters.");
    const others = model.words.filter((w) => w.spoken !== m.id);
    if (others.some((w) => w.spoken.toLowerCase() === spoken.toLowerCase()))
      return toast("That pronunciation is already saved.");
    if (others.length >= 100) return toast("You can save up to 100 words.");
    model.words = others.concat({ spoken, written }).sort((a, b) => a.written.localeCompare(b.written));
    save();
    renderMac();
    emit("wordSaved");
  }
  function phase(next) {
    model.phase = next;
    renderMac();
  }
  function cancel() {
    if (!job || model.phase === "inserting") return;
    native("cancel", { token: job.token });
    job = null;
    model.problem = "";
    model.canRetry = false;
    phase("idle");
  }
  function start(external) {
    if (model.phase === "recording") {
      if (external) job.external = true;
      phase("listening");
      native("stop", { token: job.token });
      return;
    }
    if (model.phase !== "idle") return;
    if (!model.hasKey) {
      native("open");
      return go("connect");
    }
    if (job) cancel();
    job = {
      token: ++serial,
      paste: settings.paste,
      external,
      language: settings.language,
      style: settings.style,
      words: model.words.slice(),
      seconds: 0,
    };
    model.problem = "";
    model.canRetry = false;
    phase("starting");
    const hints = [...new Set(job.words.map((w) => w.written))].join(", ");
    native("start", {
      token: job.token,
      external,
      paste: settings.paste,
      language: job.language,
      prompt: Array.from(hints).slice(0, 160).join(""),
    });
  }
  function finish(text, warning = "") {
    const j = job;
    const clean = Dictation.spell(text, j.words);
    j.item = {
      id: Date.now().toString(36) + "-" + j.token,
      language: j.language,
      style: j.style,
      seconds: j.seconds,
      at: new Date().toISOString(),
      raw: j.raw,
      text: clean,
    };
    j.warning = warning;
    phase("inserting");
    native("finish", {
      token: j.token,
      value: clean,
      insert: !!(j.external && j.paste && settings.paste && !warning),
    });
  }
  function requestEdit(revision = false, fallback = false) {
    job.attempts = (job.attempts || 0) + 1;
    native("edit", {
      token: job.token,
      messages: Dictation.messages(job.raw, job, revision),
      careful: revision || Dictation.careful(job.raw, job),
      fallback,
    });
  }
  const guidance = {
    permission: "Allow Piko in Accessibility to type in other apps.",
    protected: "Typing is disabled in secure fields.",
    selection: "Text was selected, so Piko left it untouched.",
    changed: "The field or cursor changed. Copy your text from here.",
    rejected: "The editor didn’t confirm the change. Check it before pasting.",
    field: "Click inside an editable text box before using the shortcut.",
    clipboard: "The clipboard was busy. Copy your text when ready.",
  };
  function receive(m) {
    if (m.event === "boot") return boot(m);
    if (!ready) return;
    switch (m.event) {
      case "navigate":
        return go(m.page);
      case "toggle":
        if (m.trusted !== undefined) model.trusted = !!m.trusted;
        return start(!!m.external);
      case "cancel":
        return cancel();
      case "trust":
        model.trusted = m.trusted;
        return renderMac();
      case "binding":
        model.hotkey = m.hotkey;
        return renderMac();
      case "hideMic":
        settings.floating = false;
        native("preferences", { settings });
        save();
        return renderMac();
      case "toast":
        return toast(m.message);
      case "key":
        model.hasKey = m.saved;
        renderMac();
        if (m.saved) emit("connected");
        else toast("Groq key removed.");
        return;
      case "tick":
        if (settings.updateCheck) check();
        return;
      case "checked": {
        const u = model.updates;
        u.checking = false;
        if (m.tag === "" || Dictation.parseVersion(m.tag)) {
          if (m.tag !== savedTag) {
            savedTag = m.tag;
            save();
          }
          updateTag();
          u.status = u.tag
            ? "New release on GitHub"
            : savedTag
              ? "You’re up to date"
              : "No stable release published";
        } else u.status = "Couldn’t check GitHub. Click to retry.";
        emit("updates", { updates: u });
        return;
      }
    }
    if (!job || m.token !== job.token) return;
    switch (m.event) {
      case "recording":
        phase("recording");
        break;
      case "level":
        emit("level", { level: m.level, ms: m.ms });
        break;
      case "transcribing":
        phase("listening");
        break;
      case "heard": {
        job.seconds = m.seconds;
        job.raw = m.raw;
        if (job.style === 4 && job.language !== 3) return finish(job.raw);
        phase("editing");
        requestEdit();
        break;
      }
      case "edited": {
        if (model.phase !== "editing") return;
        const final = Dictation.editorText(m.choice, job.raw);
        const echo = Dictation.needsRevision(job.raw, final, job.style);
        if (job.attempts === 1) {
          if (echo) return requestEdit(true, false);
          if (!final && m.status && m.status !== 401) return requestEdit(true, true);
        }
        if (echo) finish(job.raw, "The correction is unclear. Check the original before copying.");
        else if (!final)
          finish(
            job.raw,
            m.status === 401
              ? "Check your Groq key. Showing the original transcript."
              : m.status === 429
                ? "Groq is busy. Showing the original transcript."
                : "Couldn’t finish editing. Review the original transcript.",
          );
        else finish(final);
        break;
      }
      case "finished": {
        if (!job.item || model.phase !== "inserting") return;
        const item = job.item;
        model.last = item;
        if (m.trusted !== undefined) model.trusted = !!m.trusted;
        model.info =
          job.warning ||
          (m.inserted
            ? "Sent to the original text field."
            : job.external
              ? guidance[m.reason] ||
                (!settings.paste
                  ? "Turn on Insert at cursor to type into other apps."
                  : "Review your text here and use Copy.")
              : "");
        if (settings.history) {
          model.recent = [item, ...model.recent].slice(0, 80);
          save();
        }
        job = null;
        phase("idle");
        if (!m.inserted) {
          native("open");
          go("result");
        }
        break;
      }
      case "error":
        model.problem = m.message;
        model.canRetry = !!m.retry;
        if (!model.canRetry) job = null;
        phase("idle");
        native("open");
        go("home");
        break;
      case "expired":
        if (model.canRetry) {
          job = null;
          model.canRetry = false;
          renderMac();
        }
        break;
    }
  }
  function command(m) {
    if (m.cmd === "ready") return native("ready");
    if (!ready) return;
    switch (m.cmd) {
      case "configure":
        if (!Object.hasOwn(settings, m.id)) return;
        apply(m.id, m.value);
        save();
        renderMac();
        native("preferences", { settings });
        if (m.id === "updateCheck" && settings.updateCheck) check();
        if (m.id === "paste" && settings.paste && !model.trusted) native("access");
        return;
      case "toggle":
        return start(false);
      case "cancel":
        return cancel();
      case "retry":
        if (model.canRetry && job) {
          model.problem = "";
          model.canRetry = false;
          job.external = false;
          phase("listening");
          native("retry", { token: job.token });
        }
        return;
      case "dismiss":
        model.problem = "";
        if (job && model.canRetry) cancel();
        else renderMac();
        return;
      case "connect":
        return native("connect", { value: m.value });
      case "forget":
        if (job) cancel();
        return native("forget");
      case "word":
        return word(m);
      case "removeWord":
        model.words = model.words.filter((w) => w.spoken !== m.id);
        break;
      case "saveEdit":
        if (!m.value.trim() || m.value.length > 40000) return;
        for (const it of [...model.recent, model.last]) if (it?.id === m.id) it.text = m.value;
        toast("Changes saved.");
        break;
      case "clear":
        model.recent = [];
        model.last = null;
        model.info = "";
        break;
      case "erase":
        model.recent = model.recent.filter((x) => x.id !== m.id);
        if (model.last?.id === m.id) model.last = null;
        break;
      case "copy":
        return native("copy", { value: m.value });
      case "checkUpdates":
        return check();
      case "release":
        if (model.updates.tag) native("release", { tag: savedTag });
        return;
      case "quit":
      case "keys":
      case "access":
      case "sound":
      case "micPrivacy":
        return native(m.cmd);
      default:
        return;
    }
    save();
    renderMac();
  }
  window.pikoEvent = receive;
  window.pikoBridge = {
    addEventListener: (_, callback) => {
      notify = callback;
    },
    postMessage: command,
  };
})();
