package cn.sky.bloom;

import java.util.HashSet;
import java.util.Set;

/**
 * Layout and touch arbitration for the in-app scenic inset, not Android system PiP.
 * UI-thread only. Coordinates are root-window dp (rectangles include left/top,
 * exclude right/bottom); adapt the existing HUD's occupied bounds, never move it.
 * This class issues a SWAP intent only. It owns no camera, simulation or renderer.
 */
final class FlightPictureInPicture {
  static final int TOUCH = 48, MIN_WIDTH = 128, MAX_WIDTH = 480;
  static final int DOUBLE_MS = 300, TAP_MS = 350, SLOP = 8, DOUBLE_SLOP = 28;

  static final class Rect {
    static final Rect EMPTY = new Rect(0, 0, 0, 0);
    final int left, top, right, bottom;
    Rect(int left, int top, int right, int bottom) {
      this.left = Math.max(0, left);
      this.top = Math.max(0, top);
      this.right = Math.max(this.left, right);
      this.bottom = Math.max(this.top, bottom);
    }
    int width() { return right - left; }
    int height() { return bottom - top; }
    boolean empty() { return left == right || top == bottom; }
    boolean contains(double x, double y) {
      return x >= left && x < right && y >= top && y < bottom;
    }
    boolean overlaps(Rect other) {
      return !empty() && !other.empty() && left < other.right && right > other.left
          && top < other.bottom && bottom > other.top;
    }
  }

  /** Geometry snapshot. safe is the already-inset root rectangle. Null/empty HUD
   * slots are fine. If not even a 48dp action fits, the host must keep its existing
   * non-overlay accessibility/menu action; never steal a HUD tap. */
  static final class Window {
    final Rect safe;
    private final Rect[] blocked;
    Window(Rect safe, Rect... occupied) {
      this.safe = safe == null ? Rect.EMPTY : safe;
      this.blocked = occupied == null ? new Rect[0] : occupied.clone();
    }

    /** Closest legal placement to a preferred top-left: an optimum must be at
     * the preferred coordinate or an edge of the safe/expanded obstacle boxes.
     * No screen-sized grid, and no scan over pixel/dp area. */
    private Rect place(int w, int h, double nx, double ny) {
      if (safe.width() < w || safe.height() < h) return Rect.EMPTY;
      int hiX = safe.right - w, hiY = safe.bottom - h;
      int wantedX = safe.left + (int)Math.round((hiX - safe.left) * nx);
      int wantedY = safe.top + (int)Math.round((hiY - safe.top) * ny);
      int[] xs = new int[3 + blocked.length * 2], ys = new int[xs.length];
      int n = 3;
      xs[0] = wantedX; ys[0] = wantedY;
      xs[1] = safe.left; ys[1] = safe.top; xs[2] = hiX; ys[2] = hiY;
      for (Rect b : blocked) {
        if (b == null || !b.overlaps(safe)) continue;
        xs[n] = clamp(b.left - w, safe.left, hiX);
        ys[n++] = clamp(b.top - h, safe.top, hiY);
        xs[n] = clamp(b.right, safe.left, hiX);
        ys[n++] = clamp(b.bottom, safe.top, hiY);
      }
      Rect best = Rect.EMPTY;
      double score = Double.POSITIVE_INFINITY;
      for (int i = 0; i < n; i++) for (int j = 0; j < n; j++) {
        int x = xs[i], y = ys[j];
        double dx = (double)x - wantedX, dy = (double)y - wantedY;
        double d = dx * dx + dy * dy;
        if (d >= score) continue;
        boolean clear = true;
        for (Rect b : blocked) {
          if (b != null && !b.empty() && x < b.right && y < b.bottom
              && x + w > b.left && y + h > b.top) { clear = false; break; }
        }
        if (clear) {
          best = new Rect(x, y, x + w, y + h);
          if (d == 0) return best;
          score = d;
        }
      }
      return best;
    }
  }

  /** Host maps these primitive fields to its own saved-state mechanism. Old or
   * missing settings default to OFF. Offsets are fractions of usable travel;
   * size is a fraction of the shorter safe side, not old-orientation pixels. */
  static final class Saved {
    static final Saved DEFAULT = new Saved(false, 1, 0, .46);
    final boolean shown;
    final double x, y, size;
    Saved(boolean shown, double x, double y, double size) {
      this.shown = shown;
      this.x = bounded(x, 0, 1, 1); this.y = bounded(y, 0, 1, 0);
      this.size = bounded(size, .20, .85, .46);
    }
  }

  enum Display { HIDDEN, SHOWN, NO_ROOM }
  enum Target { NONE, BODY, CLOSE, RESIZE }
  static final class Layout {
    final Display display;
    final Rect panel, close, resize, restore;
    Layout(Saved s, Window win) {
      int side = Math.min(win.safe.width(), win.safe.height());
      int w = Math.min(win.safe.width(), clamp((int)Math.round(side * s.size), MIN_WIDTH, MAX_WIDTH));
      Rect p = Rect.EMPTY;
      if (s.shown && w >= MIN_WIDTH) {
        // Shrink in discrete steps when a larger inset cannot avoid the HUD.
        for (;;) {
          p = win.place(w, (w * 9 + 8) / 16, s.x, s.y);
          if (!p.empty() || w == MIN_WIDTH) break;
          w = Math.max(MIN_WIDTH, w - 16);
        }
      }
      panel = p;
      display = !p.empty() ? Display.SHOWN : s.shown ? Display.NO_ROOM : Display.HIDDEN;
      close = p.empty() ? Rect.EMPTY : new Rect(p.right - TOUCH, p.top, p.right, p.top + TOUCH);
      resize = p.empty() ? Rect.EMPTY : new Rect(p.left, p.bottom - TOUCH, p.left + TOUCH, p.bottom);
      // Separate host button, never part of panel hit testing. In NO_ROOM the
      // button allows disabling the preference rather than pretending it opened.
      restore = p.empty() ? win.place(TOUCH, TOUCH, 1, 0) : Rect.EMPTY;
    }
    boolean shouldDrawInset() { return display == Display.SHOWN; }
    Target hit(double x, double y) {
      if (!panel.contains(x, y)) return Target.NONE;
      if (close.contains(x, y)) return Target.CLOSE;
      if (resize.contains(x, y)) return Target.RESIZE;
      return Target.BODY;
    }
    String accessibilityState() {
      switch (display) {
        case SHOWN: return "小窗已显示；单击交换视角，双击复位，可拖动或调整大小";
        case NO_ROOM: return "空间不足，小窗暂不显示";
        default: return "小窗已隐藏";
      }
    }
    String toggleLabel() { return display == Display.HIDDEN ? "显示小窗" : "关闭小窗"; }
  }

  enum Event { DOWN, MOVE, UP, TICK, CANCEL }
  static final class Result {
    final boolean consumed, swap;
    Result(boolean consumed, boolean swap) { this.consumed = consumed; this.swap = swap; }
  }

  private Window window;
  private Saved saved;
  private Layout layout;
  private int active = -1;
  // Other fingers that start inside the inset are suppressed until their UP.
  // A finger which starts in another HUD control is not captured here.
  private final Set<Integer> suppressed = new HashSet<>();
  private Target target = Target.NONE;
  private Rect startPanel = Rect.EMPTY;
  private double downX, downY, lastTapX, lastTapY;
  private long downTime, lastTime = -1, tapTime = -1;
  private boolean moved, second, spoiled;

  FlightPictureInPicture(Window window, Saved restored) {
    saved = restored == null ? Saved.DEFAULT : restored;
    setWindow(window);
  }
  Saved save() { return saved; }
  Layout layout() { return layout; }
  /** Called for rotation, HUD changes, safe-area changes, or host reattachment.
   * Do not call every draw; on pause call cancel() before detaching the host. */
  void setWindow(Window value) {
    cancel();
    window = value == null ? new Window(Rect.EMPTY) : value;
    layout = new Layout(saved, window);
  }
  void cancel() {
    active = -1; target = Target.NONE; tapTime = -1; lastTime = -1; suppressed.clear();
    moved = false; second = false; spoiled = false;
  }
  void show(boolean enabled) {
    cancel(); update(new Saved(enabled, saved.x, saved.y, saved.size));
  }
  void reset() {
    cancel(); update(new Saved(saved.shown, Saved.DEFAULT.x, Saved.DEFAULT.y, Saved.DEFAULT.size));
  }
  /** Non-gesture equivalent for a keyboard/accessibility action. */
  void position(double x, double y, double size) {
    cancel(); update(new Saved(saved.shown, x, y, size));
  }
  private void update(Saved value) { saved = value; layout = new Layout(value, window); }
  /** Forward a single swap intent to the existing main-view state owner. */
  boolean accessibleSwap() { cancel(); return layout.shouldDrawInset(); }

  private static boolean finite(double x) { return !Double.isNaN(x) && !Double.isInfinite(x); }
  private static double bounded(double x, double min, double max, double fallback) {
    return finite(x) ? Math.max(min, Math.min(max, x)) : fallback;
  }
  private static int clamp(int x, int min, int max) { return Math.max(min, Math.min(max, x)); }
  private static boolean near(double x, double y, double a, double b, int r) {
    return Math.hypot(x - a, y - b) <= r;
  }

  /** Host schedules one TICK strictly after the 300ms double-tap window if a
   * single tap is pending. Times are monotonic UI event times, never world time.
   * Deliver swap even if consumed is false (e.g. TICK or another HUD's DOWN).
   * A nearby second DOWN takes ownership of the first tap; drag/long hold or
   * cancellation then suppresses accidental swaps. An unrelated HUD finger
   * never moves or releases the captured pointer. Extra fingers beginning in
   * the panel are consumed through UP, without causing a second pointer action. */
  boolean pendingTap() { return tapTime >= 0; }
  Result touch(Event event, int id, double x, double y, long now) {
    if (event == Event.CANCEL || now < 0 || now < lastTime) {
      boolean had = active >= 0 || !suppressed.isEmpty();
      cancel(); return new Result(had, false);
    }
    lastTime = now;
    boolean swap = tapTime >= 0 && now - tapTime > DOUBLE_MS;
    if (swap) tapTime = -1;
    if (event == Event.TICK) return new Result(false, swap);
    if (suppressed.contains(id)) {
      if (event == Event.UP) suppressed.remove(id);
      return new Result(true, swap);
    }
    if (id < 0 || !finite(x) || !finite(y)) {
      if (active >= 0 && id == active) cancel();
      return new Result(false, swap);
    }
    Target under = layout.hit(x, y);
    if (event == Event.DOWN) {
      if (active >= 0 || !suppressed.isEmpty()) {
        if (id == active) { spoiled = true; return new Result(true, swap); }
        if (under == Target.NONE) return new Result(false, swap);
        spoiled = true; suppressed.add(id);
        return new Result(true, swap);
      }
      if (under == Target.NONE) return new Result(false, swap);
      second = tapTime >= 0 && under == Target.BODY && near(x, y, lastTapX, lastTapY, DOUBLE_SLOP);
      if (tapTime >= 0 && !second && under == Target.BODY) swap = true; // separate body taps
      // Pressing close/resize within the arbitration window cancels the pending
      // body tap rather than changing the camera just as a control is used.
      active = id; target = under; startPanel = layout.panel;
      downX = x; downY = y; downTime = now; moved = false; spoiled = false; tapTime = -1;
      return new Result(true, swap);
    }
    if (active < 0 || id != active) return new Result(false, swap);
    if (!near(x, y, downX, downY, SLOP)) moved = true;
    if (moved && !spoiled) {
      double dx = x - downX, dy = y - downY;
      Rect safe = window.safe;
      if (target == Target.BODY) {
        int travelX = safe.width() - startPanel.width(), travelY = safe.height() - startPanel.height();
        update(new Saved(saved.shown,
            travelX == 0 ? saved.x : (startPanel.left - safe.left + dx) / travelX,
            travelY == 0 ? saved.y : (startPanel.top - safe.top + dy) / travelY, saved.size));
      } else if (target == Target.RESIZE) {
        // Bottom-left handle: project displacement onto the inset's aspect diagonal.
        double ratio = 9.0 / 16, shortSide = Math.min(safe.width(), safe.height());
        double width = bounded(startPanel.width() + (-dx + ratio * dy) / (1 + ratio * ratio),
            MIN_WIDTH, MAX_WIDTH, startPanel.width());
        update(new Saved(saved.shown, saved.x, saved.y, width / shortSide));
      }
    }
    if (event == Event.UP) {
      boolean click = !moved && !spoiled && now - downTime <= TAP_MS && under == target;
      Target ended = target;
      active = -1; target = Target.NONE;
      if (click && ended == Target.CLOSE) show(false);
      if (click && ended == Target.BODY) {
        if (second) reset();
        else { tapTime = now; lastTapX = x; lastTapY = y; }
      }
    }
    return new Result(true, swap);
  }
}
