package cn.sky.bloom;

import java.nio.*;
import java.util.Arrays;
import static android.opengl.GLES20.*;

/** One opaque pass. The water samples the reflected direction of recent burst centres. */
final class BaySky {
  static final String VERTEX=
      "attribute vec2 corner; uniform vec3 rightDir,upDir,front; varying mediump vec3 ray;"
      +"void main(){ray=front+corner.x*rightDir+corner.y*upDir;gl_Position=vec4(corner,0.,1.);}";
  static final String FRAGMENT=
      "precision highp float; varying mediump vec3 ray; uniform vec3 eye,lightDir[4],tint[4];"
      +"uniform float clockTime;uniform int lightCount;"
      +"void main(){"
      +"vec3 d=normalize(ray);float edge=exp(-abs(d.z)*9.);"
      +"vec3 sky=vec3(.012,.021,.064)+vec3(.065,.087,.134)*edge;"
      +"if(d.z<0.){"
      +" vec2 p=eye.xy+d.xy*eye.z/max(.012,-d.z);"
      +" float ripple=sin(p.y*1.6+sin(p.x*.36+clockTime)+clockTime*2.1)"
      +"   +.5*sin(dot(p,vec2(.42,3.7))-clockTime*2.6);"
      +" float glint=smoothstep(-.8,1.4,ripple);"
      +" sky=vec3(.008,.026,.059)+vec3(.032,.074,.12)*(edge+.24*glint);"
      +" if(lightCount>0){vec3 mirror=normalize(vec3(d.xy,-d.z+.05*ripple));"
      +" for(int i=0;i<4;i++){if(i<lightCount){"
      +"   vec3 delta=mirror-lightDir[i];"
      +"   float spread=dot(delta.xy,delta.xy)*34.+delta.z*delta.z*6.;"
      +"   sky+=tint[i]*(.07+.76*glint)/(1.+spread*spread);"
      +" }}}"
      +"}gl_FragColor=vec4(sky,1.);}";

  private final FloatBuffer quad=ByteBuffer.allocateDirect(32).order(ByteOrder.nativeOrder()).asFloatBuffer();
  private final float[] directions=new float[12],colors=new float[12];
  private final int program,corner,right,up,front,eye,lights,tint,clock,lightCount;

  BaySky(){
    quad.put(new float[]{-1,-1,1,-1,-1,1,1,1}).rewind();
    program=Lens.program(VERTEX,FRAGMENT);
    corner=glGetAttribLocation(program,"corner");
    right=glGetUniformLocation(program,"rightDir");
    up=glGetUniformLocation(program,"upDir");
    front=glGetUniformLocation(program,"front");
    eye=glGetUniformLocation(program,"eye");
    lights=glGetUniformLocation(program,"lightDir[0]");
    tint=glGetUniformLocation(program,"tint[0]");
    clock=glGetUniformLocation(program,"clockTime");
    lightCount=glGetUniformLocation(program,"lightCount");
  }

  void draw(Flight f){
    Show show=f.show;
    float[] m=show.m;
    glDisable(GL_BLEND);
    glUseProgram(program);
    glUniform3f(right,m[0]/show.fx,m[3]/show.fx,m[6]/show.fx);
    glUniform3f(up,m[1]/show.fy,m[4]/show.fy,m[7]/show.fy);
    glUniform3f(front,-m[2],-m[5],-m[8]);
    glUniform3f(eye,f.east,f.north,f.altitude);
    glUniform1f(clock,f.time);
    Arrays.fill(colors,0);
    int j=0;
    for(int i=show.shells.size()-1;i>=0&&j<12;i--){
      Show.Shell h=show.shells.get(i);
      float age=f.time-h.time;
      if(age<0||age>3)continue;
      float z=h.z+2*f.altitude;
      float length=(float)Math.sqrt(h.x*h.x+h.y*h.y+z*z);
      directions[j]=h.x/length;
      directions[j+1]=h.y/length;
      directions[j+2]=z/length;
      float gain=.68f*(float)Math.exp(-age*1.15f)/255;
      colors[j]=((h.col>>16)&255)*gain;
      colors[j+1]=((h.col>>8)&255)*gain;
      colors[j+2]=(h.col&255)*gain;
      j+=3;
    }
    // colors was zero-filled; entries after j contribute exactly zero in the old shader.
    glUniform1i(lightCount,j/3);
    glUniform3fv(lights,4,directions,0);
    glUniform3fv(tint,4,colors,0);
    Lens.drawQuad(corner,quad,2,8);
    glEnable(GL_BLEND);
  }
}
