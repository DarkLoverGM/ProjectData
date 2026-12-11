import { create } from "zustand";

let toastSeq = 0;

export const useUiStore = create((set) => ({
  // Home feed preferences
  homeTab: "all", // all | newest | popular
  viewMode: "grid", // grid | list
  liveCategory: "Tất cả",
  liveSearch: "",
  theaterMode: false,

  // Global toast notifications
  toasts: [],

  setHomeTab: (homeTab) => set({ homeTab }),
  setViewMode: (viewMode) => set({ viewMode }),
  setLiveCategory: (liveCategory) => set({ liveCategory }),
  setLiveSearch: (liveSearch) => set({ liveSearch }),
  toggleTheaterMode: () => set((s) => ({ theaterMode: !s.theaterMode })),
  setTheaterMode: (theaterMode) => set({ theaterMode }),

  addToast: ({ title, message, type = "info", duration = 4000 }) => {
    const id = ++toastSeq;
    set((s) => ({
      toasts: [...s.toasts.slice(-3), { id, title, message, type }],
    }));
    if (duration > 0) {
      setTimeout(() => {
        set((s) => ({ toasts: s.toasts.filter((t) => t.id !== id) }));
      }, duration);
    }
    return id;
  },

  dismissToast: (id) =>
    set((s) => ({ toasts: s.toasts.filter((t) => t.id !== id) })),
}));
