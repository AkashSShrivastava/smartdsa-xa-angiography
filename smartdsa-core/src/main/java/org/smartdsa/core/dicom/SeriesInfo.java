/*
 * SmartDSA - digital subtraction angiography for X-ray angiography (XA) DICOM
 * Copyright (c) 2026 Akash Shekhar Shrivastava. All rights reserved.
 */
package org.smartdsa.core.dicom;

import java.nio.file.Path;

/**
 * Header-level description of one DICOM file / multi-frame run. Holds no pixel data, so a whole
 * study can be scanned quickly.
 *
 * @author Akash Shekhar Shrivastava
 * @since 0.1
 */
public record SeriesInfo(
    Path file,
    String sopInstanceUid,
    String seriesInstanceUid,
    String studyInstanceUid,
    String patientName,
    String patientId,
    String studyDate,
    String modality,
    String manufacturer,
    String seriesDescription,
    String protocolName,
    String[] imageType,
    String pixelIntensityRelationship,
    String photometric,
    int seriesNumber,
    int instanceNumber,
    String acquisitionTime,
    int rows,
    int columns,
    int frames,
    int bitsAllocated,
    int bitsStored,
    boolean signed,
    double frameTimeMs,
    double windowCenter,
    double windowWidth,
    boolean hasMaskSubtractionSequence,
    int[] vendorMaskFrames,
    long pixelDataOffset,
    long pixelDataLength,
    boolean bigEndian,
    boolean compressed) {

  /** Frames per second derived from Frame Time, or 0 if unknown. */
  public double fps() {
    return frameTimeMs > 0 ? 1000.0 / frameTimeMs : 0;
  }

  public int frameSizeBytes() {
    return rows * columns * (bitsAllocated / 8);
  }

  public boolean isMonochrome1() {
    return "MONOCHROME1".equalsIgnoreCase(photometric);
  }

  public boolean isLogData() {
    return pixelIntensityRelationship == null
        || pixelIntensityRelationship.isBlank()
        || "LOG".equalsIgnoreCase(pixelIntensityRelationship);
  }

  public boolean isDerived() {
    return imageType != null && imageType.length > 0 && "DERIVED".equalsIgnoreCase(imageType[0]);
  }

  public boolean canLoadPixels() {
    return !compressed
        && pixelDataOffset > 0
        && rows > 0
        && columns > 0
        && (bitsAllocated == 8 || bitsAllocated == 16);
  }

  /** Short label used in lists: "S12 · Cerebral 6 fps Normal". */
  public String label() {
    String desc = seriesDescription != null && !seriesDescription.isBlank()
        ? seriesDescription
        : (protocolName != null ? protocolName : "");
    String num = seriesNumber > 0 ? "S" + seriesNumber : file.getFileName().toString();
    return desc.isBlank() ? num : num + " · " + desc;
  }
}
