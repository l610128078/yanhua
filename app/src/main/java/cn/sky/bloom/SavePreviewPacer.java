package cn.sky.bloom;

/** Camera-thread only. Keep the idle camera responsive while exporting, at up to 10 Hz. */
final class SavePreviewPacer {
  private static final long MIN_INTERVAL_NS = 100_000_000L;
  private boolean active;
  private long last;

  boolean skip(boolean idleExport, long now) {
    if (!idleExport) {
      active = false;
      return false;
    }
    long elapsed = now - last;
    if (active && elapsed >= 0 && elapsed < MIN_INTERVAL_NS) return true;
    active = true;
    last = now;
    return false;
  }
}
