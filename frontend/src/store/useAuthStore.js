import { create } from "zustand";

export const useAuthStore = create((set) => ({
  user: null,
  isAuth: false,
  authReady: false,

  setAuth: (user) =>
    set({
      user: user || null,
      isAuth: Boolean(user),
      authReady: true,
    }),

  clearAuth: () =>
    set({
      user: null,
      isAuth: false,
      authReady: true,
    }),
}));
