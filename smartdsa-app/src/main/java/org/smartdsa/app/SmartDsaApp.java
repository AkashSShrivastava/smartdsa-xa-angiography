/*
 * SmartDSA - digital subtraction angiography for X-ray angiography (XA) DICOM
 * Copyright (c) 2026 Akash Shekhar Shrivastava. All rights reserved.
 */
package org.smartdsa.app;

import com.formdev.flatlaf.FlatDarkLaf;
import java.nio.file.Path;
import javax.swing.SwingUtilities;
import javax.swing.UIManager;

/**
 * Entry point. Optional argument: a DICOM folder or file to open at start-up.
 *
 * @author Akash Shekhar Shrivastava
 * @since 0.1
 */
public final class SmartDsaApp {

  private SmartDsaApp() {}

  public static void main(String[] args) {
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
}
