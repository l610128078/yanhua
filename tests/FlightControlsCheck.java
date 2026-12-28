package cn.sky.bloom;

import java.util.ArrayList;
import java.util.Random;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

/** Standalone virtual-view input contract. Run with FlightControls.java only. */
final class FlightControlsCheck {
  private static int checks;
  private static void ok(boolean value,String message){
    checks++;
    if(!value)throw new AssertionError(message);
  }
  private static void zero(float x,float y,String who){ok(x==0&&y==0,who+" neutral");}
  private static void close(float a,float b,String who){
    ok(Math.abs(a-b)<1e-5f,who+" expected "+b+", got "+a);
  }

  private static void invariant(FlightControls.Snapshot s) {
    float[] a={s.leftX,s.leftY,s.rightX,s.rightY,s.lookX,s.lookY,s.comfortScale};
    for(float x:a)ok(Float.isFinite(x)&&Math.abs(x)<=1.00001f,"finite normalized UI value");
    ok(Math.hypot(s.leftX,s.leftY)<=1.00001,"left bounded");
    ok(Math.hypot(s.rightX,s.rightY)<=1.00001,"right bounded");
    ok(Math.hypot(s.lookX,s.lookY)<=s.comfortScale+1e-5,"look bounded by comfort");
    if(!s.leftHeld)zero(s.leftX,s.leftY,"left");
    if(!s.rightHeld)zero(s.rightX,s.rightY,"right");
    if(!s.lookHeld)zero(s.lookX,s.lookY,"look");
    ok(!s.lookHeld||!s.leftHeld&&!s.rightHeld,"look exclusive with pads");
    if(!s.acceptingInput)ok(!s.leftHeld&&!s.rightHeld&&!s.lookHeld,"blocked state zero ownership");
    ok(s.selectedPreset>=0&&s.selectedPreset<=4,"preset domain");
    ok(s.comfortScale==(s.reducedMotion?FlightControls.REDUCED_MOTION:1f),"comfort display value");
    if(s.closed)ok(!s.acceptingInput,"closed cannot accept");
  }

  private static FlightControls.Handle touch(FlightControls c,FlightControls.Target t,int id,float x,float y){
    FlightControls.Handle h=c.begin(t,id,x,y);
    ok(h!=null&&h.pointerId==id&&h.target==t,"acquire "+t+" "+id);
    return h;
  }

  private static void directed(){
    try{new FlightControls(5,false);throw new AssertionError("accepted unknown preset");}
    catch(IllegalArgumentException expected){checks++;}
    FlightControls c=new FlightControls(4,false);
    FlightControls.Snapshot initial=c.snapshot();
    ok(initial.selectedPreset==4&&initial.acceptingInput&&!initial.reducedMotion,"initial preset and comfort");
    ok(initial==c.snapshot(),"no per-render snapshot allocation without mutation");
    invariant(initial);
    FlightControls.Handle left=touch(c,FlightControls.Target.LEFT,7,.02f,-.01f);
    FlightControls.Snapshot centre=c.snapshot();
    zero(centre.leftX,centre.leftY,"dead-zone left");
    ok(centre.selectedPreset==4&&centre.selectionRevision==initial.selectionRevision,"centre does not take over");
    ok(c.begin(FlightControls.Target.LEFT,8,1,0)==null,"extra finger cannot replace pad owner");
    ok(c.begin(FlightControls.Target.RIGHT,7,1,0)==null,"same pointer cannot claim two slots");
    FlightControls.Handle right=touch(c,FlightControls.Target.RIGHT,2,Float.MAX_VALUE,Float.MAX_VALUE);
    FlightControls.Snapshot both=c.snapshot();
    ok(both.leftHeld&&both.rightHeld,"distinct fingers coexist");
    ok(both.selectedPreset==0&&both.selectionRevision==initial.selectionRevision+1,"intentional stick gesture takes over once");
    close(both.rightX,(float)Math.sqrt(.5),"diagonal X");
    close(both.rightY,(float)Math.sqrt(.5),"diagonal Y");
    ok(c.move(left,.54f,0),"move original left after right acquisition");
    close(c.snapshot().leftX,.5f,"scaled left");
    ok(c.snapshot().selectionRevision==both.selectionRevision,"no repeated takeover callback");
    ok(c.begin(FlightControls.Target.LOOK,9,.1f,.2f)==null,"background look cannot steal simultaneous sticks");
    ok(c.release(left),"release only left");
    zero(c.snapshot().leftX,c.snapshot().leftY,"left released");
    close(c.snapshot().rightY,both.rightY,"right remains active");
    ok(!c.move(left,1,1)&&!c.release(left),"released handle rejected");
    FlightControls.Handle newLeft=touch(c,FlightControls.Target.LEFT,7,-1,0);
    ok(!c.release(left)&&c.snapshot().leftHeld,"reused pointer ID is not old ownership");
    ok(c.move(newLeft,0,-1),"new handle controls its pad");
    ok(!c.move(newLeft,Float.NaN,0),"malformed sample cancels only owning pad");
    zero(c.snapshot().leftX,c.snapshot().leftY,"malformed left neutral");
    ok(c.snapshot().rightHeld,"malformed left preserves right");
    ok(c.release(right),"release right");
    ok(c.snapshot().selectedPreset==0,"manual remains after release");
    ok(c.begin(FlightControls.Target.LEFT,-1,1,0)==null,"negative pointer invalid");
    ok(c.begin(null,1,1,0)==null,"null target invalid");
    ok(c.begin(FlightControls.Target.RIGHT,1,Float.POSITIVE_INFINITY,0)==null,"invalid coordinates reject acquire");
    ok(c.selectPreset(2),"select virtual preset");
    long presetRevision=c.snapshot().selectionRevision;
    FlightControls.Handle look=touch(c,FlightControls.Target.LOOK,6,-1,-1);
    ok(c.move(look,1,1),"look move");
    close(c.snapshot().lookX,(float)Math.sqrt(.5),"look clipped radially");
    ok(c.snapshot().selectedPreset==2&&c.snapshot().selectionRevision==presetRevision,"look does not change preset");
    ok(c.begin(FlightControls.Target.LEFT,6,1,0)==null,"same pointer cannot take pad from look");
    FlightControls.Handle intent=touch(c,FlightControls.Target.LEFT,1,.99f,0);
    ok(!c.snapshot().lookHeld&&!c.release(look),"fresh stick preempts only distinct look handle");
    zero(c.snapshot().lookX,c.snapshot().lookY,"preempted look");
    float normal=c.snapshot().leftX;
    ok(c.setReducedMotion(true),"reduced comfort selected");
    zero(c.snapshot().leftX,c.snapshot().leftY,"comfort changing resets");
    ok(!c.release(intent),"old comfort gesture invalid");
    FlightControls.Handle calm=touch(c,FlightControls.Target.LEFT,1,.99f,0);
    close(c.snapshot().leftX,normal,"comfort does not alter stick response");
    ok(c.release(calm),"calm left up");
    FlightControls.Handle lookCalm=touch(c,FlightControls.Target.LOOK,3,-1,-1);
    ok(c.move(lookCalm,1,1),"calm look move");
    close(c.snapshot().lookX,(float)Math.sqrt(.5)*FlightControls.REDUCED_MOTION,"reduced look");
    close(c.snapshot().comfortScale,FlightControls.REDUCED_MOTION,"reduced display scale");

    long menu=c.openOverlay();
    ok(menu!=0&&!c.snapshot().acceptingInput&&!c.release(lookCalm),"menu neutralizes and rejects old handles");
    ok(c.begin(FlightControls.Target.LEFT,0,1,0)==null,"touch blocked by overlay");
    long other=c.openOverlay();
    ok(other!=menu&&!c.selectOverlayPreset(menu,3)&&!c.closeOverlay(menu),"stale dialog callback ignored");
    ok(!c.selectPreset(1),"direct route selection blocked under modal overlay");
    ok(!c.selectOverlayPreset(other,999)&&!c.snapshot().acceptingInput,"invalid menu selection retained");
    ok(c.selectOverlayPreset(other,3),"valid menu selects and closes");
    ok(c.snapshot().selectedPreset==3&&c.snapshot().acceptingInput&&!c.closeOverlay(other),"stale close after selection ignored");
    long rv=c.snapshot().selectionRevision;
    ok(c.selectPreset(3)&&c.snapshot().selectionRevision==rv+1,"explicit same preset starts one new revision");
    ok(!c.selectPreset(-1),"invalid preset rejected");

    FlightControls.Handle l=touch(c,FlightControls.Target.LEFT,90,1,0);
    FlightControls.Handle r=touch(c,FlightControls.Target.RIGHT,91,0,-1);
    long epoch=c.snapshot().epoch;
    c.layoutChanged();
    ok(c.snapshot().epoch>epoch&&!c.release(l)&&!c.move(r,0,1),"layout invalidates both handles");
    invariant(c.snapshot());
    FlightControls.Handle p=touch(c,FlightControls.Target.LEFT,90,0,1);
    c.pause();
    ok(!c.snapshot().acceptingInput&&!c.move(p,1,1)&&!c.selectPreset(4),"pause blocks touch and late route changes");
    invariant(c.snapshot());
    c.resume();
    FlightControls.Handle after=touch(c,FlightControls.Target.LEFT,90,0,-1);
    ok(!c.release(p)&&c.snapshot().leftHeld,"stale finger after resume cannot clear new finger");
    c.cancelAll();ok(!c.move(after,1,1),"global cancellation");
    invariant(c.snapshot());
    long oldMenu=c.openOverlay();c.pause();c.resume();
    ok(!c.selectOverlayPreset(oldMenu,4)&&c.snapshot().acceptingInput,"pause clears old modal token");
    FlightControls.Handle last=touch(c,FlightControls.Target.RIGHT,1,1,0);
    FlightControls.Snapshot beforeLeave=c.snapshot();
    c.leave();c.resume();
    ok(!c.snapshot().acceptingInput&&c.snapshot().closed&&!c.release(last)
        &&c.begin(FlightControls.Target.RIGHT,1,1,0)==null&&!c.setReducedMotion(false)
        &&c.openOverlay()==0,"leave terminal; cannot revive old view");
    invariant(c.snapshot());
    ok(beforeLeave.rightHeld&&beforeLeave.rightX>0,"old published snapshot stays immutable");
    invariant(initial);ok(initial.selectedPreset==4,"old preset snapshot immutable");
  }

  private static void randomized(){
    Random random=new Random(0xF4C0A1);
    FlightControls c=new FlightControls(4,false);
    ArrayList<FlightControls.Handle> handles=new ArrayList<>();
    long menu=0;
    FlightControls.Snapshot prev=c.snapshot();
    for(int i=0;i<12000;i++){
      int action=random.nextInt(12);
      FlightControls.Target t=FlightControls.Target.values()[random.nextInt(3)];
      FlightControls.Handle known=handles.isEmpty()?null:handles.get(random.nextInt(handles.size()));
      float x=(random.nextFloat()-.5f)*4,y=(random.nextFloat()-.5f)*4;
      switch(action){
        case 0:case 1: {
          FlightControls.Handle h=c.begin(t,random.nextInt(10),x,y);
          if(h!=null)handles.add(h);
          break;
        }
        case 2:c.move(known,x,y);break;
        case 3:c.release(known);ok(!c.release(known),"random repeat release ignored");break;
        case 4:c.move(known,Float.NaN,y);break;
        case 5:c.cancelAll();break;
        case 6:c.layoutChanged();break;
        case 7:c.setReducedMotion(random.nextBoolean());break;
        case 8:menu=c.openOverlay();break;
        case 9:if(random.nextBoolean())c.closeOverlay(menu);else c.selectOverlayPreset(menu,random.nextInt(5));break;
        case 10:c.pause();c.resume();break;
        default:c.selectPreset(random.nextInt(5));break;
      }
      FlightControls.Snapshot now=c.snapshot();
      ok(now.revision>=prev.revision&&now.epoch>=prev.epoch&&now.selectionRevision>=prev.selectionRevision,"monotonic snapshot revisions");
      invariant(now);
      prev=now;
      if(handles.size()>256)handles.subList(0,128).clear();
    }
    c.leave();invariant(c.snapshot());
  }

  private static void concurrentSnapshots()throws Exception{
    FlightControls c=new FlightControls(4,false);
    AtomicBoolean stop=new AtomicBoolean();
    AtomicReference<Throwable> failure=new AtomicReference<>();
    // Do not update the assertion counter from the reader; compare immutable
    // snapshot fields for impossible partial publication instead.
    Thread reader=new Thread(()->{
      try {
        long last=0;
        while(!stop.get()){
          FlightControls.Snapshot s=c.snapshot();
          if(s.revision<last||!Float.isFinite(s.leftX)||!Float.isFinite(s.rightY)||
             (!s.leftHeld&&s.leftX!=0)||(!s.rightHeld&&s.rightY!=0)||
             (!s.acceptingInput&&(s.leftHeld||s.rightHeld||s.lookHeld))||
             (s.lookHeld&&(s.leftHeld||s.rightHeld)))
            throw new AssertionError("incoherent published snapshot");
          last=s.revision;
        }
      }catch(Throwable e){failure.set(e);}
    },"virtual-ui-snapshot-check");
    reader.start();
    for(int i=0;i<5000;i++){
      FlightControls.Handle l=c.begin(FlightControls.Target.LEFT,1,1,0);
      FlightControls.Handle r=c.begin(FlightControls.Target.RIGHT,2,0,-1);
      c.move(l,-1,1);c.release(l);c.release(r);
      c.openOverlay();c.pause();c.resume();c.selectPreset(i%5);
    }
    stop.set(true);reader.join(5000);
    ok(!reader.isAlive()&&failure.get()==null,"reader snapshots coherent: "+failure.get());
    invariant(c.snapshot());
  }

  public static void main(String[] args)throws Exception{
    directed();randomized();concurrentSnapshots();
    System.out.println("PASS virtual input: "+checks+" assertions; two independent pointer slots, exclusive look, dead zone, comfort, stale handles, overlay/lifecycle cancellation, 12000 seeded actions and concurrent snapshot coherence");
  }
}
