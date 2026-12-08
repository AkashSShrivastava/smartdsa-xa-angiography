/*
 * SmartDSA - digital subtraction angiography for X-ray angiography (XA) DICOM
 * Copyright (c) 2026 Akash Shekhar Shrivastava. All rights reserved.
 */
package org.smartdsa.app;

import java.awt.Color;
import org.smartdsa.core.classify.RunType;

/**
 * Colours used across the UI.
 *
 * @author Akash Shekhar Shrivastava
 * @since 0.1
 */
final class Theme {

  static final Color ACCENT = new Color(0x3DD68C);
  static final Color WARN = new Color(0xFFB020);
  static final Color DSA = new Color(0x1F9D63);
  static final Color FLUORO = new Color(0x2F6FD0);
  static final Color SINGLE = new Color(0x6B7280);
  static final Color UNKNOWN = new Color(0xC2760C);
  static final Color CURVE = new Color(0x4FC3F7);
  static final Color MASK = new Color(0xFF5252);

  private Theme() {}

  /**
   * Adds a few pixels to a widget's preferred width. With fractional font metrics on scaled
   * displays (e.g. 150 %) text can paint slightly wider than measured and get cut to "…".
   */
  static <T extends javax.swing.JComponent> T slack(T c) {
    java.awt.Dimension d = c.getPreferredSize();
    c.setPreferredSize(new java.awt.Dimension(d.width + 10, d.height));
    return c;
  }

  static Color badgeColor(RunType t) {
    return switch (t) {
      case DSA -> DSA;
      case FLUORO -> FLUORO;
      case SINGLE -> SINGLE;
      case UNKNOWN -> UNKNOWN;
    };
  }
}
