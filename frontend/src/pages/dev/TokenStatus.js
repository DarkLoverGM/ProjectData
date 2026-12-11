import React, { useCallback, useEffect, useState } from "react";
import { refreshSession } from "../../utils/authFetch";

const API_URL = process.env.REACT_APP_API_URL || "http://localhost:3001";

/** "4:59" / "6 ngày 23:59:59" / "đã hết hạn" */
function formatLeft(ms) {
  if (ms <= 0) return "đã hết hạn";
  const s = Math.floor(ms / 1000);
  const d = Math.floor(s / 86400);
  const h = Math.floor((s % 86400) / 3600);
  const m = Math.floor((s % 3600) / 60);
  const sec = String(s % 60).padStart(2, "0");
  const hms = h ? `${h}:${String(m).padStart(2, "0")}:${sec}` : `${m}:${sec}`;
  return d ? `${d} ngày ${hms}` : hms;
}

function TokenRow({ label, cookie, info, offset }) {
  const left = info?.present ? info.expiresAt - (Date.now() + offset) : 0;
  const state = !info?.present ? "missing" : left <= 0 || !info.valid ? "expired" : "ok";
  const badge = {
    ok: "bg-emerald-500/15 text-emerald-300 border-emerald-500/30",
    expired: "bg-rose-500/15 text-rose-300 border-rose-500/30",
    missing: "bg-gray-500/15 text-gray-400 border-gray-500/30",
  }[state];

  return (
    <div className="rounded-lg border border-gray-800 bg-[#0f1520] p-3">
      <div className="flex items-center justify-between gap-2">
        <div>
          <p className="text-sm font-semibold text-white">{label}</p>
          <p className="font-mono text-[11px] text-gray-500">cookie: {cookie}</p>
        </div>
        <span className={`rounded-full border px-2 py-0.5 text-[11px] font-semibold ${badge}`}>
          {state === "ok" ? "hợp lệ" : state === "expired" ? "hết hạn" : "không có"}
        </span>
      </div>
      {info?.present && (
        <p className="mt-2 font-mono text-lg text-gray-100">
          {formatLeft(left)}
          <span className="ml-2 text-[11px] text-gray-500">
            ({new Date(info.expiresAt).toLocaleTimeString()})
          </span>
        </p>
      )}
    </div>
  );
}

/**
 * Bảng theo dõi access/refresh token để test luồng tự refresh.
 * Mẹo: đặt ACCESS_TOKEN_EXPIRES=30s trong server/.env, restart server, đăng nhập lại.
 */
export default function TokenStatus() {
  const [status, setStatus] = useState(null);
  // Lệch giờ giữa máy chủ và trình duyệt, để đếm ngược đúng
  const [offset, setOffset] = useState(0);
  const [, setTick] = useState(0);
  const [log, setLog] = useState([]);
  const [busy, setBusy] = useState(false);

  const addLog = useCallback((text, tone = "info") => {
    setLog((prev) => [{ at: new Date().toLocaleTimeString(), text, tone }, ...prev].slice(0, 20));
  }, []);

  const loadStatus = useCallback(async () => {
    try {
      const res = await fetch(`${API_URL}/api/user/token-status`, { credentials: "include" });
      const data = await res.json();
      setOffset(data.now - Date.now());
      setStatus(data);
    } catch (err) {
      addLog(`Không lấy được trạng thái: ${err.message}`, "error");
    }
  }, [addLog]);

  useEffect(() => {
    loadStatus();
    const timer = setInterval(() => setTick((t) => t + 1), 1000);
    const onRefreshed = () => {
      addLog("authFetch: đã tự refresh token", "ok");
      loadStatus();
    };
    const onExpired = (e) => {
      addLog(`authFetch: refresh thất bại (${e.detail?.code || "?"}) -> đã đăng xuất`, "error");
      loadStatus();
    };
    window.addEventListener("auth:refreshed", onRefreshed);
    window.addEventListener("auth:expired", onExpired);
    return () => {
      clearInterval(timer);
      window.removeEventListener("auth:refreshed", onRefreshed);
      window.removeEventListener("auth:expired", onExpired);
    };
  }, [addLog, loadStatus]);

  const run = async (fn) => {
    setBusy(true);
    try {
      await fn();
    } finally {
      setBusy(false);
      loadStatus();
    }
  };

  // Gọi route cần đăng nhập: access token hết hạn thì authFetch tự refresh rồi gửi lại
  const callProtected = () =>
    run(async () => {
      const res = await fetch(`${API_URL}/api/user/userinfo`, { credentials: "include" });
      const data = await res.json().catch(() => ({}));
      if (res.ok) addLog(`GET /userinfo -> ${res.status} (${data.username || data.user?.username || "ok"})`, "ok");
      else addLog(`GET /userinfo -> ${res.status} ${data.code || ""}`, "error");
    });

  const manualRefresh = () =>
    run(async () => {
      const ok = await refreshSession();
      addLog(ok ? "Refresh thủ công: thành công" : "Refresh thủ công: thất bại", ok ? "ok" : "error");
    });

  const logout = () =>
    run(async () => {
      await fetch(`${API_URL}/api/user/logout`, { method: "POST", credentials: "include" });
      addLog("Đã đăng xuất (xoá cả 2 cookie)");
    });

  const toneClass = { ok: "text-emerald-300", error: "text-rose-300", info: "text-gray-300" };
  const btn =
    "rounded-lg border border-gray-700 bg-gray-800/60 px-3 py-1.5 text-xs font-medium text-gray-200 transition hover:bg-gray-700 disabled:opacity-50";

  return (
    <section className="mb-6 rounded-xl border border-gray-800 bg-[#161d2b] p-4">
      <div className="mb-3 flex flex-wrap items-center justify-between gap-2">
        <div>
          <h2 className="text-sm font-bold text-white">Token</h2>
          {status?.config && (
            <p className="text-[11px] text-gray-500">
              ACCESS_TOKEN_EXPIRES={status.config.accessExpires} · REFRESH_TOKEN_EXPIRES={status.config.refreshExpires}
            </p>
          )}
        </div>
        <div className="flex flex-wrap gap-2">
          <button className={btn} disabled={busy} onClick={callProtected}>Gọi API cần đăng nhập</button>
          <button className={btn} disabled={busy} onClick={manualRefresh}>Refresh ngay</button>
          <button className={btn} disabled={busy} onClick={loadStatus}>Tải lại</button>
          <button className={btn} disabled={busy} onClick={logout}>Đăng xuất</button>
        </div>
      </div>

      <div className="grid gap-3 md:grid-cols-2">
        <TokenRow label="Access token" cookie="token" info={status?.access} offset={offset} />
        <TokenRow label="Refresh token" cookie="refreshToken" info={status?.refresh} offset={offset} />
      </div>

      {log.length > 0 && (
        <ul className="mt-3 max-h-40 space-y-1 overflow-y-auto rounded-lg bg-black/30 p-2 font-mono text-[11px]">
          {log.map((l, i) => (
            <li key={i} className={toneClass[l.tone]}>
              <span className="text-gray-600">{l.at}</span> {l.text}
            </li>
          ))}
        </ul>
      )}
    </section>
  );
}
