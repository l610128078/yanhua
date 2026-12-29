package cn.sky.bloom;

import java.util.Random;
import java.util.concurrent.CountDownLatch;
import static cn.sky.bloom.FlightDualRecordingUi.*;

/** Isolated JVM contract. No Android, renderer or audio/encoder test doubles. */
public final class FlightDualRecordingUiCheck {
  private static int checks;
  private static void check(boolean ok, String reason) {
    checks++;
    if (!ok) throw new AssertionError(reason);
  }
  private static final Bounds CORNER = new Bounds(.55f, .05f, .96f, .44f);
  private static View other(View role) { return role == View.FPV ? View.OBSERVER : View.FPV; }
  private static Presented frame(Binding b, Object w, long t, View main, Inset inset) {
    return new Presented(b, w, new Object(), t, main, new Object(), inset);
  }
  private static void bad(Runnable r) {
    try { r.run(); } catch (IllegalArgumentException e) { check(true, "invalid rejected"); return; }
    throw new AssertionError("invalid input accepted");
  }
  private static void geometry() {
    new Bounds(0, 0, 1, 1);
    for (float n : new float[]{Float.NaN, Float.NEGATIVE_INFINITY, Float.POSITIVE_INFINITY}) {
      bad(() -> new Bounds(n, 0, 1, 1)); bad(() -> new Bounds(0, n, 1, 1));
      bad(() -> new Bounds(0, 0, n, 1)); bad(() -> new Bounds(0, 0, 1, n));
    }
    bad(() -> new Bounds(0, 0, 0, 1)); bad(() -> new Bounds(0, 1, 1, 0));
    bad(() -> new Bounds(-.1f, 0, 1, 1)); bad(() -> new Bounds(0, 0, 1, 1.1f));
  }
  private static void lifecycle() {
    FlightDualRecordingUi ui = new FlightDualRecordingUi();
    Object world = new Object();
    check(ui.recording(0) == null && ui.recording(-1) == null, "no invalid generation");
    check(!ui.stopped(0) && ui.select(null, Output.MAIN_AND_INSET) == null, "no inactive request");
    Binding first = ui.recording(1);
    check(first != null && first.output == Output.MAIN_ONLY && first.generation == 1, "safe default");
    Inset thumbnail = new Inset(first, world, View.OBSERVER, CORNER, new Object());
    Presented preview = frame(first, world, 0, View.FPV, thumbnail);
    Plan p = ui.take(preview);
    check(p != null && p.main == View.FPV && p.inset == null && p.ptsNs == 0, "clean main only");
    check(p.scene == preview.scene && p.world == world && p.generation == 1, "source identity preserved");
    check(ui.take(preview) == null && ui.take(null) == null, "duplicate suppressed");
    check(ui.select(first, null) == null && ui.select(first, Output.MAIN_ONLY) == first, "invalid/no-op");
    Binding dual = ui.select(first, Output.MAIN_AND_INSET);
    check(dual != first && ui.recording(1) == dual, "same recorder; duplicate start cannot reset choice");
    check(ui.select(first, Output.MAIN_ONLY) == null && ui.presentationChanged(first) == null, "late choice");
    check(ui.take(frame(first, world, 10, View.FPV, thumbnail)) == null, "old in-flight choice");
    check(ui.take(frame(dual, world, 0, View.FPV, null)) == null, "choice cannot reset timestamp fence");
    check(ui.take(frame(dual, world, 10, View.FPV, thumbnail)).inset == null, "old inset not reused");
    Inset actual = new Inset(dual, world, View.OBSERVER, CORNER, new Object());
    Presented both = frame(dual, world, 11, View.FPV, actual);
    p = ui.take(both);
    check(p.inset == actual && p.inset.bounds == CORNER && p.scene == both.scene, "actual clean inset placement");
    check(ui.take(frame(dual, world, 145000000L, View.FPV, actual)).inset == actual,
        "throttled but actually presented cached inset; arbitrary VFR gap");
    Presented alias = new Presented(dual, world, new Object(), 145000001L, View.FPV, actual.layer, actual);
    check(ui.take(alias).inset == null, "cannot encode main layer a second time under another label");
    Binding swapped = ui.presentationChanged(dual);
    check(ui.take(frame(dual, world, 200000000L, View.FPV, actual)) == null, "obsolete swap callback blocked");
    check(ui.take(frame(swapped, world, 200000000L, View.OBSERVER, actual)).inset == null, "no stale inset after swap");
    Inset fpv = new Inset(swapped, world, View.FPV, new Bounds(0, .6f, .4f, 1), new Object());
    p = ui.take(frame(swapped, world, 200000001L, View.OBSERVER, fpv));
    check(p.main == View.OBSERVER && p.inset == fpv, "record the actual exchanged roles");
    Binding hidden = ui.presentationChanged(swapped);
    check(ui.take(frame(hidden, world, 200000002L, View.OBSERVER, null)).inset == null, "hidden/no room/no budget");
    check(ui.take(frame(swapped, world, 200000003L, View.OBSERVER, fpv)) == null, "hidden callback cannot resurrect");
    Inset wrongRole = new Inset(hidden, world, View.OBSERVER, CORNER, new Object());
    Object equalA = new String("x"), equalB = new String("x");
    check(ui.take(frame(hidden, world, 200000003L, View.OBSERVER, wrongRole)).inset == null, "not two main pictures");
    check(ui.take(frame(hidden, equalA, 200000004L, View.OBSERVER,
        new Inset(hidden, equalB, View.FPV, CORNER, new Object()))).inset == null, "same world identity, not equals()");
    FlightDualRecordingUi foreign = new FlightDualRecordingUi();
    Binding different = foreign.recording(1, Output.MAIN_AND_INSET);
    check(ui.take(frame(different, world, 200000005L, View.FPV, null)) == null, "controller-local binding");
    check(ui.stopped(1) && !ui.stopped(1) && ui.recording(1) == null, "stop once; cannot reopen");
    check(ui.take(frame(hidden, world, Long.MAX_VALUE, View.FPV, null)) == null, "nothing after stop");
    check(ui.stopped(3) && ui.recording(2) == null && ui.recording(3) == null, "cancel before delayed recording");
    check(ui.recording(4, null) == null, "invalid choice cannot advance generation");
    Binding next = ui.recording(4, Output.MAIN_AND_INSET);
    check(next.output == Output.MAIN_AND_INSET && ui.recording(4) == next, "explicit preselection on first frame");
    check(!ui.stopped(2) && ui.presentationChanged(hidden) == null, "late stop/edit cannot affect newer generation");
    check(ui.take(frame(next, world, 0, View.FPV, new Inset(next, world, View.OBSERVER, CORNER, new Object()))).inset != null,
        "PTS restarts only on new generation");
    Binding max = ui.recording(Long.MAX_VALUE);
    check(max.output == Output.MAIN_ONLY && ui.take(frame(next, world, 1, View.FPV, null)) == null, "new authoritative session");
    check(ui.take(frame(max, world, Long.MAX_VALUE, View.FPV, null)).ptsNs == Long.MAX_VALUE, "no arithmetic overflow");
    check(ui.take(frame(max, world, Long.MAX_VALUE, View.FPV, null)) == null, "at most one final PTS");
    check(ui.stopped(Long.MAX_VALUE) && ui.recording(Long.MAX_VALUE) == null, "sealed at max generation");
    bad(() -> frame(first, world, -1, View.FPV, null)); bad(() -> frame(first, null, 0, View.FPV, null));
    bad(() -> frame(first, world, 0, null, null)); bad(() -> frame(null, world, 0, View.FPV, null));
    bad(() -> new Presented(first, world, null, 0, View.FPV, new Object(), null));
    bad(() -> new Inset(first, world, null, CORNER, new Object())); bad(() -> new Inset(first, world, View.FPV, null, new Object()));
  }
  /** Deterministic oracle: mixed fixed-step and irregular recorder timestamps; camera
   * role, orientation/geometry, world changes and actual inset visibility vary independently. */
  private static void traces() {
    Random random = new Random(0x50f7c0deL);
    FlightDualRecordingUi ui = new FlightDualRecordingUi();
    for (int g = 1; g <= 80; g++) {
      Binding b = ui.recording(g);
      Object world = new Object();
      View main = View.FPV;
      Output mode = Output.MAIN_ONLY;
      boolean shown = true;
      long t = 0, prev = -1;
      Inset cached = null;
      for (int n = 0; n < 940; n++) {
        Binding old = b;
        int event = random.nextInt(12);
        if (event == 0) { mode = mode == Output.MAIN_ONLY ? Output.MAIN_AND_INSET : Output.MAIN_ONLY; b = ui.select(b, mode); }
        if (event >= 1 && event <= 4) {
          if (event == 1) main = other(main);
          if (event == 2) shown = !shown;
          if (event == 3) world = new Object(); // epoch replacement/seek
          b = ui.presentationChanged(b); // includes rotation/relayout
        }
        if (old != b)
          check(ui.take(frame(old, world, t, main, cached)) == null, "reordered render callback");
        if (shown && random.nextInt(4) != 0)
          cached = new Inset(b, world, other(main), new Bounds(.1f, .2f, .4f, .6f), new Object());
        Inset presented = shown ? cached : null;
        Presented sample = frame(b, world, t, main, presented);
        Plan plan = ui.take(sample);
        check(plan != null && plan.ptsNs > prev && plan.ptsNs == t, "pass through the sole recorder timestamp");
        check(plan.generation == g && plan.main == main && plan.world == world && plan.scene == sample.scene && plan.mainLayer == sample.mainLayer,
            "single coherent main sample");
        boolean include = mode == Output.MAIN_AND_INSET && shown && presented != null && presented.binding == b;
        check(plan.inset == (include ? presented : null), "actual clean companion iff eligible");
        check(ui.take(sample) == null, "no second output at same PTS");
        prev = t;
        t += (g % 2 == 0) ? 33333333L : 1 + random.nextInt(490000000);
      }
      check(ui.stopped(g), "close without extra frame");
    }
  }
  /** Simultaneous duplicate encoder receipts have a single linearization point. */
  private static void parallel() throws InterruptedException {
    FlightDualRecordingUi ui = new FlightDualRecordingUi();
    Binding b = ui.recording(1, Output.MAIN_AND_INSET);
    Object world = new Object();
    for (int i = 0; i < 64; i++) {
      final Presented p = frame(b, world, i, View.FPV, new Inset(b, world, View.OBSERVER, CORNER, new Object()));
      final CountDownLatch go = new CountDownLatch(1);
      final Plan[] results = new Plan[2];
      Thread[] threads = new Thread[2];
      for (int k = 0; k < 2; k++) {
        final int slot = k;
        threads[k] = new Thread(() -> {
          try { go.await(); } catch (InterruptedException ex) { throw new AssertionError(ex); }
          results[slot] = ui.take(p);
        });
        threads[k].start();
      }
      go.countDown();
      for (Thread thread : threads) thread.join();
      check((results[0] == null) != (results[1] == null), "only one concurrent receipt accepted");
    }
  }
  public static void main(String[] args) throws InterruptedException {
    geometry(); lifecycle(); traces(); parallel();
    System.out.println("FlightDualRecordingUiCheck PASS: " + checks + " assertions");
  }
}
