package cn.sky.bloom;
import java.nio.ByteBuffer;
import static android.opengl.GLES20.*;
/** Actual recordable GLES context, and a non-default parent FBO. No sensors or external media. */
final class FlightDualGlQa{
 static void ck(boolean ok,String name){if(!ok)throw new AssertionError("dual GL "+name);}
 static byte[] pixels(){ByteBuffer b=ByteBuffer.allocateDirect(128*128*4);glReadPixels(0,0,128,128,GL_RGBA,GL_UNSIGNED_BYTE,b);ck(glGetError()==GL_NO_ERROR,"readback");byte[] p=new byte[b.remaining()];b.get(p);return p;}
 static int[] vec(int id,int n){int[] x=new int[n];glGetIntegerv(id,x,0);return x;}
 // Drive the actual Android presenter and FBO lifecycle, not just poll() on the pure policy.
 static String continuousBudget() {
  StringBuilder summary=new StringBuilder();
  for(int q=0;q<3;q++){
   int[] o=Options.def.clone();o[Quality.KEY]=q;FlightQuality qt=new FlightQuality(q,60);
   Flight f=new Flight(o,42,FlightArtBridge.capture(null,o));FlightSceneRenderer primary=new FlightSceneRenderer(f.scene);
   FlightDualPresentation d=new FlightDualPresentation(o,null);d.viewport(128,96);d.choose(true);d.beginSample(1);
   try{
    long alloc=0;int reused=0;
    for(int k=0;k<60;k++){
      float x=.04f+.002f*k,y=.05f+.0008f*k;int width=48+k/2,height=27+k/4;
      FlightDualRecordingUi.Bounds r=new FlightDualRecordingUi.Bounds(x,y,x+width/128f,y+height/128f);
      d.inset(r,width,height);long tick=k*1_000_000_000L/60;
      f.advanceTo(tick/1000,0,0,0,0);long before=d.actualDraws;
      d.draw(f,primary,128,128,qt,false,true,1,tick);
      boolean refreshed=d.actualDraws!=before;
      ck(d.gl.valid,"cache remains present while layout moves");
      if(!refreshed){reused++;ck(d.gl.allocations==alloc,"REUSE reallocated FBO");}
      else ck(d.gl.allocations<=alloc+1,"multiple allocations in one DRAW");
      alloc=d.gl.allocations;d.encodeComposition(f,128,128,tick);
      ck(d.lastEncodedPts==tick && d.lastEncodedInset==refreshed,"stale old-layout receipt not encoded");
      d.composite(f,128,128); // actual preview of the current normalized rectangle, even on REUSE
    }
    int expected=new int[]{10,15,30}[q];ck(d.actualDraws==expected&&reused==60-expected&&d.actualComposites==60,"60Hz moving/resizing inset exceeded cap q="+q+" draws="+d.actualDraws);
    if(q==0){
      long before=d.actualDraws;d.hideWhenLow=true;d.draw(f,primary,128,128,qt,false,true,1,990000000);
      ck(!d.visiblyPresented()&&!d.state.snapshot().pipVisible&&!d.state.snapshot().insetCompositionReady&&!d.swap()&&!d.observer(),"no stale swap or primary focus loss while low disabled");
      d.encodeComposition(f,128,128,990000000);ck(!d.lastEncodedInset&&d.actualDraws==before&&!d.gl.valid,"no stale encode/texture");
      d.hideWhenLow=false;d.draw(f,primary,128,128,qt,false,true,1,991000000);
      ck(d.actualDraws==before+1&&!d.swap(),"not swappable until a real new preview");
      d.composite(f,128,128);ck(d.visiblyPresented(),"real resumption");
    }
    long n=d.actualDraws;ck(d.swap(),"presented inset can swap");
    d.draw(f,primary,128,128,qt,false,true,1,999999999);ck(d.actualDraws==n+1,"immediate new view after swap");
    d.viewport(96,128);d.draw(f,primary,96,128,qt,false,true,1,1000000000);ck(d.actualDraws==n+2,"immediate draw after rotation");
    long comps=d.actualComposites;d.inset(null,0,0);d.draw(f,primary,96,128,qt,false,true,1,1000000001);d.composite(f,96,128);
    ck(d.actualDraws==n+2&&d.actualComposites==comps&&!d.gl.valid,"hidden zero extra work");
    summary.append(" q").append(q).append('=').append(expected).append("/60");
   } finally{d.release();primary.close();}
  }
  return summary.toString();
 }
 static String run()throws Exception{
  try(FlightRecordingInstrumentation.Gl ignored=new FlightRecordingInstrumentation.Gl()){
   int[] tx={0},fbo={0};glGenTextures(1,tx,0);glBindTexture(GL_TEXTURE_2D,tx[0]);glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_MIN_FILTER,GL_LINEAR);glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_MAG_FILTER,GL_LINEAR);
   glTexImage2D(GL_TEXTURE_2D,0,GL_RGBA,128,128,0,GL_RGBA,GL_UNSIGNED_BYTE,null);glGenFramebuffers(1,fbo,0);glBindFramebuffer(GL_FRAMEBUFFER,fbo[0]);
   glFramebufferTexture2D(GL_FRAMEBUFFER,GL_COLOR_ATTACHMENT0,GL_TEXTURE_2D,tx[0],0);ck(glCheckFramebufferStatus(GL_FRAMEBUFFER)==GL_FRAMEBUFFER_COMPLETE,"parent FBO");
   int[] opt=Options.def.clone();Flight f=new Flight(opt,42,FlightArtBridge.capture(null,opt));f.useOrdinaryProgram();f.advanceTo(4600000,0,0,0,0);FlightProjectionFrame sf=f.emitProjectionFrame(1,f.defaultBudget);long world=f.timeUs(),number=f.show.totalShells;
   FlightDualLayers gl=new FlightDualLayers(f.scene);
   try{
    FlightObserverView.Pose eye=new FlightObserverView.Pose(0,-100,48,.7,.04,0,1.2),target=FlightDualPresentation.obs(FlightDualPresentation.pose(f));
    FlightObserverView.Frame mark=FlightObserverView.project(eye,target,FlightObserverView.Mode.CENTERED_INSET,128,128,world,FlightObserverView.Style.DEFAULT);
    ck(mark.visible&&mark.x==0&&mark.y==0,"virtual centered actual camera");
    gl.view(sf,true,mark.pose,null,128,128,12000,f.defaultBudget,false);byte[] plain=pixels();
    gl.view(sf,true,mark.pose,mark,128,128,12000,f.defaultBudget,false);byte[] dot=pixels();
    int close=0,outer=0;for(int y=0;y<128;y++)for(int x=0;x<128;x++){
      int j=(y*128+x)*4,d=Math.abs((plain[j]&255)-(dot[j]&255))+Math.abs((plain[j+1]&255)-(dot[j+1]&255));
      if(Math.abs(x-64)<13&&Math.abs(y-64)<13)close+=d;else outer+=d;
    }
    ck(close>12&&outer==0,"blink is really drawn in center only "+close+"/"+outer);
    glViewport(3,4,111,107);glEnable(GL_SCISSOR_TEST);glScissor(4,5,90,88);
    gl.update(sf,false,target,null,64,36,6500,f.defaultBudget,false);
    ck(vec(GL_FRAMEBUFFER_BINDING,1)[0]==fbo[0]&&java.util.Arrays.equals(vec(GL_VIEWPORT,4),new int[]{3,4,111,107})&&glIsEnabled(GL_SCISSOR_TEST),"cache restored parent state");
    gl.composite(128,128,new FlightDualRecordingUi.Bounds(.5f,0,1,.5f));byte[] composite=pixels();
    int inside=0,outside=0;for(int y=0;y<128;y++)for(int x=0;x<128;x++){int j=(y*128+x)*4;int d=Math.abs((composite[j]&255)-(dot[j]&255));if(y>=64&&x>=64)inside+=d;else outside+=d;}
    ck(inside>64&&outside==0&&gl.draws==1&&gl.composites==1&&f.timeUs()==world&&f.show.totalShells==number,"clean composition region / single world");
    return "\nSKYBLOOM_FPV_DUAL_GL_PASS resizeBudget="+continuousBudget()+" centerDelta="+close+" insetDelta="+inside+" outsideDelta="+outside+" boundFBO restored\n";
   }finally{gl.close();glBindFramebuffer(GL_FRAMEBUFFER,0);glDeleteFramebuffers(1,fbo,0);glDeleteTextures(1,tx,0);}
  }
 }
}
