package cn.sky.bloom;
import static android.opengl.GLES20.*;

/** One GL-context-owned draw pass for preview and the recorder's currently bound FBO.
 * No world step, no second simulation, no UI pixels or second sound timeline here. */
final class FlightSceneRenderer {
  private final int program;
  private final Lens.ParticleLocations locations;
  private final FlightSceneryPass scenery;
  FlightQuality.Budget lastDrawBudget;
  int particleCount,landmarkCount;
  FlightSceneRenderer(FlightWorld.Scene scene){
    program=Lens.lightProgram();locations=new Lens.ParticleLocations(program);
    scenery=new FlightSceneryPass(scene);
  }
  int draw(Flight f,int width,int height){return draw(f,width,height,f.defaultBudget,true);}
  int draw(Flight f,int width,int height,FlightQuality.Budget budget,boolean reflect){
    if(width<1||height<1||budget==null)throw new IllegalArgumentException("virtual display target");
    lastDrawBudget=budget;Show show=f.show;particleCount=f.render(width/(float)height,budget);
    glViewport(0,0,width,height);glDisable(GL_DEPTH_TEST);glDisable(GL_CULL_FACE);glDisable(GL_SCISSOR_TEST);
    glColorMask(true,true,true,true);glClearColor(.016f,.028f,.068f,1);glClear(GL_COLOR_BUFFER_BIT);
    landmarkCount=scenery.draw(f,width,height,budget,reflect);
    glEnable(GL_BLEND);glBlendFunc(GL_ONE,GL_ONE);glUseProgram(program);
    glUniform1f(locations.w,width*.5f);if(particleCount>0)Lens.drawPointBuffer(locations,show.points,0,particleCount);
    return particleCount;
  }
  FlightSceneryPass scenery(){return scenery;}
  void close(){scenery.release();glDeleteProgram(program);}
}
