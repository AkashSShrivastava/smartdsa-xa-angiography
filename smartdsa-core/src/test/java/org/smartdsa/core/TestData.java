/*
 * SmartDSA - digital subtraction angiography for X-ray angiography (XA) DICOM
 * Copyright (c) 2026 Akash Shekhar Shrivastava. All rights reserved.
 */
package org.smartdsa.core;

import java.nio.file.Path;
import java.util.Random;
import org.smartdsa.core.dicom.FrameStack;
import org.smartdsa.core.dicom.SeriesInfo;

/**
 * Synthetic XA runs for tests (no patient data).
 *
 * @author Akash Shekhar Shrivastava
 * @since 0.1
 */
public final class TestData {

  private TestData() {}

  public static SeriesInfo info(String desc, int frames, double frameTimeMs, String imageType, String pixRel) {
    return new SeriesInfo(
        Path.of("synthetic.dcm"), "1", "1", "1", "", "", "", "XA", "Test", desc, "",
        imageType.split("\\\\"), pixRel, "MONOCHROME2", 1, 1, "", 128, 128, frames, 8, 8, false,
        frameTimeMs, Double.NaN, Double.NaN, false, null, 1000, (long) frames * 128 * 128, false, false);
  }

  /**
   * Noisy background with a "vessel" (dark horizontal band) appearing from {@code arrival} on.
   */
  public static FrameStack dsaRun(int frames, int arrival, long seed) {
    SeriesInfo info = info("", frames, 166.6, "ORIGINAL\\PRIMARY", "LOG");
    Random r = new Random(seed);
    byte[][] d = new byte[frames][128 * 128];
    for (int f = 0; f < frames; f++) {
      for (int y = 0; y < 128; y++) {
        for (int x = 0; x < 128; x++) {
          double v = 150 + 30 * Math.sin(x / 9.0) + r.nextGaussian() * 2;
          if (f >= arrival && y >= 50 && y < 70) {
            v -= 40; // contrast darkens the vessel
          }
          d[f][y * 128 + x] = (byte) Math.max(0, Math.min(255, (int) v));
        }
      }
    }
    return FrameStack.of8(info, d);
  }
}
