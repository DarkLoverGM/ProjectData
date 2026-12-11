import { useState, useRef, useEffect } from "react";
import { AnimatePresence, motion } from "motion/react";
import { fadeDown } from "../../utils/motion";

export default function Dropdown({ options = [], placeholder = "Chọn...", onSelect }) {
  const [open, setOpen] = useState(false);
  const [selected, setSelected] = useState(null);
  const ref = useRef(null);

  const handleSelect = (option) => {
    setSelected(option);
    setOpen(false);
    if (onSelect) onSelect(option.value);
  };

  useEffect(() => {
    const handleClickOutside = (e) => {
      if (ref.current && !ref.current.contains(e.target)) setOpen(false);
    };
    if (open) document.addEventListener("mousedown", handleClickOutside);
    return () => document.removeEventListener("mousedown", handleClickOutside);
  }, [open]);

  return (
    <div ref={ref} className="relative inline-block text-left w-full">
      <button
        type="button"
        onClick={() => setOpen(!open)}
        className="flex w-full items-center justify-between rounded-lg border border-fg/10 bg-fg/[0.06] p-3 text-left text-fg transition hover:bg-fg/[0.09]"
      >
        <span className={selected ? "text-fg" : "text-fg-3"}>
          {selected ? selected.label : placeholder}
        </span>
        <span className="ml-2 text-fg-3"><i className="fa-solid fa-chevron-down"></i></span>
      </button>
      <AnimatePresence>
      {open && (
        <motion.div
          {...fadeDown}
          transition={{ duration: 0.2, ease: "easeOut" }}
          className="absolute z-20 mt-1 w-full overflow-hidden rounded-lg border border-fg/10 bg-surface-3 p-1 shadow-2xl shadow-black/50"
        >
          {options.map((option) => (
            <div
              key={option.value}
              onClick={() => handleSelect(option)}
              className="cursor-pointer rounded-md px-3 py-2 text-sm text-fg-2 transition hover:bg-red-500 hover:text-white"
            >
              {option.label}
            </div>
          ))}
        </motion.div>
      )}
      </AnimatePresence>
    </div>
  );
}
