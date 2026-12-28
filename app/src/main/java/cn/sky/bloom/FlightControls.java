package cn.sky.bloom;

/**
 * Touch state for the app's virtual scenic camera. No device, location, sensor,
 * network or real-world control interface. Mutate on the UI thread; the
 * rendering thread reads one immutable snapshot directly, never replays queued
 * old touch events. The values here are normalized UI gestures only.
 *
 * Adapter: retain the Handle returned by begin for each touched region. On
 * each move, use that handle's pointer ID, not the first MotionEvent index.
 * Release that exact handle for pointer-up, a missing pointer or split-view
 * cancellation. Call cancelAll for a whole-window cancel. Never promote an
 * already-held extra finger to a new handle. Use layoutChanged, pause/resume,
 * and leave for lifecycle transitions. Use an overlay token for menu callbacks.
 *
 * Apply a changed selectionRevision once to the existing virtual preset
 * controller; selectedPreset == MANUAL means manual scenic viewing. Read
 * left/right X/Y and look offsets from the SAME snapshot, including when they
 * return to zero. Look is a temporary virtual view offset; it is deliberately
 * not an alternate world or preset. Keep comfortScale limited to display
 * motion/roll effects: it must not change the two stick UI values or world
 * timing. Persist the reducedMotion preference in the eventual UI adapter.
 */
final class FlightControls {
  static final int MANUAL = 0;
  static final int FIRST_PRESET = 1, LAST_PRESET = 4;
  static final float DEAD_ZONE = .08f;
  static final float REDUCED_MOTION = .55f;

  enum Target { LEFT, RIGHT, LOOK }

  /** Unique identity for one pointer acquisition; an old handle never becomes valid again. */
  static final class Handle {
    final Target target;
    final int pointerId;
    private Handle(Target target, int pointerId) {
      this.target = target;
      this.pointerId = pointerId;
    }
  }

  /** One coherent set of normalized UI values, published only on mutation. */
  static final class Snapshot {
    final float leftX, leftY, rightX, rightY, lookX, lookY, comfortScale;
    final boolean leftHeld, rightHeld, lookHeld, acceptingInput, reducedMotion, closed;
    final int selectedPreset;
    final long revision, epoch, selectionRevision;

    private Snapshot(float leftX, float leftY, float rightX, float rightY,
        float lookX, float lookY, float comfortScale, boolean leftHeld,
        boolean rightHeld, boolean lookHeld, boolean acceptingInput,
        boolean reducedMotion, boolean closed, int selectedPreset,
        long revision, long epoch, long selectionRevision) {
      this.leftX=leftX; this.leftY=leftY; this.rightX=rightX; this.rightY=rightY;
      this.lookX=lookX; this.lookY=lookY; this.comfortScale=comfortScale;
      this.leftHeld=leftHeld; this.rightHeld=rightHeld; this.lookHeld=lookHeld;
      this.acceptingInput=acceptingInput; this.reducedMotion=reducedMotion; this.closed=closed;
      this.selectedPreset=selectedPreset; this.revision=revision; this.epoch=epoch;
      this.selectionRevision=selectionRevision;
    }
  }

  private static final class Slot {
    Handle handle;
    float x, y, originX, originY;
    void clear() {
      handle=null;
      x=y=originX=originY=0;
    }
  }

  private final Slot[] slots={new Slot(), new Slot(), new Slot()};
  private boolean resumed=true, reducedMotion, closed;
  private long overlayToken, nextOverlayToken=1, epoch=1, revision, selectionRevision=1;
  private int selectedPreset;
  private volatile Snapshot published;

  FlightControls(int initialPreset, boolean reducedMotion) {
    if(!validPreset(initialPreset)) throw new IllegalArgumentException("virtual preset");
    this.selectedPreset=initialPreset;
    this.reducedMotion=reducedMotion;
    publish();
  }

  private static boolean validPreset(int id) { return id>=MANUAL && id<=LAST_PRESET; }
  private Slot slot(Target target) { return slots[target.ordinal()]; }
  private boolean ready() { return resumed&&!closed&&overlayToken==0; }
  private static boolean finite(float x,float y) {
    return Float.isFinite(x)&&Float.isFinite(y);
  }
  private static float clampCoordinate(float value) { return Math.max(-1f,Math.min(1f,value)); }
  private boolean owns(Handle handle) {
    return handle!=null&&slot(handle.target).handle==handle;
  }
  private boolean pointerOwned(int pointerId) {
    for(Slot s:slots) if(s.handle!=null&&s.handle.pointerId==pointerId) return true;
    return false;
  }

  private void clearAll() {
    for(Slot s:slots) s.clear();
    epoch++;
  }

  private void publish() {
    Slot left=slot(Target.LEFT),right=slot(Target.RIGHT),look=slot(Target.LOOK);
    float scale=reducedMotion?REDUCED_MOTION:1f;
    published=new Snapshot(left.x,left.y,right.x,right.y,look.x*scale,look.y*scale,
        scale,left.handle!=null,right.handle!=null,look.handle!=null,ready(),
        reducedMotion,closed,selectedPreset,++revision,epoch,selectionRevision);
  }

  Snapshot snapshot() { return published; }

  /**
   * Coordinates for a stick: normalized relative to pad centre and radius,
   * positive vertical towards the top. Look coordinates: normalized viewport
   * position. Extra same-pad contacts and duplicate pointer IDs are ignored.
   * Look only acquires when both sticks are idle; a fresh stick cancels look.
   */
  synchronized Handle begin(Target target,int pointerId,float x,float y) {
    if(target==null||pointerId<0||!ready()||!finite(x,y)||pointerOwned(pointerId))return null;
    Slot s=slot(target);
    if(s.handle!=null)return null;
    if(target==Target.LOOK) {
      if(slot(Target.LEFT).handle!=null||slot(Target.RIGHT).handle!=null)return null;
    }else {
      // Stick intent wins over background look; invalidate its old handle.
      slot(Target.LOOK).clear();
    }
    Handle handle=new Handle(target,pointerId);
    s.handle=handle;
    if(target==Target.LOOK) {
      s.originX=clampCoordinate(x);s.originY=clampCoordinate(y);
      s.x=s.y=0;
    }else applyStick(s,x,y);
    publish();
    return handle;
  }

  /** Invalid samples cancel the exact owning region, never feed NaN into rendering. */
  synchronized boolean move(Handle handle,float x,float y) {
    if(!ready()||!owns(handle))return false;
    Slot s=slot(handle.target);
    if(!finite(x,y)) {
      s.clear();publish();return false;
    }
    if(handle.target==Target.LOOK) {
      double dx=(double)clampCoordinate(x)-s.originX;
      double dy=(double)clampCoordinate(y)-s.originY;
      double radius=Math.hypot(dx,dy);
      double scale=radius>1d?1d/radius:1d;
      s.x=(float)(dx*scale);s.y=(float)(dy*scale);
    }else applyStick(s,x,y);
    publish();return true;
  }

  private void applyStick(Slot s,float x,float y) {
    double radius=Math.hypot((double)x,(double)y);
    if(radius<=DEAD_ZONE) { s.x=s.y=0; return; }
    double strength=Math.min(1d,(radius-DEAD_ZONE)/(1d-DEAD_ZONE));
    s.x=(float)(x/radius*strength);s.y=(float)(y/radius*strength);
    if(selectedPreset!=MANUAL) {
      selectedPreset=MANUAL;
      selectionRevision++;
    }
  }

  /** UP, split target CANCEL, or a lost pointer use this exact handle. */
  synchronized boolean release(Handle handle) {
    if(!owns(handle))return false;
    slot(handle.target).clear();publish();return true;
  }

  /** Whole gesture CANCEL/focus loss; both pads and look return to neutral. */
  synchronized void cancelAll() {
    clearAll();publish();
  }

  /** Active menu tokens make late callbacks from a replaced menu harmless. */
  synchronized long openOverlay() {
    if(closed||!resumed)return 0;
    overlayToken=nextOverlayToken++;
    clearAll();publish();return overlayToken;
  }

  synchronized boolean closeOverlay(long token) {
    if(closed||!resumed||token==0||token!=overlayToken)return false;
    overlayToken=0;clearAll();publish();return true;
  }

  /** For a direct user selection outside a modal overlay. */
  synchronized boolean selectPreset(int preset) {
    if(!ready()||!validPreset(preset))return false;
    select(preset);return true;
  }

  /** For a menu callback; the matching current token is mandatory. */
  synchronized boolean selectOverlayPreset(long token,int preset) {
    if(closed||!resumed||token==0||token!=overlayToken||!validPreset(preset))return false;
    overlayToken=0;select(preset);return true;
  }

  private void select(int preset) {
    // Even choosing the same preset explicitly is a new start request.
    selectedPreset=preset;selectionRevision++;
    clearAll();publish();
  }

  synchronized boolean setReducedMotion(boolean reduced) {
    if(closed)return false;
    if(reducedMotion!=reduced) {
      reducedMotion=reduced;
      clearAll();publish();
    }
    return true;
  }

  /** Called when control dimensions or orientation change. Old handles are invalid. */
  synchronized void layoutChanged() { clearAll();publish(); }

  synchronized void pause() {
    resumed=false;overlayToken=0;clearAll();publish();
  }

  synchronized void resume() {
    if(closed)return;
    resumed=true;overlayToken=0;clearAll();publish();
  }

  /** A new virtual-scene entry creates a fresh controller; this one cannot be revived. */
  synchronized void leave() {
    closed=true;resumed=false;overlayToken=0;clearAll();publish();
  }
}
