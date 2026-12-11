"use strict";

const net = require("net");

/**
 * Zero-dependency Redis RESP2 client using Node built-in `net.Socket`.
 * Designed for ultra-low memory footprint (~1MB) in 200MB Docker containers.
 */
class MiniRedis {
  constructor({ host = "redis", port = 6379, password = "" } = {}) {
    this.host = host;
    this.port = Number(port);
    this.password = password;
    this.socket = null;
    this.buffer = Buffer.alloc(0);
    this.waiters = [];
    this.connected = false;
  }

  connect() {
    return new Promise((resolve, reject) => {
      const sock = net.createConnection({ host: this.host, port: this.port });
      this.socket = sock;
      this.buffer = Buffer.alloc(0);

      const onErr = (err) => {
        this.connected = false;
        this._rejectAll(err);
        reject(err);
      };
      sock.once("error", onErr);
      sock.once("connect", async () => {
        sock.off("error", onErr);
        this.connected = true;
        sock.on("data", (chunk) => this._onData(chunk));
        sock.on("error", (err) => {
          this.connected = false;
          this._rejectAll(err);
        });
        sock.on("close", () => {
          this.connected = false;
          this._rejectAll(new Error("Redis connection closed"));
        });
        try {
          if (this.password) await this.cmd("AUTH", this.password);
          resolve();
        } catch (authErr) {
          this.close();
          reject(authErr);
        }
      });
    });
  }

  close() {
    this.connected = false;
    if (this.socket) {
      try {
        this.socket.destroy();
      } catch {
        // ignore
      }
      this.socket = null;
    }
  }

  cmd(...args) {
    if (!this.socket || !this.connected) {
      return Promise.reject(new Error("Redis not connected"));
    }
    const parts = [`*${args.length}\r\n`];
    for (const a of args) {
      const buf = Buffer.from(String(a), "utf8");
      parts.push(`$${buf.length}\r\n`, buf, "\r\n");
    }
    const payload = Buffer.concat(parts.map((p) => (Buffer.isBuffer(p) ? p : Buffer.from(p, "utf8"))));
    return new Promise((resolve, reject) => {
      this.waiters.push({ resolve, reject });
      this.socket.write(payload);
    });
  }

  _rejectAll(err) {
    while (this.waiters.length > 0) {
      const w = this.waiters.shift();
      w.reject(err);
    }
  }

  _onData(chunk) {
    this.buffer = Buffer.concat([this.buffer, chunk]);
    while (this.waiters.length > 0) {
      const parsed = parseResp(this.buffer, 0);
      if (!parsed) break;
      this.buffer = this.buffer.subarray(parsed.next);
      const w = this.waiters.shift();
      if (parsed.isError) w.reject(new Error(parsed.value));
      else w.resolve(parsed.value);
    }
  }
}

function findCrlf(buf, offset) {
  for (let i = offset; i < buf.length - 1; i++) {
    if (buf[i] === 13 && buf[i + 1] === 10) return i;
  }
  return -1;
}

function parseResp(buf, offset) {
  if (offset >= buf.length) return null;
  const prefix = buf[offset];
  const lineEnd = findCrlf(buf, offset + 1);
  if (lineEnd === -1) return null;
  const line = buf.toString("utf8", offset + 1, lineEnd);

  if (prefix === 43) { // '+' simple string
    return { value: line, next: lineEnd + 2 };
  }
  if (prefix === 45) { // '-' error
    return { value: line, isError: true, next: lineEnd + 2 };
  }
  if (prefix === 58) { // ':' integer
    return { value: Number(line), next: lineEnd + 2 };
  }
  if (prefix === 36) { // '$' bulk string
    const len = Number(line);
    if (len === -1) return { value: null, next: lineEnd + 2 };
    const start = lineEnd + 2;
    const end = start + len;
    if (buf.length < end + 2) return null;
    return { value: buf.toString("utf8", start, end), next: end + 2 };
  }
  if (prefix === 42) { // '*' array
    const count = Number(line);
    if (count === -1) return { value: null, next: lineEnd + 2 };
    const items = [];
    let pos = lineEnd + 2;
    for (let i = 0; i < count; i++) {
      const item = parseResp(buf, pos);
      if (!item) return null;
      items.push(item.value);
      pos = item.next;
    }
    return { value: items, next: pos };
  }
  return null;
}

/** Converts Redis XREADGROUP flat field array [k1, v1, k2, v2] into an object. */
function fieldsToMap(arr) {
  const obj = {};
  if (!Array.isArray(arr)) return obj;
  for (let i = 0; i < arr.length - 1; i += 2) {
    obj[arr[i]] = arr[i + 1];
  }
  return obj;
}

module.exports = { MiniRedis, fieldsToMap };
