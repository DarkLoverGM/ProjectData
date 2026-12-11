import { create } from "zustand";
import { persist } from "zustand/middleware";

const uid = (prefix = "src") => `${prefix}_${Math.random().toString(36).slice(2, 9)}`;

export const DEFAULT_SCENES = [
  {
    id: "scene_main",
    name: "Màn hình + Cam (PiP)",
    sources: [
      {
        id: "src_bg_main",
        type: "color",
        name: "Nền Gradient",
        visible: true,
        locked: true,
        x: 0,
        y: 0,
        w: 1280,
        h: 720,
        opacity: 1,
        color1: "#0b0f19",
        color2: "#1e1b4b",
        gradient: true,
      },
      {
        id: "src_screen_main",
        type: "screen",
        name: "Chia sẻ màn hình",
        visible: true,
        locked: false,
        x: 0,
        y: 0,
        w: 1280,
        h: 720,
        opacity: 1,
        fit: "contain",
        borderRadius: 0,
      },
      {
        id: "src_cam_pip",
        type: "camera",
        name: "Webcam PiP",
        visible: true,
        locked: false,
        x: 928,
        y: 500,
        w: 320,
        h: 184,
        opacity: 1,
        mirror: true,
        shape: "rect",
        borderRadius: 18,
        borderColor: "#f43f5e",
        borderWidth: 4,
      },
      {
        id: "src_hud_main",
        type: "widget",
        name: "Live HUD & Super Chat",
        widgetKind: "hud",
        visible: true,
        locked: false,
        x: 28,
        y: 24,
        w: 340,
        h: 52,
        opacity: 0.95,
      },
      {
        id: "src_ticker_main",
        type: "text",
        name: "Thanh chạy chữ",
        visible: true,
        locked: false,
        x: 28,
        y: 656,
        w: 870,
        h: 42,
        opacity: 0.92,
        text: "Chào mừng đến với buổi phát trực tiếp trên MyWeb! Hãy thả tim ❤️ và gửi Super Chat để tương tác nhé!",
        fontSize: 20,
        color: "#ffffff",
        bgColor: "#0f172a",
        bgOpacity: 0.78,
        bold: true,
        align: "left",
        scrolling: true,
        borderRadius: 12,
      },
    ],
  },
  {
    id: "scene_cam",
    name: "Chỉ Webcam (Talkshow)",
    sources: [
      {
        id: "src_bg_cam",
        type: "color",
        name: "Nền Studio",
        visible: true,
        locked: true,
        x: 0,
        y: 0,
        w: 1280,
        h: 720,
        opacity: 1,
        color1: "#111827",
        color2: "#3b0764",
        gradient: true,
      },
      {
        id: "src_cam_full",
        type: "camera",
        name: "Webcam chính",
        visible: true,
        locked: false,
        x: 64,
        y: 36,
        w: 1152,
        h: 648,
        opacity: 1,
        mirror: true,
        shape: "rect",
        borderRadius: 24,
        borderColor: "#f43f5e",
        borderWidth: 3,
      },
      {
        id: "src_lower_third",
        type: "text",
        name: "Bảng tên (Lower Third)",
        visible: true,
        locked: false,
        x: 88,
        y: 590,
        w: 520,
        h: 64,
        opacity: 0.95,
        text: "🎙️ TALKSHOW LIVE — Hỏi đáp trực tiếp cùng cộng đồng",
        fontSize: 22,
        color: "#ffffff",
        bgColor: "#e11d48",
        bgOpacity: 0.9,
        bold: true,
        align: "left",
        scrolling: false,
        borderRadius: 16,
      },
    ],
  },
  {
    id: "scene_brb",
    name: "Sắp bắt đầu / Tạm nghỉ",
    sources: [
      {
        id: "src_bg_brb",
        type: "color",
        name: "Nền Neon",
        visible: true,
        locked: true,
        x: 0,
        y: 0,
        w: 1280,
        h: 720,
        opacity: 1,
        color1: "#090d16",
        color2: "#881337",
        gradient: true,
      },
      {
        id: "src_title_brb",
        type: "text",
        name: "Tiêu đề chờ",
        visible: true,
        locked: false,
        x: 190,
        y: 260,
        w: 900,
        h: 96,
        opacity: 1,
        text: "🔴 SẮP BẮT ĐẦU — STARTING SOON",
        fontSize: 44,
        color: "#ffffff",
        bgColor: "#000000",
        bgOpacity: 0.35,
        bold: true,
        align: "center",
        scrolling: false,
        borderRadius: 24,
      },
      {
        id: "src_sub_brb",
        type: "text",
        name: "Phụ đề chờ",
        visible: true,
        locked: false,
        x: 290,
        y: 382,
        w: 700,
        h: 54,
        opacity: 0.9,
        text: "Pha tách cà phê và chuẩn bị trò chuyện cùng mọi người nhé!",
        fontSize: 24,
        color: "#fda4af",
        bgColor: "#000000",
        bgOpacity: 0,
        bold: false,
        align: "center",
        scrolling: false,
        borderRadius: 12,
      },
    ],
  },
];

export function createDefaultSource(type, count = 1) {
  switch (type) {
    case "screen":
      return {
        id: uid("scr"),
        type: "screen",
        name: `Màn hình ${count}`,
        visible: true,
        locked: false,
        x: 0,
        y: 0,
        w: 1280,
        h: 720,
        opacity: 1,
        fit: "contain",
        borderRadius: 0,
      };
    case "camera":
      return {
        id: uid("cam"),
        type: "camera",
        name: `Webcam ${count}`,
        visible: true,
        locked: false,
        x: 920,
        y: 490,
        w: 320,
        h: 190,
        opacity: 1,
        mirror: true,
        shape: "rect",
        borderRadius: 18,
        borderColor: "#f43f5e",
        borderWidth: 4,
      };
    case "image":
      return {
        id: uid("img"),
        type: "image",
        name: `Ảnh / Logo ${count}`,
        visible: true,
        locked: false,
        x: 1090,
        y: 28,
        w: 150,
        h: 90,
        opacity: 0.95,
        src: "/imgimg.png",
        fit: "contain",
        borderRadius: 12,
      };
    case "text":
      return {
        id: uid("txt"),
        type: "text",
        name: `Chữ Overlay ${count}`,
        visible: true,
        locked: false,
        x: 80,
        y: 600,
        w: 520,
        h: 58,
        opacity: 0.95,
        text: "Nội dung chữ hiển thị trên stream...",
        fontSize: 24,
        color: "#ffffff",
        bgColor: "#0f172a",
        bgOpacity: 0.75,
        bold: true,
        align: "left",
        scrolling: false,
        borderRadius: 12,
      };
    case "widget":
      return {
        id: uid("wdg"),
        type: "widget",
        name: `Live HUD ${count}`,
        widgetKind: "hud",
        visible: true,
        locked: false,
        x: 28,
        y: 24,
        w: 340,
        h: 52,
        opacity: 0.95,
      };
    case "color":
    default:
      return {
        id: uid("clr"),
        type: "color",
        name: `Nền màu ${count}`,
        visible: true,
        locked: false,
        x: 0,
        y: 0,
        w: 1280,
        h: 720,
        opacity: 1,
        color1: "#0f172a",
        color2: "#1e293b",
        gradient: true,
      };
  }
}

export const useObsStore = create(
  persist(
    (set, get) => ({
      scenes: DEFAULT_SCENES,
      activeSceneId: DEFAULT_SCENES[0].id,
      selectedSourceId: "src_cam_pip",
      resolution: "1280x720", // "1280x720" | "1920x1080"
      fps: 30, // 24 | 30 | 60
      transition: "fade", // "fade" | "cut"
      cleanPreview: false,
      mixer: {
        mic: { volume: 1.0, muted: false },
        screen: { volume: 0.85, muted: false },
        bgm: { volume: 0.35, muted: false, fileName: "" },
      },

      setActiveScene: (sceneId) => {
        const scene = get().scenes.find((s) => s.id === sceneId);
        set({
          activeSceneId: sceneId,
          selectedSourceId: scene?.sources?.[scene.sources.length - 1]?.id || null,
        });
      },

      addScene: (name) => {
        const id = uid("scene");
        const count = get().scenes.length + 1;
        const newScene = {
          id,
          name: (name || `Cảnh ${count}`).trim(),
          sources: [createDefaultSource("color", 1)],
        };
        set((s) => ({
          scenes: [...s.scenes, newScene],
          activeSceneId: id,
          selectedSourceId: newScene.sources[0].id,
        }));
        return id;
      },

      renameScene: (sceneId, name) => {
        const trimmed = (name || "").trim();
        if (!trimmed) return;
        set((s) => ({
          scenes: s.scenes.map((sc) => (sc.id === sceneId ? { ...sc, name: trimmed } : sc)),
        }));
      },

      deleteScene: (sceneId) => {
        const current = get().scenes;
        if (current.length <= 1) return;
        const remaining = current.filter((sc) => sc.id !== sceneId);
        const nextActive = get().activeSceneId === sceneId ? remaining[0].id : get().activeSceneId;
        set({
          scenes: remaining,
          activeSceneId: nextActive,
          selectedSourceId: null,
        });
      },

      selectSource: (sourceId) => set({ selectedSourceId: sourceId }),

      addSource: (type, overrides = {}) => {
        const activeId = get().activeSceneId;
        const scene = get().scenes.find((sc) => sc.id === activeId);
        const count = (scene?.sources?.filter((x) => x.type === type).length || 0) + 1;
        const src = { ...createDefaultSource(type, count), ...overrides };
        set((s) => ({
          scenes: s.scenes.map((sc) =>
            sc.id === activeId ? { ...sc, sources: [...sc.sources, src] } : sc
          ),
          selectedSourceId: src.id,
        }));
        return src;
      },

      updateSource: (sourceId, patch) => {
        const activeId = get().activeSceneId;
        set((s) => ({
          scenes: s.scenes.map((sc) =>
            sc.id === activeId
              ? {
                  ...sc,
                  sources: sc.sources.map((src) =>
                    src.id === sourceId ? { ...src, ...patch } : src
                  ),
                }
              : sc
          ),
        }));
      },

      removeSource: (sourceId) => {
        const activeId = get().activeSceneId;
        set((s) => ({
          scenes: s.scenes.map((sc) =>
            sc.id === activeId
              ? { ...sc, sources: sc.sources.filter((src) => src.id !== sourceId) }
              : sc
          ),
          selectedSourceId: s.selectedSourceId === sourceId ? null : s.selectedSourceId,
        }));
      },

      reorderSource: (sourceId, direction) => {
        const activeId = get().activeSceneId;
        set((s) => ({
          scenes: s.scenes.map((sc) => {
            if (sc.id !== activeId) return sc;
            const list = [...sc.sources];
            const idx = list.findIndex((x) => x.id === sourceId);
            if (idx < 0) return sc;
            const [item] = list.splice(idx, 1);
            if (direction === "up") list.splice(Math.min(idx + 1, list.length), 0, item);
            else if (direction === "down") list.splice(Math.max(idx - 1, 0), 0, item);
            else if (direction === "top") list.push(item);
            else if (direction === "bottom") list.unshift(item);
            return { ...sc, sources: list };
          }),
        }));
      },

      setResolution: (resolution) => set({ resolution }),
      setFps: (fps) => set({ fps }),
      setTransition: (transition) => set({ transition }),
      setCleanPreview: (cleanPreview) => set({ cleanPreview }),

      setMixerChannel: (channel, patch) =>
        set((s) => ({
          mixer: {
            ...s.mixer,
            [channel]: { ...s.mixer[channel], ...patch },
          },
        })),

      resetPresets: () =>
        set({
          scenes: DEFAULT_SCENES,
          activeSceneId: DEFAULT_SCENES[0].id,
          selectedSourceId: "src_cam_pip",
          resolution: "1280x720",
          fps: 30,
          transition: "fade",
        }),
    }),
    {
      name: "myweb-obs-studio-v1",
      partialize: (state) => ({
        scenes: state.scenes,
        activeSceneId: state.activeSceneId,
        resolution: state.resolution,
        fps: state.fps,
        transition: state.transition,
        mixer: {
          mic: state.mixer.mic,
          screen: state.mixer.screen,
          bgm: { volume: state.mixer.bgm.volume, muted: state.mixer.bgm.muted, fileName: "" },
        },
      }),
    }
  )
);
