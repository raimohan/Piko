"use strict";
const $ = (sel, root = document) => root.querySelector(sel);
const all = (sel, root = document) => [...root.querySelectorAll(sel)];
const html = document.documentElement;
const statusLine = $("#status");
const reduced = matchMedia("(prefers-reduced-motion: reduce)");
let noMotion = reduced.matches;
let choice = null;
try {
  choice = localStorage.getItem("piko-motion");
} catch {}
const motionButton = $("#motion");
function setMotion(stop) {
  noMotion = stop;
  html.classList.toggle("still", stop);
  html.classList.toggle("allow-motion", !stop);
  $("span", motionButton).textContent = stop ? "Enable motion" : "Pause motion";
  $("use", motionButton).setAttribute("href", stop ? "#play" : "#pause");
  motionButton.setAttribute("aria-pressed", String(stop));
  $(".signal").setAttribute("aria-label", stop ? "Finish the sample" : "Pause sample animation");
  $("#mini").classList.remove("waiting");
}
setMotion(choice ? choice === "off" : reduced.matches);
reduced.addEventListener("change", (e) => {
  if (!choice) setMotion(e.matches);
});
motionButton.addEventListener("click", () => {
  setMotion(!noMotion);
  choice = noMotion ? "off" : "on";
  try {
    localStorage.setItem("piko-motion", choice);
  } catch {}
});

function restart(el, name) {
  el.classList.remove(name);
  void el.offsetWidth;
  el.classList.add(name);
}
function selectButton(collection, selected) {
  collection.forEach((b) => b.setAttribute("aria-pressed", String(b === selected)));
}

const nav = $("#header");
const menuButton = $(".menu-toggle");
const links = all('#links a[href^="#"]');
function openMenu(open) {
  nav.classList.toggle("expanded", open);
  menuButton.setAttribute("aria-expanded", String(open));
  menuButton.setAttribute("aria-label", open ? "Close navigation" : "Open navigation");
  $("use", menuButton).setAttribute("href", open ? "#close" : "#menu");
}
menuButton.addEventListener("click", () => openMenu(!nav.classList.contains("expanded")));
document.addEventListener("click", (event) => {
  if (!menuButton.contains(event.target) && nav.classList.contains("expanded")) openMenu(false);
});
document.addEventListener("keydown", (event) => {
  if (event.key === "Escape" && nav.classList.contains("expanded")) {
    openMenu(false);
    menuButton.focus();
  }
});
function onScroll() {
  nav.classList.toggle("past", window.scrollY > 20);
  for (const link of links) {
    const box = $(link.hash).getBoundingClientRect();
    link.classList.toggle("current", box.top <= 168 && box.bottom > 168);
  }
}
window.addEventListener("scroll", onScroll, { passive: true });
window.addEventListener("resize", () => {
  if (innerWidth > 790) openMenu(false);
});
onScroll();

// This miniature is an illustration. It never asks for a microphone.
const mini = $("#mini"),
  timer = $("#clock"),
  wave = $("#wave");
const levels = [
  0.18, 0.26, 0.52, 0.8, 0.98, 0.55, 0.35, 0.32, 0.59, 0.91, 0.77, 0.45, 0.6, 0.88, 0.53, 0.32, 0.2,
];
for (const [index, height] of levels.entries()) {
  const bar = document.createElement("i");
  bar.style.setProperty("--h", height);
  bar.style.setProperty("--s", 450 + ((index * 29) % 170) + "ms");
  bar.style.setProperty("--d", -100 * index + 60 + "ms");
  wave.append(bar);
}
let seconds = 2;
const signal = $(".signal");
function pauseSample(paused) {
  mini.classList.toggle("waiting", paused);
  signal.setAttribute(
    "aria-label",
    noMotion ? "Finish the sample" : paused ? "Resume sample animation" : "Pause sample animation",
  );
}
function changeSample(mode) {
  $("#bar").hidden = mode !== "play";
  $(".done").hidden = mode !== "done";
  $(".start").hidden = mode !== "stop";
  const target = mode === "play" ? signal : mode === "done" ? $("#repeat") : $(".start");
  target.focus({ preventScroll: true });
  seconds = 0;
  timer.textContent = "0:00";
  pauseSample(false);
  statusLine.textContent =
    mode === "play"
      ? "Sample playing"
      : mode === "done"
        ? "Piko types, I’ll come today."
        : "Sample cancelled";
}
$(".finish").onclick = () => changeSample("done");
$(".discard").onclick = () => changeSample("stop");
$(".start").onclick = $("#repeat").onclick = () => changeSample("play");
signal.onclick = () => {
  if (noMotion) {
    changeSample("done");
    return;
  }
  pauseSample(!mini.classList.contains("waiting"));
};
setInterval(() => {
  if (
    noMotion ||
    document.hidden ||
    $("#bar").hidden ||
    mini.classList.contains("waiting") ||
    window.scrollY > innerHeight
  )
    return;
  seconds = (seconds + 1) % 13;
  timer.textContent = "0:" + String(seconds).padStart(2, "0");
}, 1000);

const examples = {
  message: {
    spoken: "I’ll come [tomorrow. Actually, wait, I can come] today [instead.]",
    text: "I’ll come today.",
    tip: "Piko keeps your final choice when you change your mind.",
  },
  mail: {
    spoken:
      "Hi Anaya [um] can you send the revised draft by [Thursday, sorry,] Friday morning? Thanks.",
    text: "Hi Anaya,\nCould you send the revised draft by Friday morning? Thanks!",
    tip: "Formal style tidies an email while keeping the request intact.",
  },
  notes: {
    spoken: "[Okay,] I need to pack my charger, [uh,] headphones, and a notebook.",
    text: "• Charger\n• Headphones\n• Notebook",
    tip: "List style puts each item on its own line.",
  },
  hinglish: {
    spoken: "Kal meeting [chaar, nahi,] paanch baje hai. [Um,] link bhej dena.",
    text: "Kal meeting 5 baje hai. Link bhej dena.",
    tip: "Hinglish keeps Hindi and English together in Latin letters.",
  },
  names: {
    spoken: "Can you send [Shreeya] the new [ray tube] logo?",
    text: "Can you send Shriya the new RaiTube logo?",
    tip: "This example uses the saved spellings “Shriya” and “RaiTube”.",
  },
};
let sample = "message",
  copyTimer;
const paper = $(".paper"),
  output = $("#output"),
  speech = $("#speech");
const exampleButtons = all("[data-example]"),
  copyButton = $("#demo-copy");
function copyLabel(message, icon) {
  $("span", copyButton).textContent = message;
  $("use", copyButton).setAttribute("href", "#" + icon);
}
function renderExample(key) {
  const example = examples[key];
  sample = key;
  clearTimeout(copyTimer);
  copyLabel("Copy", "copy");
  speech.replaceChildren();
  let n = 0;
  for (const part of example.spoken.split(/(\[[^\]]+\])/)) {
    const removed = part.startsWith("[");
    for (const word of (removed ? part.slice(1, -1) : part).split(/(\s+)/)) {
      if (!word) continue;
      if (/^\s+$/.test(word)) {
        speech.append(word);
        continue;
      }
      const el = document.createElement(removed ? "s" : "span");
      el.textContent = word;
      el.style.setProperty("--delay", n++ * 69 + "ms");
      speech.append(el);
    }
  }
  output.textContent = example.text;
  $("#explain").textContent = example.tip;
  paper.style.setProperty("--after", n * 69 + 90 + "ms");
  restart(paper, "rolling");
}
exampleButtons.forEach(
  (button) =>
    (button.onclick = () => {
      selectButton(exampleButtons, button);
      renderExample(button.dataset.example);
      if (button.parentElement.scrollWidth > button.parentElement.clientWidth)
        button.parentElement.scrollLeft = button.offsetLeft - button.parentElement.offsetLeft - 90;
    }),
);
$("#demo-replay").onclick = () => renderExample(sample);
$("#try").addEventListener("click", () => {
  if (paper.getBoundingClientRect().top < innerHeight || paper.classList.contains("rolling"))
    renderExample(sample);
});
copyButton.onclick = async () => {
  const text = output.textContent;
  try {
    await navigator.clipboard.writeText(text);
    copyLabel("Copied", "check");
    statusLine.textContent = "Copied sample text.";
  } catch {
    const range = document.createRange();
    range.selectNodeContents(output);
    const selection = window.getSelection();
    selection.removeAllRanges();
    selection.addRange(range);
    let copied = false;
    try {
      copied = document.execCommand("copy");
    } catch {}
    copyLabel(copied ? "Copied" : "Selected", copied ? "check" : "copy");
    statusLine.textContent = copied
      ? "Copied sample text."
      : "Text selected. Use your device copy command.";
  }
  clearTimeout(copyTimer);
  copyTimer = setTimeout(() => copyLabel("Copy", "copy"), 2100);
};

const scenes = {
  mac: ["home", "keyboard-settings", "Piko for Mac with the Accessibility setup link", "Piko Keyboard setup on Android"],
  home: ["home", "home", "Piko for Windows in light mode", "Piko for Android in light mode"],
  words: [
    "listening",
    "dictionary",
    "Piko listening to a message",
    "Preferred names and spellings in Piko for Android",
  ],
  themes: ["themes", "themes", "Theme options on Windows", "Theme options on Android"],
  dark: ["dark", "dark", "Windows app with dark theme", "Android app with dark theme"],
};
const featureButtons = all("[data-feature]");
featureButtons.forEach(
  (button) =>
    (button.onclick = () => {
      if (button.getAttribute("aria-pressed") === "true") return;
      const id = button.dataset.feature;
      const [pc, phone, pcAlt, phoneAlt] = scenes[id];
      selectButton(featureButtons, button);
      $("#screens").dataset.scene = id;
      $(".desktop-shot img").src = "assets/" + (id === "mac" ? "macos-" : "windows-") + pc + ".png";
      $(".desktop-shot").setAttribute("aria-label", "Enlarge " + (id === "mac" ? "Mac" : "Windows") + " screenshot");
      $(".desktop-shot img").alt = pcAlt;
      $(".phone-shot img").src = "assets/android-" + phone + ".png";
      $(".phone-shot img").alt = phoneAlt;
      restart($(".screens-inner"), "change");
    }),
);
const viewer = $("#viewer");
all(".screen").forEach(
  (button) =>
    (button.onclick = () => {
      const shot = $("img", button);
      $("img", viewer).src = shot.src;
      $("img", viewer).alt = shot.alt;
      viewer.showModal();
    }),
);

const devices = all("[data-device]");
const platform = /Android/i.test(navigator.userAgent)
  ? "android"
  : /Macintosh/i.test(navigator.userAgent) && navigator.maxTouchPoints < 2 ? "macos" : "windows";
let chosenDevice = platform;
const winSteps = [$("#install-help").innerHTML, $("#record-help").innerHTML];
function setDevice(device) {
  chosenDevice = device;
  selectButton(
    devices,
    devices.find((item) => item.dataset.device === device),
  );
  if (device === "macos") {
    $("#install-help").innerHTML = "Unzip the app on macOS 13.3 or later. Move Piko to <strong>Applications</strong> and allow microphone access.";
    $("#record-help").innerHTML = "Allow Piko in <strong>Accessibility</strong>. Click a text box, then press <strong>Control + Option + Space</strong> to start and finish.";
    $("#shortcut-icon use").setAttribute("href", "#keyboard");
    $("#device-button span").textContent = "Get Piko for macOS";
    return;
  }
  const win = device === "windows";
  $("#install-help").innerHTML = win
    ? winSteps[0]
    : "Install the APK on Android 10 or later. Open <strong>Piko Keyboard</strong> to enable it, then select it in the keyboard picker.";
  $("#record-help").innerHTML = win
    ? winSteps[1]
    : "Tap the mic in <strong>Piko Keyboard</strong>, speak and tap ✓. Prefer another keyboard? Turn on <strong>Floating mic</strong> instead.";
  $("#shortcut-icon use").setAttribute("href", win ? "#keyboard" : "#mic");
  $("#device-button span").textContent = "Get Piko for " + (win ? "Windows" : "Android");
}
devices.forEach(
  (button) =>
    (button.onclick = () => {
      setDevice(button.dataset.device);
      restart($("#steps"), "change");
    }),
);
setDevice(platform);
const download = $("#download-modal");
all("[data-download]").forEach(
  (button) =>
    (button.onclick = () => {
      const selection = button.id === "device-button" ? chosenDevice : platform;
      all("[data-build]").forEach((el) =>
        el.classList.toggle("preferred", el.dataset.build === selection),
      );
      download.showModal();
      download.scrollTop = 0;
    }),
);
$("#setup-link").onclick = () => {
  setDevice($(".builds .preferred").dataset.build);
  download.close();
};
$("#privacy-btn").onclick = () => $("#privacy-info").showModal();
all("dialog").forEach((dlg) => {
  $(".close", dlg).onclick = () => dlg.close();
  dlg.addEventListener("click", (e) => {
    if (e.target !== dlg) return;
    const bounds = dlg.getBoundingClientRect();
    if (
      e.clientX < bounds.left ||
      e.clientX > bounds.right ||
      e.clientY < bounds.top ||
      e.clientY > bounds.bottom
    )
      dlg.close();
  });
});
if ("IntersectionObserver" in window) {
  html.classList.add("js");
  const observer = new IntersectionObserver(
    (entries) => {
      entries.forEach((entry) => {
        if (!entry.isIntersecting) return;
        entry.target.classList.add("visible");
        if (entry.target === paper) renderExample(sample);
        observer.unobserve(entry.target);
      });
    },
    { rootMargin: "0px 0px -4% 0px", threshold: 0.03 },
  );
  all(".reveal, .paper").forEach((el) => observer.observe(el));
} else renderExample(sample);
