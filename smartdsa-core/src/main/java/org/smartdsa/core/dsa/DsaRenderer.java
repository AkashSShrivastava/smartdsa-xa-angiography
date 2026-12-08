/*
 * SmartDSA - digital subtraction angiography for X-ray angiography (XA) DICOM
 * Copyright (c) 2026 Akash Shekhar Shrivastava. All rights reserved.
 */
package org.smartdsa.core.dsa;

import java.util.Arrays;
import org.smartdsa.core.dicom.FrameStack;

/**
 * Turns a frame into an 8-bit display image, either raw (window/level) or subtracted.
 *
 * <p>Subtraction is done in the logarithmic domain, where iodine contrast is additive and bone /
 * soft tissue cancel out: {@code diff = log(live) − log(mask)}. Runs already stored as LOG
 * (Pixel Intensity Relationship = LOG, typical for Philips DSA) are used as-is; LIN runs are
 * converted through a log lookup table first.
 *
 * <p>Not thread-safe: use one renderer per thread.
 *
 * @author Akash Shekhar Shrivastava
 * @since 0.1
 */
public final class DsaRenderer {

  private final FrameStack stack;
  private final float[] lut; // stored value -> log-domain value (same numeric range)
  private final boolean flipPolarity; // MONOCHROME1: high value = dark

  private float[] maskBase; // averaged, unshifted
  private String baseKey = "";
  private float[] mask; // shifted copy actually used
  private float maskMean;
  private String maskKey = "";

  public DsaRenderer(FrameStack stack) {
    this.stack = stack;
    int max = stack.maxValue();
    this.lut = new float[max + 1];
    boolean log = stack.info().isLogData();
    double k = max / Math.log1p(max);
    for (int v = 0; v <= max; v++) {
      lut[v] = log ? v : (float) (k * Math.log1p(v));
    }
    this.flipPolarity = stack.info().isMonochrome1();
  }

  public FrameStack stack() {
    return stack;
  }

  /** Render frame f into {@code out} (length = width*height), returns out. */
  public byte[] render(int f, DsaParams p, byte[] out) {
    int n = stack.pixels();
    if (out == null || out.length != n) {
      out = new byte[n];
    }
    if (p.subtract && stack.frames() > 1) {
      renderSubtracted(f, p, out);
    } else {
      renderRaw(f, p, out);
    }
    return out;
  }

  private void renderRaw(int f, DsaParams p, byte[] out) {
    int n = stack.pixels();
    double lo = p.windowCenter - p.windowWidth / 2.0;
    double scale = 255.0 / Math.max(1, p.windowWidth);
    boolean inv = p.invert ^ flipPolarity;
    for (int i = 0; i < n; i++) {
      int g = (int) ((stack.value(f, i) - lo) * scale);
      g = g < 0 ? 0 : (g > 255 ? 255 : g);
      out[i] = (byte) (inv ? 255 - g : g);
    }
  }

  private void renderSubtracted(int f, DsaParams p, byte[] out) {
    ensureMask(p, f);
    int n = stack.pixels();
    double gain = flipPolarity ? -p.gain : p.gain;
    double lm = p.landmark;
    double lmScale = 255.0 / Math.max(1, p.windowWidth);
    int bg = p.background;
    for (int i = 0; i < n; i++) {
      float lv = lut[stack.value(f, i)];
      double d = (lv - mask[i]) * gain;
      if (lm > 0) {
        d += lm * (mask[i] - maskMean) * lmScale * (flipPolarity ? -1 : 1);
      }
      int g = (int) (bg + d);
      g = g < 0 ? 0 : (g > 255 ? 255 : g);
      out[i] = (byte) (p.invert ? 255 - g : g);
    }
  }

  /** Build (or reuse) the averaged mask in log domain, shifted for frame {@code frame}. */
  private void ensureMask(DsaParams p, int frame) {
    int frames = stack.frames();
    int m = clamp(p.maskFrame, 0, frames - 1);
    int avg = Math.max(1, p.maskAverage);
    ShiftField field = p.fieldFor(frame);
    String bkey = m + "/" + avg;
    String key = bkey + "/" + p.shiftX + "/" + p.shiftY
        + (field == null ? "" : "/f" + frame + "@" + System.identityHashCode(field));
    if (key.equals(maskKey) && mask != null) {
      return;
    }
    int n = stack.pixels();
    if (!bkey.equals(baseKey) || maskBase == null) {
      float[] acc = new float[n];
      int first = Math.max(0, m - avg + 1);
      int count = 0;
      for (int f = first; f <= m; f++) {
        for (int i = 0; i < n; i++) {
          acc[i] += lut[stack.value(f, i)];
        }
        count++;
      }
      for (int i = 0; i < n; i++) {
        acc[i] /= count;
      }
      maskBase = acc;
      baseKey = bkey;
    }
    if (field != null) {
      mask = field.warp(maskBase, stack.width(), stack.height(), p.shiftX, p.shiftY);
    } else if (p.shiftX != 0 || p.shiftY != 0) {
      mask = shift(maskBase, p.shiftX, p.shiftY);
    } else {
      mask = maskBase;
    }
    double sum = 0;
    for (float v : mask) {
      sum += v;
    }
    maskMean = (float) (sum / n);
    maskKey = key;
  }

  /** Bilinear shift of an image by (dx, dy) pixels, edges clamped. */
  float[] shift(float[] src, double dx, double dy) {
    int w = stack.width();
    int h = stack.height();
    float[] dst = new float[src.length];
    for (int y = 0; y < h; y++) {
      double sy = y - dy;
      int y0 = clamp((int) Math.floor(sy), 0, h - 1);
      int y1 = clamp(y0 + 1, 0, h - 1);
      double fy = sy - Math.floor(sy);
      for (int x = 0; x < w; x++) {
        double sx = x - dx;
        int x0 = clamp((int) Math.floor(sx), 0, w - 1);
        int x1 = clamp(x0 + 1, 0, w - 1);
        double fx = sx - Math.floor(sx);
        double top = src[y0 * w + x0] * (1 - fx) + src[y0 * w + x1] * fx;
        double bot = src[y1 * w + x0] * (1 - fx) + src[y1 * w + x1] * fx;
        dst[y * w + x] = (float) (top * (1 - fy) + bot * fy);
      }
    }
    return dst;
  }

  /**
   * Suggest a gain so the strongest 0.5 % of differences at {@code frame} fill most of the grey
   * range. Uses the current mask settings in {@code p}.
   */
  public double autoGain(int frame, DsaParams p) {
    ensureMask(p, frame);
    int n = stack.pixels();
    int step = Math.max(1, n / 65536);
    float[] d = new float[(n + step - 1) / step];
    int k = 0;
    for (int i = 0; i < n; i += step) {
      d[k++] = Math.abs(lut[stack.value(frame, i)] - mask[i]);
    }
    Arrays.sort(d, 0, k);
    float p995 = d[Math.min(k - 1, (int) (k * 0.995))];
    double g = 110.0 / Math.max(0.5, p995);
    return Math.max(0.5, Math.min(40, g));
  }

  /** Window centre/width from DICOM tags or, if absent, the 1–99 % range of the middle frame. */
  public static double[] defaultWindow(FrameStack s) {
    double c = s.info().windowCenter();
    double w = s.info().windowWidth();
    if (!Double.isNaN(c) && !Double.isNaN(w) && w > 1) {
      return new double[] {c, w};
    }
    int f = s.frames() / 2;
    int n = s.pixels();
    int step = Math.max(1, n / 65536);
    int[] v = new int[(n + step - 1) / step];
    int k = 0;
    for (int i = 0; i < n; i += step) {
      v[k++] = s.value(f, i);
    }
    Arrays.sort(v, 0, k);
    int lo = v[(int) (k * 0.01)];
    int hi = v[Math.min(k - 1, (int) (k * 0.99))];
    if (hi <= lo) {
      return new double[] {s.maxValue() / 2.0, s.maxValue() + 1};
    }
    return new double[] {(lo + hi) / 2.0, hi - lo};
  }

  private static int clamp(int v, int lo, int hi) {
    return v < lo ? lo : (v > hi ? hi : v);
  }
}
