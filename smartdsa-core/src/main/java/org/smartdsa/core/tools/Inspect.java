/*
 * SmartDSA - digital subtraction angiography for X-ray angiography (XA) DICOM
 * Copyright (c) 2026 Akash Shekhar Shrivastava. All rights reserved.
 */
package org.smartdsa.core.tools;

import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import org.smartdsa.core.classify.RunClassifier;
import org.smartdsa.core.classify.RunType;
import org.smartdsa.core.dicom.DicomScanner;
import org.smartdsa.core.dicom.FrameStack;
import org.smartdsa.core.dicom.SeriesInfo;
import org.smartdsa.core.dsa.MaskSelector;

/**
 * Command-line check: {@code Inspect <folder>} prints classification and auto-mask per run as CSV.
 * Prints no patient identifiers.
 *
 * @author Akash Shekhar Shrivastava
 * @since 0.1
 */
public final class Inspect {

  public static void main(String[] args) throws Exception {
    if (args.length < 1) {
      System.err.println("usage: Inspect <dicom-folder> [--no-mask]");
      System.exit(1);
    }
    boolean doMask = !(args.length > 1 && args[1].equals("--no-mask"));
    List<SeriesInfo> all = DicomScanner.scan(Path.of(args[0]), null);
    System.out.println("series,frames,size,fps,type,reason,mask,arrival,peak,method,ms");
    for (SeriesInfo s : all) {
      RunClassifier.Classification c = RunClassifier.classify(s);
      String maskCols = ",,,,";
      if (doMask && c.type() == RunType.DSA && s.canLoadPixels()) {
        long t = System.currentTimeMillis();
        FrameStack st = FrameStack.load(s);
        MaskSelector.MaskResult m = MaskSelector.select(st);
        maskCols = m.maskFrame() + "," + m.arrivalFrame() + "," + m.peakFrame() + ","
            + m.method() + "," + (System.currentTimeMillis() - t);
      }
      System.out.printf(Locale.ROOT, "%s,%d,%dx%d,%.1f,%s,%s,%s%n",
          s.seriesNumber() > 0 ? "S" + s.seriesNumber() : "I" + s.instanceNumber(),
          s.frames(), s.columns(), s.rows(), s.fps(), c.type(), c.reason().replace(',', ';'), maskCols);
    }
  }
}
