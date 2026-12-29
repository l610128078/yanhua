package cn.sky.bloom;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Random;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;

import cn.sky.bloom.FlightDualView.*;

/** Independent host check. The integrator owns registration in scripts/check.sh. */
final class FlightDualViewCheck {
  private static final AtomicLong checks = new AtomicLong();

  static void check(boolean ok, String label) {
    if (!ok) throw new AssertionError(label);
    checks.incrementAndGet();
  }
  static void rejects(Runnable action, String label) {
    try { action.run(); throw new AssertionError("Accepted " + label); }
    catch (IllegalArgumentException expected) { checks.incrementAndGet(); }
  }

  static Pose pose(double n) {
    return new Pose(n, n + 2, n + 4, .4, -.2, -.15, 1.3);
  }
  static SharedFrame frame(long generation, long seq, long time, boolean playing,
      boolean recording) {
    return new SharedFrame("bay", generation, seq, time,
        Arrays.asList("cue-" + seq, "common"), 4, playing, 8, recording);
  }
  static FlightDualView fresh(boolean visible, FpvMode mode) {
    return new FlightDualView(frame(1, 0, 100, true, true), new FpvState(mode, "bay-route",
        pose(1)), pose(15), visible, Orientation.PORTRAIT);
  }
  static View other(View v) { return v == View.FPV ? View.OBSERVER : View.FPV; }

  /** Check the published read models, not merely internal fields. */
  static void invariants(Snapshot s) {
    check(s.frame != null && s.fpv != null && s.observerPose != null, "complete publication");
    check(s.inputFocus == (s.foreground ? s.primary : null), "unique focus");
    check((s.primary == View.FPV) == (s.observerMode == ObserverMode.CENTERED_INSET),
        "centering only when observer is inset");
    check((s.main != null) == s.foreground, "main visibility");
    check((s.inset != null) == (s.foreground && s.pipVisible), "inset render demand");
    if (s.main != null) {
      check(s.main.view == s.primary && s.main.frame == s.frame, "main uses common snapshot");
      check(s.main.pose == (s.primary == View.FPV ? s.fpv.pose : s.observerPose), "main pose");
    }
    if (s.inset != null) {
      check(s.inset.view == other(s.primary) && s.inset.frame == s.main.frame, "same frame");
      check(s.inset.pose == (s.primary == View.FPV ? s.observerPose : s.fpv.pose), "inset pose");
      check((s.inset.observerMode == ObserverMode.CENTERED_INSET) == (s.primary == View.FPV),
          "observer projection policy");
    }
  }
  static void unchangedScene(Snapshot before, Snapshot after) {
    check(before.frame == after.frame, "no UI-created scene sample");
    check(before.frame.timeUs == after.frame.timeUs, "world time untouched");
    check(before.frame.eventIds == after.frame.eventIds, "same event list");
    check(before.frame.playbackRevision == after.frame.playbackRevision
        && before.frame.playing == after.frame.playing, "playback untouched");
    check(before.frame.recordingRevision == after.frame.recordingRevision
        && before.frame.recording == after.frame.recording, "recorder untouched");
  }

  static void compositionAndFocus() {
    FlightDualView d = fresh(true, FpvMode.PRESET);
    Snapshot initial = d.snapshot();
    invariants(initial);
    check(!d.swap(initial.epoch, 1), "do not promote never-presented pose");
    Pose presented = pose(20);
    check(d.presentedObserverInset(initial, presented), "centered presentation");
    check(!d.swap(initial.epoch, 1), "failed premature tap not replayed");
    SharedFrame next = frame(1, 1, 200, true, true);
    Pose preset2 = pose(27);
    check(d.publishFrame(initial.epoch, next, preset2, null), "shared sample advances");
    Snapshot newer = d.snapshot();
    check(!d.presentedObserverInset(initial, pose(38)), "duplicate older render completion");
    check(d.swap(newer.epoch, 2), "promote observer");
    Snapshot ob = d.snapshot();
    check(ob.primary == View.OBSERVER && ob.observerMode == ObserverMode.FREE, "free default");
    check(ob.observerPose == presented, "promotion freezes actually presented composition");
    check(ob.fpv.pose == preset2 && ob.fpv.presetId.equals("bay-route"), "preset kept");
    unchangedScene(newer, ob);
    check(!d.manualFpvPose(ob.epoch, 0, pose(31)), "inactive FPV cannot accept input");
    check(!d.freeObserverPose(newer.epoch, 999, pose(44)), "stale primary input refused");
    check(!d.presentedObserverInset(newer, pose(39)), "late inset cannot overwrite main");
    check(!d.publishFrame(ob.epoch, frame(1, 2, 300, true, true), pose(31), pose(99)),
        "free view may not be implicitly auto-driven");
    Pose free = pose(45);
    check(d.freeObserverPose(ob.epoch, 2, free), "observer sole focus");
    check(!d.freeObserverPose(ob.epoch, 1, pose(40)), "out-of-order gesture rejected");
    SharedFrame step = frame(1, 2, 300, true, true);
    Pose preset3 = pose(51);
    check(d.publishFrame(ob.epoch, step, preset3, null), "inactive preset keeps advancing");
    Snapshot after = d.snapshot();
    check(after.observerPose == free && after.fpv.pose == preset3, "independent views");
    check(d.setObserverAuto(after.epoch, 3, true), "explicit AUTO opt in");
    Snapshot auto = d.snapshot();
    check(auto.observerPose == free && auto.observerMode == ObserverMode.AUTO, "no auto jump");
    Pose autoPose = pose(56);
    check(d.publishFrame(auto.epoch, frame(1, 3, 400, true, true), pose(61), autoPose),
        "external auto composition");
    check(d.snapshot().observerPose == autoPose, "auto updated only when chosen");
    check(d.freeObserverPose(auto.epoch, 0, free), "manual observer interrupts AUTO");
    Snapshot freeAgain = d.snapshot();
    check(!d.publishFrame(auto.epoch, frame(1, 4, 500, true, true), pose(66), pose(99)),
        "old auto callback rejected");
    check(d.swap(freeAgain.epoch, 0), "return to FPV");
    Snapshot fpv = d.snapshot();
    check(fpv.primary == View.FPV && fpv.fpv.mode == FpvMode.PRESET, "restore route");
    check(fpv.fpv.pose == freeAgain.fpv.pose && fpv.observerMode == ObserverMode.CENTERED_INSET,
        "untouched FPV; observer centered again");
    unchangedScene(freeAgain, fpv);
    Pose freshComposition = pose(63);
    check(d.presentedObserverInset(fpv, freshComposition), "new inset composition");
    check(d.swap(fpv.epoch, 0), "promote second time");
    check(d.snapshot().observerPose == freshComposition &&
        d.snapshot().observerMode == ObserverMode.FREE, "no silent AUTO restore");
    invariants(d.snapshot());
  }

  static void hiddenAndRestore() {
    FlightDualView d = fresh(true, FpvMode.PRESET);
    Snapshot s = d.snapshot();
    Pose fixed = pose(33);
    check(d.manualFpvPose(s.epoch, 0, fixed), "manual takeover");
    s = d.snapshot();
    check(s.fpv.presetId.equals("bay-route") && s.fpv.mode == FpvMode.MANUAL,
        "manual retains selection");
    check(d.presentedObserverInset(s, pose(23)), "first inset");
    check(d.swap(s.epoch, 0), "observer main");
    s = d.snapshot();
    check(d.setPipVisible(s.epoch, 0, false), "hide secondary FPV");
    Snapshot hidden = d.snapshot();
    unchangedScene(s, hidden);
    check(!hidden.pipVisible && hidden.inset == null && hidden.inputFocus == View.OBSERVER,
        "hide doesn't swap or change focus");
    check(!d.swap(hidden.epoch, 0), "hidden secondary cannot be tapped");
    check(d.publishFrame(hidden.epoch, frame(1, 1, 200, false, true), null, null),
        "world updates while inset hidden");
    check(d.snapshot().fpv.pose == fixed, "inactive manual view held");
    check(d.setPresentation(hidden.epoch, false, Orientation.LANDSCAPE), "background rotation");
    Snapshot paused = d.snapshot();
    invariants(paused);
    check(!d.freeObserverPose(paused.epoch, 0, pose(70)), "background no focus");
    check(!d.setPresentation(hidden.epoch, true, Orientation.PORTRAIT), "stale lifecycle rejected");
    check(d.publishFrame(paused.epoch, frame(1, 2, 300, true, true), null, null),
        "external clock not blocked by background");
    SavedState saved = d.save();
    SharedFrame live = frame(1, 5, 600, true, false);
    FlightDualView restored = FlightDualView.restore(live, saved, Orientation.PORTRAIT, null);
    Snapshot r = restored.snapshot();
    check(r.frame == live && !r.pipVisible && r.primary == View.OBSERVER, "live restore");
    check(r.fpv.pose == fixed && r.observerPose == saved.observerPose, "manual and observer retained");
    check(!restored.freeObserverPose(paused.epoch, 999, pose(70)), "old Activity epoch rejected");
    check(restored.setPipVisible(r.epoch, 0, true), "unhide FPV");
    r = restored.snapshot();
    check(restored.swap(r.epoch, 0), "manual FPV restored as main");
    r = restored.snapshot();
    check(r.fpv.pose == fixed && r.fpv.mode == FpvMode.MANUAL, "same manual composition");
    check(restored.selectPreset(r.epoch, 0, "orbit"), "select another route");
    r = restored.snapshot();
    check(r.fpv.pose == fixed && r.fpv.presetId.equals("orbit"), "new preset preserves transition origin");
    check(!restored.selectPreset(r.epoch, 3, "orbit"), "same preset no-op");
    check(!restored.manualFpvPose(r.epoch, 2, pose(83)), "noop still orders older input");
    check(!restored.publishFrame(r.epoch, frame(1, 6, 700, true, false), null, null),
        "preset frame must contain external live preset pose");
    Pose actual = pose(90);
    SharedFrame later = frame(1, 10, 1000, true, true);
    FlightDualView presetRestored = FlightDualView.restore(later, restored.save(),
        Orientation.LANDSCAPE, actual);
    Snapshot p = presetRestored.snapshot();
    check(p.frame == later && p.fpv.pose == actual && p.fpv.presetId.equals("orbit"),
        "preset restoration at current live time, not old saved scene");
    check(!p.insetCompositionReady && !presetRestored.swap(p.epoch, 0),
        "fresh surface needs first presentation");
    invariants(p);
    FlightDualView hiddenPreset = fresh(false, FpvMode.PRESET);
    Snapshot hp = hiddenPreset.snapshot();
    check(hiddenPreset.publishFrame(hp.epoch, frame(1, 1, 200, true, true), actual, null),
        "hidden preset input sampled");
    check(hiddenPreset.snapshot().fpv.pose == actual, "hidden preset evolves");
  }

  static void boundsAndStale() {
    Pose edge = new Pose(1_000_000, -1_000_000, 0, Math.PI, Math.PI / 2, -Math.PI, 8);
    check(edge.viewScale == 8, "valid display boundaries");
    rejects(() -> new Pose(Double.NaN, 0, 0, 0, 0, 0, 1), "NaN");
    rejects(() -> new Pose(0, 0, 0, Double.POSITIVE_INFINITY, 0, 0, 1), "infinity");
    rejects(() -> new Pose(1_000_001, 0, 0, 0, 0, 0, 1), "coordinate");
    rejects(() -> new Pose(0, 0, 0, Math.PI + .01, 0, 0, 1), "yaw");
    rejects(() -> new Pose(0, 0, 0, 0, -Math.PI / 2 - .01, 0, 1), "pitch");
    rejects(() -> new Pose(0, 0, 0, 0, 0, 0, 0), "zero scale");
    rejects(() -> new FpvState(FpvMode.PRESET, null, edge), "unknown preset");
    rejects(() -> new SavedState(View.OBSERVER, true, new FpvState(FpvMode.MANUAL, null, edge),
        edge, ObserverMode.CENTERED_INSET), "centered observer main restore");
    rejects(() -> new SharedFrame("bay", 1, 0, -1, Collections.emptyList(), 0, true, 0, false),
        "negative shared time");
    rejects(() -> new SharedFrame("bay", 1, 0, 0, Arrays.asList("x", "x"), 0, true, 0, false),
        "duplicate event ID");
    ArrayList<String> events = new ArrayList<>(Arrays.asList("real-scene-cue"));
    SharedFrame immutable = new SharedFrame("bay", 1, 0, 0, events, 4, true, 8, false);
    events.clear();
    check(immutable.eventIds.size() == 1, "defensive event copy");
    try { immutable.eventIds.clear(); throw new AssertionError("mutable event list"); }
    catch (UnsupportedOperationException expected) { checks.incrementAndGet(); }
    FlightDualView d = new FlightDualView(immutable, new FpvState(FpvMode.MANUAL, null, edge),
        edge, true, Orientation.LANDSCAPE);
    Snapshot s = d.snapshot();
    FlightDualView second = fresh(true, FpvMode.MANUAL);
    check(!d.presentedObserverInset(second.snapshot(), pose(9)), "foreign renderer callback");
    check(!d.manualFpvPose(second.snapshot().epoch, 0, pose(2)), "foreign input token");
    check(!d.publishFrame(s.epoch, immutable, null, null), "duplicate frame");
    check(!d.publishFrame(s.epoch, frame(0, Long.MAX_VALUE, Long.MAX_VALUE, true, true), null, null),
        "old generation cannot win via large numbers");
    check(d.publishFrame(s.epoch, frame(1, 1, 20, true, true), null, null), "later frame");
    check(!d.publishFrame(s.epoch, frame(1, 2, 19, true, true), null, null), "rewound time");
    check(!d.publishFrame(s.epoch, new SharedFrame("elsewhere", 1, 2, 21,
        Collections.emptyList(), 4, true, 8, true), null, null), "wrong world in generation");
    check(!d.publishFrame(s.epoch, new SharedFrame("bay", 2, 0, 0,
        Collections.emptyList(), 4, true, 7, false), null, null), "recording revision regression");
    Snapshot old = d.snapshot();
    SharedFrame replay = frame(2, 0, 0, true, true);
    check(d.publishFrame(old.epoch, replay, null, null), "explicit owner's new generation");
    check(!d.presentedObserverInset(old, edge), "old generation presentation");
    check(!d.publishFrame(old.epoch, frame(2, 1, 1, true, true), null, null), "old epoch");
    Snapshot r = d.snapshot();
    check(r.frame == replay && r.fpv.pose == edge, "scene replacement externally supplied");
    check(d.manualFpvPose(r.epoch, Long.MAX_VALUE, pose(7)), "largest UI sequence");
    check(!d.manualFpvPose(r.epoch, Long.MAX_VALUE, pose(8)), "max sequence can't repeat");
    check(d.setPresentation(r.epoch, true, Orientation.PORTRAIT), "new surface creates epoch");
    check(d.manualFpvPose(d.snapshot().epoch, 0, pose(9)), "fresh sequence after epoch");
    SharedFrame max = frame(Long.MAX_VALUE, Long.MAX_VALUE, Long.MAX_VALUE, false, false);
    check(d.publishFrame(d.snapshot().epoch, max, null, null), "max immutable stamp");
    check(!d.publishFrame(d.snapshot().epoch, frame(Long.MAX_VALUE, 0, 0, true, true),
        null, null), "no timestamp wrap");
  }

  static void randomized() {
    Random rng = new Random(0x534b594455414cL);
    FlightDualView d = fresh(true, FpvMode.PRESET);
    long input = 0, nextFrame = 0;
    Snapshot stale = null;
    for (int i = 0; i < 30_000; i++) {
      Snapshot before = d.snapshot();
      invariants(before);
      int op = rng.nextInt(10);
      Pose p = pose(rng.nextInt(100));
      switch (op) {
        case 0:
          boolean expectedSwap = before.foreground && before.pipVisible
              && (before.primary == View.OBSERVER || before.insetCompositionReady);
          check(d.swap(before.epoch, input++) == expectedSwap, "random swap condition");
          if (expectedSwap && before.primary == View.FPV) {
            check(d.snapshot().observerPose == before.observerPose, "promotion composition");
            check(d.snapshot().observerMode == ObserverMode.FREE, "promotion default");
          }
          check(d.snapshot().fpv == before.fpv, "swap never edits FPV");
          break;
        case 1:
          d.setPipVisible(before.epoch, input++, !before.pipVisible);
          check(d.snapshot().primary == before.primary && d.snapshot().fpv == before.fpv,
              "visibility doesn't edit roles/FPV");
          break;
        case 2:
          d.setPresentation(before.epoch, rng.nextBoolean(),
              rng.nextBoolean() ? Orientation.PORTRAIT : Orientation.LANDSCAPE);
          check(d.snapshot().primary == before.primary && d.snapshot().observerPose == before.observerPose
              && d.snapshot().fpv == before.fpv, "lifecycle preserves cameras");
          break;
        case 3:
          check(d.manualFpvPose(before.epoch, input++, p)
              == (before.foreground && before.primary == View.FPV), "random FPV input owner");
          check(d.snapshot().observerPose == before.observerPose, "FPV input doesn't move observer");
          break;
        case 4:
          check(d.freeObserverPose(before.epoch, input++, p)
              == (before.foreground && before.primary == View.OBSERVER), "random observer input owner");
          check(d.snapshot().fpv == before.fpv, "observer input doesn't move FPV");
          break;
        case 5:
          d.setObserverAuto(before.epoch, input++, rng.nextBoolean());
          check(d.snapshot().observerPose == before.observerPose, "auto selection keeps composition");
          break;
        case 6:
          d.selectPreset(before.epoch, input++, "route-" + rng.nextInt(4));
          check(d.snapshot().fpv.pose == before.fpv.pose, "selection doesn't jump");
          break;
        case 7:
          check(d.presentedObserverInset(before, p)
              == (before.foreground && before.pipVisible && before.primary == View.FPV),
              "random presented inset");
          break;
        case 8:
          SharedFrame f = frame(1, ++nextFrame, 100 + nextFrame * 10, rng.nextBoolean(), rng.nextBoolean());
          check(d.publishFrame(before.epoch, f,
              before.fpv.mode == FpvMode.PRESET ? p : null,
              before.observerMode == ObserverMode.AUTO ? p : null), "random shared frame");
          check(d.snapshot().frame == f, "exact external frame identity");
          if (before.fpv.mode == FpvMode.MANUAL) check(before.fpv == d.snapshot().fpv, "manual held");
          if (before.observerMode != ObserverMode.AUTO)
            check(before.observerPose == d.snapshot().observerPose, "non-AUTO held");
          break;
        default:
          if (stale != null && stale.epoch != before.epoch) {
            check(!d.swap(stale.epoch, Long.MAX_VALUE), "stale queued tap");
            check(!d.presentedObserverInset(stale, p), "stale queued composition");
          }
      }
      Snapshot after = d.snapshot();
      if (op != 8) unchangedScene(before, after);
      if (before.epoch != after.epoch) stale = before;
      invariants(after);
    }
    System.out.println("seeded transitions=30000");
  }

  static void concurrentPublication() throws InterruptedException {
    FlightDualView d = fresh(true, FpvMode.PRESET);
    AtomicReference<Throwable> failure = new AtomicReference<>();
    CountDownLatch start = new CountDownLatch(1);
    Thread reader = new Thread(() -> {
      try {
        start.await();
        for (int i = 0; i < 20_000; i++) invariants(d.snapshot());
      } catch (Throwable t) { failure.set(t); }
    });
    Thread writer = new Thread(() -> {
      try {
        start.await();
        for (int i = 0; i < 5000; i++) {
          Snapshot s = d.snapshot();
          check(s.primary == View.FPV, "roundtrip starts FPV");
          check(d.presentedObserverInset(s, pose(i % 100)), "fresh presentation");
          check(d.swap(s.epoch, 0), "promote atomic");
          Snapshot promoted = d.snapshot();
          check(d.swap(promoted.epoch, 0), "demote atomic");
          unchangedScene(s, d.snapshot());
        }
      } catch (Throwable t) { failure.set(t); }
    });
    reader.start(); writer.start(); start.countDown(); reader.join(); writer.join();
    if (failure.get() != null) throw new AssertionError("concurrent snapshot failure", failure.get());
    check(d.snapshot().primary == View.FPV, "all roundtrips completed");
    System.out.println("concurrent roundtrips=5000 reader publications=20000");
  }

  public static void main(String[] args) throws Exception {
    compositionAndFocus();
    hiddenAndRestore();
    boundsAndStale();
    randomized();
    concurrentPublication();
    System.out.println("FlightDualViewCheck " + checks.get() + " assertions PASS");
  }
}
