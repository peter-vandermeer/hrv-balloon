package com.hrvballoon

/**
 * Wait before asking for the next frame. The scenes are redrawn in software, so every vsync of a 120 Hz screen is wasted
 * heat: the first vsync after this wait is 33.3 ms on 60, 90 and 120 Hz screens alike, 30 frames a second.
 */
const val FRAME_DELAY_MS = 26L
