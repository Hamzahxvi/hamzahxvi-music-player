import type { Transition } from "motion/react";

/**
 * Spring and easing presets derived from damped-oscillator response/damping ratios.
 * Animates only GPU-composited properties (transform, opacity) at 60 FPS.
 */
export const MOTION_SNAP: Transition = {
  duration: 0.14,
  ease: [0.22, 1, 0.36, 1],
};

export const MOTION_SMOOTH: Transition = {
  type: "spring",
  stiffness: 270,
  damping: 28,
  mass: 1,
};

export const MOTION_PRESS: Transition = {
  type: "spring",
  stiffness: 340,
  damping: 24,
  mass: 0.85,
};

export const MOTION_BOUNCY: Transition = {
  type: "spring",
  stiffness: 250,
  damping: 22,
  mass: 1,
};

export const MOTION_APPEAR: Transition = {
  type: "spring",
  stiffness: 260,
  damping: 24,
  mass: 1,
};

export const MOTION_LEAVE: Transition = {
  duration: 0.2,
  ease: [0.32, 0, 0.67, 0],
};

export const FRAME_INTERVAL_60FPS_MS = 1000 / 60;
