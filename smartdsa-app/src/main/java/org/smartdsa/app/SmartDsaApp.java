/*
 * SmartDSA - digital subtraction angiography for X-ray angiography (XA) DICOM
 * Copyright (c) 2026 Akash Shekhar Shrivastava. All rights reserved.
 */
package org.smartdsa.app;

import com.formdev.flatlaf.FlatDarkLaf;
import java.nio.file.Path;
import javax.swing.SwingUtilities;
import javax.swing.UIManager;
import org.smartdsa.core.classify.RunClassifier;
import org.smartdsa.core.dicom.FrameStack;
import org.smartdsa.core.dicom.SeriesInfo;
import org.smartdsa.core.dsa.DsaParams;
import org.smartdsa.core.dsa.DsaRenderer;
import org.smartdsa.core.dsa.MaskSelector;

/**
 * Entry point. Optional argument: a DICOM folder or file to open at start-up.
 *
 * @author Akash Shekhar Shrivastava
 * @since 0.1
 */
public final class SmartDsaApp {

  private SmartDsaApp() {}

  public static void main(String[] args) {
    if (args.length > 0 && args[0].equals("--selftest")) {
      System.exit(selfTest());
    }
    System.setProperty("flatlaf.uiScale.allowScaleDown", "true");
    FlatDarkLaf.setup();
    UIManager.put("Component.arc", 8);
    UIManager.put("Button.arc", 8);
    UIManager.put("ScrollBar.showButtons", false);
    UIManager.put("ScrollBar.width", 12);
    UIManager.put("SplitPane.dividerSize", 6);
    SwingUtilities.invokeLater(() -> {
      MainFrame f = new MainFrame();
      f.setVisible(true);
      if (args.length > 0) {
        f.openPath(Path.of(args[0]));
      }
    });
  }

  /**
   * Headless smoke test of the core pipeline on a synthetic run (no patient data, no window). Used
   * by the installer build and CI to confirm the packaged binary links and runs. Returns 0 on
   * success.
   */
  private static int selfTest() {
    try {
      int n = 16;
      int w = 128;
      int h = 128;
      int arrival = 8;
      byte[][] d = new byte[n][w * h];
      for (int fr = 0; fr < n; fr++) {
        for (int y = 0; y < h; y++) {
          for (int x = 0; x < w; x++) {
            double v = 150 + 30 * Math.sin(x / 9.0);
            if (fr >= arrival && y >= 50 && y < 70) {
              v -= 40;
            }
            d[fr][y * w + x] = (byte) Math.max(0, Math.min(255, (int) v));
          }
        }
      }
      SeriesInfo info =
          new SeriesInfo(
              Path.of("synthetic.dcm"), "1", "1", "1", "", "", "", "XA", "Test",
              "Cerebral 6 fps Normal", "", "ORIGINAL\\PRIMARY".split("\\\\"), "LOG", "MONOCHROME2",
              1, 1, "", h, w, n, 8, 8, false, 166.6, Double.NaN, Double.NaN, false, null,
              1000, (long) n * w * h, false, false);
      RunClassifier.Classification cls = RunClassifier.classify(info);
      FrameStack stack = FrameStack.of8(info, d);
      MaskSelector.MaskResult mask = MaskSelector.select(stack);
      DsaRenderer renderer = new DsaRenderer(stack);
      DsaParams p = new DsaParams();
      p.subtract = true;
      p.maskFrame = mask.maskFrame();
      byte[] out = renderer.render(n - 1, p, null);
      if (cls == null || out == null || out.length != w * h) {
        throw new IllegalStateException("unexpected pipeline output");
      }
      System.out.println(
          "SELFTEST OK  class=" + cls.type() + "  mask=frame " + mask.maskFrame());
      return 0;
    } catch (Throwable t) {
      System.err.println("SELFTEST FAILED: " + t);
      t.printStackTrace();
      return 1;
    }
  }
}
