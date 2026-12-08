/*
 * SmartDSA - digital subtraction angiography for X-ray angiography (XA) DICOM
 * Copyright (c) 2026 Akash Shekhar Shrivastava. All rights reserved.
 */
package org.smartdsa.app;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.geom.Path2D;
import javax.swing.JComponent;
import org.smartdsa.core.dsa.MaskSelector;

/**
 * Time–contrast curve of the run. Red line = mask, white = current frame. Click to jump to a
 * frame; Shift+click to set that frame as mask.
 *
 * @author Akash Shekhar Shrivastava
 * @since 0.1
 */
final class CurvePanel extends JComponent {

  private final ViewerController ctl;

  CurvePanel(ViewerController ctl) {
    this.ctl = ctl;
    setPreferredSize(new Dimension(240, 90));
    setToolTipText("Contrast over time. Click = go to frame, Shift+click = use as mask");
    ctl.addListener(c -> repaint());
    MouseAdapter m = new MouseAdapter() {
      @Override
      public void mousePressed(MouseEvent e) {
        handle(e);
      }

      @Override
      public void mouseDragged(MouseEvent e) {
        if (!e.isShiftDown()) {
          handle(e);
        }
      }
    };
    addMouseListener(m);
    addMouseMotionListener(m);
  }

  private void handle(MouseEvent e) {
    int n = ctl.frames();
    if (n < 2) {
      return;
    }
    int f = (int) Math.round((e.getX() - 6) / (double) (getWidth() - 12) * (n - 1));
    f = Math.max(0, Math.min(n - 1, f));
    ctl.stop();
    if (e.isShiftDown()) {
      ctl.setMaskFrame(f, SeriesEntry.MaskSource.MANUAL);
    }
    ctl.setFrame(f);
  }

  @Override
  protected void paintComponent(Graphics g0) {
    Graphics2D g = (Graphics2D) g0.create();
    g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
    g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
    int w = getWidth();
    int h = getHeight();
    g.setColor(new Color(20, 22, 26));
    g.fillRoundRect(0, 0, w, h, 8, 8);
    int n = ctl.frames();
    MaskSelector.MaskResult r = ctl.maskResult();
    g.setFont(getFont().deriveFont(Font.PLAIN, 10f));
    if (n < 2 || r == null) {
      g.setColor(Color.GRAY);
      g.drawString(n < 2 ? "No curve (single frame)" : "Curve available for DSA runs", 8, h / 2);
      g.dispose();
      return;
    }
    double[] c = r.curve();
    double max = 1e-9;
    for (double v : c) {
      max = Math.max(max, v);
    }
    int x0 = 6;
    int pw = w - 12;
    int top = 14;
    int ph = h - top - 6;
    Path2D path = new Path2D.Double();
    for (int f = 0; f < c.length; f++) {
      double x = x0 + f * pw / (double) (n - 1);
      double y = top + ph - (c[f] / max) * ph;
      if (f == 0) {
        path.moveTo(x, y);
      } else {
        path.lineTo(x, y);
      }
    }
    g.setColor(Theme.CURVE);
    g.setStroke(new BasicStroke(1.6f));
    g.draw(path);

    int mx = x0 + (int) Math.round(ctl.params().maskFrame * pw / (double) (n - 1));
    g.setColor(Theme.MASK);
    g.setStroke(new BasicStroke(2f));
    g.drawLine(mx, top - 2, mx, top + ph);
    int cx = x0 + (int) Math.round(ctl.frame() * pw / (double) (n - 1));
    g.setColor(Color.WHITE);
    g.setStroke(new BasicStroke(1f));
    g.drawLine(cx, top - 2, cx, top + ph);

    g.setColor(Color.LIGHT_GRAY);
    String label;
    if (ctl.runType() != org.smartdsa.core.classify.RunType.DSA) {
      label = "Change over time (not a DSA run)";
    } else {
      label = r.contrastDetected()
          ? "Contrast arrives at frame " + (r.arrivalFrame() + 1)
          : "No clear contrast bolus found";
    }
    g.drawString(label, 6, 11);
    g.setColor(Theme.MASK);
    String m = "mask " + (ctl.params().maskFrame + 1);
    g.drawString(m, w - 6 - g.getFontMetrics().stringWidth(m), 11);
    g.dispose();
  }
}
