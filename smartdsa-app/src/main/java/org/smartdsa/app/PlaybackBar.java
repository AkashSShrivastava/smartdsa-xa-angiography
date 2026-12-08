/*
 * SmartDSA - digital subtraction angiography for X-ray angiography (XA) DICOM
 * Copyright (c) 2026 Akash Shekhar Shrivastava. All rights reserved.
 */
package org.smartdsa.app;

import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.util.Locale;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JSlider;
import javax.swing.JSpinner;
import javax.swing.SpinnerNumberModel;

/**
 * Cine controls under the image: play/pause, step, frame slider, speed, loop.
 *
 * @author Akash Shekhar Shrivastava
 * @since 0.1
 */
final class PlaybackBar extends JPanel {

  private final ViewerController ctl;
  private final JButton play = new JButton("▶");
  private final JButton prev = new JButton("◀◀");
  private final JButton next = new JButton("▶▶");
  private final JSlider slider = new JSlider(1, 1, 1);
  private final JLabel frameLabel = new JLabel("– / –");
  private final JSpinner fps = new JSpinner(new SpinnerNumberModel(10.0, 1.0, 60.0, 1.0));
  private final JCheckBox loop = new JCheckBox("Loop", true);
  private boolean updating;

  PlaybackBar(ViewerController ctl) {
    super(new BorderLayout(8, 0));
    this.ctl = ctl;
    setBorder(BorderFactory.createEmptyBorder(6, 8, 6, 8));

    JPanel leftBtns = new JPanel(new FlowLayout(FlowLayout.LEFT, 4, 0));
    for (JButton b : new JButton[] {prev, play, next}) {
      b.setFocusable(false);
      leftBtns.add(b);
    }
    play.setFont(play.getFont().deriveFont(Font.BOLD, 14f));
    play.setPreferredSize(new Dimension(54, 30));
    play.setToolTipText("Play / pause (Space)");
    prev.setToolTipText("Previous frame (←)");
    next.setToolTipText("Next frame (→)");
    play.addActionListener(e -> ctl.togglePlay());
    prev.addActionListener(e -> {
      ctl.stop();
      ctl.step(-1);
    });
    next.addActionListener(e -> {
      ctl.stop();
      ctl.step(1);
    });

    slider.setFocusable(false);
    slider.addChangeListener(e -> {
      if (!updating) {
        ctl.stop();
        ctl.setFrame(slider.getValue() - 1);
      }
    });

    JPanel rightBox = new JPanel(new FlowLayout(FlowLayout.RIGHT, 6, 0));
    frameLabel.setPreferredSize(new Dimension(80, 20));
    rightBox.add(frameLabel);
    rightBox.add(new JLabel("Speed (fps)"));
    fps.setPreferredSize(new Dimension(70, fps.getPreferredSize().height));
    rightBox.add(fps);
    loop.setFocusable(false);
    rightBox.add(loop);
    fps.addChangeListener(e -> {
      if (!updating) {
        ctl.setPlayFps((Double) fps.getValue());
      }
    });
    loop.addActionListener(e -> ctl.setLoop(loop.isSelected()));

    add(leftBtns, BorderLayout.WEST);
    add(slider, BorderLayout.CENTER);
    add(rightBox, BorderLayout.EAST);

    ctl.addListener(c -> sync());
    sync();
  }

  private void sync() {
    updating = true;
    try {
      int n = ctl.frames();
      boolean on = n > 1;
      for (javax.swing.JComponent c : new javax.swing.JComponent[] {play, prev, next, slider, fps, loop}) {
        c.setEnabled(on);
      }
      slider.setMaximum(Math.max(1, n));
      slider.setValue(ctl.frame() + 1);
      frameLabel.setText(n == 0 ? "– / –" : String.format(Locale.ROOT, "%d / %d", ctl.frame() + 1, n));
      play.setText(ctl.isPlaying() ? "❚❚" : "▶");
      fps.setValue(Math.round(ctl.playFps() * 10) / 10.0);
      loop.setSelected(ctl.loop());
    } finally {
      updating = false;
    }
  }
}
