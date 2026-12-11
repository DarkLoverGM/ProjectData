import React from "react"
import { motion } from "motion/react"

export default function Marquee({ text = [] }) {
  if (!text || !text.length) return null

  // Ensure enough copies so marquee spans wide screens before duplicating track
  const singleSet = text.length < 4 ? [...text, ...text] : text

  return (
    <div className="select-none overflow-hidden border-b border-fg/10 bg-surface-2 py-2 text-sm">
      <motion.div
        className="flex w-max will-change-transform"
        animate={{ x: ["0%", "-50%"] }}
        transition={{ duration: 35, ease: "linear", repeat: Infinity }}
      >
        {/* Track 1 */}
        <div className="flex shrink-0 items-center">
          {singleSet.map((item, idx) => (
            <div key={`t1-${idx}`} className="flex items-center shrink-0 pr-12">
              <span className="mr-2 animate-pulse"><i className="fa-solid fa-bullhorn -rotate-45 text-red-400"></i></span>
              <span className="text-fg-2">{item}</span>
              <span className="ml-8 text-fg-4">•</span>
            </div>
          ))}
        </div>
        {/* Track 2 (Identical copy for seamless 50% loop) */}
        <div className="flex shrink-0 items-center" aria-hidden="true">
          {singleSet.map((item, idx) => (
            <div key={`t2-${idx}`} className="flex items-center shrink-0 pr-12">
              <span className="mr-2 animate-pulse"><i className="fa-solid fa-bullhorn -rotate-45 text-red-400"></i></span>
              <span className="text-fg-2">{item}</span>
              <span className="ml-8 text-fg-4">•</span>
            </div>
          ))}
        </div>
      </motion.div>
    </div>
  )
}
