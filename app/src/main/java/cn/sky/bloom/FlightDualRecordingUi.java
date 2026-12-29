package cn.sky.bloom;

/**
 * Selects clean scene layers for ONE frame already requested by the existing recorder.
 * No encoder, pacing, audio, controls, storage or Android dependency. The presenter
 * supplies actual clean layer receipts, not a desired layout or a screen capture.
 */
final class FlightDualRecordingUi {
  enum Output { MAIN_ONLY, MAIN_AND_INSET }
  enum View { FPV, OBSERVER }

  /** Opaque binding captured before drawing. Do not re-stamp an old callback. */
  static final class Binding {
    final long generation;
    final Output output;
    private Binding(long generation, Output output) {
      this.generation = generation;
      this.output = output;
    }
  }

  /** Normalized edges within the clean output (not Activity/screen pixels). */
  static final class Bounds {
    final float left, top, right, bottom;
    Bounds(float left, float top, float right, float bottom) {
      if (!(left >= 0 && top >= 0 && left < right && top < bottom && right <= 1 && bottom <= 1))
        throw new IllegalArgumentException("invalid inset bounds");
      this.left = left; this.top = top; this.right = right; this.bottom = bottom;
    }
  }

  /**
   * A clean inset actually shown, with its effective placement. Omit when hidden,
   * backgrounded, budget-suppressed or out of room. A cached, lower-rate layer is
   * eligible only if it was actually presented in this world and binding; this
   * contract never asks the renderer to refresh a hidden or throttled inset.
   */
  static final class Inset {
    final Binding binding;
    final Object world, layer; // immutable receipt for an existing clean projection
    final View view;
    final Bounds bounds;
    Inset(Binding binding, Object world, View view, Bounds bounds, Object layer) {
      if (binding == null || world == null || view == null || bounds == null || layer == null)
        throw new IllegalArgumentException("missing inset receipt");
      this.binding = binding; this.world = world; this.view = view; this.bounds = bounds; this.layer = layer;
    }
  }

  /**
   * Single immutable observation of presentation for one recorder sample. world is
   * the existing world's identity; scene is its existing immutable frame snapshot.
   * mainLayer is the presenter's immutable receipt for its clean main projection.
   * Nothing is copied, sampled again or advanced here. ptsNs comes from the recorder
   * (NOT scene time); neither fixed-step nor realtime duration is inferred from it.
   */
  static final class Presented {
    final Binding binding;
    final Object world, scene, mainLayer;
    final long ptsNs;
    final View main;
    final Inset inset; // actually visible, if any
    Presented(Binding binding, Object world, Object scene, long ptsNs, View main, Object mainLayer, Inset inset) {
      if (binding == null || world == null || scene == null || main == null || mainLayer == null || ptsNs < 0)
        throw new IllegalArgumentException("missing presentation or negative recorder PTS");
      this.binding = binding; this.world = world; this.scene = scene;
      this.ptsNs = ptsNs; this.main = main; this.mainLayer = mainLayer; this.inset = inset;
    }
  }

  /** One existing recorder submission, exactly one shared scene; no UI/audio layer slot. */
  static final class Plan {
    final long generation, ptsNs;
    final Object world, scene, mainLayer;
    final View main;
    final Inset inset; // null = only the clean main scene, even if preview shows a window
    private Plan(Presented frame, Inset inset) {
      generation = frame.binding.generation; ptsNs = frame.ptsNs;
      world = frame.world; scene = frame.scene; main = frame.main;
      mainLayer = frame.mainLayer; this.inset = inset;
    }
  }

  private long latestGeneration, lastPtsNs = -1;
  private Binding current;

  /** Call on authoritative RECORDING, not on a user START request. Duplicate callbacks
   * keep the selection. A newer generation supersedes older work and defaults to main.
   * A terminal generation (even one never observed recording) cannot be reopened. */
  Binding recording(long generation) { return recording(generation, Output.MAIN_ONLY); }

  /** Atomically apply a user's explicit pre-record choice to the first frame. */
  synchronized Binding recording(long generation, Output initialChoice) {
    if (generation <= 0 || generation < latestGeneration || initialChoice == null) return null;
    if (generation == latestGeneration) return current;
    latestGeneration = generation;
    lastPtsNs = -1;
    current = new Binding(generation, initialChoice);
    return current;
  }

  /** Explicit UI choice while recording.
   * Changing the choice invalidates in-flight frames but does not reset recorder PTS. */
  synchronized Binding select(Binding expected, Output choice) {
    if (expected == null || expected != current || choice == null) return null;
    if (choice != current.output) current = new Binding(current.generation, choice);
    return current;
  }

  /** On swap, hide/show, geometry, background/return, budget suppression or world
   * replacement: serialize with the visible change BEFORE queuing new frames. Earlier
   * GL receipts cannot restore an obsolete role or stale rectangle. Do not invalidate
   * for ordinary scene ticks or when reusing an actually visible throttled inset. */
  synchronized Binding presentationChanged(Binding expected) {
    if (expected == null || expected != current) return null;
    current = new Binding(current.generation, current.output);
    return current;
  }

  /** On authoritative STOPPING/terminal, never on an unacknowledged save request.
   * Tombstone a newer terminal received out of order; ignore duplicate/old stops. */
  synchronized boolean stopped(long generation) {
    if (generation <= 0 || generation < latestGeneration
        || (generation == latestGeneration && current == null)) return false;
    latestGeneration = generation;
    current = null;
    return true;
  }

  /**
   * Linearization point on the presenter's ordered submit path. Consume the returned
   * plan there, not later on an independently queued worker. Null means do not submit
   * this stale/duplicate receipt; don't fabricate a replacement frame. The caller
   * still owns encoder success/error and the single original audio path.
   */
  synchronized Plan take(Presented frame) {
    if (frame == null || frame.binding != current || frame.ptsNs <= lastPtsNs) return null;
    Inset inset = frame.inset;
    if (current.output != Output.MAIN_AND_INSET || inset == null || inset.binding != current
        || inset.world != frame.world || inset.view == frame.main || inset.layer == frame.mainLayer) inset = null;
    lastPtsNs = frame.ptsNs;
    return new Plan(frame, inset);
  }
}
