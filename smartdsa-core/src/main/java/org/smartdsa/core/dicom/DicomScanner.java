/*
 * SmartDSA - digital subtraction angiography for X-ray angiography (XA) DICOM
 * Copyright (c) 2026 Akash Shekhar Shrivastava. All rights reserved.
 */
package org.smartdsa.core.dicom;

import java.io.BufferedInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.function.Consumer;
import java.util.stream.Stream;
import org.dcm4che3.data.Attributes;
import org.dcm4che3.data.Sequence;
import org.dcm4che3.data.Tag;
import org.dcm4che3.io.DicomInputStream;

/**
 * Reads DICOM headers (stopping before pixel data) for a single file or a whole folder tree.
 *
 * @author Akash Shekhar Shrivastava
 * @since 0.1
 */
public final class DicomScanner {

  private DicomScanner() {}

  /** Scan a file or folder recursively. Non-DICOM files are silently skipped. */
  public static List<SeriesInfo> scan(Path root, Consumer<String> progress) throws IOException {
    List<Path> files;
    if (Files.isDirectory(root)) {
      try (Stream<Path> s = Files.walk(root)) {
        files = s.filter(Files::isRegularFile).filter(DicomScanner::looksLikeDicom).toList();
      }
    } else {
      files = List.of(root);
    }
    List<SeriesInfo> out = new ArrayList<>();
    int i = 0;
    for (Path f : files) {
      i++;
      if (progress != null) {
        progress.accept("Reading header " + i + " / " + files.size());
      }
      try {
        SeriesInfo info = readHeader(f);
        if (info != null && info.rows() > 0) {
          out.add(info);
        }
      } catch (Exception e) {
        // not a readable DICOM image — skip
      }
    }
    out.sort(
        Comparator.comparing((SeriesInfo s) -> nz(s.patientId()))
            .thenComparing(s -> nz(s.studyInstanceUid()))
            .thenComparingInt(SeriesInfo::seriesNumber)
            .thenComparing(s -> nz(s.acquisitionTime()))
            .thenComparingInt(SeriesInfo::instanceNumber));
    return out;
  }

  private static String nz(String s) {
    return s == null ? "" : s;
  }

  /** Cheap pre-filter: extension, or the "DICM" magic at offset 128. */
  static boolean looksLikeDicom(Path p) {
    String n = p.getFileName().toString().toLowerCase();
    if (n.endsWith(".dcm") || n.endsWith(".dicom")) {
      return true;
    }
    if (n.contains(".") && !n.matches(".*\\.\\d+$")) {
      return false; // has some other extension (.mp4, .txt, ...)
    }
    try (InputStream in = Files.newInputStream(p)) {
      byte[] b = in.readNBytes(132);
      return b.length == 132 && b[128] == 'D' && b[129] == 'I' && b[130] == 'C' && b[131] == 'M';
    } catch (IOException e) {
      return false;
    }
  }

  public static SeriesInfo readHeader(Path file) throws IOException {
    try (DicomInputStream dis =
        new DicomInputStream(new BufferedInputStream(Files.newInputStream(file), 64 * 1024))) {
      Attributes fmi = dis.readFileMetaInformation();
      Attributes a = dis.readDatasetUntilPixelData();
      boolean hasPixels = dis.tag() == Tag.PixelData;
      long offset = hasPixels ? dis.getPosition() : -1;
      long length = hasPixels ? dis.unsignedLength() : -1;
      boolean compressed = hasPixels && dis.length() == -1;

      String ts = fmi != null ? fmi.getString(Tag.TransferSyntaxUID, "") : "";
      boolean bigEndian = "1.2.840.10008.1.2.2".equals(ts);

      Sequence maskSeq = a.getSequence(Tag.MaskSubtractionSequence);
      int[] vendorMask = null;
      if (maskSeq != null && !maskSeq.isEmpty()) {
        vendorMask = maskSeq.get(0).getInts(Tag.MaskFrameNumbers);
      }

      return new SeriesInfo(
          file,
          a.getString(Tag.SOPInstanceUID, ""),
          a.getString(Tag.SeriesInstanceUID, ""),
          a.getString(Tag.StudyInstanceUID, ""),
          a.getString(Tag.PatientName, ""),
          a.getString(Tag.PatientID, ""),
          a.getString(Tag.StudyDate, ""),
          a.getString(Tag.Modality, ""),
          a.getString(Tag.Manufacturer, ""),
          a.getString(Tag.SeriesDescription, ""),
          a.getString(Tag.ProtocolName, ""),
          a.getStrings(Tag.ImageType),
          a.getString(Tag.PixelIntensityRelationship, ""),
          a.getString(Tag.PhotometricInterpretation, "MONOCHROME2"),
          a.getInt(Tag.SeriesNumber, 0),
          a.getInt(Tag.InstanceNumber, 0),
          a.getString(Tag.AcquisitionTime, a.getString(Tag.ContentTime, "")),
          a.getInt(Tag.Rows, 0),
          a.getInt(Tag.Columns, 0),
          a.getInt(Tag.NumberOfFrames, 1),
          a.getInt(Tag.BitsAllocated, 8),
          a.getInt(Tag.BitsStored, a.getInt(Tag.BitsAllocated, 8)),
          a.getInt(Tag.PixelRepresentation, 0) == 1,
          frameTime(a),
          a.getDouble(Tag.WindowCenter, Double.NaN),
          a.getDouble(Tag.WindowWidth, Double.NaN),
          maskSeq != null && !maskSeq.isEmpty(),
          vendorMask,
          offset,
          length,
          bigEndian,
          compressed);
    }
  }

  private static double frameTime(Attributes a) {
    double ft = a.getDouble(Tag.FrameTime, 0);
    if (ft > 0) {
      return ft;
    }
    double rate = a.getDouble(Tag.RecommendedDisplayFrameRate, 0);
    if (rate <= 0) {
      rate = a.getDouble(Tag.CineRate, 0);
    }
    return rate > 0 ? 1000.0 / rate : 0;
  }
}
