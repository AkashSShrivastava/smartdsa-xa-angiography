/*
 * SmartDSA - digital subtraction angiography for X-ray angiography (XA) DICOM
 * Copyright (c) 2026 Akash Shekhar Shrivastava. All rights reserved.
 */
package org.smartdsa.core.dsa;

import java.util.Arrays;
import org.smartdsa.core.dicom.FrameStack;

/**
 * Automatic motion correction between the mask and each live frame.
 *
 * <p><b>Stage 1 – global shift.</b> Coarse-to-fine search on an image pyramid (¼, ½, full
 * resolution) for the translation minimising the cost below over the central 76 % of the image,
 * with parabolic sub-pixel refinement. Handles whole-body movement.
 *
 * <p><b>Stage 2 – local (block-wise) shift.</b> The image is divided into blocks (32 px for a 512
 * image). For each textured block the shift is searched ±4 px around the global shift. A block
 * keeps its own shift only if that lowers the cost clearly (≥ 4 %); textureless or unreliable
 * blocks take the global value. The field is cleaned with a 3×3 median filter and interpolated
 * bilinearly when warping the mask ({@link ShiftField}). Handles local motion such as breathing,
 * swallowing or bowel movement, which a global shift cannot fix.
 *
 * <p><b>Cost.</b> Mean |live − shiftedMask − meanOffset| (L1). Contrast-filled vessels add an
 * almost constant penalty at every shift so they hardly bias the result; removing the mean offset
 * cancels exposure-control brightness changes.
 *
 * @author Akash Shekhar Shrivastava
 * @since 0.1
 */
public final class MotionEstimator {

  /** Maximum global shift searched, full-resolution pixels. */
  public static final int MAX_SHIFT = 24;
  /** Local search radius around the global shift, pixels. */
  public static final int LOCAL_RADIUS = 4;
  /** Minimum relative cost improvement for a block to keep its own shift. */
  private static final double MIN_GAIN = 0.04;

  private MotionEstimator() {}

  /** Called after each frame; return false to cancel. */
  public interface Progress {
    boolean update(int done, int total);
  }

  /**
   * Displacement fields for every frame relative to the (averaged) mask. Frames inside the mask
   * window get {@link ShiftField#ZERO}. Returns null if cancelled.
   */
  public static ShiftField[] estimateAll(FrameStack s, int maskFrame, int maskAverage, Progress progress) {
    int n = s.frames();
    int w = s.width();
    int h = s.height();
    float[] mask = averagedMask(s, maskFrame, maskAverage);
    Level[] maskPyr = pyramid(mask, w, h);
    Blocks blocks = new Blocks(mask, w, h);
    ShiftField[] out = new ShiftField[n];
    int first = Math.max(0, maskFrame - Math.max(1, maskAverage) + 1);
    float[] buf = null;
    for (int f = 0; f < n; f++) {
      if (f >= first && f <= maskFrame) {
        out[f] = ShiftField.ZERO;
      } else {
        buf = s.toFloat(f, buf);
        double[] g = globalShift(maskPyr, pyramid(buf, w, h));
        out[f] = localField(blocks, mask, buf, g);
      }
      if (progress != null && !progress.update(f + 1, n)) {
        return null;
      }
    }
    return out;
  }

  static float[] averagedMask(FrameStack s, int maskFrame, int avg) {
    int first = Math.max(0, maskFrame - Math.max(1, avg) + 1);
    float[] acc = new float[s.pixels()];
    float[] buf = null;
    int count = 0;
    for (int f = first; f <= maskFrame; f++) {
      buf = s.toFloat(f, buf);
      for (int i = 0; i < acc.length; i++) {
        acc[i] += buf[i];
      }
      count++;
    }
    for (int i = 0; i < acc.length; i++) {
      acc[i] /= count;
    }
    return acc;
  }

  // ------------------------------------------------------------------ stage 1: global

  static double[] globalShift(Level[] m, Level[] l) {
    int[] best = search(m[2], l[2], 0, 0, MAX_SHIFT / 4);
    best = search(m[1], l[1], best[0] * 2, best[1] * 2, 2);
    best = search(m[0], l[0], best[0] * 2, best[1] * 2, 1);
    int bx = best[0];
    int by = best[1];
    double c0 = cost(m[0], l[0], bx, by);
    double dx = bx + parabola(cost(m[0], l[0], bx - 1, by), c0, cost(m[0], l[0], bx + 1, by));
    double dy = by + parabola(cost(m[0], l[0], bx, by - 1), c0, cost(m[0], l[0], bx, by + 1));
    if (Math.abs(dx) < 0.25 && Math.abs(dy) < 0.25) {
      return new double[] {0, 0};
    }
    return new double[] {dx, dy};
  }

  private static int[] search(Level m, Level l, int cx, int cy, int r) {
    double best = Double.MAX_VALUE;
    int bx = cx;
    int by = cy;
    for (int dy = cy - r; dy <= cy + r; dy++) {
      for (int dx = cx - r; dx <= cx + r; dx++) {
        double c = cost(m, l, dx, dy) * (1 + 1e-4 * (Math.abs(dx) + Math.abs(dy)));
        if (c < best) {
          best = c;
          bx = dx;
          by = dy;
        }
      }
    }
    return new int[] {bx, by};
  }

  static double cost(Level m, Level l, int dx, int dy) {
    int x0 = (int) (m.w * 0.12);
    int y0 = (int) (m.h * 0.12);
    int step = Math.max(1, Math.min(m.w, m.h) / 128);
    return regionCost(m.px, l.px, m.w, m.h, x0, y0, m.w - x0, m.h - y0, step, dx, dy);
  }

  /** Mean |live(x,y) − mask(x−dx, y−dy) − meanOffset| over the rectangle [x0,x1)×[y0,y1). */
  static double regionCost(float[] mask, float[] live, int w, int h,
      int x0, int y0, int x1, int y1, int step, int dx, int dy) {
    int cnt = 0;
    double sum = 0;
    for (int y = y0; y < y1; y += step) {
      int row = clamp(y - dy, 0, h - 1) * w;
      for (int x = x0; x < x1; x += step) {
        sum += live[y * w + x] - mask[row + clamp(x - dx, 0, w - 1)];
        cnt++;
      }
    }
    if (cnt == 0) {
      return 0;
    }
    double mean = sum / cnt;
    double abs = 0;
    for (int y = y0; y < y1; y += step) {
      int row = clamp(y - dy, 0, h - 1) * w;
      for (int x = x0; x < x1; x += step) {
        abs += Math.abs(live[y * w + x] - mask[row + clamp(x - dx, 0, w - 1)] - mean);
      }
    }
    return abs / cnt;
  }

  private static double parabola(double cm, double c0, double cp) {
    double den = cm - 2 * c0 + cp;
    if (den <= 1e-12) {
      return 0;
    }
    return Math.max(-0.5, Math.min(0.5, 0.5 * (cm - cp) / den));
  }

  // ------------------------------------------------------------------ stage 2: local

  /** Block layout and which blocks have enough texture to be matched reliably. */
  static final class Blocks {
    final int w;
    final int h;
    final int bw;
    final int bh;
    final int gw;
    final int gh;
    final boolean[] textured;

    Blocks(float[] mask, int w, int h) {
      this.w = w;
      this.h = h;
      int size = Math.max(16, Math.min(w, h) / 16);
      bw = size;
      bh = size;
      gw = Math.max(1, w / bw);
      gh = Math.max(1, h / bh);
      textured = new boolean[gw * gh];
      double[] energy = new double[gw * gh];
      for (int by = 0; by < gh; by++) {
        for (int bx = 0; bx < gw; bx++) {
          double e = 0;
          int c = 0;
          for (int y = by * bh; y < Math.min(h - 1, (by + 1) * bh); y++) {
            for (int x = bx * bw; x < Math.min(w - 1, (bx + 1) * bw); x++) {
              int i = y * w + x;
              e += Math.abs(mask[i + 1] - mask[i]) + Math.abs(mask[i + w] - mask[i]);
              c++;
            }
          }
          energy[by * gw + bx] = c == 0 ? 0 : e / c;
        }
      }
      double[] sorted = energy.clone();
      Arrays.sort(sorted);
      // textured = above the 35th percentile of gradient energy and not flat (collimator / air)
      double thr = Math.max(0.6, sorted[(int) (sorted.length * 0.35)]);
      for (int i = 0; i < energy.length; i++) {
        textured[i] = energy[i] >= thr;
      }
    }
  }

  static ShiftField localField(Blocks b, float[] mask, float[] live, double[] g) {
    int n = b.gw * b.gh;
    float[] fx = new float[n];
    float[] fy = new float[n];
    int gx = (int) Math.round(g[0]);
    int gy = (int) Math.round(g[1]);
    int margin = b.bw / 4; // overlap so neighbouring blocks agree
    int r = LOCAL_RADIUS;
    boolean any = false;
    for (int by = 0; by < b.gh; by++) {
      for (int bx = 0; bx < b.gw; bx++) {
        int k = by * b.gw + bx;
        fx[k] = (float) g[0];
        fy[k] = (float) g[1];
        if (!b.textured[k]) {
          continue;
        }
        int x0 = Math.max(0, bx * b.bw - margin);
        int y0 = Math.max(0, by * b.bh - margin);
        int x1 = Math.min(b.w, (bx + 1) * b.bw + margin);
        int y1 = Math.min(b.h, (by + 1) * b.bh + margin);
        double cGlobal = regionCost(mask, live, b.w, b.h, x0, y0, x1, y1, 2, gx, gy);
        double best = Double.MAX_VALUE;
        int bdx = gx;
        int bdy = gy;
        for (int dy = gy - r; dy <= gy + r; dy++) {
          for (int dx = gx - r; dx <= gx + r; dx++) {
            double c = regionCost(mask, live, b.w, b.h, x0, y0, x1, y1, 2, dx, dy)
                * (1 + 2e-3 * (Math.abs(dx - gx) + Math.abs(dy - gy)));
            if (c < best) {
              best = c;
              bdx = dx;
              bdy = dy;
            }
          }
        }
        if (cGlobal <= 0 || (cGlobal - best) / cGlobal < MIN_GAIN) {
          continue; // no clear improvement: keep global shift
        }
        double c0 = regionCost(mask, live, b.w, b.h, x0, y0, x1, y1, 1, bdx, bdy);
        double sx = bdx + parabola(regionCost(mask, live, b.w, b.h, x0, y0, x1, y1, 1, bdx - 1, bdy), c0,
            regionCost(mask, live, b.w, b.h, x0, y0, x1, y1, 1, bdx + 1, bdy));
        double sy = bdy + parabola(regionCost(mask, live, b.w, b.h, x0, y0, x1, y1, 1, bdx, bdy - 1), c0,
            regionCost(mask, live, b.w, b.h, x0, y0, x1, y1, 1, bdx, bdy + 1));
        fx[k] = (float) sx;
        fy[k] = (float) sy;
        any = true;
      }
    }
    if (!any) {
      return ShiftField.uniform(g[0], g[1]);
    }
    return new ShiftField(b.gw, b.gh, b.bw, b.bh, median3(fx, b.gw, b.gh), median3(fy, b.gw, b.gh));
  }

  /** 3×3 median filter on a gw×gh grid (removes isolated wrong block matches). */
  private static float[] median3(float[] v, int gw, int gh) {
    float[] out = new float[v.length];
    float[] win = new float[9];
    for (int y = 0; y < gh; y++) {
      for (int x = 0; x < gw; x++) {
        int c = 0;
        for (int dy = -1; dy <= 1; dy++) {
          for (int dx = -1; dx <= 1; dx++) {
            int xx = clamp(x + dx, 0, gw - 1);
            int yy = clamp(y + dy, 0, gh - 1);
            win[c++] = v[yy * gw + xx];
          }
        }
        Arrays.sort(win, 0, c);
        out[y * gw + x] = win[c / 2];
      }
    }
    return out;
  }

  // ------------------------------------------------------------------ pyramid

  record Level(float[] px, int w, int h) {}

  static Level[] pyramid(float[] img, int w, int h) {
    Level l0 = new Level(img, w, h);
    Level l1 = half(l0);
    return new Level[] {l0, l1, half(l1)};
  }

  private static Level half(Level s) {
    int w = s.w / 2;
    int h = s.h / 2;
    float[] o = new float[w * h];
    for (int y = 0; y < h; y++) {
      for (int x = 0; x < w; x++) {
        int i = (2 * y) * s.w + 2 * x;
        o[y * w + x] = (s.px[i] + s.px[i + 1] + s.px[i + s.w] + s.px[i + s.w + 1]) * 0.25f;
      }
    }
    return new Level(o, w, h);
  }

  private static int clamp(int v, int lo, int hi) {
    return v < lo ? lo : (v > hi ? hi : v);
  }
}
