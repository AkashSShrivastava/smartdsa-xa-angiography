/*
 * SmartDSA - digital subtraction angiography for X-ray angiography (XA) DICOM
 * Copyright (c) 2026 Akash Shekhar Shrivastava. All rights reserved.
 */
package org.smartdsa.core.classify;

import java.util.Locale;
import org.smartdsa.core.dicom.SeriesInfo;

/**
 * Decides whether a run is a DSA acquisition (subtract) or fluoroscopy (do not subtract).
 *
 * <p>Order of evidence, strongest first:
 *
 * <ol>
 *   <li>Single frame → SINGLE.
 *   <li>Vendor Mask Subtraction Sequence present → DSA.
 *   <li>Keywords in Series Description / Protocol Name ("fluoro" vs "DSA", "angio", "cerebral"…).
 *   <li>Acquisition signature: DSA runs are low frame rate (≤ 7.5 fps), ORIGINAL, LOG; fluoro is
 *       usually ≥ 7.5 fps, often DERIVED or LIN.
 * </ol>
 *
 * @author Akash Shekhar Shrivastava
 * @since 0.1
 */
public final class RunClassifier {

  private static final String[] FLUORO_WORDS = {"fluoro", "roadmap", "road map"};
  private static final String[] DSA_WORDS = {
    "dsa", "subtract", "angio", "cerebral", "carotid", "vertebral", "aortic", "runoff", "cardiac exp",
    "exposure", "acquisition"
  };

  private RunClassifier() {}

  public static Classification classify(SeriesInfo s) {
    if (s.frames() <= 1) {
      return new Classification(RunType.SINGLE, 1.0, "Only one frame");
    }
    if (s.hasMaskSubtractionSequence()) {
      return new Classification(RunType.DSA, 1.0, "Vendor Mask Subtraction Sequence present");
    }
    String text = (" " + s.seriesDescription() + " " + s.protocolName() + " ").toLowerCase(Locale.ROOT);
    for (String w : FLUORO_WORDS) {
      if (text.contains(w)) {
        return new Classification(RunType.FLUORO, 0.95, "Description mentions \"" + w.trim() + "\"");
      }
    }
    for (String w : DSA_WORDS) {
      if (text.contains(w)) {
        return new Classification(RunType.DSA, 0.9, "Description mentions \"" + w.trim() + "\"");
      }
    }
    // No useful text: fall back on the acquisition signature.
    double fps = s.fps();
    int score = 0;
    StringBuilder why = new StringBuilder();
    if (fps > 0 && fps <= 7.5) {
      score += 2;
      why.append(String.format(Locale.ROOT, "%.1f fps (low)", fps));
    } else if (fps > 7.5) {
      score -= 2;
      why.append(String.format(Locale.ROOT, "%.1f fps (high)", fps));
    }
    if (s.isDerived()) {
      score -= 1;
      why.append(", DERIVED");
    }
    if ("LIN".equalsIgnoreCase(s.pixelIntensityRelationship())) {
      score -= 1;
      why.append(", LIN");
    }
    if (s.frames() > 80) {
      score -= 1;
      why.append(", long run");
    }
    if (score >= 1) {
      return new Classification(RunType.DSA, 0.7, why.toString());
    }
    if (score <= -1) {
      return new Classification(RunType.FLUORO, 0.7, why.toString());
    }
    return new Classification(RunType.UNKNOWN, 0.3, why.length() == 0 ? "No evidence" : why.toString());
  }

  /** Result of classification with a human-readable reason (shown in the UI). */
  public record Classification(RunType type, double confidence, String reason) {}
}
