import store from "./store";

export function showSuccessAndWait(message,action) {
  return new Promise((resolve) => {
    store.dispatch(action(message));

    const unsubscribe = store.subscribe(() => {
      const state = store.getState();
      if (!state.notifications) return;
      if (!state.notifications.success) {
        unsubscribe();
        resolve();
      }
    });
  });
}
