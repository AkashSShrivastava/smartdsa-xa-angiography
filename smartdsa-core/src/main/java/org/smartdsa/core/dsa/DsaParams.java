/*
 * SmartDSA - digital subtraction angiography for X-ray angiography (XA) DICOM
 * Copyright (c) 2026 Akash Shekhar Shrivastava. All rights reserved.
 */
package org.smartdsa.core.dsa;

/**
 * User-adjustable display/subtraction settings for one run. Mutable; owned by the UI thread.
 *
 * @author Akash Shekhar Shrivastava
 * @since 0.1
 */
public final class DsaParams {

  /** Subtraction on/off. When off the raw frames are shown with window/level. */
  public boolean subtract;

  /** Mask frame, 0-based. */
  public int maskFrame;

  /** Number of frames averaged into the mask (1 = single frame). Reduces noise. */
  public int maskAverage = 1;

  /** Mask shift in pixels (patient-motion correction). */
  public double shiftX;

  public double shiftY;

  /** Use the automatically estimated per-frame shift (added to the manual shift). */
  public boolean autoMotion;

  /**
   * Per-frame automatic displacement fields, computed for the current mask (frame and averaging);
   * null until computed. Treated as immutable once set.
   */
  public ShiftField[] autoShift;

  /** Contrast gain applied to the difference image. */
  public double gain = 4.0;

  /** Grey level of "no change" (background) in subtracted image, 0..255. */
  public int background = 128;

  /** 0..1: how much anatomy (mask image) is blended back in as a landmark. */
  public double landmark;

  /** Show vessels bright on dark instead of dark on light. */
  public boolean invert;

  /** Window centre / width for raw (unsubtracted) display, in stored-value units. */
  public double windowCenter = 128;

  public double windowWidth = 256;

  /** Automatic displacement field for frame f, or null if auto motion is off / not computed. */
  public ShiftField fieldFor(int f) {
    if (autoMotion && autoShift != null && f >= 0 && f < autoShift.length && autoShift[f] != null
        && !autoShift[f].isZero()) {
      return autoShift[f];
    }
    return null;
  }

  public DsaParams copy() {
    DsaParams p = new DsaParams();
    p.subtract = subtract;
    p.maskFrame = maskFrame;
    p.maskAverage = maskAverage;
    p.shiftX = shiftX;
    p.shiftY = shiftY;
    p.autoMotion = autoMotion;
    p.autoShift = autoShift;
    p.gain = gain;
    p.background = background;
    p.landmark = landmark;
    p.invert = invert;
    p.windowCenter = windowCenter;
    p.windowWidth = windowWidth;
    return p;
  }
}
