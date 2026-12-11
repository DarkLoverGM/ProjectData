import { create } from "zustand";

let reactionSeq = 0;

export const useLiveStore = create((set) => ({
  stream: null,
  isHost: false,
  streamKey: null,
  viewerCount: 0,
  likeCount: 0,
  broadcasterOnline: false,
  connectionState: "idle", // idle | connecting | connected | reconnecting | ended
  messages: [],
  pinnedMessage: null,
  floatingReactions: [],

  initRoom: (detail) =>
    set({
      stream: detail?.stream || null,
      isHost: Boolean(detail?.isHost),
      streamKey: detail?.streamKey || null,
      viewerCount: detail?.stream?.viewerCount || 0,
      likeCount: detail?.stream?.likeCount || 0,
      broadcasterOnline: Boolean(detail?.stream?.broadcasterOnline),
      messages: Array.isArray(detail?.messages) ? detail.messages : [],
      pinnedMessage: detail?.pinnedMessage || null,
      connectionState: detail?.stream?.status === "ENDED" ? "ended" : "connecting",
    }),

  updateStream: (stream) =>
    set((s) => ({
      stream: stream ? { ...s.stream, ...stream } : s.stream,
      viewerCount: stream?.viewerCount ?? s.viewerCount,
      likeCount: stream?.likeCount ?? s.likeCount,
    })),

  setViewerCount: (viewerCount) =>
    set((s) => ({
      viewerCount: Math.max(0, Number(viewerCount) || 0),
      stream: s.stream ? { ...s.stream, viewerCount: Math.max(0, Number(viewerCount) || 0) } : null,
    })),

  setLikeCount: (likeCount) =>
    set((s) => ({
      likeCount: Math.max(0, Number(likeCount) || 0),
      stream: s.stream ? { ...s.stream, likeCount: Math.max(0, Number(likeCount) || 0) } : null,
    })),

  setBroadcasterOnline: (broadcasterOnline) => set({ broadcasterOnline }),
  setConnectionState: (connectionState) => set({ connectionState }),

  appendMessage: (msg) =>
    set((s) => {
      if (!msg?.id || s.messages.some((m) => m.id === msg.id)) return s;
      return { messages: [...s.messages.slice(-149), msg] };
    }),

  removeMessage: (messageId) =>
    set((s) => ({
      messages: s.messages.filter((m) => m.id !== messageId),
      pinnedMessage: s.pinnedMessage?.id === messageId ? null : s.pinnedMessage,
    })),

  setPinnedMessage: (msg) => set({ pinnedMessage: msg || null }),

  pushReaction: (emoji) => {
    const id = ++reactionSeq;
    const xOffset = 10 + Math.random() * 75;
    set((s) => ({
      floatingReactions: [...s.floatingReactions.slice(-18), { id, emoji, xOffset }],
    }));
    setTimeout(() => {
      set((s) => ({
        floatingReactions: s.floatingReactions.filter((r) => r.id !== id),
      }));
    }, 2400);
  },

  markEnded: () =>
    set((s) => ({
      connectionState: "ended",
      broadcasterOnline: false,
      stream: s.stream ? { ...s.stream, status: "ENDED", endedAt: new Date().toISOString() } : null,
    })),

  resetRoom: () =>
    set({
      stream: null,
      isHost: false,
      streamKey: null,
      viewerCount: 0,
      likeCount: 0,
      broadcasterOnline: false,
      connectionState: "idle",
      messages: [],
      pinnedMessage: null,
      floatingReactions: [],
    }),
}));
