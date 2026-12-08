/*
 * SmartDSA - digital subtraction angiography for X-ray angiography (XA) DICOM
 * Copyright (c) 2026 Akash Shekhar Shrivastava. All rights reserved.
 */
package org.smartdsa.core.dsa;

import org.smartdsa.core.dicom.FrameStack;

/**
 * How the default mask frame is chosen when a run is opened.
 *
 * @author Akash Shekhar Shrivastava
 * @since 0.1
 */
public enum MaskStrategy {
  /** First frame of the run — the clinical team's usual practice. */
  FIRST_FRAME("First frame"),
  /** Last frame before contrast arrives (minimises time between mask and live → less motion). */
  SMART("Just before contrast");

  private final String label;

  MaskStrategy(String label) {
    this.label = label;
  }

  public String label() {
    return label;
  }

  /** Mask frame for this strategy, given the auto-detection result (may be null). */
  public int maskFrame(FrameStack s, MaskSelector.MaskResult r) {
    if (this == SMART && r != null && r.contrastDetected()) {
      return r.maskFrame();
    }
    return 0;
  }
}
