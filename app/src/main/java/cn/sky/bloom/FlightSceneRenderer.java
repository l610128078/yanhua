package cn.sky.bloom;
import java.nio.*;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import static android.opengl.GLES20.*;

/** One actual rendering pass used by preview and recorder. P0 simple anchors; P1 owns richer mesh. */
final class FlightSceneRenderer {
  private final int program;
  private final Lens.ParticleLocations locations;
  private final BaySky bay;
  private final AnchorPass anchors;
  int particleCount,landmarkCount;
  FlightSceneRenderer(FlightWorld.Scene scene){
    program=Lens.lightProgram();locations=new Lens.ParticleLocations(program);bay=new BaySky();anchors=new AnchorPass(scene);
  }
  /** Caller owns the active FBO and the one visual clock tick; no second simulation. */
  int draw(Flight f,int width,int height){
    if(width<1||height<1)throw new IllegalArgumentException("virtual display target");
    Show show=f.show;P0FrameTiming.mark(P0FrameTiming.T.POINTS_B);particleCount=f.render(width/(float)height);P0FrameTiming.mark(P0FrameTiming.T.POINTS_E,particleCount);
    P0FrameTiming.mark(P0FrameTiming.T.CLEAR_B);glViewport(0,0,width,height);glDisable(GL_DEPTH_TEST);glDisable(GL_CULL_FACE);glDisable(GL_SCISSOR_TEST);
    glColorMask(true,true,true,true);glClearColor(.016f,.028f,.068f,1);glClear(GL_COLOR_BUFFER_BIT);
    P0FrameTiming.mark(P0FrameTiming.T.CLEAR_E);P0FrameTiming.mark(P0FrameTiming.T.BAY_B);bay.draw(f);P0FrameTiming.mark(P0FrameTiming.T.BAY_E);P0FrameTiming.mark(P0FrameTiming.T.ANCHOR_B);landmarkCount=anchors.draw(f);P0FrameTiming.mark(P0FrameTiming.T.ANCHOR_E,landmarkCount);
    glEnable(GL_BLEND);glBlendFunc(GL_ONE,GL_ONE);glUseProgram(program);glUniform1f(locations.w,width*.5f);
    P0FrameTiming.mark(P0FrameTiming.T.PARTICLES_B);if(particleCount>0)Lens.drawPointBuffer(locations,show.points,0,particleCount);P0FrameTiming.mark(P0FrameTiming.T.PARTICLES_E);
    return particleCount;
  }
  /** Minimal fixed decorative reference boxes for visibly recognizable virtual world landmarks. */
  private static final class AnchorPass {
    private static final int[] FACES={0,1,2,0,2,3,4,6,5,4,7,6,0,4,5,0,5,1,1,5,6,1,6,2,2,6,7,2,7,3,3,7,4,3,4,0};
    private static final float[] SHADE={.58f,1,.73f,.84f,.66f,.9f};
    private static final int STRIDE=6,VERTICES=36;
    private static final String VERTEX="attribute vec3 p,c;uniform vec3 eye,rightDir,upDir,front;uniform vec2 view;varying mediump vec3 tint;"
        +"void main(){vec3 q=p-eye;float d=dot(front,q);gl_Position=vec4(view.x*dot(rightDir,q),view.y*dot(upDir,q),1.002*d-6.006,d);tint=c;}";
    private static final String FRAGMENT="precision mediump float;varying mediump vec3 tint;void main(){gl_FragColor=vec4(tint,1.);}";
    private final Box[] boxes;
    private final FloatBuffer vertices;
    private final int program,p,c,eye,right,up,front,view;
    private static final class Box{
      final FlightWorld.Landmark landmark;final float[] mesh=new float[VERTICES*STRIDE];double distance;
      Box(FlightWorld.Landmark l){
        landmark=l;
        float[] xx={(float)(l.center.east-l.halfExtents.east),(float)(l.center.east+l.halfExtents.east)};
        float[] yy={(float)(l.center.north-l.halfExtents.north),(float)(l.center.north+l.halfExtents.north)};
        float[] zz={(float)(l.center.up-l.halfExtents.up),(float)(l.center.up+l.halfExtents.up)};
        int[][] corners={{0,0,0},{1,0,0},{1,1,0},{0,1,0},{0,0,1},{1,0,1},{1,1,1},{0,1,1}};
        int at=0;for(int i=0;i<FACES.length;i++){
          int[] q=corners[FACES[i]];float shade=l.emissive>0?(float)(.75+.25*l.emissive):SHADE[i/6];
          mesh[at++]=xx[q[0]];mesh[at++]=yy[q[1]];mesh[at++]=zz[q[2]];
          mesh[at++]=((l.rgb>>>16)&255)*shade/255;mesh[at++]=((l.rgb>>>8)&255)*shade/255;mesh[at++]=(l.rgb&255)*shade/255;
        }
      }
    }
    private static final Comparator<Box> PAINTER=Comparator.comparingDouble((Box b)->b.distance).reversed().thenComparing(b->b.landmark.id);
    AnchorPass(FlightWorld.Scene scene){
      ArrayList<Box> list=new ArrayList<>();for(FlightWorld.Landmark l:scene.landmarks)if(l.kind!=FlightWorld.Kind.SEA)list.add(new Box(l));
      boxes=list.toArray(new Box[0]);vertices=ByteBuffer.allocateDirect(boxes.length*VERTICES*STRIDE*4).order(ByteOrder.nativeOrder()).asFloatBuffer();
      program=Lens.program(VERTEX,FRAGMENT);p=glGetAttribLocation(program,"p");c=glGetAttribLocation(program,"c");
      eye=glGetUniformLocation(program,"eye");right=glGetUniformLocation(program,"rightDir");up=glGetUniformLocation(program,"upDir");front=glGetUniformLocation(program,"front");view=glGetUniformLocation(program,"view");
    }
    int draw(Flight f){
      float[] m=f.show.m;for(Box b:boxes){FlightWorld.Vec3 a=b.landmark.center;double x=a.east-f.east,y=a.north-f.north,z=a.up-f.altitude;b.distance=x*x+y*y+z*z;}
      Arrays.sort(boxes,PAINTER);vertices.clear();for(Box b:boxes)vertices.put(b.mesh);vertices.flip();
      glDisable(GL_BLEND);glUseProgram(program);glUniform3f(eye,f.east,f.north,f.altitude);
      glUniform3f(right,m[0],m[3],m[6]);glUniform3f(up,m[1],m[4],m[7]);glUniform3f(front,-m[2],-m[5],-m[8]);glUniform2f(view,f.show.fx,f.show.fy);
      glBindBuffer(GL_ARRAY_BUFFER,0);
      try{vertices.position(0);glEnableVertexAttribArray(p);glVertexAttribPointer(p,3,GL_FLOAT,false,24,vertices);
        vertices.position(3);glEnableVertexAttribArray(c);glVertexAttribPointer(c,3,GL_FLOAT,false,24,vertices);
        glDrawArrays(GL_TRIANGLES,0,boxes.length*VERTICES);
      }finally{glDisableVertexAttribArray(p);glDisableVertexAttribArray(c);}
      return boxes.length;
    }
  }
}
