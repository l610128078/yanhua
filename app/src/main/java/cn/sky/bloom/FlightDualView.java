package cn.sky.bloom;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;

/**
 * Presentation and input ownership for two virtual scenic views of ONE externally
 * owned scene. No renderer, scene generator, clock, recorder, sensors or I/O.
 * The integrator maps the existing FPV controller and observer projection onto
 * the immutable inputs below. These are not instructions to move any device.
 */
final class FlightDualView {
  enum View { FPV, OBSERVER }
  enum Orientation { PORTRAIT, LANDSCAPE }
  enum FpvMode { PRESET, MANUAL }
  enum ObserverMode { CENTERED_INSET, FREE, AUTO }

  /** Absolute fictional display coordinates and normalized radians, same bounds/conventions as FlightTimeline. */
  static final class Pose {
    final double east, north, up, yaw, pitch, roll, viewScale;
    Pose(double east, double north, double up, double yaw, double pitch,
        double roll, double viewScale) {
      require(finite(east) && finite(north) && finite(up)
          && finite(yaw) && finite(pitch) && finite(roll) && finite(viewScale)
          && Math.abs(east) <= 1_000_000 && Math.abs(north) <= 1_000_000
          && Math.abs(up) <= 1_000_000 && Math.abs(yaw) <= Math.PI && Math.abs(roll) <= Math.PI
          && Math.abs(pitch) <= Math.PI / 2 && viewScale > 0 && viewScale <= 8,
          "invalid display pose");
      this.east = east; this.north = north; this.up = up;
      this.yaw = yaw; this.pitch = pitch; this.roll = roll; this.viewScale = viewScale;
    }
  }

  /**
   * A read-only stamp of the caller's actual common scene snapshot, not a clock.
   * generation advances only when the owner explicitly replaces/replays the scene;
   * sequence increases for each published sample in that generation.
   * Activity/recorder state is opaque evidence (including revisions), never commands.
   */
  static final class SharedFrame {
    final String worldId;
    final long generation, sequence, timeUs, playbackRevision, recordingRevision;
    final boolean playing, recording;
    final List<String> eventIds;
    SharedFrame(String worldId, long generation, long sequence, long timeUs,
        List<String> eventIds, long playbackRevision, boolean playing,
        long recordingRevision, boolean recording) {
      require(nonempty(worldId) && generation >= 0 && sequence >= 0 && timeUs >= 0
          && playbackRevision >= 0 && recordingRevision >= 0 && eventIds != null,
          "invalid shared frame");
      List<String> copy = new ArrayList<>(eventIds);
      HashSet<String> unique = new HashSet<>();
      for (String id : copy) require(nonempty(id) && unique.add(id), "invalid event ID");
      this.worldId = worldId; this.generation = generation; this.sequence = sequence;
      this.timeUs = timeUs; this.eventIds = Collections.unmodifiableList(copy);
      this.playbackRevision = playbackRevision; this.playing = playing;
      this.recordingRevision = recordingRevision; this.recording = recording;
    }
  }

  /** The last selected preset identifier survives manual takeover and all swaps. */
  static final class FpvState {
    final FpvMode mode;
    final String presetId; // null only when no preset has ever been selected
    final Pose pose;
    FpvState(FpvMode mode, String presetId, Pose pose) {
      require(mode != null && pose != null && (presetId == null || nonempty(presetId))
          && (mode != FpvMode.PRESET || presetId != null), "invalid FPV state");
      this.mode = mode; this.presetId = presetId; this.pose = pose;
    }
  }

  /** Non-forgeable, controller-local identity for asynchronous UI/render work. */
  static final class Epoch {
    private Epoch() {}
  }

  static final class ViewRequest {
    final View view;
    final Pose pose;
    final SharedFrame frame;
    final ObserverMode observerMode; // null for FPV
    private ViewRequest(View view, Pose pose, SharedFrame frame, ObserverMode observerMode) {
      this.view = view; this.pose = pose; this.frame = frame; this.observerMode = observerMode;
    }
  }

  /**
   * A coherent publication for both projections. CENTERED_INSET pose is a hint;
   * the observer projection module computes centering against the common frame.
   * Inset is null when hidden/backgrounded; neither request advances simulation.
   */
  static final class Snapshot {
    final Epoch epoch;
    final long revision;
    final SharedFrame frame;
    final View primary, inputFocus; // inputFocus is null in background
    final Orientation orientation;
    final boolean foreground, pipVisible, insetCompositionReady;
    final FpvState fpv;
    final Pose observerPose;
    final ObserverMode observerMode;
    final ViewRequest main, inset; // null when rendering is suppressed
    private Snapshot(FlightDualView s) {
      epoch = s.epoch; revision = s.revision; frame = s.frame; primary = s.primary;
      orientation = s.orientation; foreground = s.foreground; pipVisible = s.pipVisible;
      inputFocus = foreground ? primary : null;
      fpv = s.fpv; observerPose = s.observerPose; observerMode = s.observerMode;
      insetCompositionReady = s.insetDrawRevision >= 0;
      main = foreground ? request(primary) : null;
      inset = foreground && pipVisible ? request(other(primary)) : null;
    }
    private ViewRequest request(View view) {
      return view == View.FPV ? new ViewRequest(view, fpv.pose, frame, null)
          : new ViewRequest(view, observerPose, frame, observerMode);
    }
  }

  /**
   * Local UI state to save across Activity recreation. Deliberately contains no
   * time, event IDs or playback/recorder data; restore uses the LIVE scene stamp.
   * It is not a persistence format or setting key.
   */
  static final class SavedState {
    final View primary;
    final boolean pipVisible;
    final FpvState fpv;
    final Pose observerPose;
    final ObserverMode observerMode;
    SavedState(View primary, boolean pipVisible, FpvState fpv,
        Pose observerPose, ObserverMode observerMode) {
      require(primary != null && fpv != null && observerPose != null && observerMode != null
          && ((primary == View.FPV) == (observerMode == ObserverMode.CENTERED_INSET)),
          "inconsistent saved views");
      this.primary = primary; this.pipVisible = pipVisible; this.fpv = fpv;
      this.observerPose = observerPose; this.observerMode = observerMode;
    }
  }

  private SharedFrame frame;
  private FpvState fpv;
  private View primary;
  private Pose observerPose;
  private ObserverMode observerMode;
  private Orientation orientation;
  private boolean foreground = true, pipVisible;
  private Epoch epoch = new Epoch();
  private long revision, lastInputSequence = -1, insetDrawRevision = -1;

  FlightDualView(SharedFrame initialFrame, FpvState initialFpv, Pose observerPose,
      boolean pipVisible, Orientation orientation) {
    this(initialFrame, new SavedState(View.FPV, pipVisible, initialFpv, observerPose,
        ObserverMode.CENTERED_INSET), orientation, initialFpv == null ? null : initialFpv.pose);
  }

  /**
   * Restore the saved display roles/manual poses, using the caller's fresh preset
   * pose at the LIVE common time if a preset was selected. A fresh epoch rejects old
   * Activity's callbacks. The new inset must actually present before it may swap.
   */
  static FlightDualView restore(SharedFrame liveFrame, SavedState saved,
      Orientation orientation, Pose livePresetPose) {
    return new FlightDualView(liveFrame, saved, orientation, livePresetPose);
  }

  private FlightDualView(SharedFrame initialFrame, SavedState saved,
      Orientation orientation, Pose livePresetPose) {
    require(initialFrame != null && saved != null && orientation != null
        && (saved.fpv.mode != FpvMode.PRESET || livePresetPose != null),
        "missing live display state");
    frame = initialFrame; primary = saved.primary; pipVisible = saved.pipVisible;
    observerPose = saved.observerPose; observerMode = saved.observerMode;
    fpv = saved.fpv.mode == FpvMode.PRESET
        ? new FpvState(FpvMode.PRESET, saved.fpv.presetId, livePresetPose) : saved.fpv;
    this.orientation = orientation;
  }

  synchronized Snapshot snapshot() { return new Snapshot(this); }

  synchronized SavedState save() {
    return new SavedState(primary, pipVisible, fpv, observerPose, observerMode);
  }

  /**
   * Publish a single external sample with the current view contract. Preset views
   * continue receiving their pose from the same timeline even when inset is hidden
   * or Activity is backgrounded. Manual pose remains untouched. AUTO is explicitly
   * chosen and only supplies observer main pose; centered projection is a separate
   * module. If epoch is old, resample the still-live external owner under the new
   * snapshot; this method never requests pausing or replaying that owner.
   */
  synchronized boolean publishFrame(Epoch expected, SharedFrame next, Pose presetPose,
      Pose autoObserverPose) {
    if (expected != epoch || next == null || !later(next, frame)) return false;
    if ((fpv.mode == FpvMode.PRESET) != (presetPose != null)
        || (autoObserverPose != null && observerMode != ObserverMode.AUTO)) return false;
    boolean newScene = next.generation > frame.generation;
    frame = next;
    if (presetPose != null) fpv = new FpvState(fpv.mode, fpv.presetId, presetPose);
    if (autoObserverPose != null) observerPose = autoObserverPose;
    if (newScene) invalidateEpoch();
    changed();
    return true;
  }

  /**
   * Called only after the centered observer inset has actually been presented.
   * Its exact composition, not a future predicted camera, starts free observation
   * on promotion. Older or duplicate completion callbacks cannot replace it.
   */
  synchronized boolean presentedObserverInset(Snapshot drawn, Pose composition) {
    if (drawn == null || composition == null || drawn.epoch != epoch
        || primary != View.FPV || !pipVisible || !foreground
        || drawn.inset == null || drawn.inset.view != View.OBSERVER
        || drawn.frame.generation != frame.generation
        || drawn.revision <= insetDrawRevision || drawn.revision > revision)
      return false;
    observerPose = composition;
    insetDrawRevision = drawn.revision;
    changed();
    return true;
  }

  /** One update publishes both role and input-focus changes together. */
  synchronized boolean swap(Epoch expected, long sequence) {
    if (!acceptInput(expected, sequence) || !pipVisible
        || (primary == View.FPV && insetDrawRevision < 0)) return false;
    primary = other(primary);
    observerMode = primary == View.OBSERVER ? ObserverMode.FREE : ObserverMode.CENTERED_INSET;
    // Neither camera is re-selected, and no scene or recording field is changed.
    invalidateEpoch();
    changed();
    return true;
  }

  synchronized boolean setPipVisible(Epoch expected, long sequence, boolean visible) {
    if (!acceptInput(expected, sequence) || pipVisible == visible) return false;
    pipVisible = visible;
    invalidateEpoch();
    changed();
    return true;
  }

  /**
   * Lifecycle changes preserve camera and shared frame, invalidate pointer/render
   * work from the old surface, and suppress all render/input requests in background.
   * The caller routes lifecycle changes in UI order with the current snapshot epoch.
   */
  synchronized boolean setPresentation(Epoch expected, boolean active, Orientation next) {
    if (expected != epoch || next == null || (active == foreground && orientation == next))
      return false;
    foreground = active; orientation = next;
    invalidateEpoch();
    changed();
    return true;
  }

  /** Select a preset without resetting its world phase; current pose is the transition origin. */
  synchronized boolean selectPreset(Epoch expected, long sequence, String presetId) {
    if (!acceptFocus(expected, sequence, View.FPV) || !nonempty(presetId)) return false;
    if (fpv.mode == FpvMode.PRESET && presetId.equals(fpv.presetId)) return false;
    fpv = new FpvState(FpvMode.PRESET, presetId, fpv.pose);
    invalidateEpoch();
    changed();
    return true;
  }

  /** A resolved absolute manual pose, not a second implementation of gesture dynamics. */
  synchronized boolean manualFpvPose(Epoch expected, long sequence, Pose pose) {
    if (!acceptFocus(expected, sequence, View.FPV) || pose == null) return false;
    boolean takeover = fpv.mode != FpvMode.MANUAL;
    fpv = new FpvState(FpvMode.MANUAL, fpv.presetId, pose);
    if (takeover) invalidateEpoch();
    changed();
    return true;
  }

  synchronized boolean freeObserverPose(Epoch expected, long sequence, Pose pose) {
    if (!acceptFocus(expected, sequence, View.OBSERVER) || pose == null) return false;
    boolean takeover = observerMode != ObserverMode.FREE;
    observerMode = ObserverMode.FREE;
    observerPose = pose;
    if (takeover) invalidateEpoch();
    changed();
    return true;
  }

  synchronized boolean setObserverAuto(Epoch expected, long sequence, boolean enabled) {
    if (!acceptFocus(expected, sequence, View.OBSERVER)) return false;
    ObserverMode next = enabled ? ObserverMode.AUTO : ObserverMode.FREE;
    if (observerMode == next) return false;
    observerMode = next; // selection alone never changes the current composition
    invalidateEpoch();
    changed();
    return true;
  }

  private boolean acceptFocus(Epoch expected, long sequence, View view) {
    return primary == view && acceptInput(expected, sequence);
  }

  private boolean acceptInput(Epoch expected, long sequence) {
    if (expected != epoch || !foreground || sequence < 0 || sequence <= lastInputSequence)
      return false;
    // Consume even a no-op attempt; delayed older input cannot reverse a newer choice.
    lastInputSequence = sequence;
    return true;
  }

  private void invalidateEpoch() {
    epoch = new Epoch(); lastInputSequence = -1; insetDrawRevision = -1;
  }

  // Only publication ordering; never used as elapsed/world/recording time.
  // At exhaustion fail closed, retaining the last legitimate visual publication.
  private void changed() {
    if (revision == Long.MAX_VALUE) {
      // Reset only this local publication counter in a new opaque epoch.
      revision = 0;
      invalidateEpoch();
    } else revision++;
  }

  private static boolean later(SharedFrame next, SharedFrame current) {
    if (next.playbackRevision < current.playbackRevision
        || next.recordingRevision < current.recordingRevision) return false;
    if (next.generation > current.generation) return true;
    return next.generation == current.generation && next.worldId.equals(current.worldId)
        && next.sequence > current.sequence && next.timeUs >= current.timeUs;
  }

  private static View other(View view) {
    return view == View.FPV ? View.OBSERVER : View.FPV;
  }
  private static boolean finite(double n) { return !Double.isNaN(n) && !Double.isInfinite(n); }
  private static boolean nonempty(String s) { return s != null && !s.trim().isEmpty(); }
  private static void require(boolean b, String message) {
    if (!b) throw new IllegalArgumentException(message);
  }
}
