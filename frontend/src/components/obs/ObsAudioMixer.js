import React, { useEffect, useState } from "react";
import { useObsStore } from "../../store/useObsStore";

const CHANNELS = [
  { key: "mic", label: "Micro", icon: "fa-microphone" },
  { key: "screen", label: "Âm thanh màn hình", icon: "fa-desktop" },
  { key: "bgm", label: "Nhạc nền (BGM)", icon: "fa-music" },
];

export default function ObsAudioMixer({ engineRef, hasMic, hasScreenAudio }) {
  const mixer = useObsStore((s) => s.mixer);
  const setMixerChannel = useObsStore((s) => s.setMixerChannel);
  const [levels, setLevels] = useState({ mic: 0, screen: 0, bgm: 0 });

  useEffect(() => {
    engineRef.current?.syncMixerGains(mixer);
  }, [mixer, engineRef]);

  useEffect(() => {
    const timer = setInterval(() => {
      if (engineRef.current) {
        setLevels(engineRef.current.getAudioLevels());
      }
    }, 70);
    return () => clearInterval(timer);
  }, [engineRef]);

  const handleBgmUpload = (e) => {
    const file = e.target.files?.[0];
    if (!file) return;
    engineRef.current?.setBgmFile(file);
    setMixerChannel("bgm", { fileName: file.name, muted: false });
  };

  const handleClearBgm = () => {
    engineRef.current?.disconnectAudioChannel("bgm");
    setMixerChannel("bgm", { fileName: "" });
  };

  return (
    <div className="rounded-2xl border border-fg/10 bg-surface-1 p-3.5 shadow-lg">
      <div className="mb-3 flex items-center justify-between">
        <h3 className="flex items-center gap-2 text-xs font-extrabold uppercase tracking-wider text-fg-2">
          <i className="fa-solid fa-sliders text-rose-500" />
          Audio Mixer
        </h3>
        <span className="text-[10px] font-medium text-fg-3">Web Audio API</span>
      </div>

      <div className="space-y-3">
        {CHANNELS.map(({ key, label, icon }) => {
          const cfg = mixer[key] || { volume: 1, muted: false };
          const active =
            key === "mic" ? hasMic : key === "screen" ? hasScreenAudio : Boolean(cfg.fileName);
          const level = cfg.muted ? 0 : levels[key] || 0;

          return (
            <div key={key} className="rounded-xl border border-fg/10 bg-surface-2/80 p-2.5">
              <div className="mb-1.5 flex items-center justify-between gap-2 text-xs">
                <span className="flex min-w-0 items-center gap-1.5 font-semibold text-fg">
                  <i className={`fa-solid ${icon} text-[11px] ${active ? "text-emerald-500" : "text-fg-4"}`} />
                  <span className="truncate">{label}</span>
                </span>
                <div className="flex items-center gap-1.5">
                  <span className="w-9 text-right text-[11px] font-mono text-fg-3">
                    {cfg.muted ? "MUTE" : `${Math.round(cfg.volume * 100)}%`}
                  </span>
                  <button
                    type="button"
                    onClick={() => setMixerChannel(key, { muted: !cfg.muted })}
                    className={`flex h-6 w-6 items-center justify-center rounded-lg text-[11px] transition ${
                      cfg.muted
                        ? "bg-red-500 text-white"
                        : "bg-fg/10 text-fg-2 hover:bg-fg/20"
                    }`}
                    title={cfg.muted ? "Bỏ tắt tiếng" : "Tắt tiếng"}
                  >
                    <i className={`fa-solid ${cfg.muted ? "fa-volume-xmark" : "fa-volume-high"}`} />
                  </button>
                </div>
              </div>

              {/* VU Meter Bar */}
              <div className="mb-2 h-2 w-full overflow-hidden rounded-full bg-black/30">
                <div
                  className="h-full rounded-full transition-[width] duration-75"
                  style={{
                    width: `${level}%`,
                    background:
                      level > 82
                        ? "linear-gradient(90deg, #10b981 0%, #f59e0b 65%, #ef4444 100%)"
                        : level > 50
                        ? "linear-gradient(90deg, #10b981 0%, #f59e0b 100%)"
                        : "#10b981",
                  }}
                />
              </div>

              <input
                type="range"
                min="0"
                max="1.5"
                step="0.05"
                value={cfg.volume}
                onChange={(e) => setMixerChannel(key, { volume: parseFloat(e.target.value), muted: false })}
                className="h-1.5 w-full cursor-pointer accent-rose-500"
              />

              {key === "bgm" && (
                <div className="mt-2 flex items-center justify-between gap-2 text-[11px]">
                  <label className="cursor-pointer truncate font-semibold text-rose-500 hover:underline">
                    <i className="fa-solid fa-folder-open mr-1" />
                    {cfg.fileName ? cfg.fileName : "Chọn file nhạc nền (.mp3/.wav)"}
                    <input
                      type="file"
                      accept="audio/*"
                      onChange={handleBgmUpload}
                      className="hidden"
                    />
                  </label>
                  {cfg.fileName && (
                    <button
                      type="button"
                      onClick={handleClearBgm}
                      className="shrink-0 text-fg-3 hover:text-red-500"
                      title="Gỡ nhạc nền"
                    >
                      <i className="fa-solid fa-xmark" />
                    </button>
                  )}
                </div>
              )}
            </div>
          );
        })}
      </div>
    </div>
  );
}
