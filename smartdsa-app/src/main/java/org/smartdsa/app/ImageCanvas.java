/*
 * SmartDSA - digital subtraction angiography for X-ray angiography (XA) DICOM
 * Copyright (c) 2026 Akash Shekhar Shrivastava. All rights reserved.
 */
package org.smartdsa.app;

import java.awt.AlphaComposite;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Point;
import java.awt.RenderingHints;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.event.MouseWheelEvent;
import java.awt.image.BufferedImage;
import java.util.Locale;
import javax.swing.JComponent;
import javax.swing.SwingUtilities;
import org.smartdsa.core.dsa.DsaParams;

/**
 * Shows the current frame. Mouse: wheel = frame, Ctrl+wheel = zoom, left-drag = pan,
 * right-drag = contrast (raw: window/level; subtracted: gain / brightness), double-click = fit.
 *
 * @author Akash Shekhar Shrivastava
 * @since 0.1
 */
final class ImageCanvas extends JComponent {

  private final ViewerController ctl;
  private BufferedImage image;
  private byte[] buf;
  private double zoom = 1.0;
  private double panX;
  private double panY;
  private boolean showOverlay = true;

  ImageCanvas(ViewerController ctl) {
    this.ctl = ctl;
    setOpaque(true);
    setBackground(Color.BLACK);
    setPreferredSize(new Dimension(700, 700));
    setFocusable(true);
    ctl.addListener(c -> {
      if (c == ViewerController.Change.SERIES) {
        resetView();
      }
      if (c != ViewerController.Change.PLAYBACK && c != ViewerController.Change.STATUS) {
        refresh();
      } else {
        repaint();
      }
    });
    MouseAdapter m = new Mouse();
    addMouseListener(m);
    addMouseMotionListener(m);
    addMouseWheelListener(m);
  }

  void resetView() {
    zoom = 1.0;
    panX = 0;
    panY = 0;
    repaint();
  }

  void setShowOverlay(boolean b) {
    showOverlay = b;
    repaint();
  }

  boolean showOverlay() {
    return showOverlay;
  }

  /** Re-render the current frame into the display image. */
  void refresh() {
    if (!ctl.hasImage()) {
      image = null;
      repaint();
      return;
    }
    int w = ctl.stack().width();
    int h = ctl.stack().height();
    if (image == null || image.getWidth() != w || image.getHeight() != h) {
      image = new BufferedImage(w, h, BufferedImage.TYPE_BYTE_GRAY);
      buf = new byte[w * h];
    }
    buf = ctl.render(buf);
    image.getRaster().setDataElements(0, 0, w, h, buf);
    repaint();
  }

  BufferedImage currentImage() {
    return image;
  }

  private double baseScale() {
    if (image == null) {
      return 1;
    }
    return Math.min(getWidth() / (double) image.getWidth(), getHeight() / (double) image.getHeight());
  }

  @Override
  protected void paintComponent(Graphics g0) {
    Graphics2D g = (Graphics2D) g0.create();
    g.setColor(getBackground());
    g.fillRect(0, 0, getWidth(), getHeight());
    if (image == null) {
      paintEmpty(g);
      g.dispose();
      return;
    }
    double s = baseScale() * zoom;
    int dw = (int) Math.round(image.getWidth() * s);
    int dh = (int) Math.round(image.getHeight() * s);
    int x = (int) Math.round((getWidth() - dw) / 2.0 + panX);
    int y = (int) Math.round((getHeight() - dh) / 2.0 + panY);
    g.setRenderingHint(RenderingHints.KEY_INTERPOLATION,
        s < 1 ? RenderingHints.VALUE_INTERPOLATION_BILINEAR : RenderingHints.VALUE_INTERPOLATION_BICUBIC);
    g.drawImage(image, x, y, dw, dh, null);
    if (showOverlay) {
      paintOverlay(g);
    }
    g.dispose();
  }

  private void paintEmpty(Graphics2D g) {
    g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
    g.setColor(new Color(150, 150, 150));
    g.setFont(getFont().deriveFont(Font.PLAIN, 18f));
    String a = "Open a DICOM folder or file";
    String b = "File ▸ Open folder…  (Ctrl+O)   or drag & drop it here";
    FontMetrics fm = g.getFontMetrics();
    g.drawString(a, (getWidth() - fm.stringWidth(a)) / 2, getHeight() / 2 - 10);
    g.setFont(getFont().deriveFont(Font.PLAIN, 13f));
    fm = g.getFontMetrics();
    g.drawString(b, (getWidth() - fm.stringWidth(b)) / 2, getHeight() / 2 + 18);
  }

  private void paintOverlay(Graphics2D g) {
    g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
    g.setFont(getFont().deriveFont(Font.PLAIN, 13f));
    FontMetrics fm = g.getFontMetrics();
    int lh = fm.getHeight();
    SeriesEntry e = ctl.entry();
    DsaParams p = ctl.params();

    // top-left: series
    shadowText(g, e.info.label(), 10, 8 + fm.getAscent(), Color.WHITE);
    String type = e.cls.type().badge() + " · " + e.cls.type().description();
    shadowText(g, type, 10, 8 + fm.getAscent() + lh, Theme.badgeColor(e.cls.type()).brighter());

    // top-right: frame
    String fr = String.format(Locale.ROOT, "Frame %d / %d", ctl.frame() + 1, ctl.frames());
    String fps = String.format(Locale.ROOT, "%s %.0f fps", ctl.isPlaying() ? "▶" : "❚❚", ctl.playFps());
    shadowText(g, fr, getWidth() - 10 - fm.stringWidth(fr), 8 + fm.getAscent(), Color.WHITE);
    shadowText(g, fps, getWidth() - 10 - fm.stringWidth(fps), 8 + fm.getAscent() + lh, Color.LIGHT_GRAY);

    // bottom-left: mode
    String mode;
    if (p.subtract) {
      mode = String.format(Locale.ROOT, "SUBTRACTED · mask %d%s%s%s",
          p.maskFrame + 1,
          " (" + e.maskSource.label + ")",
          p.maskAverage > 1 ? " ·avg " + p.maskAverage : "",
          (p.shiftX != 0 || p.shiftY != 0)
              ? String.format(Locale.ROOT, " · shift %.1f, %.1f", p.shiftX, p.shiftY) : "");
    } else {
      mode = "ORIGINAL (unsubtracted)";
    }
    shadowText(g, mode + (p.subtract && p.autoMotion ? " · motion corr." : ""), 10, getHeight() - 10 - lh, p.subtract ? Theme.ACCENT : Color.LIGHT_GRAY);
    String wl = p.subtract
        ? String.format(Locale.ROOT, "Contrast %.1f  Brightness %d%s", p.gain, p.background,
            p.landmark > 0 ? String.format(Locale.ROOT, "  Landmark %d%%", Math.round(p.landmark * 100)) : "")
        : String.format(Locale.ROOT, "W %.0f  L %.0f", p.windowWidth, p.windowCenter);
    shadowText(g, wl, 10, getHeight() - 10, Color.LIGHT_GRAY);

    // mask frame marker
    if (p.subtract && ctl.frame() == p.maskFrame) {
      String t = "MASK FRAME";
      shadowText(g, t, getWidth() - 10 - fm.stringWidth(t), getHeight() - 10, Theme.WARN);
    }
    // warning: subtracting a fluoro run
    if (ctl.isFluoroForcedSubtraction()) {
      String t = "⚠ Fluoroscopy run – subtraction is usually not appropriate";
      int tw = fm.stringWidth(t) + 20;
      int x = (getWidth() - tw) / 2;
      g.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, 0.75f));
      g.setColor(new Color(120, 70, 0));
      g.fillRoundRect(x, 50, tw, lh + 8, 10, 10);
      g.setComposite(AlphaComposite.SrcOver);
      g.setColor(Color.WHITE);
      g.drawString(t, x + 10, 54 + fm.getAscent());
    }
  }

  private static void shadowText(Graphics2D g, String s, int x, int y, Color c) {
    g.setColor(new Color(0, 0, 0, 180));
    g.drawString(s, x + 1, y + 1);
    g.setColor(c);
    g.drawString(s, x, y);
  }

  private final class Mouse extends MouseAdapter {
    private Point start;
    private double startA;
    private double startB;
    private double startPanX;
    private double startPanY;
    private boolean contrastDrag;

    @Override
    public void mousePressed(MouseEvent e) {
      requestFocusInWindow();
      if (!ctl.hasImage()) {
        return;
      }
      start = e.getPoint();
      contrastDrag = SwingUtilities.isRightMouseButton(e);
      DsaParams p = ctl.params();
      if (contrastDrag) {
        startA = p.subtract ? p.gain : p.windowWidth;
        startB = p.subtract ? p.background : p.windowCenter;
        setCursor(Cursor.getPredefinedCursor(Cursor.CROSSHAIR_CURSOR));
      } else {
        startPanX = panX;
        startPanY = panY;
        setCursor(Cursor.getPredefinedCursor(Cursor.MOVE_CURSOR));
      }
    }

    @Override
    public void mouseReleased(MouseEvent e) {
      start = null;
      setCursor(Cursor.getDefaultCursor());
    }

    @Override
    public void mouseDragged(MouseEvent e) {
      if (start == null || !ctl.hasImage()) {
        return;
      }
      int dx = e.getX() - start.x;
      int dy = e.getY() - start.y;
      if (contrastDrag) {
        if (ctl.params().subtract) {
          // horizontal = contrast (gain, multiplicative), vertical = brightness
          ctl.setGain(startA * Math.exp(dx / 200.0));
          ctl.setBackground((int) Math.round(startB - dy / 2.0));
        } else {
          double range = ctl.stack().maxValue() + 1;
          ctl.setWindow(startB - dy * range / 500.0, startA + dx * range / 500.0);
        }
      } else {
        panX = startPanX + dx;
        panY = startPanY + dy;
        repaint();
      }
    }

    @Override
    public void mouseClicked(MouseEvent e) {
      if (e.getClickCount() == 2 && SwingUtilities.isLeftMouseButton(e)) {
        resetView();
      }
    }

    @Override
    public void mouseWheelMoved(MouseWheelEvent e) {
      if (!ctl.hasImage()) {
        return;
      }
      if (e.isControlDown()) {
        double f = Math.pow(1.15, -e.getPreciseWheelRotation());
        zoom = Math.max(0.2, Math.min(12, zoom * f));
        repaint();
      } else {
        ctl.stop();
        ctl.step(e.getWheelRotation() > 0 ? 1 : -1);
      }
    }
  }

}
