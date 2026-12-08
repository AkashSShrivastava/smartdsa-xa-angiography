/*
 * SmartDSA - digital subtraction angiography for X-ray angiography (XA) DICOM
 * Copyright (c) 2026 Akash Shekhar Shrivastava. All rights reserved.
 */
package org.smartdsa.core.export;

import java.awt.image.BufferedImage;
import java.awt.image.IndexColorModel;
import java.io.File;
import java.io.IOException;
import java.util.List;
import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageTypeSpecifier;
import javax.imageio.ImageWriteParam;
import javax.imageio.ImageWriter;
import javax.imageio.metadata.IIOMetadata;
import javax.imageio.metadata.IIOMetadataNode;
import javax.imageio.stream.ImageOutputStream;

/**
 * Writes rendered 8-bit grey frames as PNG files or an animated GIF (easy to drop into slides).
 *
 * @author Akash Shekhar Shrivastava
 * @since 0.1
 */
public final class ImageExporter {

  private static final IndexColorModel GREY;

  static {
    byte[] g = new byte[256];
    for (int i = 0; i < 256; i++) {
      g[i] = (byte) i;
    }
    GREY = new IndexColorModel(8, 256, g, g, g);
  }

  private ImageExporter() {}

  public static BufferedImage toImage(byte[] grey, int w, int h) {
    BufferedImage im = new BufferedImage(w, h, BufferedImage.TYPE_BYTE_GRAY);
    im.getRaster().setDataElements(0, 0, w, h, grey);
    return im;
  }

  public static void writePng(byte[] grey, int w, int h, File out) throws IOException {
    ImageIO.write(toImage(grey, w, h), "png", out);
  }

  /** Animated, looping GIF. {@code delayMs} is the time per frame. */
  public static void writeGif(List<byte[]> frames, int w, int h, int delayMs, File out) throws IOException {
    ImageWriter writer = ImageIO.getImageWritersBySuffix("gif").next();
    ImageWriteParam param = writer.getDefaultWriteParam();
    ImageTypeSpecifier type = new ImageTypeSpecifier(GREY, GREY.createCompatibleSampleModel(w, h));
    if (out.exists() && !out.delete()) {
      throw new IOException("Cannot overwrite " + out);
    }
    try (ImageOutputStream ios = ImageIO.createImageOutputStream(out)) {
      writer.setOutput(ios);
      writer.prepareWriteSequence(null);
      boolean first = true;
      for (byte[] f : frames) {
        BufferedImage im = new BufferedImage(w, h, BufferedImage.TYPE_BYTE_INDEXED, GREY);
        im.getRaster().setDataElements(0, 0, w, h, f);
        IIOMetadata meta = writer.getDefaultImageMetadata(type, param);
        configure(meta, Math.max(2, Math.round(delayMs / 10f)), first);
        writer.writeToSequence(new IIOImage(im, null, meta), param);
        first = false;
      }
      writer.endWriteSequence();
    } finally {
      writer.dispose();
    }
  }

  private static void configure(IIOMetadata meta, int delayCs, boolean first) throws IOException {
    String fmt = meta.getNativeMetadataFormatName();
    IIOMetadataNode root = (IIOMetadataNode) meta.getAsTree(fmt);
    IIOMetadataNode gce = child(root, "GraphicControlExtension");
    gce.setAttribute("disposalMethod", "none");
    gce.setAttribute("userInputFlag", "FALSE");
    gce.setAttribute("transparentColorFlag", "FALSE");
    gce.setAttribute("delayTime", Integer.toString(delayCs));
    gce.setAttribute("transparentColorIndex", "0");
    if (first) {
      IIOMetadataNode apps = child(root, "ApplicationExtensions");
      IIOMetadataNode app = new IIOMetadataNode("ApplicationExtension");
      app.setAttribute("applicationID", "NETSCAPE");
      app.setAttribute("authenticationCode", "2.0");
      app.setUserObject(new byte[] {1, 0, 0}); // loop forever
      apps.appendChild(app);
    }
    meta.setFromTree(fmt, root);
  }

  private static IIOMetadataNode child(IIOMetadataNode root, String name) {
    for (int i = 0; i < root.getLength(); i++) {
      if (root.item(i).getNodeName().equalsIgnoreCase(name)) {
        return (IIOMetadataNode) root.item(i);
      }
    }
    IIOMetadataNode n = new IIOMetadataNode(name);
    root.appendChild(n);
    return n;
  }
}
