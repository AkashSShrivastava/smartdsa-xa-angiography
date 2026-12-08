/*
 * SmartDSA - digital subtraction angiography for X-ray angiography (XA) DICOM
 * Copyright (c) 2026 Akash Shekhar Shrivastava. All rights reserved.
 */
package org.smartdsa.app;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.Toolkit;
import java.awt.datatransfer.DataFlavor;
import java.awt.event.ActionEvent;
import java.awt.event.InputEvent;
import java.awt.event.KeyEvent;
import java.awt.image.BufferedImage;
import java.io.File;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.concurrent.ExecutionException;
import java.util.prefs.Preferences;
import javax.swing.AbstractAction;
import javax.swing.BorderFactory;
import javax.swing.InputMap;
import javax.swing.JButton;
import javax.swing.JCheckBoxMenuItem;
import javax.swing.JComponent;
import javax.swing.JFileChooser;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JMenu;
import javax.swing.JMenuBar;
import javax.swing.JMenuItem;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JProgressBar;
import javax.swing.JSplitPane;
import javax.swing.JToolBar;
import javax.swing.KeyStroke;
import javax.swing.SwingWorker;
import javax.swing.TransferHandler;
import javax.swing.filechooser.FileNameExtensionFilter;
import org.smartdsa.core.classify.RunClassifier;
import org.smartdsa.core.classify.RunType;
import org.smartdsa.core.dicom.DicomScanner;
import org.smartdsa.core.dicom.FrameStack;
import org.smartdsa.core.dicom.SeriesInfo;
import org.smartdsa.core.dsa.DsaParams;
import org.smartdsa.core.dsa.DsaRenderer;
import org.smartdsa.core.dsa.MaskSelector;
import org.smartdsa.core.dsa.MaskStrategy;
import org.smartdsa.core.export.ImageExporter;

/**
 * Main window: series list | image + cine bar | subtraction controls.
 *
 * @author Akash Shekhar Shrivastava
 * @since 0.1
 */
final class MainFrame extends JFrame {

  private static final String APP = "SmartDSA";
  private final Preferences prefs = Preferences.userNodeForPackage(MainFrame.class);

  private final ViewerController ctl = new ViewerController();
  private final ImageCanvas canvas = new ImageCanvas(ctl);
  private final SeriesListPanel seriesPanel = new SeriesListPanel(this::openSeries);
  private final DsaPanel dsaPanel = new DsaPanel(ctl);
  private final PlaybackBar playback = new PlaybackBar(ctl);
  private final JLabel patientLabel = new JLabel(" ");
  private final JLabel status = new JLabel("Ready");
  private final JProgressBar progress = new JProgressBar();
  private final JCheckBoxMenuItem hideIdentity = new JCheckBoxMenuItem("Hide patient identity", true);

  private List<SeriesEntry> entries = new ArrayList<>();
  private SwingWorker<?, ?> thumbWorker;
  private int loadToken;

  MainFrame() {
    super(APP);
    setDefaultCloseOperation(EXIT_ON_CLOSE);
    setMinimumSize(new Dimension(1100, 700));
    hideIdentity.setSelected(prefs.getBoolean("hideIdentity", true));

    JPanel center = new JPanel(new BorderLayout());
    patientLabel.setBorder(BorderFactory.createEmptyBorder(6, 10, 6, 10));
    patientLabel.setFont(patientLabel.getFont().deriveFont(Font.BOLD, 13f));
    center.add(patientLabel, BorderLayout.NORTH);
    center.add(canvas, BorderLayout.CENTER);
    center.add(playback, BorderLayout.SOUTH);

    JSplitPane right = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT, center, dsaPanel);
    right.setResizeWeight(1.0);
    right.setContinuousLayout(true);
    JSplitPane main = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT, seriesPanel, right);
    main.setResizeWeight(0.0);
    main.setContinuousLayout(true);

    JPanel statusBar = new JPanel(new BorderLayout(8, 0));
    statusBar.setBorder(BorderFactory.createEmptyBorder(3, 8, 3, 8));
    statusBar.add(status, BorderLayout.CENTER);
    progress.setPreferredSize(new Dimension(180, 14));
    progress.setVisible(false);
    statusBar.add(progress, BorderLayout.EAST);

    getContentPane().add(buildToolBar(), BorderLayout.NORTH);
    getContentPane().add(main, BorderLayout.CENTER);
    getContentPane().add(statusBar, BorderLayout.SOUTH);
    setJMenuBar(buildMenu());
    installKeys();
    installDrop();
    seriesPanel.setHideIdentity(hideIdentity.isSelected());

    ctl.addListener(c -> {
      if (c == ViewerController.Change.SERIES) {
        updatePatientLabel();
      }
    });
    updatePatientLabel();
    pack();
    setSize(1500, 920);
    setLocationRelativeTo(null);
  }

  // ------------------------------------------------------------------ UI building

  private JToolBar buildToolBar() {
    JToolBar tb = new JToolBar();
    tb.setFloatable(false);
    tb.add(toolButton("📂 Open folder", "Open a folder with DICOM files (Ctrl+O)", e -> chooseFolder()));
    tb.add(toolButton("📄 Open file", "Open a single DICOM file", e -> chooseFile()));
    tb.addSeparator();
    tb.add(toolButton("⇄ Subtraction", "Toggle subtraction (S)", e -> ctl.setSubtract(!ctl.params().subtract)));
    tb.add(toolButton("⌖ Smart mask", "Mask = last frame before contrast (A).  F = first frame", e -> ctl.smartMask()));
    tb.add(toolButton("≋ Motion corr.", "Automatic motion correction on/off (T)", e -> { if (ctl.hasImage()) ctl.setAutoMotion(!ctl.params().autoMotion); }));
    tb.add(toolButton("◐ Auto contrast", "Auto contrast (C)", e -> ctl.autoContrast()));
    tb.addSeparator();
    tb.add(toolButton("🎞 Export GIF", "Export the run as an animated GIF (for slides)", e -> exportGif()));
    tb.add(toolButton("🖼 Export PNG", "Export the current frame as PNG (Ctrl+E)", e -> exportPng()));
    tb.addSeparator();
    tb.add(toolButton("? Shortcuts", "Keyboard and mouse shortcuts (F1)", e -> showHelp()));
    return tb;
  }

  private static JButton toolButton(String text, String tip, java.awt.event.ActionListener l) {
    JButton b = new JButton(text);
    b.setToolTipText(tip);
    b.setFocusable(false);
    b.addActionListener(l);
    return b;
  }

  private JMenuBar buildMenu() {
    JMenuBar mb = new JMenuBar();
    JMenu file = new JMenu("File");
    file.add(item("Open folder…", KeyStroke.getKeyStroke(KeyEvent.VK_O, InputEvent.CTRL_DOWN_MASK), e -> chooseFolder()));
    file.add(item("Open file…", null, e -> chooseFile()));
    file.addSeparator();
    file.add(item("Export current frame (PNG)…", KeyStroke.getKeyStroke(KeyEvent.VK_E, InputEvent.CTRL_DOWN_MASK), e -> exportPng()));
    file.add(item("Export run as animated GIF…", KeyStroke.getKeyStroke(KeyEvent.VK_E, InputEvent.CTRL_DOWN_MASK | InputEvent.SHIFT_DOWN_MASK), e -> exportGif()));
    file.add(item("Export run as PNG sequence…", null, e -> exportPngSequence()));
    file.addSeparator();
    file.add(item("Exit", null, e -> dispose()));
    mb.add(file);

    JMenu view = new JMenu("View");
    hideIdentity.addActionListener(e -> {
      prefs.putBoolean("hideIdentity", hideIdentity.isSelected());
      seriesPanel.setHideIdentity(hideIdentity.isSelected());
      updatePatientLabel();
    });
    view.add(hideIdentity);
    JCheckBoxMenuItem overlay = new JCheckBoxMenuItem("Show text overlay", true);
    overlay.setAccelerator(KeyStroke.getKeyStroke(KeyEvent.VK_O, 0));
    overlay.addActionListener(e -> canvas.setShowOverlay(overlay.isSelected()));
    view.add(overlay);
    JCheckBoxMenuItem autoPlay = new JCheckBoxMenuItem("Auto-play when a run opens", prefs.getBoolean("autoPlay", true));
    ctl.setAutoPlay(autoPlay.isSelected());
    autoPlay.addActionListener(e -> {
      ctl.setAutoPlay(autoPlay.isSelected());
      prefs.putBoolean("autoPlay", autoPlay.isSelected());
    });
    view.add(autoPlay);
    view.add(item("Fit image to window", KeyStroke.getKeyStroke(KeyEvent.VK_R, 0), e -> canvas.resetView()));
    mb.add(view);

    JMenu settings = new JMenu("Settings");
    JMenu maskMenu = new JMenu("Default mask for new runs");
    javax.swing.ButtonGroup mg = new javax.swing.ButtonGroup();
    MaskStrategy saved = MaskStrategy.valueOf(prefs.get("maskStrategy", MaskStrategy.FIRST_FRAME.name()));
    ctl.setMaskStrategy(saved);
    for (MaskStrategy s : MaskStrategy.values()) {
      String text = s == MaskStrategy.FIRST_FRAME
          ? "First frame (clinical default)" : "Smart – last frame before contrast";
      javax.swing.JRadioButtonMenuItem mi = new javax.swing.JRadioButtonMenuItem(text, s == saved);
      mi.addActionListener(e -> {
        ctl.setMaskStrategy(s);
        prefs.put("maskStrategy", s.name());
        status.setText("New runs will use: " + text + "  (already opened runs keep their mask)");
      });
      mg.add(mi);
      maskMenu.add(mi);
    }
    settings.add(maskMenu);
    JCheckBoxMenuItem motionDefault = new JCheckBoxMenuItem("Automatic motion correction for new runs",
        prefs.getBoolean("autoMotion", true));
    ctl.setAutoMotionDefault(motionDefault.isSelected());
    motionDefault.addActionListener(e -> {
      ctl.setAutoMotionDefault(motionDefault.isSelected());
      prefs.putBoolean("autoMotion", motionDefault.isSelected());
    });
    settings.add(motionDefault);
    mb.add(settings);

    JMenu help = new JMenu("Help");
    help.add(item("Keyboard & mouse shortcuts", KeyStroke.getKeyStroke(KeyEvent.VK_F1, 0), e -> showHelp()));
    help.add(item("About SmartDSA", null, e -> showAbout()));
    mb.add(help);
    return mb;
  }

  private static JMenuItem item(String text, KeyStroke ks, java.awt.event.ActionListener l) {
    JMenuItem i = new JMenuItem(text);
    if (ks != null) {
      i.setAccelerator(ks);
    }
    i.addActionListener(l);
    return i;
  }

  private void installKeys() {
    JComponent root = getRootPane();
    InputMap im = root.getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW);
    bind(root, im, KeyEvent.VK_SPACE, 0, "play", ctl::togglePlay);
    bind(root, im, KeyEvent.VK_RIGHT, 0, "next", () -> { ctl.stop(); ctl.step(1); });
    bind(root, im, KeyEvent.VK_LEFT, 0, "prev", () -> { ctl.stop(); ctl.step(-1); });
    bind(root, im, KeyEvent.VK_HOME, 0, "first", () -> { ctl.stop(); ctl.setFrame(0); });
    bind(root, im, KeyEvent.VK_END, 0, "last", () -> { ctl.stop(); ctl.setFrame(ctl.frames() - 1); });
    bind(root, im, KeyEvent.VK_S, 0, "sub", () -> { if (ctl.hasImage()) ctl.setSubtract(!ctl.params().subtract); });
    bind(root, im, KeyEvent.VK_M, 0, "mask", ctl::useCurrentFrameAsMask);
    bind(root, im, KeyEvent.VK_A, 0, "auto", ctl::smartMask);
    bind(root, im, KeyEvent.VK_F, 0, "firstMask", ctl::firstFrameMask);
    bind(root, im, KeyEvent.VK_T, 0, "motion", () -> { if (ctl.hasImage()) ctl.setAutoMotion(!ctl.params().autoMotion); });
    bind(root, im, KeyEvent.VK_C, 0, "contrast", ctl::autoContrast);
    bind(root, im, KeyEvent.VK_I, 0, "invert", () -> { if (ctl.hasImage()) ctl.setInvert(!ctl.params().invert); });
    bind(root, im, KeyEvent.VK_PAGE_DOWN, 0, "nextRun", () -> seriesPanel.move(1));
    bind(root, im, KeyEvent.VK_PAGE_UP, 0, "prevRun", () -> seriesPanel.move(-1));
    int alt = InputEvent.ALT_DOWN_MASK;
    bind(root, im, KeyEvent.VK_LEFT, alt, "shL", () -> ctl.nudgeShift(-0.5, 0));
    bind(root, im, KeyEvent.VK_RIGHT, alt, "shR", () -> ctl.nudgeShift(0.5, 0));
    bind(root, im, KeyEvent.VK_UP, alt, "shU", () -> ctl.nudgeShift(0, -0.5));
    bind(root, im, KeyEvent.VK_DOWN, alt, "shD", () -> ctl.nudgeShift(0, 0.5));
    // keep the series list from swallowing frame keys
    InputMap li = seriesPanel.seriesList().getInputMap(JComponent.WHEN_FOCUSED);
    for (int k : new int[] {KeyEvent.VK_LEFT, KeyEvent.VK_RIGHT, KeyEvent.VK_SPACE, KeyEvent.VK_HOME, KeyEvent.VK_END,
        KeyEvent.VK_PAGE_UP, KeyEvent.VK_PAGE_DOWN, KeyEvent.VK_A, KeyEvent.VK_F, KeyEvent.VK_T, KeyEvent.VK_C, KeyEvent.VK_I, KeyEvent.VK_M, KeyEvent.VK_S}) {
      li.put(KeyStroke.getKeyStroke(k, 0), "none");
    }
  }

  private static void bind(JComponent root, InputMap im, int key, int mods, String name, Runnable r) {
    im.put(KeyStroke.getKeyStroke(key, mods), name);
    root.getActionMap().put(name, new AbstractAction() {
      @Override
      public void actionPerformed(ActionEvent e) {
        r.run();
      }
    });
  }

  private void installDrop() {
    setTransferHandler(new TransferHandler() {
      @Override
      public boolean canImport(TransferSupport s) {
        return s.isDataFlavorSupported(DataFlavor.javaFileListFlavor);
      }

      @Override
      @SuppressWarnings("unchecked")
      public boolean importData(TransferSupport s) {
        try {
          List<File> files = (List<File>) s.getTransferable().getTransferData(DataFlavor.javaFileListFlavor);
          if (!files.isEmpty()) {
            openPath(files.get(0).toPath());
            return true;
          }
        } catch (Exception ex) {
          error("Could not open dropped item", ex);
        }
        return false;
      }
    });
  }

  // ------------------------------------------------------------------ opening

  private void chooseFolder() {
    JFileChooser fc = new JFileChooser(prefs.get("lastDir", null));
    fc.setDialogTitle("Open folder with DICOM files");
    fc.setFileSelectionMode(JFileChooser.DIRECTORIES_ONLY);
    if (fc.showOpenDialog(this) == JFileChooser.APPROVE_OPTION) {
      openPath(fc.getSelectedFile().toPath());
    }
  }

  private void chooseFile() {
    JFileChooser fc = new JFileChooser(prefs.get("lastDir", null));
    fc.setDialogTitle("Open DICOM file");
    fc.setFileFilter(new FileNameExtensionFilter("DICOM (*.dcm)", "dcm", "dicom"));
    fc.setAcceptAllFileFilterUsed(true);
    if (fc.showOpenDialog(this) == JFileChooser.APPROVE_OPTION) {
      openPath(fc.getSelectedFile().toPath());
    }
  }

  void openPath(Path path) {
    File f = path.toFile();
    prefs.put("lastDir", (f.isDirectory() ? f : f.getParentFile()).getAbsolutePath());
    if (thumbWorker != null) {
      thumbWorker.cancel(true);
    }
    ctl.close();
    busy("Scanning " + f.getName() + " …");
    new SwingWorker<List<SeriesInfo>, String>() {
      @Override
      protected List<SeriesInfo> doInBackground() throws Exception {
        return DicomScanner.scan(path, this::publish);
      }

      @Override
      protected void process(List<String> chunks) {
        status.setText(chunks.get(chunks.size() - 1));
      }

      @Override
      protected void done() {
        idle();
        try {
          showSeries(get());
        } catch (Exception ex) {
          error("Could not read " + f.getName(), ex);
        }
      }
    }.execute();
  }

  private void showSeries(List<SeriesInfo> infos) {
    entries = new ArrayList<>();
    String lastKey = null;
    int idx = 0;
    for (SeriesInfo s : infos) {
      SeriesEntry e = new SeriesEntry(s, RunClassifier.classify(s), ++idx);
      String key = s.patientId() + "|" + s.studyInstanceUid();
      if (!Objects.equals(key, lastKey)) {
        e.groupTitle = s.patientName().replace('^', ' ').trim() + " · " + s.patientId() + " | " + formatDate(s.studyDate());
        lastKey = key;
      }
      entries.add(e);
    }
    seriesPanel.setEntries(entries);
    if (entries.isEmpty()) {
      status.setText("No DICOM images found.");
      JOptionPane.showMessageDialog(this, "No DICOM images were found in this location.", APP, JOptionPane.INFORMATION_MESSAGE);
      return;
    }
    long dsa = entries.stream().filter(e -> e.cls.type() == RunType.DSA).count();
    status.setText(entries.size() + " runs loaded · " + dsa + " need subtraction (DSA)");
    loadThumbnails();
    seriesPanel.selectFirst(RunType.DSA);
  }

  private void loadThumbnails() {
    List<SeriesEntry> todo = new ArrayList<>(entries);
    thumbWorker = new SwingWorker<Void, Void>() {
      @Override
      protected Void doInBackground() {
        int i = 0;
        for (SeriesEntry e : todo) {
          if (isCancelled()) {
            return null;
          }
          try {
            if (e.info.canLoadPixels()) {
              int n = e.info.frames();
              int f = e.cls.type() == RunType.DSA ? (n * 2) / 3 : n / 2;
              FrameStack one = FrameStack.loadRange(e.info, f, 1);
              DsaParams p = new DsaParams();
              double[] w = DsaRenderer.defaultWindow(one);
              p.windowCenter = w[0];
              p.windowWidth = w[1];
              byte[] px = new DsaRenderer(one).render(0, p, null);
              e.thumbnail = scale(ImageExporter.toImage(px, one.width(), one.height()), 64);
            }
          } catch (Exception ex) {
            // leave without thumbnail
          }
          if (++i % 6 == 0) {
            publish();
          }
        }
        return null;
      }

      @Override
      protected void process(List<Void> chunks) {
        seriesPanel.thumbnailsUpdated();
      }

      @Override
      protected void done() {
        seriesPanel.thumbnailsUpdated();
      }
    };
    thumbWorker.execute();
  }

  private static BufferedImage scale(BufferedImage src, int size) {
    double s = Math.min(size / (double) src.getWidth(), size / (double) src.getHeight());
    int w = Math.max(1, (int) (src.getWidth() * s));
    int h = Math.max(1, (int) (src.getHeight() * s));
    BufferedImage out = new BufferedImage(w, h, BufferedImage.TYPE_BYTE_GRAY);
    java.awt.Graphics2D g = out.createGraphics();
    g.setRenderingHint(java.awt.RenderingHints.KEY_INTERPOLATION, java.awt.RenderingHints.VALUE_INTERPOLATION_BILINEAR);
    g.drawImage(src, 0, 0, w, h, null);
    g.dispose();
    return out;
  }

  private void openSeries(SeriesEntry e) {
    if (!e.info.canLoadPixels()) {
      status.setText("Cannot display this run: " + (e.info.compressed()
          ? "compressed pixel data is not supported yet." : "no readable pixel data."));
      return;
    }
    int token = ++loadToken;
    ctl.stop();
    busy("Loading #" + e.index + " (" + e.info.frames() + " frames) …");
    new SwingWorker<FrameStack, Void>() {
      @Override
      protected FrameStack doInBackground() throws Exception {
        FrameStack s = FrameStack.load(e.info);
        boolean wantMask = e.cls.type() == RunType.DSA || e.cls.type() == RunType.UNKNOWN || s.frames() <= 120;
        if (e.mask == null && s.frames() > 1 && wantMask) {
          e.mask = MaskSelector.select(s);
        }
        return s;
      }

      @Override
      protected void done() {
        if (token != loadToken) {
          return; // user already picked another run
        }
        idle();
        try {
          FrameStack s = get();
          ctl.open(e, s);
          String maskInfo = "";
          if (e.cls.type() == RunType.DSA) {
            maskInfo = " · mask = frame " + (ctl.params().maskFrame + 1) + " (" + e.maskSource.label + ")";
            if (e.mask != null && e.mask.contrastDetected()) {
              maskInfo += " · contrast arrives at frame " + (e.mask.arrivalFrame() + 1);
            }
          }
          status.setText("#" + e.index + " · " + e.cls.type().description() + maskInfo);
          canvas.requestFocusInWindow();
        } catch (InterruptedException | ExecutionException ex) {
          error("Could not load run #" + e.index, ex);
        } catch (OutOfMemoryError oom) {
          error("Not enough memory for this run. Start SmartDSA with more memory (-Xmx).", null);
        }
      }
    }.execute();
  }

  private void updatePatientLabel() {
    SeriesEntry e = ctl.entry();
    if (e == null) {
      patientLabel.setText(entries.isEmpty() ? "No study open" : "Select a run on the left");
      patientLabel.setForeground(Color.GRAY);
      return;
    }
    SeriesInfo s = e.info;
    String who = hideIdentity.isSelected()
        ? "Patient: hidden"
        : "Patient: " + s.patientName().replace('^', ' ').trim() + "   ID: " + s.patientId();
    patientLabel.setText(who + "    Study: " + formatDate(s.studyDate()) + "    " + s.manufacturer()
        + " " + s.modality() + "    Run #" + e.index);
    patientLabel.setForeground(null);
  }

  private static String formatDate(String d) {
    return d != null && d.length() == 8 ? d.substring(0, 4) + "-" + d.substring(4, 6) + "-" + d.substring(6) : (d == null ? "" : d);
  }

  // ------------------------------------------------------------------ export

  private String baseName() {
    SeriesEntry e = ctl.entry();
    String num = e.info.seriesNumber() > 0 ? "S" + e.info.seriesNumber() : "run" + e.index;
    return num + (ctl.params().subtract ? "_subtracted" : "_original");
  }

  private File chooseSave(String title, String name, String ext, boolean dir) {
    JFileChooser fc = new JFileChooser(prefs.get("exportDir", System.getProperty("user.home")));
    fc.setDialogTitle(title);
    if (dir) {
      fc.setFileSelectionMode(JFileChooser.DIRECTORIES_ONLY);
    } else {
      fc.setSelectedFile(new File(fc.getCurrentDirectory(), name + "." + ext));
    }
    if (fc.showSaveDialog(this) != JFileChooser.APPROVE_OPTION) {
      return null;
    }
    File f = fc.getSelectedFile();
    if (!dir && !f.getName().toLowerCase(Locale.ROOT).endsWith("." + ext)) {
      f = new File(f.getParentFile(), f.getName() + "." + ext);
    }
    prefs.put("exportDir", (dir ? f : f.getParentFile()).getAbsolutePath());
    return f;
  }

  private void exportPng() {
    if (!ctl.hasImage()) {
      return;
    }
    File f = chooseSave("Export current frame", baseName() + "_f" + (ctl.frame() + 1), "png", false);
    if (f == null) {
      return;
    }
    try {
      FrameStack s = ctl.stack();
      ImageExporter.writePng(ctl.render(ctl.frame(), null), s.width(), s.height(), f);
      status.setText("Saved " + f.getAbsolutePath());
    } catch (Exception ex) {
      error("Export failed", ex);
    }
  }

  private void exportGif() {
    if (!ctl.hasImage() || ctl.frames() < 2) {
      return;
    }
    File f = chooseSave("Export run as animated GIF", baseName(), "gif", false);
    if (f != null) {
      exportFrames(f, true);
    }
  }

  private void exportPngSequence() {
    if (!ctl.hasImage()) {
      return;
    }
    File dir = chooseSave("Choose a folder for the PNG frames", baseName(), "png", true);
    if (dir != null) {
      exportFrames(new File(dir, baseName()), false);
    }
  }

  /** Renders every frame with a private renderer (thread-safe) and writes GIF or PNG files. */
  private void exportFrames(File target, boolean gif) {
    FrameStack s = ctl.stack();
    DsaParams p = ctl.params().copy();
    int delay = (int) Math.round(1000.0 / ctl.playFps());
    busy("Exporting …");
    progress.setIndeterminate(false);
    progress.setMaximum(s.frames());
    new SwingWorker<File, Integer>() {
      @Override
      protected File doInBackground() throws Exception {
        DsaRenderer r = new DsaRenderer(s);
        List<byte[]> frames = new ArrayList<>();
        if (!gif && !target.exists() && !target.mkdirs()) {
          throw new java.io.IOException("Cannot create " + target);
        }
        for (int i = 0; i < s.frames(); i++) {
          byte[] px = r.render(i, p, null);
          if (gif) {
            frames.add(px);
          } else {
            ImageExporter.writePng(px, s.width(), s.height(), new File(target, String.format(Locale.ROOT, "frame_%03d.png", i + 1)));
          }
          publish(i + 1);
        }
        if (gif) {
          ImageExporter.writeGif(frames, s.width(), s.height(), delay, target);
        }
        return target;
      }

      @Override
      protected void process(List<Integer> chunks) {
        progress.setValue(chunks.get(chunks.size() - 1));
      }

      @Override
      protected void done() {
        idle();
        try {
          status.setText("Saved " + get().getAbsolutePath());
        } catch (Exception ex) {
          error("Export failed", ex);
        }
      }
    }.execute();
  }

  // ------------------------------------------------------------------ dialogs / status

  private void busy(String msg) {
    status.setText(msg);
    progress.setIndeterminate(true);
    progress.setVisible(true);
  }

  private void idle() {
    progress.setVisible(false);
    progress.setIndeterminate(false);
  }

  private void error(String msg, Throwable ex) {
    idle();
    Throwable c = ex instanceof ExecutionException && ex.getCause() != null ? ex.getCause() : ex;
    String detail = c == null ? "" : "\n\n" + c.getClass().getSimpleName() + ": " + c.getMessage();
    status.setText(msg);
    Toolkit.getDefaultToolkit().beep();
    JOptionPane.showMessageDialog(this, msg + detail, APP, JOptionPane.ERROR_MESSAGE);
  }

  private void showHelp() {
    String html = """
        <html><body style='width:420px'>
        <h3>Keyboard</h3>
        <table>
        <tr><td><b>Space</b></td><td>Play / pause</td></tr>
        <tr><td><b>← / →</b></td><td>Previous / next frame</td></tr>
        <tr><td><b>Home / End</b></td><td>First / last frame</td></tr>
        <tr><td><b>Page Up / Down</b></td><td>Previous / next run</td></tr>
        <tr><td><b>S</b></td><td>Subtraction on / off</td></tr>
        <tr><td><b>F</b></td><td>Mask = first frame (clinical default)</td></tr>
        <tr><td><b>A</b></td><td>Smart mask (last frame before contrast)</td></tr>
        <tr><td><b>T</b></td><td>Automatic motion correction on / off</td></tr>
        <tr><td><b>M</b></td><td>Use current frame as mask</td></tr>
        <tr><td><b>C</b></td><td>Auto contrast</td></tr>
        <tr><td><b>I</b></td><td>Invert (white / black vessels)</td></tr>
        <tr><td><b>Alt + arrows</b></td><td>Shift mask ½ pixel (motion correction)</td></tr>
        <tr><td><b>O</b></td><td>Text overlay on / off</td></tr>
        <tr><td><b>R</b></td><td>Fit image to window</td></tr>
        <tr><td><b>Ctrl+O</b></td><td>Open folder</td></tr>
        <tr><td><b>Ctrl+E / Ctrl+Shift+E</b></td><td>Export PNG / animated GIF</td></tr>
        </table>
        <h3>Mouse</h3>
        <table>
        <tr><td><b>Wheel</b></td><td>Scroll through frames</td></tr>
        <tr><td><b>Ctrl + wheel</b></td><td>Zoom</td></tr>
        <tr><td><b>Left drag</b></td><td>Pan</td></tr>
        <tr><td><b>Right drag</b></td><td>Contrast ↔ / brightness ↕</td></tr>
        <tr><td><b>Double click</b></td><td>Fit to window</td></tr>
        <tr><td><b>Curve: click / Shift+click</b></td><td>Go to frame / set as mask</td></tr>
        </table></body></html>""";
    JOptionPane.showMessageDialog(this, html, APP + " – shortcuts", JOptionPane.PLAIN_MESSAGE);
  }

  private void showAbout() {
    JOptionPane.showMessageDialog(this, """
        <html><body style='width:380px'>
        <h2>SmartDSA 0.1</h2>
        <p>Digital subtraction angiography viewer for X-ray angiography (XA) DICOM runs.</p>
        <ul>
        <li>Recognises DSA vs fluoroscopy runs automatically</li>
        <li>Finds the mask (pre-contrast) frame automatically</li>
        <li>Log-domain subtraction, mask averaging, pixel shift, landmarking</li>
        </ul>
        <p><b>Research prototype – not for primary diagnosis.</b></p>
        <p>M.Tech dissertation, BITS Pilani (WILP).</p>
        </body></html>""", "About " + APP, JOptionPane.INFORMATION_MESSAGE);
  }
}
