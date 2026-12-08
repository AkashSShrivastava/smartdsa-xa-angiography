/*
 * SmartDSA - digital subtraction angiography for X-ray angiography (XA) DICOM
 * Copyright (c) 2026 Akash Shekhar Shrivastava. All rights reserved.
 */
package org.smartdsa.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import org.smartdsa.core.classify.RunClassifier;
import org.smartdsa.core.classify.RunType;
import org.smartdsa.core.dicom.FrameStack;
import org.smartdsa.core.dsa.DsaParams;
import org.smartdsa.core.dsa.DsaRenderer;
import org.smartdsa.core.dsa.MaskSelector;

/**
 * Unit tests for the core algorithms, run on synthetic data.
 *
 * @author Akash Shekhar Shrivastava
 * @since 0.1
 */
class CoreTest {

  @Test
  void classifiesByDescription() {
    assertEquals(RunType.DSA,
        RunClassifier.classify(TestData.info("Cerebral 6 fps Normal", 24, 166.6, "ORIGINAL", "LOG")).type());
    assertEquals(RunType.FLUORO,
        RunClassifier.classify(TestData.info("Fluoroscopy - stored", 200, 66.6, "DERIVED", "LIN")).type());
    assertEquals(RunType.SINGLE,
        RunClassifier.classify(TestData.info("Fluoroscopy - stored", 1, 66.6, "ORIGINAL", "LOG")).type());
  }

  @Test
  void classifiesBySignatureWhenNoDescription() {
    assertEquals(RunType.DSA,
        RunClassifier.classify(TestData.info("", 24, 166.6, "ORIGINAL", "LOG")).type());
    assertEquals(RunType.FLUORO,
        RunClassifier.classify(TestData.info("", 300, 66.6, "DERIVED", "LIN")).type());
  }

  @Test
  void findsMaskJustBeforeContrast() {
    for (int arrival : new int[] {3, 5, 8}) {
      FrameStack s = TestData.dsaRun(20, arrival, arrival);
      MaskSelector.MaskResult r = MaskSelector.select(s);
      assertTrue(r.contrastDetected());
      assertEquals(arrival - 1, r.maskFrame(), "arrival=" + arrival);
    }
  }

  @Test
  void motionEstimatorRecoversKnownShift() {
    // textured 128x128 image; frame 1 = frame 0 moved by (+3, -2) pixels
    java.util.Random r = new java.util.Random(7);
    byte[] a = new byte[128 * 128];
    byte[] b = new byte[128 * 128];
    // non-periodic "anatomy": 60 random soft blobs
    double[][] tex = new double[160][160];
    for (int k = 0; k < 60; k++) {
      double cx = r.nextDouble() * 160;
      double cy = r.nextDouble() * 160;
      double rad = 4 + r.nextDouble() * 14;
      double amp = (r.nextDouble() - 0.5) * 120;
      for (int y = 0; y < 160; y++) {
        for (int x = 0; x < 160; x++) {
          double d2 = ((x - cx) * (x - cx) + (y - cy) * (y - cy)) / (rad * rad);
          tex[y][x] += amp * Math.exp(-d2);
        }
      }
    }
    for (int y = 0; y < 160; y++) {
      for (int x = 0; x < 160; x++) {
        tex[y][x] = Math.max(5, Math.min(250, 128 + tex[y][x]));
      }
    }
    for (int y = 0; y < 128; y++) {
      for (int x = 0; x < 128; x++) {
        a[y * 128 + x] = (byte) (int) (tex[y + 16][x + 16] + r.nextGaussian());
        b[y * 128 + x] = (byte) (int) (tex[y + 16 + 2][x + 16 - 3] + r.nextGaussian());
      }
    }
    FrameStack s = FrameStack.of8(TestData.info("", 2, 166, "ORIGINAL", "LOG"), new byte[][] {a, b});
    org.smartdsa.core.dsa.ShiftField[] sh = org.smartdsa.core.dsa.MotionEstimator.estimateAll(s, 0, 1, null);
    assertEquals(3.0, sh[1].meanDx(), 0.4);
    assertEquals(-2.0, sh[1].meanDy(), 0.4);
    assertTrue(sh[0].isZero()); // mask frame itself is never shifted
  }

  @Test
  void subtractionRemovesBackgroundAndShowsVessel() {
    FrameStack s = TestData.dsaRun(10, 4, 1);
    DsaRenderer r = new DsaRenderer(s);
    DsaParams p = new DsaParams();
    p.subtract = true;
    p.maskFrame = 3;
    p.gain = 2;
    byte[] out = r.render(8, p, null);
    int bg = out[10 * 128 + 64] & 0xFF; // outside vessel
    int vessel = out[60 * 128 + 64] & 0xFF; // inside vessel
    assertTrue(Math.abs(bg - 128) < 15, "background ~128 but was " + bg);
    assertTrue(vessel < 70, "vessel should be dark but was " + vessel);
  }
}
