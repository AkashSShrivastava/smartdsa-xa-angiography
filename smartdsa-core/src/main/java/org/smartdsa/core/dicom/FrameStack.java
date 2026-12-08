/*
 * SmartDSA - digital subtraction angiography for X-ray angiography (XA) DICOM
 * Copyright (c) 2026 Akash Shekhar Shrivastava. All rights reserved.
 */
package org.smartdsa.core.dicom;

import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.channels.FileChannel;

/**
 * Pixel data of one multi-frame run, kept in its native bit depth (8-bit runs stay byte[] to save
 * memory: a 575-frame 512x512 run is ~150 MB).
 *
 * @author Akash Shekhar Shrivastava
 * @since 0.1
 */
public final class FrameStack {

  private final SeriesInfo info;
  private final int width;
  private final int height;
  private final int frames;
  private final byte[][] data8;
  private final short[][] data16;
  private final int maxValue;

  private FrameStack(SeriesInfo info, byte[][] d8, short[][] d16) {
    this.info = info;
    this.width = info.columns();
    this.height = info.rows();
    this.data8 = d8;
    this.data16 = d16;
    this.frames = d8 != null ? d8.length : d16.length;
    this.maxValue = (1 << Math.min(info.bitsStored(), 16)) - 1;
  }

  /** Build directly from arrays (used by tests and synthetic data). */
  public static FrameStack of8(SeriesInfo info, byte[][] frames) {
    return new FrameStack(info, frames, null);
  }

  public static FrameStack of16(SeriesInfo info, short[][] frames) {
    return new FrameStack(info, null, frames);
  }

  /** Read pixel data from disk using the offset found during header scanning. */
  public static FrameStack load(SeriesInfo info) throws IOException {
    return loadRange(info, 0, Integer.MAX_VALUE);
  }

  /** Read {@code count} frames starting at {@code first} (clipped to what exists). */
  public static FrameStack loadRange(SeriesInfo info, int first, int count) throws IOException {
    if (!info.canLoadPixels()) {
      throw new IOException(
          info.compressed()
              ? "Compressed (encapsulated) pixel data is not supported yet."
              : "No readable pixel data in this file.");
    }
    int frameBytes = info.frameSizeBytes();
    long available = info.pixelDataLength() > 0 ? info.pixelDataLength() : Long.MAX_VALUE;
    int total = (int) Math.min(info.frames(), available / frameBytes);
    first = Math.max(0, Math.min(first, total - 1));
    int n = (int) Math.min((long) count, total - first);
    if (total <= 0 || n <= 0) {
      throw new IOException("Pixel data shorter than one frame.");
    }
    try (RandomAccessFile raf = new RandomAccessFile(info.file().toFile(), "r");
        FileChannel ch = raf.getChannel()) {
      ch.position(info.pixelDataOffset() + (long) first * frameBytes);
      if (info.bitsAllocated() == 8) {
        byte[][] d = new byte[n][frameBytes];
        for (int f = 0; f < n; f++) {
          readFully(ch, ByteBuffer.wrap(d[f]));
        }
        return new FrameStack(info, d, null);
      } else {
        short[][] d = new short[n][info.rows() * info.columns()];
        ByteBuffer buf = ByteBuffer.allocate(frameBytes)
            .order(info.bigEndian() ? ByteOrder.BIG_ENDIAN : ByteOrder.LITTLE_ENDIAN);
        int mask = (1 << info.bitsStored()) - 1;
        for (int f = 0; f < n; f++) {
          buf.clear();
          readFully(ch, buf);
          buf.flip();
          buf.asShortBuffer().get(d[f]);
          if (info.bitsStored() < 16 && !info.signed()) {
            short[] fr = d[f];
            for (int i = 0; i < fr.length; i++) {
              fr[i] = (short) (fr[i] & mask);
            }
          }
        }
        return new FrameStack(info, null, d);
      }
    }
  }

  private static void readFully(FileChannel ch, ByteBuffer b) throws IOException {
    while (b.hasRemaining()) {
      if (ch.read(b) < 0) {
        throw new IOException("Unexpected end of file in pixel data.");
      }
    }
  }

  public SeriesInfo info() {
    return info;
  }

  public int width() {
    return width;
  }

  public int height() {
    return height;
  }

  public int frames() {
    return frames;
  }

  public int pixels() {
    return width * height;
  }

  /** Largest stored pixel value (255 for 8-bit). */
  public int maxValue() {
    return maxValue;
  }

  /** Raw stored value of pixel i in frame f. */
  public int value(int f, int i) {
    if (data8 != null) {
      return data8[f][i] & 0xFF;
    }
    return info.signed() ? data16[f][i] : data16[f][i] & 0xFFFF;
  }

  /** Copy frame f into a float array. */
  public float[] toFloat(int f, float[] dst) {
    int n = pixels();
    if (dst == null || dst.length != n) {
      dst = new float[n];
    }
    if (data8 != null) {
      byte[] s = data8[f];
      for (int i = 0; i < n; i++) {
        dst[i] = s[i] & 0xFF;
      }
    } else {
      short[] s = data16[f];
      boolean signed = info.signed();
      for (int i = 0; i < n; i++) {
        dst[i] = signed ? s[i] : (s[i] & 0xFFFF);
      }
    }
    return dst;
  }
}
