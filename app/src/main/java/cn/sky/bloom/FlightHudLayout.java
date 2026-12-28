package cn.sky.bloom;

/**
 * Immutable, density-independent geometry for the fictional scenic-view HUD.
 * The Activity supplies current window dimensions and system safe insets in dp
 * (rounded inward for the safe rectangle). All rectangles use root-window
 * coordinates, half-open [left,right) x [top,bottom). This class does not own
 * gestures, scene controls, recorder state, rendering or Android Views.
 */
final class FlightHudLayout {
  static final int MIN_TOUCH_DP=48, MIN_PAD_DP=64, MAX_PAD_DP=148;
  private static final int GAP=8, MARGIN=8, STATUS_MIN=72;

  enum Hand { LEFT, RIGHT }

  static final class Rect {
    static final Rect EMPTY=new Rect(0,0,0,0);
    final int left,top,right,bottom;
    private Rect(int l,int t,int r,int b) { left=l;top=t;right=r;bottom=b; }
    int width(){return right-left;}
    int height(){return bottom-top;}
    boolean isEmpty(){return width()==0||height()==0;}
    boolean contains(int x,int y){return x>=left&&x<right&&y>=top&&y<bottom;}
    boolean overlaps(Rect other){
      return !isEmpty()&&!other.isEmpty()&&left<other.right&&right>other.left
          &&top<other.bottom&&bottom>other.top;
    }
    boolean within(Rect outer){
      return isEmpty()||left>=outer.left&&right<=outer.right&&top>=outer.top&&bottom<=outer.bottom;
    }
    boolean same(Rect other){
      return left==other.left&&top==other.top&&right==other.right&&bottom==other.bottom;
    }
  }

  final Rect safe,exit,route,hudToggle,leftPad,rightPad,record,recordStatus;
  /** Compact controls need icon/short labels plus accessible descriptions. */
  final boolean compactRoute,compactRecord,inlineRecordStatus;
  /** Some controls cannot fit without clipping or shrinking below accessible size. */
  final boolean constrained;
  /** True only when actual pad bounds, not recording/status visibility, change. */
  boolean padsChangedFrom(FlightHudLayout previous){
    return previous==null||!leftPad.same(previous.leftPad)||!rightPad.same(previous.rightPad);
  }

  private FlightHudLayout(Rect safe,Rect exit,Rect route,Rect toggle,Rect left,Rect right,
      Rect record,Rect status,boolean compactRoute,boolean compactRecord,boolean constrained,
      boolean hudVisible,boolean recordingVisible) {
    this.safe=safe;this.exit=exit;this.hudToggle=toggle;
    this.route=hudVisible?route:Rect.EMPTY;
    this.leftPad=hudVisible?left:Rect.EMPTY;this.rightPad=hudVisible?right:Rect.EMPTY;
    this.record=recordingVisible?record:Rect.EMPTY;
    this.recordStatus=recordingVisible?status:Rect.EMPTY;
    this.compactRoute=compactRoute;this.compactRecord=compactRecord;
    this.inlineRecordStatus=recordingVisible&&!record.isEmpty()&&status.isEmpty();
    this.constrained=constrained;
  }

  /**
   * hudVisible hides the route selector and both pads but retains exit and the
   * HUD toggle (which restores the layout). recordingVisible is independently
   * controlled by the recording UI; hiding it does not resize or move pads or
   * other buttons. A clean recorded image comes from the existing separate
   * scene renderer, not from these flags. The outer Activity is responsible for
   * accessibility focus/labels, visibility and cancellation on pad changes.
   *
   * On normal windows use two bottom-corner pads and keep the recording button
   * near the chosen hand. On wide/short windows use the space between pads; on
   * narrow/tall windows use a separate row immediately above them. If safe
   * space is extremely small, suppress whole controls rather than overlap,
   * clip, or create undersized touch targets.
   */
  static FlightHudLayout of(int width,int height,int safeLeft,int safeTop,int safeRight,
      int safeBottom,float fontScale,Hand hand,boolean hudVisible,boolean recordingVisible) {
    width=Math.max(0,width);height=Math.max(0,height);
    int l=clamp(safeLeft,0,width),t=clamp(safeTop,0,height);
    int r=width-clamp(safeRight,0,width-l),b=height-clamp(safeBottom,0,height-t);
    Rect safe=new Rect(l,t,r,b);
    int sw=r-l,sh=b-t;
    Rect exit=Rect.EMPTY,route=Rect.EMPTY,toggle=Rect.EMPTY,left=Rect.EMPTY,
        right=Rect.EMPTY,record=Rect.EMPTY,status=Rect.EMPTY;
    if(sw<MIN_TOUCH_DP||sh<MIN_TOUCH_DP)
      return new FlightHudLayout(safe,exit,route,toggle,left,right,record,status,true,true,true,
          hudVisible,recordingVisible);

    // Margin is expendable before accessible hit targets. Insets never are.
    if(sw>=MIN_TOUCH_DP+2*MARGIN){l+=MARGIN;r-=MARGIN;}
    if(sh>=MIN_TOUCH_DP+2*MARGIN){t+=MARGIN;b-=MARGIN;}
    int w=r-l,h=b-t;
    float fs=Float.isFinite(fontScale)&&fontScale>0?clamp(fontScale,1,2):1;
    int desired=(int)Math.ceil(MIN_TOUCH_DP*Math.sqrt(fs));
    int touch=Math.min(desired,Math.min(w,h));
    int routeLabelWidth=(int)Math.ceil(126*fs),recordLabelWidth=(int)Math.ceil(64*fs);
    boolean leftHand=hand==Hand.LEFT;
    // Keep an exit and the restore toggle visible when the main HUD is hidden.
    if(w>=3*touch+2*GAP){
      exit=box(l,t,touch,touch);
      toggle=box(r-touch,t,touch,touch);
      int routeWidth=Math.min(routeLabelWidth,w-2*touch-2*GAP);
      route=box(r-touch-GAP-routeWidth,t,routeWidth,touch);
      t=advance(t,touch,b);
    }else if(w>=2*touch+GAP){
      exit=box(l,t,touch,touch);
      toggle=box(r-touch,t,touch,touch);
      t=advance(t,touch,b);
      // Prefer a second header row only if the record row can also fit.
      if(b-t>=2*touch+GAP){
        route=box(l,t,Math.min(routeLabelWidth,w),touch);
        t=advance(t,touch,b);
      }
    }else{
      // Extremely narrow split: restore toggle first, then exit if safe.
      toggle=box(leftHand?l:r-touch,t,touch,touch);
      t=advance(t,touch,b);
      if(b-t>=touch){
        exit=box(leftHand?l:r-touch,t,touch,touch);
        t=advance(t,touch,b);
      }
      if(b-t>=2*touch+GAP){
        route=box(l,t,Math.min(routeLabelWidth,w),touch);
        t=advance(t,touch,b);
      }
    }
    int remaining=b-t;
    int maxPad=Math.min(MAX_PAD_DP,Math.min((w-GAP)/2,remaining));
    // Wide layouts leave room for a record control in the bottom gap;
    // otherwise preserve larger pads with a separate record row.
    int centerSize=Math.min(maxPad,(w-touch-2*GAP)/2);
    int stackedSize=Math.min(maxPad,remaining-touch-GAP);
    boolean center=remaining>=touch&&centerSize>=MIN_PAD_DP&&(w>=h||stackedSize<MIN_PAD_DP||centerSize>=stackedSize);
    int pad=center?centerSize:stackedSize;
    if(pad>=MIN_PAD_DP){
      left=box(l,b-pad,pad,pad);right=box(r-pad,b-pad,pad,pad);
      if(center){
        int cl=left.right+GAP,cr=right.left-GAP,room=cr-cl;
        int recWidth=Math.min(recordLabelWidth,room);
        recWidth=Math.max(touch,recWidth);
        int recX=leftHand?cl:cr-recWidth;
        record=box(recX,b-touch,recWidth,touch);
        // Separate noninteractive status above the button, if room remains.
        if(pad>=2*touch+GAP&&room>=STATUS_MIN){
          int statusWidth=Math.min(room,(int)Math.ceil(100*fs));
          status=box(leftHand?cl:cr-statusWidth,b-2*touch-GAP,statusWidth,touch);
        }
      }else{
        int recWidth=Math.max(touch,Math.min(recordLabelWidth,w));
        int y=b-pad-GAP-touch;
        record=box(leftHand?l:r-recWidth,y,recWidth,touch);
        int room=w-recWidth-GAP;
        if(room>=STATUS_MIN){
          int statusWidth=Math.min(room,(int)Math.ceil(100*fs));
          status=box(leftHand?record.right+GAP:record.left-GAP-statusWidth,y,statusWidth,touch);
        }
      }
    }else if(remaining>=touch) {
      // Record remains an accessible target when a pad pair will not fit.
      int recWidth=Math.max(touch,Math.min(recordLabelWidth,w));
      record=box(leftHand?l:r-recWidth,b-touch,recWidth,touch);
      int room=w-recWidth-GAP;
      if(room>=STATUS_MIN){
        int statusWidth=Math.min(room,(int)Math.ceil(100*fs));
        status=box(leftHand?record.right+GAP:record.left-GAP-statusWidth,b-touch,statusWidth,touch);
      }
    }
    return new FlightHudLayout(safe,exit,route,toggle,left,right,record,status,
        route.width()<routeLabelWidth,record.width()<recordLabelWidth,
        touch<desired||exit.isEmpty()||route.isEmpty()||left.isEmpty()||record.isEmpty(),
        hudVisible,recordingVisible);
  }
  private static int advance(int pos,int size,int end){
    return pos+size+Math.min(GAP,end-pos-size);
  }
  private static int clamp(int x,int lo,int hi){return Math.max(lo,Math.min(hi,x));}
  private static float clamp(float x,float lo,float hi){return Math.max(lo,Math.min(hi,x));}
  private static Rect box(int x,int y,int w,int h){return new Rect(x,y,x+w,y+h);}
}
