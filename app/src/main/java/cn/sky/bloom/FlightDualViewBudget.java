package cn.sky.bloom;

/**
 * Render-thread policy for the secondary virtual view only. Poll once per
 * preview frame with monotonic elapsed ns, never encoder PTS or scene time.
 * DRAW samples the existing world snapshot. REUSE composites the last texture.
 * SKIP does neither and the caller can release the secondary target.
 * Pass current box dimensions every poll. Only DRAW commits the latest
 * texture dimensions. On REUSE scale the cached texture into the box without
 * reallocating. Call invalidate() for display rotation, view exchange, seek,
 * GL loss or a failed DRAW, never for ordinary resizing.
 */
final class FlightDualViewBudget {
  enum Action { SKIP, DRAW, REUSE }
  enum Status { HIDDEN, LOW_DISABLED, NO_SPACE, ACTIVE, REDUCED }

  // Initial ceilings, not device measurements. P1 owns all feedback windows.
  private static final int[] EDGE = {320, 480, 720};
  private static final int[] RATE = {10, 15, 30};
  private static final long SECOND = 1_000_000_000L;
  private Status status = Status.HIDDEN;
  private int width, height, fps;
  private long previous = -1, lastDraw, credit;

  Status status() { return status; }
  int width() { return width; }
  int height() { return height; }
  int fps() { return fps; }
  void invalidate() { previous = -1; }

  private Action skip(Status reason) {
    status = reason;
    width = height = fps = 0;
    invalidate();
    return Action.SKIP;
  }

  Action poll(FlightQuality primary, boolean visible, boolean hideOnLow,
              int boxWidth, int boxHeight, long nowNs) {
    if (nowNs < 0 || boxWidth < 0 || boxHeight < 0)
      throw new IllegalArgumentException("invalid preview time or size");
    if (!visible) return skip(Status.HIDDEN);
    FlightQuality.Budget b = primary.budget();
    if (hideOnLow && b.preset == FlightQuality.LOW) return skip(Status.LOW_DISABLED);
    if (boxWidth == 0 || boxHeight == 0) return skip(Status.NO_SPACE);

    int rate = Math.min(primary.targetFps(), RATE[b.preset]);
    int nextFps = Math.max(5, rate * (100 - 12 * b.stage) / 100);
    status = b.stage > 0 || b.preset == FlightQuality.LOW ? Status.REDUCED : Status.ACTIVE;
    // Preserve fractional progress across rate changes, even during resize.
    fps = nextFps;

    // Fractional periods survive vsync rounding. Drop backlog after stalls;
    // never render a burst to repay missed secondary frames.
    if (previous < 0 || nowNs < previous || nowNs - previous >= SECOND) {
      credit = 0;
    } else {
      credit += (nowNs - previous) * fps;
      previous = nowNs;
      long elapsed = nowNs - lastDraw;
      if (credit < SECOND - fps || (elapsed < SECOND && elapsed * fps < SECOND / 2))
        return Action.REUSE;
      credit = credit >= 2 * SECOND ? 0 : credit - SECOND;
    }
    // Scale the long edge once. The caller keeps the original box projection.
    int edge = Math.max(boxWidth, boxHeight);
    int limit = b.internalEdge(Math.min(edge, EDGE[b.preset]));
    int size = Math.max(1, limit * (100 - 8 * b.stage) / 100);
    int w = Math.max(1, (int)(((long)boxWidth * size + edge / 2) / edge));
    int h = Math.max(1, (int)(((long)boxHeight * size + edge / 2) / edge));
    width = w;
    height = h;
    previous = lastDraw = nowNs;
    return Action.DRAW;
  }
}
