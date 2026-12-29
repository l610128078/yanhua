package cn.sky.bloom;

import static cn.sky.bloom.FlightDualViewBudget.Action.*;
import static cn.sky.bloom.FlightDualViewBudget.Status.*;

public final class FlightDualViewBudgetCheck {
  private static void check(boolean ok, String why) {
    if (!ok) throw new AssertionError(why);
  }

  private static void cadence(int preset, int hz, int cap) {
    FlightQuality q = new FlightQuality(preset, hz);
    FlightQuality.Budget original = q.budget();
    FlightDualViewBudget p = new FlightDualViewBudget();
    int draws = 0;
    for (int i = 0; i < hz * 30; i++) {
      long now = i * 1_000_000_000L / hz;
      if (p.poll(q, true, false, 1920, 1080, now) == DRAW) draws++;
      check(p.poll(q, true, false, 1920, 1080, now) == REUSE, "duplicate tick");
    }
    check(p.fps() == cap && draws == cap * 30, hz + "Hz draws=" + draws);
    check(q.budget() == original && q.metrics().sampleCount == 0 && q.targetFps() == hz,
        "preview changed primary state");
  }

  private static void lifecycle() {
    FlightQuality q = new FlightQuality(FlightQuality.HIGH, 60);
    FlightDualViewBudget p = new FlightDualViewBudget();
    check(p.poll(q, true, false, 1920, 1080, 0) == DRAW, "first");
    check(p.width() == 720 && p.height() == 405 && p.status() == ACTIVE, "landscape");
    p.invalidate(); // actual display rotation, not a layout resize
    check(p.poll(q, true, false, 1080, 1920, 1) == DRAW, "rotate");
    check(p.width() == 405 && p.height() == 720, "portrait");
    for (int i = 2; i < 1000; i++)
      check(p.poll(q, false, false, 1080, 1920, i) == SKIP, "hidden");
    check(p.status() == HIDDEN && p.width() == 0 && p.height() == 0 && p.fps() == 0, "hidden cost");
    check(p.poll(q, true, false, 1080, 1920, 1000) == DRAW, "show");
    p.invalidate();
    check(p.poll(q, true, false, 1080, 1920, 1000) == DRAW, "lost cache");
    check(p.poll(q, true, false, 1080, 1920, 5) == DRAW, "rollback");
    check(p.poll(q, true, false, 1080, 1920, 850_000_000) == DRAW, "stall");
    check(p.poll(q, true, false, 1080, 1920, 851_000_000) == REUSE, "catch-up");
    check(p.poll(q, true, false, 1080, 1920, Long.MAX_VALUE) == DRAW, "long pause");
    check(p.poll(q, true, false, 0, 10, 0) == SKIP && p.status() == NO_SPACE, "empty");
    q.setPreset(FlightQuality.LOW);
    check(p.poll(q, true, true, 100, 80, 1) == SKIP && p.status() == LOW_DISABLED, "opt out");
    check(p.poll(q, true, false, 100, 80, 2) == DRAW && p.status() == REDUCED, "low");
    check(p.width() == 75 && p.height() == 60, "small box");
    p.poll(q, true, false, Integer.MAX_VALUE, 1, 100_000_002);
    check(p.width() == 240 && p.height() == 1, "edge overflow");
    try {
      p.poll(q, true, false, -1, 1, 4);
      throw new AssertionError("negative width");
    } catch (IllegalArgumentException expected) {
      check(p.width() == 240, "invalid sample mutated state");
    }
  }

  private static void resize(int preset, int expected) {
    FlightQuality q = new FlightQuality(preset, 60);
    FlightDualViewBudget p = new FlightDualViewBudget();
    int draws = 0, w = 0, h = 0;
    for (int i = 0; i < 60; i++) {
      int edge = 200 + i * 2;
      long now = i * 1_000_000_000L / 60;
      FlightDualViewBudget.Action action = p.poll(q, true, false, edge, edge / 2, now);
      if (action == DRAW) {
        draws++;
        w = q.budget().internalEdge(edge);
        h = (w + 1) / 2;
      } else {
        check(action == REUSE, "visible resize skipped");
      }
      check(p.width() == w && p.height() == h, "size must describe cached texture");
    }
    check(draws == expected && draws == p.fps(), "60 Hz resize draws=" + draws);
    check(p.poll(q, true, false, 80, 160, 1_000_000_000L) == DRAW
        && p.height() == q.budget().internalEdge(160), "latest box wins");
    check(p.poll(q, true, false, 160, 80, 1_000_000_001L) == REUSE,
        "aspect change alone is not a rotation event");
    p.invalidate();
    check(p.poll(q, true, false, 160, 80, 1_000_000_002L) == DRAW
        && p.width() == q.budget().internalEdge(160), "explicit invalidation");
  }

  private static void windows() {
    FlightQuality q = new FlightQuality(FlightQuality.HIGH, 50);
    FlightDualViewBudget p = new FlightDualViewBudget();
    int width = 0, fps = 0;
    for (int i = 0; i <= 2505; i++) {
      long t = i * 20_000_000L;
      q.observe(t, 20_000_000, i <= 500 ? 20_000_000 : 1_000_000, -1, -1, -1, 0);
      int stage = i <= 500 ? i / 100 : Math.max(0, 5 - (i - 500) / 400);
      check(q.budget().stage == stage, "P1 hysteresis " + i);
      p.poll(q, true, false, 1280, 720, t);
      if (i > 0 && i <= 505) check(p.width() <= width && p.fps() <= fps, "pressure");
      if (i > 505) check(p.width() >= width && p.fps() >= fps, "recovery");
      width = p.width();
      fps = p.fps();
      if (i == 505) check(width == 345 && fps == 12 && p.status() == REDUCED, "max pressure");
    }
    check(width == 720 && fps == 30 && p.status() == ACTIVE, "full recovery");
    check(q.metrics().sampleCount == 2506, "duplicate feedback");
  }

  public static void main(String[] args) {
    for (int hz : new int[]{15, 24, 30, 45, 60, 90, 120}) {
      cadence(FlightQuality.LOW, hz, 10);
      cadence(FlightQuality.STANDARD, hz, 15);
      cadence(FlightQuality.HIGH, hz, Math.min(30, hz));
    }
    resize(FlightQuality.LOW, 10);
    resize(FlightQuality.STANDARD, 15);
    resize(FlightQuality.HIGH, 30);
    lifecycle();
    windows();
    System.out.println("FlightDualViewBudgetCheck OK");
  }
}
