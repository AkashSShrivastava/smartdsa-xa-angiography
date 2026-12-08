/*
 * SmartDSA - digital subtraction angiography for X-ray angiography (XA) DICOM
 * Copyright (c) 2026 Akash Shekhar Shrivastava. All rights reserved.
 */
package org.smartdsa.core.dsa;

/**
 * A smooth displacement field on a coarse grid of block centres. Warping the mask with it
 * corrects local (non-rigid) motion such as breathing or swallowing, which a single global shift
 * cannot. Immutable.
 *
 * @author Akash Shekhar Shrivastava
 * @since 0.1
 */
public final class ShiftField {

  public static final ShiftField ZERO = new ShiftField(1, 1, 1, 1, new float[1], new float[1]);

  final int gw;
  final int gh;
  final int blockW;
  final int blockH;
  final float[] dx;
  final float[] dy;
  private final boolean zero;

  ShiftField(int gw, int gh, int blockW, int blockH, float[] dx, float[] dy) {
    this.gw = gw;
    this.gh = gh;
    this.blockW = blockW;
    this.blockH = blockH;
    this.dx = dx;
    this.dy = dy;
    boolean z = true;
    for (int i = 0; i < dx.length; i++) {
      if (dx[i] != 0 || dy[i] != 0) {
        z = false;
        break;
      }
    }
    this.zero = z;
  }

  static ShiftField uniform(double sx, double sy) {
    if (sx == 0 && sy == 0) {
      return ZERO;
    }
    return new ShiftField(1, 1, 1, 1, new float[] {(float) sx}, new float[] {(float) sy});
  }

  public boolean isZero() {
    return zero;
  }

  /** Average displacement (for display). */
  public double meanDx() {
    double s = 0;
    for (float v : dx) {
      s += v;
    }
    return s / dx.length;
  }

  public double meanDy() {
    double s = 0;
    for (float v : dy) {
      s += v;
    }
    return s / dy.length;
  }

  /** Largest displacement magnitude in the field (for display). */
  public double maxMagnitude() {
    double m = 0;
    for (int i = 0; i < dx.length; i++) {
      m = Math.max(m, Math.hypot(dx[i], dy[i]));
    }
    return m;
  }

  /** Field value at pixel (x, y), bilinear between block centres. out = {dx, dy}. */
  void at(double x, double y, double[] out) {
    if (gw == 1 && gh == 1) {
      out[0] = dx[0];
      out[1] = dy[0];
      return;
    }
    double gx = x / blockW - 0.5;
    double gy = y / blockH - 0.5;
    int x0 = (int) Math.floor(gx);
    int y0 = (int) Math.floor(gy);
    double fx = gx - x0;
    double fy = gy - y0;
    int xa = clamp(x0, 0, gw - 1);
    int xb = clamp(x0 + 1, 0, gw - 1);
    int ya = clamp(y0, 0, gh - 1);
    int yb = clamp(y0 + 1, 0, gh - 1);
    if (x0 < 0) {
      fx = 0;
    } else if (x0 >= gw - 1) {
      fx = 0;
    }
    if (y0 < 0) {
      fy = 0;
    } else if (y0 >= gh - 1) {
      fy = 0;
    }
    int i00 = ya * gw + xa;
    int i01 = ya * gw + xb;
    int i10 = yb * gw + xa;
    int i11 = yb * gw + xb;
    out[0] = (dx[i00] * (1 - fx) + dx[i01] * fx) * (1 - fy) + (dx[i10] * (1 - fx) + dx[i11] * fx) * fy;
    out[1] = (dy[i00] * (1 - fx) + dy[i01] * fx) * (1 - fy) + (dy[i10] * (1 - fx) + dy[i11] * fx) * fy;
  }

  /**
   * Warp image {@code src} (w×h): result(x,y) = src(x − d(x,y) − extra), bilinear, edges clamped.
   */
  public float[] warp(float[] src, int w, int h, double extraDx, double extraDy) {
    float[] dst = new float[src.length];
    double[] d = new double[2];
    boolean uniform = gw == 1 && gh == 1;
    if (uniform) {
      at(0, 0, d);
    }
    for (int y = 0; y < h; y++) {
      for (int x = 0; x < w; x++) {
        if (!uniform) {
          at(x, y, d);
        }
        double sx = x - d[0] - extraDx;
        double sy = y - d[1] - extraDy;
        int x0 = (int) Math.floor(sx);
        int y0 = (int) Math.floor(sy);
        double fx = sx - x0;
        double fy = sy - y0;
        int xa = clamp(x0, 0, w - 1);
        int xb = clamp(x0 + 1, 0, w - 1);
        int ya = clamp(y0, 0, h - 1);
        int yb = clamp(y0 + 1, 0, h - 1);
        double top = src[ya * w + xa] * (1 - fx) + src[ya * w + xb] * fx;
        double bot = src[yb * w + xa] * (1 - fx) + src[yb * w + xb] * fx;
        dst[y * w + x] = (float) (top * (1 - fy) + bot * fy);
      }
    }
    return dst;
  }

  private static int clamp(int v, int lo, int hi) {
    return v < lo ? lo : (v > hi ? hi : v);
  }
}
