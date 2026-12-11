// Shared Motion presets for <motion.*> components

export const springSnappy = {
  type: "spring",
  stiffness: 420,
  damping: 32,
  mass: 0.8,
};

export const springGentle = {
  type: "spring",
  stiffness: 260,
  damping: 26,
};

// Dropdown, modal, tooltip
export const fadeDown = {
  initial: { opacity: 0, y: -10, scale: 0.98 },
  animate: { opacity: 1, y: 0, scale: 1 },
  exit: { opacity: 0, y: -14, scale: 0.98 },
  transition: { duration: 0.22, ease: [0.22, 1, 0.36, 1] },
};

// Slide up
export const fadeUp = {
  initial: { opacity: 0, y: 12 },
  animate: { opacity: 1, y: 0 },
  exit: { opacity: 0, y: 16 },
  transition: { duration: 0.26, ease: [0.22, 1, 0.36, 1] },
};

// Page wrapper (opacity only so fixed children like Modal/Shorts keep correct viewport coordinates)
export const pageIn = {
  initial: { opacity: 0 },
  animate: { opacity: 1 },
  transition: { duration: 0.24, ease: "easeOut" },
};

// Tab / filter content swap
export const swap = {
  initial: { opacity: 0, y: 8 },
  animate: { opacity: 1, y: 0 },
  exit: { opacity: 0, y: -8 },
  transition: { duration: 0.2, ease: "easeOut" },
};

// Staggered grid/list item — animates upward smoothly when entering viewport
export const listItem = (i = 0) => ({
  initial: { opacity: 0, y: 32, scale: 0.985 },
  whileInView: { opacity: 1, y: 0, scale: 1 },
  viewport: { once: true, amount: "some" },
  transition: {
    duration: 0.45,
    ease: [0.22, 1, 0.36, 1],
    delay: (i % 4) * 0.055,
  },
});

// Video card viewport scroll-reveal (moveY upward into place)
export const cardInView = (i = 0) => ({
  initial: { opacity: 0, y: 36 },
  whileInView: { opacity: 1, y: 0 },
  viewport: { once: true, amount: 0.15 },
  transition: {
    duration: 0.48,
    ease: [0.22, 1, 0.36, 1],
    delay: (i % 4) * 0.06,
  },
});

// Card micro-interaction
export const cardHover = {
  whileHover: { y: -4, transition: { duration: 0.2, ease: "easeOut" } },
  whileTap: { scale: 0.985 },
};

// Drawer slide-in
export const drawerSlide = {
  initial: { x: "-100%" },
  animate: { x: 0 },
  exit: { x: "-100%" },
  transition: { type: "spring", stiffness: 360, damping: 36 },
};
