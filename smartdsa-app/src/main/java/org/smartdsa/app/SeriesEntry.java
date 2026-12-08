/*
 * SmartDSA - digital subtraction angiography for X-ray angiography (XA) DICOM
 * Copyright (c) 2026 Akash Shekhar Shrivastava. All rights reserved.
 */
package org.smartdsa.app;

import java.awt.image.BufferedImage;
import org.smartdsa.core.classify.RunClassifier;
import org.smartdsa.core.dicom.SeriesInfo;
import org.smartdsa.core.dsa.DsaParams;
import org.smartdsa.core.dsa.MaskSelector;

/**
 * One row of the series list: header info, classification and the user's settings for it.
 *
 * @author Akash Shekhar Shrivastava
 * @since 0.1
 */
final class SeriesEntry {

  final SeriesInfo info;
  final RunClassifier.Classification cls;
  /** Index in the study (1-based) shown to the user. */
  final int index;

  volatile BufferedImage thumbnail;
  String groupTitle; // non-null on the first entry of a new patient/study

  // Filled the first time the run is opened; kept so switching back restores settings.
  DsaParams params;
  MaskSelector.MaskResult mask;
  MaskSource maskSource = MaskSource.FIRST;
  /** "maskFrame/average" the current auto-motion fields were computed for. */
  String autoShiftKey;
  int lastFrame;

  /** Where the current mask frame came from (shown to the user). */
  enum MaskSource {
    FIRST("first frame"),
    SMART("smart: before contrast"),
    MANUAL("manual");

    final String label;

    MaskSource(String label) {
      this.label = label;
    }
  }

  SeriesEntry(SeriesInfo info, RunClassifier.Classification cls, int index) {
    this.info = info;
    this.cls = cls;
    this.index = index;
  }
}
