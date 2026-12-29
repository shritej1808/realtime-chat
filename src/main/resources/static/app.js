import { Stomp } from "./stomp.js";
const $ = (id) => document.getElementById(id);
const esc = (s) => String(s ?? "").replace(/[&<>"]/g, (c) => ({ "&": "&amp;", "<": "&lt;", ">": "&gt;", '"': "&quot;" })[c]);
let token = sessionStorage.getItem("chat-token"), me = sessionStorage.getItem("chat-user");
let stomp, room = null, unsubs = [], typingTimer, lastTyping = 0;

const api = async (path, opts = {}) => {
  const r = await fetch(path, { ...opts, headers: { "Content-Type": "application/json", ...(token ? { Authorization: "Bearer " + token } : {}) } });
  const body = await r.json().catch(() => ({}));
  if (r.status === 401 && token) return logout();
  if (!r.ok) throw new Error(body.error || r.status);
  return body;
};

$("authForm").onclick = async (e) => {
  const mode = e.target.dataset?.mode;
  if (!mode) return;
  e.preventDefault();
  const f = Object.fromEntries(new FormData($("authForm")));
  try {
    const r = await api(`api/auth/${mode}`, { method: "POST", body: JSON.stringify(f) });
    token = r.token; me = r.username;
    sessionStorage.setItem("chat-token", token); sessionStorage.setItem("chat-user", me);
    start();
  } catch (err) { $("authErr").textContent = err.message; }
};
$("logout").onclick = () => logout();
function logout() { sessionStorage.clear(); location.reload(); }

function start() {
  $("auth").style.display = "none"; $("app").style.display = ""; $("logout").style.display = "";
  $("me").textContent = "@" + me;
  const wsUrl = new URL("ws", location.href); wsUrl.protocol = location.protocol === "https:" ? "wss:" : "ws:";
  stomp = new Stomp(wsUrl.href);
  stomp.connect({ Authorization: "Bearer " + token }, async () => {
    stomp.subscribe("/user/queue/errors", (e) => ($("err").textContent = e.error));
    await loadRooms();
  }, (e) => ($("err").textContent = e.error + " (reload to reconnect)"));
}

async function loadRooms() {
  const rooms = await api("api/rooms");
  $("rooms").innerHTML = rooms.map((r) => `<button class="pill ${room === r.id ? "active" : ""}" data-id="${r.id}" data-name="${esc(r.name)}">#${esc(r.name)} <small>${r.online || ""}</small></button>`).join("");
  $("rooms").querySelectorAll("button").forEach((b) => (b.onclick = () => join(Number(b.dataset.id), b.dataset.name)));
  if (room == null && rooms.length) join(rooms[0].id, rooms[0].name);
}

async function join(id, name) {
  unsubs.forEach((u) => u()); unsubs = [];
  room = id; $("roomTitle").textContent = "#" + name; $("msgs").innerHTML = ""; $("err").textContent = "";
  (await api(`api/rooms/${id}/messages?limit=50`)).forEach(render);
  unsubs.push(stomp.subscribe(`/topic/rooms/${id}`, (m) => { render(m); $("typing").textContent = ""; }));
  unsubs.push(stomp.subscribe(`/topic/rooms/${id}/presence`, (p) => ($("online").innerHTML = p.online.map((u) => `<div><span class="chip ok">●</span> ${esc(u)}</div>`).join(""))));
  unsubs.push(stomp.subscribe(`/topic/rooms/${id}/typing`, (t) => {
    if (t.user === me) return;
    $("typing").textContent = `${t.user} is typing…`;
    clearTimeout(typingTimer); typingTimer = setTimeout(() => ($("typing").textContent = ""), 2500);
  }));
  document.querySelectorAll("#rooms button").forEach((b) => b.classList.toggle("active", Number(b.dataset.id) === id));
}

function render(m) {
  const div = document.createElement("div");
  div.className = "msg" + (m.sender === me ? " me" : "");
  div.innerHTML = `<b>${esc(m.sender)}</b><time>${new Date(m.sentAt).toLocaleTimeString([], { hour: "2-digit", minute: "2-digit" })}</time><div>${esc(m.text)}</div>`;
  $("msgs").appendChild(div);
  $("msgs").scrollTop = $("msgs").scrollHeight;
}

$("send").onsubmit = (e) => {
  e.preventDefault();
  const text = $("text").value.trim();
  if (!text || room == null) return;
  stomp.send(`/app/rooms/${room}/send`, { text });
  $("text").value = ""; $("err").textContent = "";
};
$("text").oninput = () => { if (Date.now() - lastTyping > 2000 && room != null) { lastTyping = Date.now(); stomp.send(`/app/rooms/${room}/typing`, {}); } };
$("newRoom").onsubmit = async (e) => {
  e.preventDefault();
  try { const r = await api("api/rooms", { method: "POST", body: JSON.stringify({ name: e.target.name.value }) }); e.target.reset(); room = null; await loadRooms(); join(r.id, r.name); }
  catch (err) { $("err").textContent = err.message; }
};
if (token) start();
