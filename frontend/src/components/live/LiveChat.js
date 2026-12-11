import React, { useEffect, useRef, useState } from "react";
import { AnimatePresence, motion } from "motion/react";
import { useLiveStore } from "../../store/useLiveStore";
import { useAuthStore } from "../../store/useAuthStore";
import { useUiStore } from "../../store/useUiStore";
import {
  usePostLiveChatMutation,
  usePinLiveChatMutation,
  useDeleteLiveChatMutation,
} from "../../hooks/queries/usePlatformQueries";
import UserAvatar from "../user/UserAvatar";

const SUPER_CHAT_TIERS = [
  { amount: 20_000, label: "20K", color: "#2563eb" },
  { amount: 50_000, label: "50K", color: "#10b981" },
  { amount: 100_000, label: "100K", color: "#d97706" },
  { amount: 200_000, label: "200K", color: "#ea580c" },
  { amount: 500_000, label: "500K", color: "#e11d48" },
];

const QUICK_EMOJIS = ["❤️", "🔥", "👏", "😂", "🎉", "💎", "🚀"];

const formatVnd = (n) => `${Number(n || 0).toLocaleString("vi-VN")}đ`;

export default function LiveChat({ streamId, onSendReaction, compact = false }) {
  const user = useAuthStore((s) => s.user);
  const addToast = useUiStore((s) => s.addToast);

  const stream = useLiveStore((s) => s.stream);
  const isHost = useLiveStore((s) => s.isHost);
  const messages = useLiveStore((s) => s.messages);
  const pinnedMessage = useLiveStore((s) => s.pinnedMessage);

  const [text, setText] = useState("");
  const [superMode, setSuperMode] = useState(false);
  const [superAmount, setSuperAmount] = useState(50_000);
  const bottomRef = useRef(null);

  const postChat = usePostLiveChatMutation(streamId);
  const pinChat = usePinLiveChatMutation(streamId);
  const deleteChat = useDeleteLiveChatMutation(streamId);

  useEffect(() => {
    bottomRef.current?.scrollIntoView({ behavior: "smooth", block: "nearest" });
  }, [messages.length]);

  const handleSubmit = async (e) => {
    e.preventDefault();
    const trimmed = text.trim();
    if (!trimmed) return;
    if (!user) {
      addToast({ title: "Cần đăng nhập", message: "Hãy đăng nhập để tham gia trò chuyện trực tiếp.", type: "info" });
      return;
    }
    try {
      await postChat.mutateAsync({
        content: trimmed,
        type: superMode ? "SUPER_CHAT" : "CHAT",
        amount: superMode ? superAmount : 0,
      });
      setText("");
      if (superMode) {
        setSuperMode(false);
        onSendReaction?.("💎");
        addToast({ title: "Super Chat đã gửi!", message: `Cảm ơn bạn đã ủng hộ ${formatVnd(superAmount)}`, type: "success" });
      }
    } catch (err) {
      addToast({ title: "Không gửi được tin nhắn", message: err.message, type: "error" });
    }
  };

  const canModerate = isHost || user?.role === "admin";
  const chatDisabled = stream && stream.chatEnabled === false && !canModerate;

  return (
    <div
      className={`flex flex-col overflow-hidden rounded-2xl border border-fg/10 bg-surface-1/95 shadow-xl ${
        compact ? "h-[520px]" : "h-[600px] lg:h-[650px]"
      }`}
    >
      {/* Header */}
      <div className="flex items-center justify-between border-b border-fg/10 px-4 py-3">
        <div className="flex items-center gap-2">
          <span className="h-2 w-2 rounded-full bg-rose-500" />
          <h3 className="text-sm font-bold text-fg">Trò chuyện trực tiếp</h3>
        </div>
        <span className="rounded-full bg-fg/[0.08] px-2.5 py-0.5 text-[11px] font-medium text-fg-2">
          {messages.length} tin nhắn
        </span>
      </div>

      {/* Pinned banner */}
      <AnimatePresence>
        {pinnedMessage && (
          <motion.div
            initial={{ opacity: 0, height: 0 }}
            animate={{ opacity: 1, height: "auto" }}
            exit={{ opacity: 0, height: 0 }}
            className="border-b border-amber-500/25 bg-amber-500/10 px-3.5 py-2.5"
          >
            <div className="flex items-start gap-2 text-xs">
              <i className="fa-solid fa-thumbtack mt-0.5 text-amber-500" />
              <div className="min-w-0 flex-1">
                <span className="font-bold text-amber-600 dark-mode:text-amber-300">
                  {pinnedMessage.username}:{" "}
                </span>
                <span className="text-fg-2">{pinnedMessage.content}</span>
              </div>
            </div>
          </motion.div>
        )}
      </AnimatePresence>

      {/* Messages feed */}
      <div className="flex-1 space-y-2.5 overflow-y-auto px-3.5 py-3">
        <AnimatePresence initial={false}>
          {messages.map((m) => {
            if (m.type === "SYSTEM") {
              return (
                <motion.div
                  key={m.id}
                  initial={{ opacity: 0, y: 6 }}
                  animate={{ opacity: 1, y: 0 }}
                  className="rounded-xl border border-fg/10 bg-fg/[0.04] px-3 py-2 text-center text-xs text-fg-3"
                >
                  <i className="fa-solid fa-sparkles mr-1.5 text-amber-400" />
                  {m.content}
                </motion.div>
              );
            }

            if (m.type === "SUPER_CHAT") {
              return (
                <motion.div
                  key={m.id}
                  initial={{ opacity: 0, scale: 0.92, y: 8 }}
                  animate={{ opacity: 1, scale: 1, y: 0 }}
                  className="group relative overflow-hidden rounded-2xl p-3 text-white shadow-lg"
                  style={{
                    background: `linear-gradient(135deg, ${m.color || "#d97706"}, #0f172a 135%)`,
                  }}
                >
                  <div className="flex items-center justify-between gap-2">
                    <div className="flex items-center gap-2">
                      <UserAvatar src={m.avatar} name={m.username} size="h-7 w-7" />
                      <div>
                        <p className="text-xs font-bold leading-tight">{m.username}</p>
                        <p className="text-[10px] font-semibold uppercase tracking-wider text-white/85">
                          Super Chat · {formatVnd(m.amount)}
                        </p>
                      </div>
                    </div>
                    {canModerate && (
                      <div className="flex gap-1 opacity-0 transition group-hover:opacity-100">
                        <button
                          type="button"
                          onClick={() => pinChat.mutate(m.id)}
                          className="rounded-md bg-black/35 px-1.5 py-1 text-[10px] hover:bg-black/60"
                          title="Ghim tin nhắn"
                        >
                          <i className="fa-solid fa-thumbtack" />
                        </button>
                        <button
                          type="button"
                          onClick={() => deleteChat.mutate(m.id)}
                          className="rounded-md bg-black/35 px-1.5 py-1 text-[10px] hover:bg-red-600"
                          title="Xoá tin nhắn"
                        >
                          <i className="fa-solid fa-trash" />
                        </button>
                      </div>
                    )}
                  </div>
                  <p className="mt-2 text-sm font-medium leading-snug">{m.content}</p>
                </motion.div>
              );
            }

            return (
              <motion.div
                key={m.id}
                initial={{ opacity: 0, y: 6 }}
                animate={{ opacity: 1, y: 0 }}
                className="group flex items-start gap-2 rounded-xl px-2 py-1.5 transition hover:bg-fg/[0.04]"
              >
                <UserAvatar src={m.avatar} name={m.username} size="h-6 w-6" />
                <div className="min-w-0 flex-1 text-xs leading-relaxed">
                  <span className="mr-1.5 inline-flex items-center gap-1 font-bold text-fg">
                    {m.username}
                    {m.role === "host" && (
                      <span className="rounded bg-rose-500 px-1 py-0.2 text-[9px] font-bold uppercase text-white">
                        HOST
                      </span>
                    )}
                    {m.role === "admin" && (
                      <span className="rounded bg-blue-500 px-1 py-0.2 text-[9px] font-bold uppercase text-white">
                        MOD
                      </span>
                    )}
                  </span>
                  <span className="break-words text-fg-2">{m.content}</span>
                </div>
                {canModerate && (
                  <div className="flex shrink-0 gap-1 opacity-0 transition group-hover:opacity-100">
                    <button
                      type="button"
                      onClick={() => pinChat.mutate(m.id)}
                      className="rounded p-1 text-[10px] text-fg-3 hover:bg-fg/10 hover:text-amber-500"
                      title="Ghim"
                    >
                      <i className="fa-solid fa-thumbtack" />
                    </button>
                    <button
                      type="button"
                      onClick={() => deleteChat.mutate(m.id)}
                      className="rounded p-1 text-[10px] text-fg-3 hover:bg-red-500/15 hover:text-red-500"
                      title="Xoá"
                    >
                      <i className="fa-solid fa-trash" />
                    </button>
                  </div>
                )}
              </motion.div>
            );
          })}
        </AnimatePresence>
        <div ref={bottomRef} />
      </div>

      {/* Quick floating reaction bar */}
      <div className="flex items-center justify-between gap-1 border-t border-fg/10 bg-surface-2/60 px-3 py-2">
        <span className="text-[11px] font-medium text-fg-3">Cảm xúc:</span>
        <div className="flex items-center gap-1">
          {QUICK_EMOJIS.map((emoji) => (
            <motion.button
              key={emoji}
              type="button"
              whileHover={{ scale: 1.25 }}
              whileTap={{ scale: 0.85 }}
              onClick={() => onSendReaction?.(emoji)}
              className="flex h-7 w-7 items-center justify-center rounded-full text-sm transition hover:bg-fg/10"
              title={`Thả ${emoji}`}
            >
              {emoji}
            </motion.button>
          ))}
        </div>
      </div>

      {/* Super Chat picker */}
      <AnimatePresence>
        {superMode && (
          <motion.div
            initial={{ opacity: 0, height: 0 }}
            animate={{ opacity: 1, height: "auto" }}
            exit={{ opacity: 0, height: 0 }}
            className="border-t border-amber-500/30 bg-amber-500/10 px-3 py-2.5"
          >
            <div className="mb-2 flex items-center justify-between text-xs font-semibold text-amber-600 dark-mode:text-amber-300">
              <span>
                <i className="fa-solid fa-gem mr-1.5" />
                Chọn mức Super Chat nổi bật
              </span>
              <button type="button" onClick={() => setSuperMode(false)} className="text-fg-3 hover:text-fg">
                <i className="fa-solid fa-xmark" />
              </button>
            </div>
            <div className="grid grid-cols-5 gap-1.5">
              {SUPER_CHAT_TIERS.map((tier) => (
                <button
                  key={tier.amount}
                  type="button"
                  onClick={() => setSuperAmount(tier.amount)}
                  className={`rounded-lg py-1.5 text-xs font-bold text-white transition ${
                    superAmount === tier.amount ? "scale-105 ring-2 ring-white shadow-md" : "opacity-75 hover:opacity-100"
                  }`}
                  style={{ backgroundColor: tier.color }}
                >
                  {tier.label}
                </button>
              ))}
            </div>
          </motion.div>
        )}
      </AnimatePresence>

      {/* Chat input */}
      <form onSubmit={handleSubmit} className="border-t border-fg/10 bg-surface-2/80 p-3">
        {chatDisabled ? (
          <p className="py-1 text-center text-xs text-fg-3">Chủ kênh đã tạm tắt trò chuyện.</p>
        ) : (
          <div className="flex items-center gap-2">
            <button
              type="button"
              onClick={() => setSuperMode((v) => !v)}
              className={`flex h-9 w-9 shrink-0 items-center justify-center rounded-full border text-sm transition ${
                superMode
                  ? "border-amber-500 bg-amber-500 text-white shadow-md"
                  : "border-fg/15 bg-fg/[0.06] text-amber-500 hover:bg-amber-500/15"
              }`}
              title="Gửi Super Chat nổi bật"
            >
              <i className="fa-solid fa-gem" />
            </button>
            <input
              type="text"
              value={text}
              onChange={(e) => setText(e.target.value)}
              maxLength={300}
              disabled={postChat.isPending || stream?.status === "ENDED"}
              placeholder={
                stream?.status === "ENDED"
                  ? "Phiên LIVE đã kết thúc"
                  : user
                  ? superMode
                    ? `Nhập lời nhắn Super Chat (${formatVnd(superAmount)})...`
                    : "Nhập tin nhắn trò chuyện..."
                  : "Đăng nhập để trò chuyện..."
              }
              className="h-9 flex-1 rounded-full border border-fg/10 bg-surface-3 px-3.5 text-sm text-fg outline-none placeholder:text-fg-3 focus:border-rose-500/60"
            />
            <motion.button
              type="submit"
              whileTap={{ scale: 0.9 }}
              disabled={postChat.isPending || !text.trim() || stream?.status === "ENDED"}
              className="flex h-9 w-9 shrink-0 items-center justify-center rounded-full bg-gradient-to-r from-rose-500 to-red-600 text-white shadow-md disabled:opacity-40"
              aria-label="Gửi tin nhắn"
            >
              <i className="fa-solid fa-paper-plane text-xs" />
            </motion.button>
          </div>
        )}
      </form>
    </div>
  );
}
