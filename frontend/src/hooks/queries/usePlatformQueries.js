import { useQuery, useMutation, useQueryClient } from "@tanstack/react-query";
import { apiJson } from "../../api/queryClient";

export const queryKeys = {
  userInfo: ["auth", "userinfo"],
  videosAll: ["videos", "all"],
  videoWatch: (slug, id) => ["videos", "watch", slug, id],
  videoStats: (slug, id) => ["videos", "stats", slug, id],
  videoLibraryStatus: (id) => ["videos", "library-status", id],
  notifications: (userId) => ["notifications", userId],
  liveList: (category, q) => ["live", "list", category || "all", q || ""],
  liveDetail: (id) => ["live", "detail", id],
  liveMy: ["live", "my"],
};

// ================= AUTH =================
export function useUserInfoQuery() {
  return useQuery({
    queryKey: queryKeys.userInfo,
    queryFn: async () => {
      try {
        return await apiJson("/api/user/userinfo");
      } catch (err) {
        if (err.status === 401 || err.status === 403) return null;
        throw err;
      }
    },
    staleTime: 60_000,
    retry: false,
  });
}

// ================= VIDEOS =================
export function useVideosAllQuery() {
  return useQuery({
    queryKey: queryKeys.videosAll,
    queryFn: () => apiJson("/api/videos/all"),
    staleTime: 45_000,
  });
}

export function useWatchVideoQuery(slug, id) {
  return useQuery({
    queryKey: queryKeys.videoWatch(slug, id),
    queryFn: () => apiJson(`/api/videos/watch/${slug}/${id}`),
    enabled: Boolean(slug && id),
    staleTime: 20_000,
  });
}

// ================= NOTIFICATIONS =================
export function useNotificationsQuery(userId, enabled = true) {
  return useQuery({
    queryKey: queryKeys.notifications(userId),
    queryFn: () => apiJson(`/api/user/notification/${userId}`),
    enabled: Boolean(userId && enabled),
    staleTime: 15_000,
  });
}

export function useMarkNotificationReadMutation(userId) {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: (notiId) =>
      apiJson(`/api/user/notification/read/${notiId}`, {
        method: "POST",
        body: JSON.stringify({ userId }),
      }),
    onMutate: async (notiId) => {
      const key = queryKeys.notifications(userId);
      await qc.cancelQueries({ queryKey: key });
      const prev = qc.getQueryData(key);
      qc.setQueryData(key, (old) =>
        Array.isArray(old) ? old.map((n) => (n.id === notiId ? { ...n, is_read: 1 } : n)) : old
      );
      return { prev };
    },
    onError: (_err, _id, ctx) => {
      if (ctx?.prev) qc.setQueryData(queryKeys.notifications(userId), ctx.prev);
    },
  });
}

// ================= LIVE STREAMING =================
export function useLiveStreamsQuery({ category = "", q = "" } = {}) {
  const params = new URLSearchParams();
  if (category && category !== "Tất cả") params.set("category", category);
  if (q && q.trim()) params.set("q", q.trim());
  const qs = params.toString();

  return useQuery({
    queryKey: queryKeys.liveList(category, q),
    queryFn: () => apiJson(`/api/live${qs ? `?${qs}` : ""}`),
    staleTime: 10_000,
    refetchInterval: 20_000,
  });
}

export function useLiveDetailQuery(streamId) {
  return useQuery({
    queryKey: queryKeys.liveDetail(streamId),
    queryFn: () => apiJson(`/api/live/${streamId}`),
    enabled: Boolean(streamId),
    staleTime: 5_000,
  });
}

export function useMyLiveStreamsQuery(enabled = true) {
  return useQuery({
    queryKey: queryKeys.liveMy,
    queryFn: () => apiJson("/api/live/my"),
    enabled,
    staleTime: 15_000,
  });
}

export function useCreateLiveMutation() {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: (payload) =>
      apiJson("/api/live", {
        method: "POST",
        body: JSON.stringify(payload),
      }),
    onSuccess: () => {
      qc.invalidateQueries({ queryKey: ["live"] });
    },
  });
}

export function useUpdateLiveMutation(streamId) {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: (payload) =>
      apiJson(`/api/live/${streamId}`, {
        method: "PATCH",
        body: JSON.stringify(payload),
      }),
    onSuccess: () => {
      qc.invalidateQueries({ queryKey: queryKeys.liveDetail(streamId) });
      qc.invalidateQueries({ queryKey: ["live", "list"] });
    },
  });
}

export function useEndLiveMutation() {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: (streamId) =>
      apiJson(`/api/live/${streamId}/end`, { method: "POST" }),
    onSuccess: (_data, streamId) => {
      qc.invalidateQueries({ queryKey: queryKeys.liveDetail(streamId) });
      qc.invalidateQueries({ queryKey: ["live"] });
    },
  });
}

export function usePostLiveChatMutation(streamId) {
  return useMutation({
    mutationFn: (payload) =>
      apiJson(`/api/live/${streamId}/chat`, {
        method: "POST",
        body: JSON.stringify(payload),
      }),
  });
}

export function useLikeLiveMutation(streamId) {
  return useMutation({
    mutationFn: () => apiJson(`/api/live/${streamId}/like`, { method: "POST" }),
  });
}

export function usePinLiveChatMutation(streamId) {
  return useMutation({
    mutationFn: (msgId) =>
      apiJson(`/api/live/${streamId}/chat/${msgId}/pin`, { method: "POST" }),
  });
}

export function useDeleteLiveChatMutation(streamId) {
  return useMutation({
    mutationFn: (msgId) =>
      apiJson(`/api/live/${streamId}/chat/${msgId}`, { method: "DELETE" }),
  });
}
