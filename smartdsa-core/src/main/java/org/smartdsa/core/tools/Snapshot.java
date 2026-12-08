/*
 * SmartDSA - digital subtraction angiography for X-ray angiography (XA) DICOM
 * Copyright (c) 2026 Akash Shekhar Shrivastava. All rights reserved.
 */
package org.smartdsa.core.tools;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.File;
import java.nio.file.Path;
import javax.imageio.ImageIO;
import org.smartdsa.core.dicom.DicomScanner;
import org.smartdsa.core.dicom.FrameStack;
import org.smartdsa.core.dicom.SeriesInfo;
import org.smartdsa.core.dsa.DsaParams;
import org.smartdsa.core.dsa.DsaRenderer;
import org.smartdsa.core.dsa.MaskSelector;

/**
 * Debug montage: {@code Snapshot <file.dcm> <out.png>} → row 1 raw (first / mask / peak / last),
 * row 2 subtracted, row 3 contrast curve. No patient text is drawn.
 *
 * @author Akash Shekhar Shrivastava
 * @since 0.1
 */
public final class Snapshot {

  public static void main(String[] args) throws Exception {
    SeriesInfo info = DicomScanner.readHeader(Path.of(args[0]));
    FrameStack s = FrameStack.load(info);
    MaskSelector.MaskResult m = MaskSelector.select(s);
    DsaRenderer r = new DsaRenderer(s);
    DsaParams p = new DsaParams();
    double[] win = DsaRenderer.defaultWindow(s);
    p.windowCenter = win[0];
    p.windowWidth = win[1];
    p.maskFrame = m.maskFrame();
    int[] frames = {0, m.maskFrame(), m.peakFrame(), s.frames() - 1};
    int tw = 256;
    int th = 256 * s.height() / s.width();
    BufferedImage out = new BufferedImage(tw * 4, th * 2 + 120, BufferedImage.TYPE_INT_RGB);
    Graphics2D g = out.createGraphics();
    for (int row = 0; row < 2; row++) {
      p.subtract = row == 1;
      if (p.subtract) {
        p.gain = r.autoGain(m.peakFrame(), p);
      }
      for (int c = 0; c < 4; c++) {
        byte[] px = r.render(frames[c], p, null);
        BufferedImage im = new BufferedImage(s.width(), s.height(), BufferedImage.TYPE_BYTE_GRAY);
        im.getRaster().setDataElements(0, 0, s.width(), s.height(), px);
        g.drawImage(im, c * tw, row * th, tw, th, null);
        g.setColor(Color.YELLOW);
        g.drawString((row == 0 ? "raw f" : "sub f") + frames[c], c * tw + 4, row * th + 14);
      }
    }
    double[] curve = m.curve();
    double max = 1e-9;
    for (double v : curve) {
      max = Math.max(max, v);
    }
    int y0 = th * 2 + 110;
    g.setColor(Color.GREEN);
    for (int f = 1; f < curve.length; f++) {
      int x1 = (f - 1) * out.getWidth() / curve.length;
      int x2 = f * out.getWidth() / curve.length;
      g.drawLine(x1, y0 - (int) (curve[f - 1] / max * 100), x2, y0 - (int) (curve[f] / max * 100));
    }
    g.setColor(Color.RED);
    int mx = m.maskFrame() * out.getWidth() / curve.length;
    g.drawLine(mx, y0 - 100, mx, y0);
    g.drawString("mask " + m.maskFrame() + " / arrival " + m.arrivalFrame() + " / peak " + m.peakFrame(), 4, th * 2 + 12);
    g.dispose();
    ImageIO.write(out, "png", new File(args[1]));
  }
}
