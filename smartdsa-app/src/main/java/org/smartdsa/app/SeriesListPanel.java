/*
 * SmartDSA - digital subtraction angiography for X-ray angiography (XA) DICOM
 * Copyright (c) 2026 Akash Shekhar Shrivastava. All rights reserved.
 */
package org.smartdsa.app;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;
import javax.swing.BorderFactory;
import javax.swing.ButtonGroup;
import javax.swing.DefaultListModel;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JToggleButton;
import javax.swing.ListCellRenderer;
import javax.swing.ListSelectionModel;
import org.smartdsa.core.classify.RunType;

/**
 * Left-hand list of runs with thumbnail, type badge and a DSA / Fluoro filter.
 *
 * @author Akash Shekhar Shrivastava
 * @since 0.1
 */
final class SeriesListPanel extends JPanel {

  private final DefaultListModel<SeriesEntry> model = new DefaultListModel<>();
  private final JList<SeriesEntry> list = new JList<>(model);
  private final JLabel summary = new JLabel(" ");
  private List<SeriesEntry> all = new ArrayList<>();
  private RunType filter; // null = all
  private boolean hideIdentity = true;

  SeriesListPanel(Consumer<SeriesEntry> onSelect) {
    super(new BorderLayout());
    setPreferredSize(new Dimension(270, 600));

    JPanel top = new JPanel(new BorderLayout());
    JPanel filters = new JPanel(new FlowLayout(FlowLayout.LEFT, 3, 4));
    ButtonGroup g = new ButtonGroup();
    filters.add(filterButton("All", null, g, true));
    filters.add(filterButton("DSA", RunType.DSA, g, false));
    filters.add(filterButton("Fluoro", RunType.FLUORO, g, false));
    filters.add(filterButton("Single", RunType.SINGLE, g, false));
    top.add(filters, BorderLayout.NORTH);
    summary.setBorder(BorderFactory.createEmptyBorder(0, 8, 4, 8));
    summary.putClientProperty("FlatLaf.styleClass", "small");
    top.add(summary, BorderLayout.SOUTH);
    add(top, BorderLayout.NORTH);

    list.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
    list.setCellRenderer(new Renderer());
    list.addListSelectionListener(e -> {
      if (!e.getValueIsAdjusting() && list.getSelectedValue() != null) {
        onSelect.accept(list.getSelectedValue());
      }
    });
    add(new JScrollPane(list), BorderLayout.CENTER);
  }

  private JToggleButton filterButton(String text, RunType t, ButtonGroup g, boolean sel) {
    JToggleButton b = new JToggleButton(text, sel);
    b.setFocusable(false);
    b.putClientProperty("JButton.buttonType", "roundRect");
    b.setMargin(new java.awt.Insets(2, 8, 2, 8));
    b.addActionListener(e -> {
      filter = t;
      applyFilter();
    });
    g.add(b);
    Theme.slack(b);
    return b;
  }

  void setEntries(List<SeriesEntry> entries) {
    all = entries;
    long dsa = entries.stream().filter(e -> e.cls.type() == RunType.DSA).count();
    long fl = entries.stream().filter(e -> e.cls.type() == RunType.FLUORO).count();
    long single = entries.stream().filter(e -> e.cls.type() == RunType.SINGLE).count();
    summary.setText(String.format(Locale.ROOT, "%d runs · %d DSA · %d fluoro · %d single",
        entries.size(), dsa, fl, single));
    applyFilter();
  }

  private void applyFilter() {
    SeriesEntry sel = list.getSelectedValue();
    model.clear();
    for (SeriesEntry e : all) {
      if (filter == null || e.cls.type() == filter) {
        model.addElement(e);
      }
    }
    if (sel != null && model.contains(sel)) {
      list.setSelectedValue(sel, true);
    }
  }

  void selectFirst(RunType preferred) {
    for (int i = 0; i < model.size(); i++) {
      if (model.get(i).cls.type() == preferred) {
        list.setSelectedIndex(i);
        list.ensureIndexIsVisible(i);
        return;
      }
    }
    if (!model.isEmpty()) {
      list.setSelectedIndex(0);
    }
  }

  /** Move selection by d rows (PageUp/PageDown style navigation between runs). */
  void move(int d) {
    if (model.isEmpty()) {
      return;
    }
    int i = Math.max(0, Math.min(model.size() - 1, list.getSelectedIndex() + d));
    list.setSelectedIndex(i);
    list.ensureIndexIsVisible(i);
  }

  void thumbnailsUpdated() {
    list.repaint();
  }

  void setHideIdentity(boolean h) {
    hideIdentity = h;
    list.repaint();
  }

  JList<SeriesEntry> seriesList() {
    return list;
  }

  /** Cell: thumbnail on the left, badge + label + details on the right. */
  private final class Renderer extends JPanel implements ListCellRenderer<SeriesEntry> {
    private final Thumb thumb = new Thumb();
    private final JLabel group = new JLabel();
    private final JLabel title = new JLabel();
    private final JLabel detail = new JLabel();
    private final Badge badge = new Badge();

    Renderer() {
      super(new BorderLayout(8, 0));
      setBorder(BorderFactory.createEmptyBorder(4, 6, 4, 6));
      JPanel text = new JPanel();
      text.setOpaque(false);
      text.setLayout(new javax.swing.BoxLayout(text, javax.swing.BoxLayout.Y_AXIS));
      JPanel line1 = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
      line1.setOpaque(false);
      line1.add(badge);
      text.add(line1);
      text.add(title);
      text.add(detail);
      title.setFont(title.getFont().deriveFont(Font.BOLD));
      detail.putClientProperty("FlatLaf.styleClass", "small");
      group.setFont(group.getFont().deriveFont(Font.BOLD));
      group.setBorder(BorderFactory.createEmptyBorder(2, 0, 4, 0));
      add(group, BorderLayout.NORTH);
      add(thumb, BorderLayout.WEST);
      add(text, BorderLayout.CENTER);
    }

    @Override
    public Component getListCellRendererComponent(
        JList<? extends SeriesEntry> l, SeriesEntry e, int index, boolean selected, boolean focus) {
      setBackground(selected ? l.getSelectionBackground() : l.getBackground());
      Color fg = selected ? l.getSelectionForeground() : l.getForeground();
      title.setForeground(fg);
      detail.setForeground(selected ? fg : Color.GRAY);
      group.setForeground(Theme.ACCENT);
      if (e.groupTitle != null) {
        group.setText(hideIdentity ? "Study " + e.groupTitle.replaceAll(".*\\|", "").trim() : e.groupTitle);
        group.setVisible(true);
      } else {
        group.setVisible(false);
      }
      thumb.image = e.thumbnail;
      badge.type = e.cls.type();
      String desc = e.info.seriesDescription().isBlank() ? e.info.protocolName() : e.info.seriesDescription();
      title.setText("#" + e.index + "  " + (desc.isBlank() ? e.info.file().getFileName() : desc));
      String fps = e.info.fps() > 0 ? String.format(Locale.ROOT, " · %.0f fps", e.info.fps()) : "";
      detail.setText(e.info.frames() + (e.info.frames() == 1 ? " frame" : " frames") + fps
          + " · " + e.info.columns() + "×" + e.info.rows()
          + (e.info.compressed() ? " · compressed (not supported yet)" : ""));
      setToolTipText(e.cls.type().description() + " — " + e.cls.reason());
      return this;
    }
  }

  private static final class Thumb extends JComponent {
    java.awt.image.BufferedImage image;

    Thumb() {
      setPreferredSize(new Dimension(64, 64));
    }

    @Override
    protected void paintComponent(Graphics g0) {
      Graphics2D g = (Graphics2D) g0;
      g.setColor(Color.BLACK);
      g.fillRect(0, 0, 64, 64);
      if (image != null) {
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        double s = Math.min(64.0 / image.getWidth(), 64.0 / image.getHeight());
        int w = (int) (image.getWidth() * s);
        int h = (int) (image.getHeight() * s);
        g.drawImage(image, (64 - w) / 2, (64 - h) / 2, w, h, null);
      }
    }
  }

  private static final class Badge extends JComponent {
    RunType type = RunType.UNKNOWN;

    Badge() {
      setPreferredSize(new Dimension(62, 18));
    }

    @Override
    protected void paintComponent(Graphics g0) {
      Graphics2D g = (Graphics2D) g0;
      g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
      g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
      g.setColor(Theme.badgeColor(type));
      g.fillRoundRect(0, 1, getWidth() - 2, getHeight() - 2, 8, 8);
      g.setColor(Color.WHITE);
      g.setFont(getFont().deriveFont(Font.BOLD, 11f));
      String t = type.badge();
      int tw = g.getFontMetrics().stringWidth(t);
      g.drawString(t, (getWidth() - 2 - tw) / 2, 13);
    }
  }
}
