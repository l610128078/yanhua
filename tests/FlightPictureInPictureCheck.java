package cn.sky.bloom;

import java.util.Random;
import static cn.sky.bloom.FlightPictureInPicture.*;

/** Deterministic, pure host contract tests. No UI, renderer, OS PiP or device claims. */
final class FlightPictureInPictureCheck {
  static int checks;
  static void ok(boolean v, String message) {
    checks++; if (!v) throw new AssertionError(message);
  }
  static boolean eq(Rect a, Rect b) {
    return a.left == b.left && a.top == b.top && a.right == b.right && a.bottom == b.bottom;
  }
  static boolean inside(Rect a, Rect b) {
    return a.empty() || a.left >= b.left && a.top >= b.top && a.right <= b.right && a.bottom <= b.bottom;
  }
  static int x(Rect r) { return r.left + r.width() / 2; }
  static int y(Rect r) { return r.top + r.height() / 2; }
  static void verify(Layout l, Rect safe, Rect... hud) {
    ok(inside(l.panel, safe) && inside(l.restore, safe), "whole geometry in safe area");
    ok(inside(l.close, l.panel) && inside(l.resize, l.panel), "controls in panel");
    ok(!l.close.overlaps(l.resize) && !l.restore.overlaps(l.panel), "disjoint controls");
    for (Rect obstacle : hud) if (obstacle != null)
      ok(!obstacle.overlaps(l.panel) && !obstacle.overlaps(l.restore), "existing HUD not covered");
    ok(l.shouldDrawInset() == !l.panel.empty(), "render intent");
    ok(!l.toggleLabel().isEmpty() && !l.accessibilityState().isEmpty(), "descriptive state");
    if (l.display == Display.SHOWN) {
      ok(l.panel.width() >= MIN_WIDTH && l.panel.width() <= MAX_WIDTH, "bounded width");
      ok(Math.abs(16*l.panel.height() - 9*l.panel.width()) <= 8, "16:9 rounding");
      ok(l.close.width() == 48 && l.close.height() == 48 && l.resize.width() == 48 && l.resize.height() == 48,
          "full size controls");
      ok(l.hit(x(l.close), y(l.close)) == Target.CLOSE && l.hit(x(l.resize), y(l.resize)) == Target.RESIZE,
          "control hit priority");
      ok(l.hit(x(l.panel), y(l.panel)) == Target.BODY, "center is reachable body");
      ok(l.hit(l.panel.right, l.panel.top) == Target.NONE, "half-open edge");
    } else {
      ok(l.panel.empty() && l.close.empty() && l.resize.empty(), "no invisible targets");
      ok(l.hit(x(l.restore), y(l.restore)) == Target.NONE, "restore is a separate HUD action");
      ok(l.restore.empty() || l.restore.width() == 48 && l.restore.height() == 48, "restorable target size");
    }
  }
  static void exampleGeometry() {
    Rect area = new Rect(7, 24, 382, 817);
    Rect[] obstacles = {new Rect(7,24,55,72), new Rect(205,24,382,72),
        new Rect(7,651,146,817), new Rect(222,651,382,817), new Rect(190,585,382,641)};
    Window w = new Window(area, obstacles);
    FlightPictureInPicture p = new FlightPictureInPicture(w, null);
    verify(p.layout(), area, obstacles);
    ok(p.layout().display == Display.HIDDEN && !p.accessibleSwap(), "legacy/default off");
    p.show(true); verify(p.layout(), area, obstacles);
    ok(p.layout().display == Display.SHOWN, "portrait fits");
    p.position(.22,.84,.80);
    Saved saved = p.save();
    Rect orig = p.layout().panel;
    Rect landscape = new Rect(36,8,827,375);
    p.setWindow(new Window(landscape, new Rect(36,217,166,375), new Rect(678,217,827,375)));
    ok(p.save()==saved && p.layout().display == Display.SHOWN, "rotation preserves preference");
    p.setWindow(w); ok(eq(p.layout().panel, orig), "rotation round trip");
    p.show(false); p = new FlightPictureInPicture(w,p.save());
    ok(p.layout().display == Display.HIDDEN && p.save().size == saved.size, "hidden survives recreate");
    p.show(true); ok(eq(p.layout().panel,orig), "restore customized layout");
    Rect block = new Rect(0,0,200,200);
    Rect[] mutable = {block};
    Window crowded = new Window(block, mutable);
    mutable[0] = null;
    p.setWindow(crowded);
    ok(p.layout().display == Display.NO_ROOM && p.layout().restore.empty(), "copied occlusions and fail closed");
    ok(p.save().shown && !p.accessibleSwap(), "collision doesn't delete preference or allow swap");
    p.setWindow(new Window(new Rect(0,0,64,64)));
    ok(p.layout().display == Display.NO_ROOM && !p.layout().restore.empty(), "only toggle fits");
    p.setWindow(new Window(new Rect(0,0,128,72)));
    ok(p.layout().panel.width()==128 && p.layout().panel.height()==72, "exact minimum fit");
    p.setWindow(new Window(new Rect(0,0,127,71)));
    ok(p.layout().panel.empty(), "never shrink touch targets");
    p.setWindow(new Window(new Rect(0,0,246,216), new Rect(0,0,118,216)));
    ok(p.layout().panel.width()==128 && p.layout().panel.left==118, "fit exact minimum after larger choices collide");
    p.setWindow(new Window(new Rect(Integer.MAX_VALUE-384, Integer.MAX_VALUE-768,
        Integer.MAX_VALUE, Integer.MAX_VALUE)));
    verify(p.layout(),new Rect(Integer.MAX_VALUE-384,Integer.MAX_VALUE-768,Integer.MAX_VALUE,Integer.MAX_VALUE));
    Saved bad = new Saved(true,Double.NaN,Double.NEGATIVE_INFINITY,Double.POSITIVE_INFINITY);
    ok(bad.x==1 && bad.y==0 && bad.size==Saved.DEFAULT.size, "corrupt saved data normalized");
  }
  static boolean tap(FlightPictureInPicture p, int id, int x, int y, long down) {
    Result a = p.touch(Event.DOWN,id,x,y,down), b = p.touch(Event.UP,id,x,y,down+20);
    ok(a.consumed && b.consumed, "tap captured");
    return a.swap || b.swap;
  }
  static void gestures() {
    Window w = new Window(new Rect(0,0,900,500));
    FlightPictureInPicture p = new FlightPictureInPicture(w, null);
    p.show(true); p.position(.40,.55,.58);
    int x=x(p.layout().panel), y=y(p.layout().panel);
    ok(!tap(p,1,x,y,100) && p.pendingTap(), "single deferred");
    ok(!p.touch(Event.TICK,-1,0,0,420).swap && p.touch(Event.TICK,-1,0,0,421).swap, "300ms boundary");
    ok(!p.touch(Event.TICK,-1,0,0,700).swap, "only one intent");
    ok(!tap(p,1,x,y,800), "first half of double");
    ok(!tap(p,2,x+2,y+2,1120) && !p.pendingTap(), "second down at threshold still double");
    ok(p.save().x==1 && p.save().y==0 && p.save().size==Saved.DEFAULT.size, "double resets geometry");
    x=x(p.layout().panel); y=y(p.layout().panel);
    ok(!tap(p,1,x-22,y,1500), "first separate tap");
    ok(tap(p,1,x+22,y,1600) && p.touch(Event.TICK,-1,0,0,1922).swap, "two spatially distinct taps");
    Rect before = p.layout().panel;
    p.touch(Event.DOWN,9,x,y,2000);
    ok(!p.touch(Event.DOWN,10,0,499,2001).consumed && !p.touch(Event.UP,10,0,499,2002).consumed,
        "other control remains independent");
    ok(p.touch(Event.MOVE,9,x-95,y+90,2020).consumed, "drag captured");
    ok(!p.touch(Event.UP,9,x-95,y+90,2040).swap && !p.pendingTap(), "drag not a tap");
    ok(p.layout().panel.left==before.left-95 && p.layout().panel.top==before.top+90, "anchored drag offset");
    Rect grip = p.layout().resize;
    int gx=x(grip), gy=y(grip), width=p.layout().panel.width();
    p.touch(Event.DOWN,9,gx,gy,2100);
    p.touch(Event.MOVE,9,gx-70,gy+40,2120);
    p.touch(Event.UP,9,gx-70,gy+40,2150);
    ok(!p.pendingTap() && p.layout().panel.width()>width, "resize never swaps");
    x=x(p.layout().panel); y=y(p.layout().panel);
    tap(p,1,x,y,2200); p.setWindow(w);
    ok(!p.pendingTap() && !p.touch(Event.TICK,-1,0,0,2600).swap, "no stale swap on relayout");
    p.touch(Event.DOWN,1,x,y,2700);
    ok(p.touch(Event.DOWN,2,x+4,y,2701).consumed, "second inset pointer must not leak into main view");
    ok(p.touch(Event.UP,2,x+4,y,2710).consumed, "extra pointer released without clicking");
    p.touch(Event.UP,1,x,y,2720); ok(!p.pendingTap(), "multi pointer doesn't click");
    p.touch(Event.DOWN,1,x,y,2730); p.touch(Event.DOWN,2,x,y,2731);
    p.touch(Event.UP,1,x,y,2732);
    ok(p.touch(Event.MOVE,2,-10,-10,2733).consumed && p.touch(Event.UP,2,-10,-10,2734).consumed,
        "suppressed pointer stays captured even after owner releases");
    ok(!p.pendingTap(), "reverse release order cannot click");
    p.touch(Event.DOWN,1,x,y,2800); p.touch(Event.UP,1,x,y,3160);
    ok(!p.pendingTap(), "long press not a tap");
    p.touch(Event.DOWN,1,x,y,3200); p.touch(Event.MOVE,1,x+9,y,3201); p.touch(Event.UP,1,x,y,3202);
    ok(!p.pendingTap(), "returning drag isn't a click");
    tap(p,1,x,y,3300); p.touch(Event.DOWN,1,x,y,3350); p.touch(Event.MOVE,1,x+25,y,3351);
    p.touch(Event.UP,1,x+25,y,3360); ok(!p.pendingTap(), "drag on second tap disambiguated");
    x=x(p.layout().panel); y=y(p.layout().panel);
    p.touch(Event.DOWN,1,x,y,3400); p.touch(Event.CANCEL,-1,0,0,3402);
    ok(!p.touch(Event.UP,1,x,y,3403).consumed && !p.pendingTap(), "cancel releases capture");
    p.touch(Event.DOWN,1,x,y,3500); p.touch(Event.UP,1,x,y,3499);
    ok(!p.pendingTap(), "backward event cancels");
    p.touch(Event.DOWN,1,x,y,3600); p.touch(Event.MOVE,1,Double.NaN,y,3601);
    ok(!p.touch(Event.UP,1,x,y,3602).consumed, "bad coordinates cancel capture");
    Rect close=p.layout().close;
    x=x(p.layout().panel); y=y(p.layout().panel);
    tap(p,3,x,y,3650);
    ok(!tap(p,3,x(close),y(close),3700), "close within pending tap window cancels swap");
    ok(p.layout().display==Display.HIDDEN && !p.pendingTap() && !p.accessibleSwap(), "close beats body");
    ok(!p.touch(Event.DOWN,1,x,y,3800).consumed, "hidden panel never catches touch");
    Rect restore=p.layout().restore;
    ok(!p.touch(Event.DOWN,1,x(restore),y(restore),3801).consumed, "restore handled by separate host action");
    p.show(true); ok(p.accessibleSwap(), "non-gesture intent");
  }
  static void fuzz() {
    Random random = new Random(0x2027beefL);
    for (int i=0;i<5000;i++) {
      int left=random.nextInt(48), top=random.nextInt(64);
      Rect safe = new Rect(left,top,left+random.nextInt(1600),top+random.nextInt(1600));
      Rect[] hud = new Rect[random.nextInt(8)];
      for (int j=0;j<hud.length;j++) {
        int l=random.nextInt(safe.right+1), t=random.nextInt(safe.bottom+1);
        hud[j]=new Rect(l,t,l+random.nextInt(160),t+random.nextInt(180));
      }
      Window win=new Window(safe,hud);
      FlightPictureInPicture p=new FlightPictureInPicture(win,new Saved(true,
          random.nextDouble(),random.nextDouble(),random.nextDouble()));
      verify(p.layout(),safe,hud);
      if(!p.layout().shouldDrawInset())continue;
      long tm=0;
      for(int k=0;k<8;k++) {
        Rect panel=p.layout().panel;
        if(panel.empty())break;
        int id=random.nextInt(9), x=panel.left+random.nextInt(panel.width()), y=panel.top+random.nextInt(panel.height());
        Result down=p.touch(Event.DOWN,id,x,y,++tm);
        ok(down.consumed,"random down");
        int dx=random.nextInt(401)-200,dy=random.nextInt(401)-200;
        p.touch(Event.MOVE,id,x+dx,y+dy,++tm);
        Result up=p.touch(Event.UP,id,x+dx,y+dy,++tm);
        ok(up.consumed,"random up");
        if(Math.hypot(dx,dy)>SLOP)ok(!p.pendingTap(),"random motion not click");
        verify(p.layout(),safe,hud);
        if(k==3) {
          p.cancel(); Saved saved=p.save(); Layout old=p.layout();
          p=new FlightPictureInPicture(win,saved);
          ok(eq(old.panel,p.layout().panel) && !p.pendingTap(),"recreate is deterministic");
        }
      }
    }
  }
  public static void main(String[] args) {
    exampleGeometry(); gestures(); fuzz();
    System.out.println("FlightPictureInPictureCheck PASS: "+checks+" assertions (5000 seeded windows)");
  }
}
