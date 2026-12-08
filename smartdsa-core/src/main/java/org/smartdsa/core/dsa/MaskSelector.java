/*
 * SmartDSA - digital subtraction angiography for X-ray angiography (XA) DICOM
 * Copyright (c) 2026 Akash Shekhar Shrivastava. All rights reserved.
 */
package org.smartdsa.core.dsa;

import java.util.Arrays;
import org.smartdsa.core.dicom.FrameStack;

/**
 * Finds the mask frame: the last frame before contrast arrives.
 *
 * <p>Iodine only ever <em>darkens</em> a MONOCHROME2 X-ray image, while patient or catheter motion
 * moves edges and produces paired dark and bright changes. We therefore measure a one-sided,
 * magnitude-weighted darkening score on 4×-downsampled frames, after removing the median change
 * (cancels exposure-control brightness shifts):
 *
 * <pre>
 *   score(a→b) = Σ max(0, d − T) − Σ max(0, −d − T),   d = a − b − median(a − b),  T = 4σ
 * </pre>
 *
 * <ol>
 *   <li><b>Inflow curve</b> (frame f−1 → f): contrast filling the arteries gives a sharp positive
 *       burst over ~2 frames. Arrival = start of the strongest 2-frame burst, walked back while
 *       the previous step is still ≥ 25 % of the burst.
 *   <li><b>Fallback</b> for faint runs (no clear burst): cumulative curve against frame 0, arrival
 *       = first frame above 15 % of its peak.
 * </ol>
 *
 * The last frame is ignored (some vendors store an extra reference frame at the end).
 *
 * @author Akash Shekhar Shrivastava
 * @since 0.1
 */
public final class MaskSelector {

  private static final int DOWNSAMPLE = 4;
  /** Minimum 2-frame burst (per-pixel mean, ×1000) considered a real bolus. */
  private static final double MIN_BURST = 10e-3;

  private MaskSelector() {}

  public static MaskResult select(FrameStack stack) {
    int n = stack.frames();
    if (n < 3) {
      return new MaskResult(0, Math.min(1, n - 1), Math.min(1, n - 1), new double[n], false, "Too few frames");
    }
    int w = stack.width() / DOWNSAMPLE;
    int h = stack.height() / DOWNSAMPLE;
    float[][] small = new float[n][];
    for (int f = 0; f < n; f++) {
      small[f] = downsample(stack, f, w, h);
    }
    boolean mono1 = stack.info().isMonochrome1();
    double thr = Math.max(2.0, 4.0 * noiseSigma(small[0], small[1]));

    int last = n - 2; // ignore final frame
    double[] inflow = new double[n];
    double[] cumulative = new double[n];
    for (int f = 1; f <= last; f++) {
      inflow[f] = darkening(small[f - 1], small[f], thr, mono1);
      cumulative[f] = Math.max(0, darkening(small[0], small[f], thr, mono1));
    }

    // 1) strongest 2-frame inflow burst
    int burst = -1;
    double best = 0;
    for (int f = 1; f <= last; f++) {
      double s = inflow[f] + (f + 1 <= last ? Math.max(0, inflow[f + 1]) : 0);
      if (s > best) {
        best = s;
        burst = f;
      }
    }
    int peak = argMax(cumulative);
    if (burst > 0 && best >= MIN_BURST) {
      int arrival = burst;
      double ref = Math.max(inflow[burst], inflow[Math.min(burst + 1, last)]);
      if (inflow[arrival] < 0.25 * ref && arrival < last) {
        arrival++; // window started one frame early
      }
      while (arrival > 1 && inflow[arrival - 1] >= 0.25 * ref) {
        arrival--;
      }
      return new MaskResult(arrival - 1, arrival, Math.max(peak, arrival), cumulative, true, "Inflow burst");
    }

    // 2) faint run: cumulative curve
    double pk = cumulative[peak];
    if (pk > 1e-3) {
      double level = 0.15 * pk;
      int arrival = 1;
      for (int f = 1; f <= peak; f++) {
        if (cumulative[f] >= level) {
          arrival = f;
          break;
        }
      }
      return new MaskResult(Math.max(0, arrival - 1), arrival, peak, cumulative, true, "Cumulative curve");
    }
    return new MaskResult(1, 1, 1, cumulative, false, "No contrast detected");
  }

  /** One-sided, magnitude-weighted darkening from a to b (per pixel mean). */
  static double darkening(float[] a, float[] b, double thr, boolean mono1) {
    int len = a.length;
    float[] d = new float[len];
    for (int i = 0; i < len; i++) {
      d[i] = mono1 ? b[i] - a[i] : a[i] - b[i];
    }
    float med = median(d);
    double dk = 0;
    double br = 0;
    for (float v : d) {
      double x = v - med;
      if (x > thr) {
        dk += x - thr;
      } else if (x < -thr) {
        br += -x - thr;
      }
    }
    return (dk - br) / len;
  }

  static float[] downsample(FrameStack s, int f, int w, int h) {
    float[] out = new float[w * h];
    int W = s.width();
    int k = DOWNSAMPLE;
    float inv = 1f / (k * k);
    for (int y = 0; y < h; y++) {
      for (int x = 0; x < w; x++) {
        float sum = 0;
        for (int dy = 0; dy < k; dy++) {
          int row = (y * k + dy) * W + x * k;
          for (int dx = 0; dx < k; dx++) {
            sum += s.value(f, row + dx);
          }
        }
        out[y * w + x] = sum * inv;
      }
    }
    return out;
  }

  static double noiseSigma(float[] a, float[] b) {
    float[] d = new float[a.length];
    for (int i = 0; i < d.length; i++) {
      d[i] = a[i] - b[i];
    }
    float med = median(d);
    for (int i = 0; i < d.length; i++) {
      d[i] = Math.abs(d[i] - med);
    }
    return 1.4826 * median(d);
  }

  static float median(float[] v) {
    float[] c = v.clone();
    Arrays.sort(c);
    return c[c.length / 2];
  }

  private static int argMax(double[] v) {
    int best = 0;
    for (int i = 1; i < v.length; i++) {
      if (v[i] > v[best]) {
        best = i;
      }
    }
    return best;
  }

  /**
   * @param maskFrame chosen mask (0-based)
   * @param arrivalFrame first frame with contrast
   * @param peakFrame frame with most contrast (used for auto contrast)
   * @param curve per-frame contrast amount vs frame 0 (for display)
   * @param contrastDetected false if no bolus was found (mask falls back to frame 1)
   * @param method which rule decided (shown to the user)
   */
  public record MaskResult(
      int maskFrame, int arrivalFrame, int peakFrame, double[] curve, boolean contrastDetected, String method) {}
}
