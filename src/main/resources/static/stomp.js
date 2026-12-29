// Minimal STOMP 1.2 client over a native WebSocket (no dependencies). Supports CONNECT, SUBSCRIBE, SEND, heart-beats.
// Frames: COMMAND\nheader:value\n\nbody\0
export class Stomp {
  constructor(url) { this.url = url; this.subs = new Map(); this.next = 0; }

  connect(headers, onConnect, onError) {
    this.ws = new WebSocket(this.url);
    this.ws.onopen = () => this.frame("CONNECT", { "accept-version": "1.2", "heart-beat": "10000,10000", ...headers });
    this.ws.onmessage = (e) => e.data.split("\0").filter((f) => f.trim()).forEach((f) => this.handle(f, onConnect, onError));
    this.ws.onclose = () => { clearInterval(this.hb); onError && onError({ error: "Disconnected" }); };
  }

  handle(raw, onConnect, onError) {
    const [head, ...rest] = raw.replace(/^\n+/, "").split("\n\n");
    const [command, ...lines] = head.split("\n");
    const h = Object.fromEntries(lines.map((l) => [l.slice(0, l.indexOf(":")), l.slice(l.indexOf(":") + 1)]));
    const body = rest.join("\n\n");
    if (command === "CONNECTED") { this.hb = setInterval(() => this.ws.readyState === 1 && this.ws.send("\n"), 10000); onConnect(h); }
    else if (command === "MESSAGE") { const cb = this.subs.get(h.subscription); cb && cb(JSON.parse(body || "null"), h); }
    else if (command === "ERROR") onError && onError({ error: h.message || body });
  }

  frame(command, headers = {}, body = "") {
    const h = Object.entries(headers).map(([k, v]) => `${k}:${v}`).join("\n");
    this.ws.send(`${command}\n${h}\n\n${body}\0`);
  }

  subscribe(destination, cb) {
    const id = "sub-" + this.next++;
    this.subs.set(id, cb);
    this.frame("SUBSCRIBE", { id, destination });
    return () => { this.subs.delete(id); this.frame("UNSUBSCRIBE", { id }); };
  }

  send(destination, obj) { this.frame("SEND", { destination, "content-type": "application/json" }, JSON.stringify(obj)); }
}
