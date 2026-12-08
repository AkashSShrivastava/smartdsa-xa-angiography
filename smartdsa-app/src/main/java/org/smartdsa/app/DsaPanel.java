/*
 * SmartDSA - digital subtraction angiography for X-ray angiography (XA) DICOM
 * Copyright (c) 2026 Akash Shekhar Shrivastava. All rights reserved.
 */
package org.smartdsa.app;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.GridLayout;
import java.util.Locale;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JSlider;
import javax.swing.JSpinner;
import javax.swing.JToggleButton;
import javax.swing.SpinnerNumberModel;
import javax.swing.SwingConstants;
import org.smartdsa.core.dsa.DsaParams;
import org.smartdsa.core.dsa.MaskSelector;

/**
 * Right-hand panel: subtraction on/off, mask, contrast, motion correction, window/level.
 *
 * @author Akash Shekhar Shrivastava
 * @since 0.1
 */
final class DsaPanel extends JPanel {

  private final ViewerController ctl;
  private boolean updating;

  private final JLabel typeLabel = new JLabel(" ");
  private final JLabel reasonLabel = new JLabel(" ");
  private final JToggleButton subtractBtn = new JToggleButton("Subtraction OFF");

  private final JLabel maskLabel = new JLabel("Mask frame: –");
  private final JSlider maskSlider = slider(1, 1, 1);
  private final JButton firstMaskBtn = new JButton("First");
  private final JButton autoMaskBtn = new JButton("Smart");
  private final JButton currentMaskBtn = new JButton("This frame");
  private final JCheckBox motionBox = new JCheckBox("Auto motion correction");
  private final JLabel motionLabel = new JLabel(" ");
  private final JSpinner maskAvg = new JSpinner(new SpinnerNumberModel(1, 1, 8, 1));
  private final CurvePanel curve;

  private final JSlider gainSlider = slider(0, 1000, 500);
  private final JSlider brightSlider = slider(0, 255, 128);
  private final JSlider landmarkSlider = slider(0, 100, 0);
  private final JCheckBox invertBox = new JCheckBox("Invert");
  private final JButton autoContrastBtn = new JButton("Auto contrast");

  private final JSpinner shiftX = new JSpinner(new SpinnerNumberModel(0.0, -50.0, 50.0, 0.5));
  private final JSpinner shiftY = new JSpinner(new SpinnerNumberModel(0.0, -50.0, 50.0, 0.5));
  private final JButton shiftReset = new JButton("Reset");

  private final JSlider wlCenter = slider(0, 255, 128);
  private final JSlider wlWidth = slider(1, 512, 256);
  private final JButton wlReset = new JButton("Reset");

  private final JButton resetAll = new JButton("Reset all settings for this run");

  private final java.util.List<JComponent> dsaControls = new java.util.ArrayList<>();
  private final java.util.List<JComponent> rawControls = new java.util.ArrayList<>();

  DsaPanel(ViewerController ctl) {
    super(new BorderLayout());
    this.ctl = ctl;
    this.curve = new CurvePanel(ctl);
    setPreferredSize(new Dimension(290, 600));
    setMinimumSize(new Dimension(250, 300));

    JPanel col = new WidthTrackingPanel();
    col.setLayout(new BoxLayout(col, BoxLayout.Y_AXIS));
    col.setBorder(BorderFactory.createEmptyBorder(8, 10, 8, 10));

    // --- run type
    typeLabel.setFont(typeLabel.getFont().deriveFont(Font.BOLD, 16f));
    reasonLabel.putClientProperty("FlatLaf.styleClass", "small");
    reasonLabel.setForeground(Color.GRAY);
    col.add(full(typeLabel, 24));
    col.add(full(reasonLabel, 34));
    col.add(Box.createVerticalStrut(8));
    subtractBtn.setFont(subtractBtn.getFont().deriveFont(Font.BOLD, 14f));
    subtractBtn.setFocusable(false);
    subtractBtn.setToolTipText("Toggle subtraction (S)");
    subtractBtn.addActionListener(e -> {
      if (!updating) {
        ctl.setSubtract(subtractBtn.isSelected());
      }
    });
    col.add(full(subtractBtn, 38));

    // --- mask
    col.add(section("Mask (pre-contrast frame)"));
    col.add(left(maskLabel));
    col.add(full(maskSlider, 26));
    maskSlider.addChangeListener(e -> {
      if (!updating) {
        ctl.setMaskFrame(maskSlider.getValue() - 1, SeriesEntry.MaskSource.MANUAL);
      }
    });
    JPanel mb = new JPanel(new GridLayout(1, 3, 4, 0));
    mb.add(firstMaskBtn);
    mb.add(autoMaskBtn);
    mb.add(currentMaskBtn);
    firstMaskBtn.setToolTipText("Use the first frame as mask – usual clinical choice (F)");
    autoMaskBtn.setToolTipText("Smart: last frame before contrast arrives – less motion (A)");
    currentMaskBtn.setToolTipText("Use the frame on screen as mask (M)");
    firstMaskBtn.addActionListener(e -> ctl.firstFrameMask());
    autoMaskBtn.addActionListener(e -> ctl.smartMask());
    currentMaskBtn.addActionListener(e -> ctl.useCurrentFrameAsMask());
    col.add(full(mb, 30));
    col.add(Box.createVerticalStrut(4));
    col.add(row("Average frames", maskAvg));
    maskAvg.setToolTipText("Average several frames into the mask to reduce noise");
    maskAvg.addChangeListener(e -> {
      if (!updating) {
        ctl.setMaskAverage((Integer) maskAvg.getValue());
      }
    });
    col.add(Box.createVerticalStrut(6));
    col.add(full(curve, 90));
    dsaControls.add(maskSlider);
    dsaControls.add(firstMaskBtn);
    dsaControls.add(autoMaskBtn);
    dsaControls.add(currentMaskBtn);
    dsaControls.add(maskAvg);

    // --- appearance
    col.add(section("Subtracted image"));
    col.add(labeled("Contrast", gainSlider));
    col.add(labeled("Brightness", brightSlider));
    col.add(labeled("Landmark (show anatomy)", landmarkSlider));
    gainSlider.addChangeListener(e -> {
      if (!updating) {
        ctl.setGain(sliderToGain(gainSlider.getValue()));
      }
    });
    brightSlider.addChangeListener(e -> {
      if (!updating) {
        ctl.setBackground(brightSlider.getValue());
      }
    });
    landmarkSlider.addChangeListener(e -> {
      if (!updating) {
        ctl.setLandmark(landmarkSlider.getValue() / 100.0);
      }
    });
    invertBox.addActionListener(e -> {
      if (!updating) {
        ctl.setInvert(invertBox.isSelected());
      }
    });
    invertBox.setToolTipText("White vessels on dark background (I)");
    autoContrastBtn.addActionListener(e -> ctl.autoContrast());
    JPanel ab = new JPanel(new BorderLayout());
    ab.add(Theme.slack(invertBox), BorderLayout.WEST);
    ab.add(autoContrastBtn, BorderLayout.EAST);
    col.add(full(ab, 30));
    dsaControls.add(gainSlider);
    dsaControls.add(brightSlider);
    dsaControls.add(landmarkSlider);
    dsaControls.add(autoContrastBtn);

    // --- motion
    col.add(section("Motion correction"));
    motionBox.setToolTipText("Align the mask to every frame automatically, incl. local motion (T)");
    motionBox.addActionListener(e -> {
      if (!updating) {
        ctl.setAutoMotion(motionBox.isSelected());
      }
    });
    col.add(left(Theme.slack(motionBox)));
    motionLabel.putClientProperty("FlatLaf.styleClass", "small");
    motionLabel.setForeground(Theme.ACCENT);
    col.add(full(motionLabel, 20));
    JLabel fine = new JLabel("Manual fine shift (pixels)");
    fine.putClientProperty("FlatLaf.styleClass", "small");
    col.add(left(fine));
    dsaControls.add(motionBox);
    JPanel sh = new JPanel(new FlowLayout(FlowLayout.LEFT, 4, 0));
    sh.add(new JLabel("X"));
    sh.add(shiftX);
    sh.add(new JLabel("Y"));
    sh.add(shiftY);
    sh.add(shiftReset);
    shiftX.setPreferredSize(new Dimension(64, shiftX.getPreferredSize().height));
    shiftY.setPreferredSize(new Dimension(64, shiftY.getPreferredSize().height));
    col.add(full(sh, 30));
    JLabel hint = new JLabel("Tip: Alt + arrow keys nudge the mask");
    hint.putClientProperty("FlatLaf.styleClass", "small");
    hint.setForeground(Color.GRAY);
    col.add(left(hint));
    javax.swing.event.ChangeListener shl = e -> {
      if (!updating) {
        ctl.setShift((Double) shiftX.getValue(), (Double) shiftY.getValue());
      }
    };
    shiftX.addChangeListener(shl);
    shiftY.addChangeListener(shl);
    shiftReset.addActionListener(e -> ctl.setShift(0, 0));
    dsaControls.add(shiftX);
    dsaControls.add(shiftY);
    dsaControls.add(shiftReset);

    // --- raw window/level
    col.add(section("Original image (window / level)"));
    col.add(labeled("Level", wlCenter));
    col.add(labeled("Width", wlWidth));
    col.add(full(right(wlReset), 30));
    javax.swing.event.ChangeListener wl = e -> {
      if (!updating) {
        ctl.setWindow(wlCenter.getValue(), wlWidth.getValue());
      }
    };
    wlCenter.addChangeListener(wl);
    wlWidth.addChangeListener(wl);
    wlReset.addActionListener(e -> ctl.resetWindow());
    rawControls.add(wlCenter);
    rawControls.add(wlWidth);
    rawControls.add(wlReset);

    col.add(Box.createVerticalStrut(14));
    resetAll.addActionListener(e -> ctl.resetAll());
    col.add(full(resetAll, 30));
    col.add(Box.createVerticalGlue());

    JScrollPane sp = new JScrollPane(col);
    sp.setBorder(null);
    sp.getVerticalScrollBar().setUnitIncrement(16);
    add(sp, BorderLayout.CENTER);

    ctl.addListener(c -> {
      if (c == ViewerController.Change.FRAME) {
        motionLabel.setText(ctl.motionInfo());
      } else if (c != ViewerController.Change.PLAYBACK) {
        sync();
      }
    });
    sync();
  }

  // gain 0.2..60 on a log scale mapped to 0..1000
  private static double sliderToGain(int v) {
    return 0.2 * Math.pow(300, v / 1000.0);
  }

  private static int gainToSlider(double g) {
    return (int) Math.round(1000 * Math.log(g / 0.2) / Math.log(300));
  }

  /** Copy controller state into the widgets. */
  void sync() {
    updating = true;
    try {
      boolean has = ctl.hasImage();
      setEnabledAll(has);
      if (!has) {
        typeLabel.setText("No run open");
        reasonLabel.setText(" ");
        subtractBtn.setSelected(false);
        subtractBtn.setText("Subtraction OFF");
        return;
      }
      SeriesEntry e = ctl.entry();
      DsaParams p = ctl.params();
      String[] d = e.cls.type().description().split(" – ", 2);
      typeLabel.setText(e.cls.type().badge() + "  ·  " + d[0]);
      typeLabel.setForeground(Theme.badgeColor(e.cls.type()).brighter());
      reasonLabel.setText("<html>" + (d.length > 1 ? "<b>" + d[1] + "</b><br>" : "")
          + "Detected from: " + e.cls.reason() + "</html>");
      int n = ctl.frames();
      subtractBtn.setEnabled(n > 1);
      subtractBtn.setSelected(p.subtract);
      subtractBtn.setText(p.subtract ? "Subtraction ON" : "Subtraction OFF");
      subtractBtn.putClientProperty("JButton.buttonType", null);
      subtractBtn.setBackground(p.subtract ? Theme.DSA : null);

      maskSlider.setMaximum(Math.max(1, n));
      maskSlider.setValue(p.maskFrame + 1);
      MaskSelector.MaskResult r = ctl.maskResult();
      String smart = r != null && r.contrastDetected() && e.maskSource != SeriesEntry.MaskSource.SMART
          ? "  · smart = " + (r.maskFrame() + 1) : "";
      maskLabel.setText("<html>Mask frame: <b>" + (p.maskFrame + 1) + "</b> (" + e.maskSource.label + ")"
          + smart + "</html>");
      maskAvg.setValue(p.maskAverage);
      motionBox.setSelected(p.autoMotion);
      motionLabel.setText(ctl.motionInfo());

      gainSlider.setValue(gainToSlider(p.gain));
      brightSlider.setValue(p.background);
      landmarkSlider.setValue((int) Math.round(p.landmark * 100));
      invertBox.setSelected(p.invert);
      shiftX.setValue(p.shiftX);
      shiftY.setValue(p.shiftY);

      int max = ctl.stack().maxValue();
      wlCenter.setMaximum(max);
      wlWidth.setMaximum(2 * (max + 1));
      wlCenter.setValue((int) Math.round(p.windowCenter));
      wlWidth.setValue((int) Math.round(p.windowWidth));

      boolean sub = p.subtract;
      for (JComponent c : dsaControls) {
        c.setEnabled(n > 1 && (sub || c == maskSlider || c == autoMaskBtn || c == currentMaskBtn
            || c == firstMaskBtn));
      }
      for (JComponent c : rawControls) {
        c.setEnabled(!sub);
      }
    } finally {
      updating = false;
    }
  }

  private void setEnabledAll(boolean b) {
    for (JComponent c : dsaControls) {
      c.setEnabled(b);
    }
    for (JComponent c : rawControls) {
      c.setEnabled(b);
    }
    subtractBtn.setEnabled(b);
    resetAll.setEnabled(b);
  }

  // ------------------------------------------------------------- layout helpers

  private static JSlider slider(int min, int max, int v) {
    JSlider s = new JSlider(min, max, v);
    s.setFocusable(false);
    return s;
  }

  private static JComponent section(String title) {
    JLabel l = new JLabel(title.toUpperCase(Locale.ROOT));
    l.setFont(l.getFont().deriveFont(Font.BOLD, 11f));
    l.setForeground(Theme.ACCENT);
    JPanel p = new JPanel(new BorderLayout());
    p.setBorder(BorderFactory.createEmptyBorder(14, 0, 4, 0));
    p.add(l, BorderLayout.WEST);
    p.setMaximumSize(new Dimension(Integer.MAX_VALUE, 34));
    p.setAlignmentX(Component.LEFT_ALIGNMENT);
    return p;
  }

  private static JComponent labeled(String text, JComponent c) {
    JPanel p = new JPanel(new BorderLayout());
    JLabel l = new JLabel(text);
    l.putClientProperty("FlatLaf.styleClass", "small");
    p.add(l, BorderLayout.NORTH);
    p.add(c, BorderLayout.CENTER);
    p.setMaximumSize(new Dimension(Integer.MAX_VALUE, 46));
    p.setAlignmentX(Component.LEFT_ALIGNMENT);
    return p;
  }

  private static JComponent row(String text, JComponent c) {
    JPanel p = new JPanel(new BorderLayout(8, 0));
    p.add(new JLabel(text), BorderLayout.CENTER);
    p.add(c, BorderLayout.EAST);
    p.setMaximumSize(new Dimension(Integer.MAX_VALUE, 30));
    p.setAlignmentX(Component.LEFT_ALIGNMENT);
    return p;
  }

  private static JComponent left(JComponent c) {
    JPanel p = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
    p.add(c);
    p.setMaximumSize(new Dimension(Integer.MAX_VALUE, c.getPreferredSize().height + 2));
    p.setAlignmentX(Component.LEFT_ALIGNMENT);
    return p;
  }

  private static JComponent right(JComponent c) {
    JPanel p = new JPanel(new FlowLayout(FlowLayout.RIGHT, 0, 0));
    p.add(c);
    return p;
  }

  private static JComponent full(JComponent c, int h) {
    JPanel p = new JPanel(new BorderLayout());
    p.add(c, BorderLayout.CENTER);
    p.setMaximumSize(new Dimension(Integer.MAX_VALUE, h));
    p.setPreferredSize(new Dimension(200, h));
    p.setAlignmentX(Component.LEFT_ALIGNMENT);
    return p;
  }

  static JLabel center(String s) {
    return new JLabel(s, SwingConstants.CENTER);
  }

  /** Column that always fits the scroll pane's width (vertical scrolling only). */
  private static final class WidthTrackingPanel extends JPanel implements javax.swing.Scrollable {
    @Override
    public Dimension getPreferredScrollableViewportSize() {
      return getPreferredSize();
    }

    @Override
    public int getScrollableUnitIncrement(java.awt.Rectangle r, int o, int d) {
      return 16;
    }

    @Override
    public int getScrollableBlockIncrement(java.awt.Rectangle r, int o, int d) {
      return r.height - 32;
    }

    @Override
    public boolean getScrollableTracksViewportWidth() {
      return true;
    }

    @Override
    public boolean getScrollableTracksViewportHeight() {
      return false;
    }
  }
}
