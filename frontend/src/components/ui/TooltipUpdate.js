import React, { useState } from "react";
import { AnimatePresence, motion } from "motion/react";
import { fadeDown } from "../../utils/motion";

const Tooltip = ({ children, text, position = "top", StyleOverride, StyleCustom }) => {
  const [show, setShow] = useState(false);

  const positionClasses = {
    top: {
      tooltip: "bottom-full left-1/2 -translate-x-1/2 mb-3",
      arrow: "top-full left-1/2 -translate-x-1/2 -mt-1",
    },
    bottom: {
      tooltip: "top-full left-1/2 -translate-x-1/2 mt-3",
      arrow: "bottom-full left-1/2 -translate-x-1/2 -mb-1",
    },
    left: {
      tooltip: "right-full top-1/2 -translate-y-1/2 mr-3",
      arrow: "left-full top-1/2 -translate-y-1/2 -ml-1",
    },
    right: {
      tooltip: "left-full top-1/2 -translate-y-1/2 ml-3",
      arrow: "right-full top-1/2 -translate-y-1/2 -mr-1",
    },
  };

  return (
    <div
      className="relative"
      onMouseEnter={() => setShow(true)}
      onMouseLeave={() => setShow(false)}
    >
      {children}
      <AnimatePresence>
      {show && (
        <div
          className={`absolute z-50 ${text.toLowerCase().trim() === "picture in picture"? "w-33" : text.toLowerCase().trim() === "exit fullscreen" ? "w-28" : "w-auto"} ${positionClasses[position].tooltip}`}
          style={StyleOverride}
        >
          <motion.div
            {...fadeDown}
            exit={{ opacity: 0, transition: { duration: 0.15 } }}
            className="relative px-2 py-1 text-sm text-white bg-gray-800 rounded shadow"
          >
            <p className="text-center w-full">{text}</p>
            <div
              className={`absolute w-2 h-2 bg-gray-800 rotate-45 ${positionClasses[position].arrow}`}
              style={StyleCustom}
            />
          </motion.div>
        </div>
      )}
      </AnimatePresence>
    </div>
  );
};

export default Tooltip;
