const PORT = 47863;
const BUILD = 2;
let socket = null;
let retry = 1000;
let retryTimer = null;

function connect() {
  if (socket && (socket.readyState === WebSocket.CONNECTING || socket.readyState === WebSocket.OPEN)) {
    return;
  }
  clearTimeout(retryTimer);
  try {
    socket = new WebSocket(`ws://127.0.0.1:${PORT}/venti`);
  } catch (e) {
    later();
    return;
  }
  socket.onopen = () => {
    retry = 1000;
    send({ type: "hello", version: 1, build: BUILD });
    pushState();
  };
  socket.onmessage = (event) => {
    let message;
    try {
      message = JSON.parse(event.data);
    } catch (e) {
      return;
    }
    handle(message).catch((error) => send({ type: "error", message: String(error) }));
  };
  socket.onclose = () => {
    socket = null;
    later();
  };
  socket.onerror = () => {};
}

function later() {
  clearTimeout(retryTimer);
  retryTimer = setTimeout(connect, retry);
  retry = Math.min(retry * 2, 15000);
}

function send(message) {
  if (socket && socket.readyState === WebSocket.OPEN) {
    socket.send(JSON.stringify(message));
  }
}

async function findTab() {
  const tabs = await chrome.tabs.query({ url: "*://www.youtube.com/*" });
  if (tabs.length === 0) {
    return null;
  }
  const score = (tab) => (tab.audible ? 4 : 0) + (tab.url.includes("/watch") ? 2 : 0) + (tab.active ? 1 : 0);
  tabs.sort((a, b) => score(b) - score(a));
  return tabs[0];
}

async function inTab(tab, func, args = []) {
  const [result] = await chrome.scripting.executeScript({ target: { tabId: tab.id }, world: "MAIN", func, args });
  return result ? result.result : null;
}

function readPlayer() {
  const player = document.getElementById("movie_player");
  const video = document.querySelector("video.html5-main-video") || document.querySelector("video");
  const data = player && player.getVideoData ? player.getVideoData() : {};
  const id = data.video_id || new URLSearchParams(location.search).get("v") || "";
  const state = player && player.getPlayerState ? player.getPlayerState() : -1;
  return {
    videoId: location.pathname === "/watch" ? id : "",
    title: data.title || document.title.replace(/ - YouTube$/, ""),
    channel: data.author || "",
    time: video ? video.currentTime : 0,
    duration: video && isFinite(video.duration) ? video.duration : 0,
    paused: video ? video.paused : true,
    ended: state === 0 || (video ? video.ended : false),
    volume: player && player.getVolume ? (player.isMuted && player.isMuted() ? 0 : player.getVolume()) : video ? video.volume * 100 : 100
  };
}

function controlPlayer(action, value) {
  const player = document.getElementById("movie_player");
  const video = document.querySelector("video.html5-main-video") || document.querySelector("video");
  if (action === "toggle") {
    const state = player && player.getPlayerState ? player.getPlayerState() : (video && !video.paused ? 1 : 2);
    if (state !== 1 && state !== 3) {
      player && player.playVideo ? player.playVideo() : video.play();
    } else if (video) {
      player && player.pauseVideo ? player.pauseVideo() : video.pause();
    }
  } else if (action === "play") {
    player && player.playVideo ? player.playVideo() : video && video.play();
  } else if (action === "pause") {
    player && player.pauseVideo ? player.pauseVideo() : video && video.pause();
  } else if (action === "seek") {
    player && player.seekTo ? player.seekTo(value, true) : video && (video.currentTime = value);
  } else if (action === "volume") {
    if (player && player.setVolume) {
      if (player.isMuted && player.isMuted()) {
        player.unMute();
      }
      player.setVolume(value);
    } else if (video) {
      video.volume = Math.max(0, Math.min(1, value / 100));
    }
  } else if (action === "next") {
    player && player.nextVideo ? player.nextVideo() : document.querySelector(".ytp-next-button")?.click();
  } else if (action === "prev") {
    if (video && video.currentTime > 3) {
      player && player.seekTo ? player.seekTo(0, true) : (video.currentTime = 0);
    } else {
      history.back();
    }
  }
  return true;
}

let stateBusy = false;
async function pushState() {
  if (!socket || socket.readyState !== WebSocket.OPEN || stateBusy) {
    return;
  }
  stateBusy = true;
  try {
    const tab = await findTab();
    if (!tab) {
      send({ type: "state", hasTab: false });
      return;
    }
    const state = await inTab(tab, readPlayer);
    send(Object.assign({ type: "state", hasTab: true }, state || {}));
  } catch (e) {
    send({ type: "state", hasTab: false });
  } finally {
    stateBusy = false;
  }
}

function text(node) {
  if (!node) {
    return "";
  }
  if (node.simpleText) {
    return node.simpleText;
  }
  if (node.runs) {
    return node.runs.map((run) => run.text).join("");
  }
  if (node.content) {
    return node.content;
  }
  return "";
}

function collect(node, out) {
  if (!node || typeof node !== "object" || out.length >= 24) {
    return;
  }
  if (node.videoRenderer && node.videoRenderer.videoId) {
    const v = node.videoRenderer;
    out.push({
      videoId: v.videoId,
      title: text(v.title),
      channel: text(v.ownerText || v.longBylineText || v.shortBylineText),
      length: text(v.lengthText),
      views: text(v.shortViewCountText || v.viewCountText)
    });
    return;
  }
  for (const key in node) {
    collect(node[key], out);
  }
}

async function search(id, query) {
  try {
    const response = await fetch("https://www.youtube.com/results?search_query=" + encodeURIComponent(query) + "&sp=EgIQAQ%253D%253D", { credentials: "include" });
    const html = await response.text();
    const match = html.match(/var ytInitialData\s*=\s*(\{.+?\});\s*<\/script>/s) || html.match(/ytInitialData"\]\s*=\s*(\{.+?\});\s*<\/script>/s);
    if (!match) {
      send({ type: "results", id, items: [], error: "YouTube didn't return results" });
      return;
    }
    const items = [];
    collect(JSON.parse(match[1]), items);
    send({ type: "results", id, items });
  } catch (e) {
    send({ type: "results", id, items: [], error: "Search failed" });
  }
}

async function play(videoId) {
  if (!/^[A-Za-z0-9_-]{6,20}$/.test(videoId)) {
    return;
  }
  const url = "https://www.youtube.com/watch?v=" + videoId;
  const tab = await findTab();
  if (tab) {
    await chrome.tabs.update(tab.id, { url });
  } else {
    await chrome.tabs.create({ url, active: false });
  }
}

const readBass = async () => {
  const v = document.querySelector('video.html5-main-video') || document.querySelector('video');
  if (!v) return '';
  let a = window.__ventiAudio;
  if (!a) {
    const C = window.AudioContext || window.webkitAudioContext;
    if (!C) return '';
    const ctx = new C();
    try { await ctx.resume(); } catch (e) {}
    if (ctx.state !== 'running') { ctx.close(); return ''; }
    const an = ctx.createAnalyser();
    an.fftSize = 4096;
    an.smoothingTimeConstant = 0.45;
    an.connect(ctx.destination);
    a = window.__ventiAudio = { ctx, an, data: new Uint8Array(an.frequencyBinCount) };
  }
  if (a.ctx.state !== 'running') { try { await a.ctx.resume(); } catch (e) {} }
  if (v.__ventiNode !== a) {
    try { a.ctx.createMediaElementSource(v).connect(a.an); v.__ventiNode = a; } catch (e) { return ''; }
  }
  a.an.getByteFrequencyData(a.data);
  const n = a.data.length, rate = a.ctx.sampleRate, out = [];
  for (let i = 0; i < 32; i++) {
    const f0 = 30 * Math.pow(8000 / 30, i / 32), f1 = 30 * Math.pow(8000 / 30, (i + 1) / 32);
    const lo = Math.floor(f0 * n * 2 / rate), hi = Math.max(lo + 1, Math.ceil(f1 * n * 2 / rate));
    let m = 0;
    for (let k = lo; k < hi && k < n; k++) m = Math.max(m, a.data[k]);
    out.push(m);
  }
  return out.join(',');
};

let bassTimer = null;
let bassBusy = false;

async function pushBass() {
  if (bassBusy || !socket || socket.readyState !== WebSocket.OPEN) {
    return;
  }
  bassBusy = true;
  try {
    const tab = await findTab();
    if (tab) {
      const bands = await inTab(tab, readBass);
      if (bands) {
        send({ type: "bass", bands });
      }
    }
  } catch (error) {
  } finally {
    bassBusy = false;
  }
}

async function handle(message) {
  if (message.type === "reload") {
    chrome.runtime.reload();
    return;
  }
  if (message.type === "bass") {
    if (message.on && !bassTimer) {
      bassTimer = setInterval(pushBass, 50);
    } else if (!message.on && bassTimer) {
      clearInterval(bassTimer);
      bassTimer = null;
    }
    return;
  }
  if (message.type === "search") {
    await search(message.id, String(message.query || ""));
  } else if (message.type === "play") {
    await play(String(message.videoId || ""));
  } else if (message.type === "control") {
    const tab = await findTab();
    if (tab) {
      await inTab(tab, controlPlayer, [String(message.action), Number(message.value) || 0]);
      setTimeout(pushState, 150);
    }
  }
}

chrome.alarms.create("venti-reconnect", { periodInMinutes: 0.5 });
chrome.alarms.onAlarm.addListener(connect);
chrome.runtime.onStartup.addListener(connect);
chrome.runtime.onInstalled.addListener(connect);
setInterval(pushState, 1000);
connect();
