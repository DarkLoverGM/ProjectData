import { useState, useRef, useEffect } from "react";
import { AnimatePresence, motion } from "motion/react";
import { fadeDown } from "../../utils/motion";
import Tooltip from "../ui/TooltipUpdate";

export default function VideoControls({
  fs,
  isPlaying,
  showControls,
  currentTime,
  duration,
  volume,
  isMuted,
  playbackRate,
  formatTime,
  togglePlay,
  toggleMute,
  toggleFullscreen,
  handleSeekChange,
  handleVolumeChange,
  handleRateChange,
  handleNext,
  handlePrev,
  prevDisabled = false,
  togglePiP,
  PiP,
  bufferedTime,
  mobile,
  floating,
  subtitleTracks = [],
  ccLang,
  cycleCC,
  hlsActive = false,
  qualityLevels = [],
  selectedQuality = -1,
  activeHeight = 0,
  handleQualityChange,
}) {
  const [open, setOpen] = useState(false);
  const [qualityOpen, setQualityOpen] = useState(false);
  const [speedOpen, setSpeedOpen] = useState(false);
  const ref = useRef(null);
  const qualityRef = useRef(null);
  const speedRef = useRef(null);
  const rates = [0.5, 0.75, 1, 1.25, 1.5, 1.75, 2];
  const [menu, setMenu] = useState("main");
  const isTablet = window.innerWidth > 768 && window.innerWidth <= 1024;
  const useFloatingMenu = !mobile && floating && !fs;
  const useTabletMenu = isTablet && !fs;

  useEffect(() => {
    const handleClickOutside = (e) => {
      if (ref.current && !ref.current.contains(e.target)) setOpen(false);
      if (qualityRef.current && !qualityRef.current.contains(e.target)) setQualityOpen(false);
      if (speedRef.current && !speedRef.current.contains(e.target)) setSpeedOpen(false);
    };
    document.addEventListener("mousedown", handleClickOutside);
    return () => document.removeEventListener("mousedown", handleClickOutside);
  }, []);

  const hasMultiQuality = hlsActive && qualityLevels.length > 1;

  const currentQualityLabel = (() => {
    if (hasMultiQuality) {
      if (selectedQuality === -1) {
        return activeHeight ? `Auto · ${activeHeight}p` : "Auto";
      }
      const found = qualityLevels.find((q) => q.index === selectedQuality);
      return found ? found.label : "Auto";
    }
    if (hlsActive) return activeHeight ? `${activeHeight}p HLS` : "HLS";
    return activeHeight ? `${activeHeight}p` : "HD";
  })();

  const renderVolumeIcon = () => {
    if (isMuted || volume === 0) return <i className="fa-solid fa-volume-xmark" />;
    if (volume < 0.5) return <i className="fa-solid fa-volume-low" />;
    return <i className="fa-solid fa-volume-high" />;
  };

  const handleClose = () => setOpen(false);
  const resetMenu = () => setMenu("main");

  const stopBubble = (e) => {
    e.stopPropagation();
  };

  return (
    <div
      onClick={stopBubble}
      onDoubleClick={stopBubble}
      onPointerDown={stopBubble}
      className={`absolute bottom-0 left-0 right-0 z-30 transition-opacity duration-300 ${
        showControls ? "opacity-100" : "pointer-events-none opacity-0"
      }`}
    >
      {/* Vortex Progress Scrubber */}
      <div className="group/bar relative h-1.5 w-full bg-white/20 transition-all hover:h-2">
        <div
          className="absolute left-0 top-0 h-full bg-white/35"
          style={{ width: `${(bufferedTime / duration) * 100 || 0}%` }}
        />
        <div
          className="absolute left-0 top-0 h-full bg-gradient-to-r from-[#a078ff] via-[#4cd7f6] to-[#ff516a]"
          style={{ width: `${(currentTime / duration) * 100 || 0}%` }}
        />
        <input
          type="range"
          min="0"
          max={duration || 0}
          step="0.1"
          value={currentTime || 0}
          onChange={(e) => handleSeekChange(+e.target.value)}
          className="absolute -top-2 inset-x-0 h-5 w-full cursor-pointer opacity-0"
        />
      </div>

      {/* Main Bottom Control Bar */}
      <div className="flex h-12 flex-nowrap items-center gap-2 bg-gradient-to-t from-black/90 via-black/70 to-transparent px-3 text-sm text-white sm:gap-3 sm:px-4">
        {/* Transport controls */}
        <Tooltip position="top" text="Video trước" StyleOverride={{ left: "20px" }} StyleCustom={{ left: "25px" }}>
          <button
            type="button"
            onClick={handlePrev}
            disabled={prevDisabled}
            className="flex h-8 w-8 items-center justify-center rounded-full transition hover:bg-white/15 disabled:cursor-not-allowed disabled:opacity-40"
          >
            <i className="fa-solid fa-forward-step rotate-180 text-base" />
          </button>
        </Tooltip>

        <Tooltip position="top" text={isPlaying ? "Tạm dừng (Space)" : "Phát (Space)"}>
          <button
            type="button"
            onClick={togglePlay}
            className="flex h-8 w-8 items-center justify-center rounded-full transition hover:bg-white/15"
          >
            <i className={`fa-solid ${isPlaying ? "fa-pause" : "fa-play"} text-base`} />
          </button>
        </Tooltip>

        <Tooltip position="top" text="Video tiếp theo">
          <button
            type="button"
            onClick={handleNext}
            className="flex h-8 w-8 items-center justify-center rounded-full transition hover:bg-white/15"
          >
            <i className="fa-solid fa-forward-step text-base" />
          </button>
        </Tooltip>

        {/* Volume (Desktop) */}
        <div className="group/vol relative hidden items-center lg:flex">
          <button
            type="button"
            onClick={toggleMute}
            className="flex h-8 w-8 items-center justify-center rounded-full transition hover:bg-white/15"
          >
            {renderVolumeIcon()}
          </button>
          <div className="flex w-0 items-center overflow-hidden transition-all duration-200 group-hover/vol:ml-1.5 group-hover/vol:w-20">
            <input
              type="range"
              min="0"
              max="1"
              step="0.01"
              value={volume || 0}
              onChange={(e) => handleVolumeChange(parseFloat(e.target.value))}
              className="h-1 w-full cursor-pointer accent-[#4cd7f6]"
            />
          </div>
        </div>

        {/* Timecode */}
        <span className="shrink-0 font-mono text-[11px] text-white/90 sm:text-xs">
          {formatTime(currentTime)} <span className="text-white/45">/</span> {formatTime(duration)}
        </span>

        <div className="flex-grow" />

        {/* Right Controls: Quality, Speed, CC, PiP, Settings, Fullscreen */}
        {/* 1. Quality Selector (ALWAYS visible so user sees current resolution & can switch HLS ABR!) */}
        <div className="relative" ref={qualityRef}>
          <button
            type="button"
            onClick={() => {
              setSpeedOpen(false);
              setQualityOpen((v) => !v);
            }}
            title={hasMultiQuality ? "Chuyển chất lượng (HLS Adaptive Bitrate)" : "Thông tin độ phân giải"}
            className={`flex h-7 items-center gap-1.5 rounded-full border px-2.5 font-mono text-[11px] font-bold transition ${
              hasMultiQuality
                ? "border-cyan-400/60 bg-cyan-500/15 text-cyan-200 hover:border-cyan-300 hover:bg-cyan-500/25"
                : "border-white/25 bg-white/10 text-white/90 hover:border-white/50 hover:bg-white/20"
            }`}
          >
            <span className={`h-1.5 w-1.5 rounded-full ${hasMultiQuality ? "bg-cyan-400" : "bg-white/70"}`} />
            <span className="whitespace-nowrap">{currentQualityLabel}</span>
            <i className="fa-solid fa-chevron-up text-[8px] opacity-75" />
          </button>

          <AnimatePresence>
            {qualityOpen && (
              <motion.div
                {...fadeDown}
                className="absolute bottom-full right-0 z-50 mb-2.5 w-48 overflow-hidden rounded-2xl border border-white/15 bg-[#121318]/95 p-1.5 text-xs shadow-2xl backdrop-blur-xl"
              >
                <div className="flex items-center justify-between border-b border-white/10 px-2.5 py-1.5">
                  <span className="font-mono text-[10px] font-bold uppercase tracking-wider text-cyan-300">
                    Chất lượng phát
                  </span>
                  <span className="rounded bg-white/10 px-1.5 py-0.5 font-mono text-[9px] text-white/75">
                    {hlsActive ? "HLS ABR" : "MP4"}
                  </span>
                </div>

                {hasMultiQuality ? (
                  <div className="mt-1 space-y-0.5">
                    {qualityLevels.map((lvl) => {
                      const active = selectedQuality === lvl.index;
                      return (
                        <button
                          key={lvl.index}
                          type="button"
                          onClick={() => {
                            handleQualityChange?.(lvl.index);
                            setQualityOpen(false);
                          }}
                          className={`flex w-full items-center justify-between rounded-xl px-2.5 py-2 text-left font-mono text-[11px] transition ${
                            active
                              ? "bg-[#a078ff]/30 font-bold text-white"
                              : "text-white/80 hover:bg-white/10 hover:text-white"
                          }`}
                        >
                          <span>
                            {lvl.index === -1 && activeHeight
                              ? `Auto (${activeHeight}p)`
                              : lvl.label}
                          </span>
                          {active && <i className="fa-solid fa-check text-[10px] text-cyan-300" />}
                        </button>
                      );
                    })}
                  </div>
                ) : (
                  <div className="px-2.5 py-2 text-[11px] leading-relaxed text-white/75">
                    <p className="font-mono font-semibold text-white">
                      Bản gốc {activeHeight ? `${activeHeight}p` : "HD"} (MP4)
                    </p>
                    <p className="mt-1 text-[10px] text-white/55">
                      Video cũ hoặc đang tạo luồng HLS nền. Vào <strong>Studio → Nén &amp; Tạo HLS ABR</strong> để bật chuyển nhiều mức nét.
                    </p>
                  </div>
                )}
              </motion.div>
            )}
          </AnimatePresence>
        </div>

        {/* 2. Speed Selector (Desktop) / Compact Settings (Mobile & Floating) */}
        {mobile && !isTablet ? (
          <div className="relative flex" ref={ref}>
            <button
              type="button"
              name="Setting"
              onClick={() => (open ? handleClose() : setOpen(true))}
              className="flex h-8 w-8 items-center justify-center rounded-full transition hover:bg-white/15"
            >
              <i className={`fa-solid fa-gear text-sm transition-transform duration-300 ${open ? "rotate-90" : ""}`} />
            </button>

            <AnimatePresence onExitComplete={resetMenu}>
              {open && (
                <div className="fixed inset-0 z-50 flex items-end">
                  <motion.div
                    className="absolute inset-0 bg-black/50"
                    initial={{ opacity: 0 }}
                    animate={{ opacity: 1 }}
                    exit={{ opacity: 0 }}
                    transition={{ duration: 0.2 }}
                    onClick={handleClose}
                  />
                  <motion.div
                    className="relative w-full rounded-t-2xl border-t border-white/15 bg-[#121318]"
                    initial={{ y: "100%" }}
                    animate={{ y: 0 }}
                    exit={{ y: "100%" }}
                    transition={{ duration: 0.25, ease: "easeOut" }}
                  >
                    <div className="mx-auto my-3 h-1 w-10 rounded bg-white/30" />
                    {menu === "main" && (
                      <>
                        <button
                          type="button"
                          onClick={() => setMenu("volume")}
                          className="flex w-full justify-between border-b border-white/10 p-4"
                        >
                          Âm lượng ({Math.round(volume * 100)}%)
                          <span>›</span>
                        </button>
                        <button
                          type="button"
                          onClick={() => setMenu("speed")}
                          className="flex w-full justify-between border-b border-white/10 p-4"
                        >
                          Tốc độ ({playbackRate}x)
                          <span>›</span>
                        </button>
                        <button type="button" onClick={togglePiP} className="w-full p-4 text-left">
                          {PiP ? "Tắt Picture-in-Picture" : "Bật Picture-in-Picture"}
                        </button>
                      </>
                    )}
                    {menu === "volume" && (
                      <>
                        <button type="button" onClick={() => setMenu("main")} className="w-full border-b border-white/10 p-4 text-left">
                          ← Quay lại
                        </button>
                        <div className="p-4">
                          <div className="mb-3 flex justify-between">
                            <span>Âm lượng</span>
                            <button type="button" onClick={toggleMute}>{renderVolumeIcon()}</button>
                          </div>
                          <input
                            type="range"
                            min="0"
                            max="1"
                            step="0.01"
                            value={volume}
                            onChange={(e) => handleVolumeChange(parseFloat(e.target.value))}
                            className="h-2 w-full accent-[#4cd7f6]"
                          />
                        </div>
                      </>
                    )}
                    {menu === "speed" && (
                      <>
                        <button type="button" onClick={() => setMenu("main")} className="w-full border-b border-white/10 p-4 text-left">
                          ← Quay lại
                        </button>
                        <div className="grid grid-cols-3 gap-2.5 p-4">
                          {rates.map((rate) => (
                            <button
                              type="button"
                              key={rate}
                              onClick={() => {
                                handleRateChange(rate);
                                handleClose();
                              }}
                              className={`rounded-xl py-2.5 font-mono text-xs font-bold ${
                                playbackRate === rate ? "bg-[#a078ff] text-white" : "bg-white/10 text-white"
                              }`}
                            >
                              {rate}x
                            </button>
                          ))}
                        </div>
                      </>
                    )}
                  </motion.div>
                </div>
              )}
            </AnimatePresence>
          </div>
        ) : useFloatingMenu || useTabletMenu ? (
          <div className="relative flex" ref={ref}>
            <button
              type="button"
              name="Setting"
              onClick={() => (open && !fs ? handleClose() : setOpen(true))}
              className="flex h-8 w-8 items-center justify-center rounded-full transition hover:bg-white/15"
            >
              <i className={`fa-solid fa-gear text-sm transition-transform duration-300 ${open ? "rotate-90" : ""}`} />
            </button>
            <AnimatePresence onExitComplete={resetMenu}>
              {open && (
                <motion.div
                  {...fadeDown}
                  className="absolute bottom-full right-0 z-50 mb-2 w-40 rounded-2xl border border-white/15 bg-[#121318]/95 p-1.5 text-xs shadow-2xl backdrop-blur-xl"
                >
                  {menu === "main" && (
                    <>
                      <button type="button" onClick={() => setMenu("volume")} className="flex w-full justify-between rounded-lg p-2 hover:bg-white/10">
                        Âm lượng ({Math.round(volume * 100)}%) <span>›</span>
                      </button>
                      <button type="button" onClick={() => setMenu("speed")} className="flex w-full justify-between rounded-lg p-2 hover:bg-white/10">
                        Tốc độ ({playbackRate}x) <span>›</span>
                      </button>
                      <button type="button" onClick={togglePiP} className="w-full rounded-lg p-2 text-left hover:bg-white/10">
                        {PiP ? "Đóng PiP" : "Mở PiP"}
                      </button>
                    </>
                  )}
                  {menu === "volume" && (
                    <div className="p-2">
                      <button type="button" onClick={() => setMenu("main")} className="mb-2 text-cyan-300">← Quay lại</button>
                      <input
                        type="range"
                        min="0"
                        max="1"
                        step="0.01"
                        value={volume}
                        onChange={(e) => handleVolumeChange(parseFloat(e.target.value))}
                        className="h-1.5 w-full accent-[#4cd7f6]"
                      />
                    </div>
                  )}
                  {menu === "speed" && (
                    <div className="p-1.5">
                      <button type="button" onClick={() => setMenu("main")} className="mb-2 px-1 text-cyan-300">← Quay lại</button>
                      <div className="grid grid-cols-3 gap-1.5">
                        {rates.map((rate) => (
                          <button
                            type="button"
                            key={rate}
                            onClick={() => {
                              handleRateChange(rate);
                              handleClose();
                            }}
                            className={`rounded-lg py-1.5 font-mono text-[11px] ${
                              playbackRate === rate ? "bg-[#a078ff] font-bold text-white" : "bg-white/10"
                            }`}
                          >
                            {rate}x
                          </button>
                        ))}
                      </div>
                    </div>
                  )}
                </motion.div>
              )}
            </AnimatePresence>
          </div>
        ) : (
          <>
            {/* Speed Popover (clean, no horizontal layout jump) */}
            <div className="relative hidden lg:block" ref={speedRef}>
              <button
                type="button"
                onClick={() => {
                  setQualityOpen(false);
                  setSpeedOpen((v) => !v);
                }}
                title="Tốc độ phát"
                className="flex h-7 items-center rounded-full border border-white/25 bg-white/10 px-2.5 font-mono text-[11px] font-bold text-white transition hover:border-white/50 hover:bg-white/20"
              >
                {playbackRate}x
              </button>
              <AnimatePresence>
                {speedOpen && (
                  <motion.div
                    {...fadeDown}
                    className="absolute bottom-full right-0 z-50 mb-2.5 w-28 overflow-hidden rounded-2xl border border-white/15 bg-[#121318]/95 p-1 text-xs shadow-2xl backdrop-blur-xl"
                  >
                    {rates.map((rate) => (
                      <button
                        key={rate}
                        type="button"
                        onClick={() => {
                          handleRateChange(rate);
                          setSpeedOpen(false);
                        }}
                        className={`flex w-full items-center justify-between rounded-xl px-2.5 py-1.5 font-mono text-[11px] transition ${
                          playbackRate === rate
                            ? "bg-[#a078ff]/30 font-bold text-white"
                            : "text-white/80 hover:bg-white/10 hover:text-white"
                        }`}
                      >
                        <span>{rate}x</span>
                        {playbackRate === rate && <i className="fa-solid fa-check text-[10px] text-cyan-300" />}
                      </button>
                    ))}
                  </motion.div>
                )}
              </AnimatePresence>
            </div>

            <Tooltip position="top" text="Picture in Picture (p)">
              <button
                type="button"
                className="flex h-8 w-8 items-center justify-center rounded-full transition hover:bg-white/15"
                onClick={togglePiP}
                name="PiP"
              >
                <svg xmlns="http://www.w3.org/2000/svg" width="19" height="19" viewBox="0 0 24 24">
                  <g fill="none" stroke="currentColor" strokeLinecap="round" strokeLinejoin="round" strokeWidth="2">
                    <path d="M11 19H5a2 2 0 0 1-2-2V7a2 2 0 0 1 2-2h14a2 2 0 0 1 2 2v4" />
                    <path d="M14 15a1 1 0 0 1 1-1h5a1 1 0 0 1 1 1v3a1 1 0 0 1-1 1h-5a1 1 0 0 1-1-1zM7 9l4 4m-4-1V9h3" />
                  </g>
                </svg>
              </button>
            </Tooltip>
          </>
        )}

        {/* CC Toggle */}
        {subtitleTracks.length > 0 && (
          <Tooltip
            position="top"
            text={ccLang ? `Phụ đề: ${subtitleTracks.find((t) => t.lang === ccLang)?.label} (c)` : "Bật phụ đề (c)"}
          >
            <button
              type="button"
              onClick={cycleCC}
              aria-pressed={!!ccLang}
              className={`relative flex h-7 items-center rounded-md border px-1.5 font-mono text-[11px] font-bold transition ${
                ccLang ? "border-white bg-white text-black" : "border-white/50 text-white hover:border-white"
              }`}
            >
              CC
              {ccLang && (
                <span className="absolute -right-1.5 -top-1.5 rounded bg-[#a078ff] px-1 text-[8px] leading-3 text-white">
                  {ccLang.toUpperCase()}
                </span>
              )}
            </button>
          </Tooltip>
        )}

        {/* Fullscreen */}
        <button
          type="button"
          onClick={toggleFullscreen}
          title={fs ? "Thu nhỏ (f)" : "Toàn màn hình (f)"}
          className="flex h-8 w-8 items-center justify-center rounded-full transition hover:bg-white/15"
        >
          <i className={`fa-solid ${fs ? "fa-compress" : "fa-expand"} text-base`} />
        </button>
      </div>
    </div>
  );
}
