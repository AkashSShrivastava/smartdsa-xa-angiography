/*
 * SmartDSA - digital subtraction angiography for X-ray angiography (XA) DICOM
 * Copyright (c) 2026 Akash Shekhar Shrivastava. All rights reserved.
 */
package org.smartdsa.app;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import javax.swing.SwingWorker;
import javax.swing.Timer;
import org.smartdsa.core.classify.RunType;
import org.smartdsa.core.dicom.FrameStack;
import org.smartdsa.core.dsa.DsaParams;
import org.smartdsa.core.dsa.DsaRenderer;
import org.smartdsa.core.dsa.MaskSelector;
import org.smartdsa.core.dsa.MaskStrategy;
import org.smartdsa.core.dsa.MotionEstimator;
import org.smartdsa.core.dsa.ShiftField;

/**
 * Single source of truth for what the viewer shows. All methods must be called on the EDT.
 *
 * @author Akash Shekhar Shrivastava
 * @since 0.1
 */
final class ViewerController {

  /** STATUS = only a status text changed (no re-render needed). */
  enum Change { SERIES, FRAME, PARAMS, PLAYBACK, STATUS }

  interface Listener {
    void changed(Change c);
  }

  private final List<Listener> listeners = new ArrayList<>();
  private final Timer timer;

  private SeriesEntry entry;
  private FrameStack stack;
  private DsaRenderer renderer;
  private DsaParams params = new DsaParams();
  private int frame;
  private double playFps = 10;
  private boolean loop = true;
  private boolean autoPlay = true;

  private MaskStrategy maskStrategy = MaskStrategy.FIRST_FRAME;
  private boolean autoMotionDefault = true;
  private SwingWorker<ShiftField[], Integer> motionWorker;
  private String motionStatus = "";

  ViewerController() {
    timer = new Timer(100, e -> tick());
    timer.setCoalesce(true);
  }

  void addListener(Listener l) {
    listeners.add(l);
  }

  private void fire(Change c) {
    for (Listener l : listeners) {
      l.changed(c);
    }
  }

  // ---------------------------------------------------------------- series

  /** Called after the pixel data (and auto mask) has been loaded in the background. */
  void open(SeriesEntry e, FrameStack s) {
    stop();
    if (entry != null) {
      entry.lastFrame = frame;
    }
    entry = e;
    stack = s;
    renderer = new DsaRenderer(s);
    if (e.params == null) {
      DsaParams p = new DsaParams();
      double[] win = DsaRenderer.defaultWindow(s);
      p.windowCenter = win[0];
      p.windowWidth = win[1];
      p.subtract = e.cls.type().subtractByDefault() && s.frames() > 1;
      p.maskFrame = maskStrategy.maskFrame(s, e.mask);
      e.maskSource = (maskStrategy == MaskStrategy.SMART && e.mask != null && e.mask.contrastDetected())
          ? SeriesEntry.MaskSource.SMART : SeriesEntry.MaskSource.FIRST;
      p.autoMotion = autoMotionDefault;
      p.gain = renderer.autoGain(peakFrame(), p);
      e.params = p;
      e.lastFrame = 0;
    }
    params = e.params;
    frame = Math.min(e.lastFrame, s.frames() - 1);
    playFps = s.info().fps() > 0 ? s.info().fps() : 10;
    cancelMotion();
    fire(Change.SERIES);
    ensureMotion();
    if (autoPlay && s.frames() > 1) {
      play();
    }
  }

  // ---------------------------------------------------------------- motion correction

  private String motionKey() {
    return params.maskFrame + "/" + params.maskAverage;
  }

  private void cancelMotion() {
    if (motionWorker != null) {
      motionWorker.cancel(true);
      motionWorker = null;
    }
    motionStatus = "";
  }

  /** Mask settings changed: old fields are no longer valid. */
  private void invalidateMotion() {
    cancelMotion();
    params.autoShift = null;
    if (entry != null) {
      entry.autoShiftKey = null;
    }
  }

  /** Start the background motion estimation if it is wanted and not yet available. */
  private void ensureMotion() {
    if (stack == null || !params.autoMotion || !params.subtract || stack.frames() < 2) {
      return;
    }
    String key = motionKey();
    if (params.autoShift != null && key.equals(entry.autoShiftKey)) {
      return;
    }
    cancelMotion();
    final SeriesEntry e = entry;
    final FrameStack s = stack;
    final DsaParams p = params;
    final int m = params.maskFrame;
    final int avg = params.maskAverage;
    motionStatus = "Computing motion correction…";
    fire(Change.STATUS);
    motionWorker = new SwingWorker<>() {
      @Override
      protected ShiftField[] doInBackground() {
        return MotionEstimator.estimateAll(s, m, avg, (done, total) -> {
          publish(done * 100 / total);
          return !isCancelled();
        });
      }

      @Override
      protected void process(List<Integer> chunks) {
        if (motionWorker == this) {
          motionStatus = "Computing motion correction… " + chunks.get(chunks.size() - 1) + " %";
          fire(Change.STATUS);
        }
      }

      @Override
      protected void done() {
        if (isCancelled() || motionWorker != this) {
          return;
        }
        motionWorker = null;
        motionStatus = "";
        try {
          ShiftField[] r = get();
          if (r != null && entry == e && params == p && key.equals(motionKey())) {
            p.autoShift = r;
            e.autoShiftKey = key;
          }
        } catch (Exception ex) {
          motionStatus = "Motion correction failed: " + ex.getMessage();
        }
        fire(Change.PARAMS);
      }
    };
    motionWorker.execute();
  }

  void setAutoMotion(boolean on) {
    params.autoMotion = on;
    if (!on) {
      cancelMotion();
    }
    fire(Change.PARAMS);
    ensureMotion();
  }

  /** Short text about motion correction for the current frame, for the UI. */
  String motionInfo() {
    if (!motionStatus.isEmpty()) {
      return motionStatus;
    }
    if (stack == null || !params.subtract) {
      return "";
    }
    if (!params.autoMotion) {
      return "Off";
    }
    if (params.autoShift == null) {
      return "Waiting…";
    }
    ShiftField f = params.fieldFor(frame);
    if (f == null) {
      return frame == params.maskFrame ? "Mask frame – no shift" : "No motion detected on this frame";
    }
    return String.format(Locale.ROOT, "Corrected up to %.1f px on this frame", f.maxMagnitude());
  }

  boolean isMotionBusy() {
    return motionWorker != null;
  }

  MaskStrategy maskStrategy() {
    return maskStrategy;
  }

  void setMaskStrategy(MaskStrategy s) {
    maskStrategy = s;
  }

  boolean autoMotionDefault() {
    return autoMotionDefault;
  }

  void setAutoMotionDefault(boolean b) {
    autoMotionDefault = b;
  }

  void close() {
    stop();
    entry = null;
    stack = null;
    renderer = null;
    fire(Change.SERIES);
  }

  boolean hasImage() {
    return stack != null;
  }

  SeriesEntry entry() {
    return entry;
  }

  FrameStack stack() {
    return stack;
  }

  DsaParams params() {
    return params;
  }

  int frame() {
    return frame;
  }

  int frames() {
    return stack == null ? 0 : stack.frames();
  }

  int peakFrame() {
    if (entry != null && entry.mask != null && entry.mask.contrastDetected()) {
      return Math.min(entry.mask.peakFrame(), frames() - 1);
    }
    return Math.max(0, frames() / 2);
  }

  boolean isFluoroForcedSubtraction() {
    return entry != null && params.subtract && !entry.cls.type().subtractByDefault();
  }

  byte[] render(byte[] buf) {
    return renderer.render(frame, params, buf);
  }

  /** Render any frame with the current settings (export). */
  byte[] render(int f, byte[] buf) {
    return renderer.render(f, params, buf);
  }

  // ---------------------------------------------------------------- frames / cine

  void setFrame(int f) {
    if (stack == null) {
      return;
    }
    int nf = Math.max(0, Math.min(stack.frames() - 1, f));
    if (nf != frame) {
      frame = nf;
      fire(Change.FRAME);
    }
  }

  void step(int d) {
    if (stack == null) {
      return;
    }
    int n = stack.frames();
    setFrame(loop ? Math.floorMod(frame + d, n) : frame + d);
  }

  boolean isPlaying() {
    return timer.isRunning();
  }

  void togglePlay() {
    if (isPlaying()) {
      stop();
    } else {
      play();
    }
  }

  void play() {
    if (stack == null || stack.frames() < 2) {
      return;
    }
    if (!loop && frame >= stack.frames() - 1) {
      frame = 0;
    }
    timer.setDelay((int) Math.max(10, Math.round(1000.0 / playFps)));
    timer.start();
    fire(Change.PLAYBACK);
  }

  void stop() {
    if (timer.isRunning()) {
      timer.stop();
      fire(Change.PLAYBACK);
    }
  }

  private void tick() {
    if (stack == null) {
      stop();
      return;
    }
    if (!loop && frame >= stack.frames() - 1) {
      stop();
      return;
    }
    step(1);
  }

  double playFps() {
    return playFps;
  }

  void setPlayFps(double fps) {
    playFps = Math.max(1, Math.min(60, fps));
    timer.setDelay((int) Math.round(1000.0 / playFps));
    fire(Change.PLAYBACK);
  }

  boolean loop() {
    return loop;
  }

  void setLoop(boolean l) {
    loop = l;
    fire(Change.PLAYBACK);
  }

  boolean autoPlay() {
    return autoPlay;
  }

  void setAutoPlay(boolean a) {
    autoPlay = a;
  }

  // ---------------------------------------------------------------- subtraction params

  private void paramsChanged() {
    fire(Change.PARAMS);
  }

  void setSubtract(boolean on) {
    if (stack == null) {
      return;
    }
    params.subtract = on && stack.frames() > 1;
    paramsChanged();
    ensureMotion();
  }

  void setMaskFrame(int m, SeriesEntry.MaskSource source) {
    if (stack == null) {
      return;
    }
    int nm = Math.max(0, Math.min(stack.frames() - 1, m));
    if (nm != params.maskFrame) {
      params.maskFrame = nm;
      invalidateMotion();
    }
    entry.maskSource = source;
    if (!params.subtract && source == SeriesEntry.MaskSource.MANUAL) {
      params.subtract = true;
    }
    paramsChanged();
    ensureMotion();
  }

  void useCurrentFrameAsMask() {
    setMaskFrame(frame, SeriesEntry.MaskSource.MANUAL);
  }

  /** Mask = last frame before contrast (automatic detection). */
  void smartMask() {
    if (entry == null) {
      return;
    }
    if (entry.mask == null || !entry.mask.contrastDetected()) {
      firstFrameMask();
      return;
    }
    setMaskFrame(entry.mask.maskFrame(), SeriesEntry.MaskSource.SMART);
  }

  /** Mask = first frame (clinical default). */
  void firstFrameMask() {
    setMaskFrame(0, SeriesEntry.MaskSource.FIRST);
  }

  void setMaskAverage(int n) {
    int v = Math.max(1, Math.min(8, n));
    if (v != params.maskAverage) {
      params.maskAverage = v;
      invalidateMotion();
    }
    paramsChanged();
    ensureMotion();
  }

  void setGain(double g) {
    params.gain = Math.max(0.2, Math.min(60, g));
    paramsChanged();
  }

  void autoContrast() {
    if (renderer == null) {
      return;
    }
    params.gain = renderer.autoGain(peakFrame(), params);
    params.background = 128;
    paramsChanged();
  }

  void setBackground(int b) {
    params.background = Math.max(0, Math.min(255, b));
    paramsChanged();
  }

  void setLandmark(double l) {
    params.landmark = Math.max(0, Math.min(1, l));
    paramsChanged();
  }

  void setInvert(boolean inv) {
    params.invert = inv;
    paramsChanged();
  }

  void setShift(double dx, double dy) {
    params.shiftX = Math.max(-50, Math.min(50, dx));
    params.shiftY = Math.max(-50, Math.min(50, dy));
    paramsChanged();
  }

  void nudgeShift(double dx, double dy) {
    setShift(params.shiftX + dx, params.shiftY + dy);
  }

  void setWindow(double c, double w) {
    params.windowCenter = c;
    params.windowWidth = Math.max(1, w);
    paramsChanged();
  }

  void resetWindow() {
    if (stack == null) {
      return;
    }
    double[] win = DsaRenderer.defaultWindow(stack);
    setWindow(win[0], win[1]);
  }

  /** Reset every subtraction setting of this run to the automatic defaults. */
  void resetAll() {
    if (entry == null) {
      return;
    }
    entry.params = null;
    entry.maskSource = SeriesEntry.MaskSource.FIRST;
    cancelMotion();
    entry.lastFrame = frame;
    open(entry, stack);
  }

  RunType runType() {
    return entry == null ? RunType.UNKNOWN : entry.cls.type();
  }

  MaskSelector.MaskResult maskResult() {
    return entry == null ? null : entry.mask;
  }
}
