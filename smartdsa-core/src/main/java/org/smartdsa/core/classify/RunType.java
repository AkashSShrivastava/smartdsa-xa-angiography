/*
 * SmartDSA - digital subtraction angiography for X-ray angiography (XA) DICOM
 * Copyright (c) 2026 Akash Shekhar Shrivastava. All rights reserved.
 */
package org.smartdsa.core.classify;

/**
 * What kind of X-ray sequence a series is, and therefore whether it should be subtracted.
 *
 * @author Akash Shekhar Shrivastava
 * @since 0.1
 */
public enum RunType {
  DSA("DSA", "Angiography run – subtraction recommended", true),
  FLUORO("FLUORO", "Fluoroscopy run – view unsubtracted", false),
  SINGLE("SINGLE", "Single frame – nothing to subtract", false),
  UNKNOWN("?", "Unknown – check manually", false);

  private final String badge;
  private final String description;
  private final boolean subtract;

  RunType(String badge, String description, boolean subtract) {
    this.badge = badge;
    this.description = description;
    this.subtract = subtract;
  }

  public String badge() {
    return badge;
  }

  public String description() {
    return description;
  }

  /** True if subtraction should be switched on by default. */
  public boolean subtractByDefault() {
    return subtract;
  }
}
