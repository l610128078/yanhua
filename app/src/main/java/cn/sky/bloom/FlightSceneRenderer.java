package cn.sky.bloom;
import static android.opengl.GLES20.*;

/** One GL-context-owned draw pass for preview and the recorder's currently bound FBO.
 * No world step, no second simulation, no UI pixels or second sound timeline here. */
final class FlightSceneRenderer {
  private final int program,smokeProgram;
  private final Lens.ParticleLocations locations,smokeLoc;
  private final FlightSceneryPass scenery;
  FlightQuality.Budget lastDrawBudget;
  int particleCount,landmarkCount;
  FlightSceneRenderer(FlightWorld.Scene scene){
    smokeProgram=FlightDualLayers.smokeProgram();smokeLoc=new Lens.ParticleLocations(smokeProgram);
    program=Lens.lightProgram();locations=new Lens.ParticleLocations(program);
    scenery=new FlightSceneryPass(scene);
  }
  int draw(Flight f,int width,int height){return draw(f,width,height,f.defaultBudget,true);}
  int draw(Flight f,int width,int height,FlightQuality.Budget budget,boolean reflect){
    if(width<1||height<1||budget==null)throw new IllegalArgumentException("virtual display target");
    f.render(width/(float)height,budget);return prepared(f,width,height,budget,reflect);
  }
  int prepared(Flight f,int width,int height,FlightQuality.Budget budget,boolean reflect){
    lastDrawBudget=budget;Show show=f.show;particleCount=show.points.limit()/8;
    glViewport(0,0,width,height);glDisable(GL_DEPTH_TEST);glDisable(GL_CULL_FACE);glDisable(GL_SCISSOR_TEST);
    glColorMask(true,true,true,true);glClearColor(.016f,.028f,.068f,1);glClear(GL_COLOR_BUFFER_BIT);
    landmarkCount=scenery.draw(f,width,height,budget,reflect);
    if(f.ordinary!=null&&show.smokeCount>0){
      glEnable(GL_BLEND);glBlendFunc(GL_SRC_ALPHA,GL_ONE_MINUS_SRC_ALPHA);glUseProgram(smokeProgram);
      glUniform1f(smokeLoc.w,width*.5f);Lens.drawPointBuffer(smokeLoc,show.smokePoints,0,show.smokeCount);
    }
    glEnable(GL_BLEND);glBlendFunc(GL_ONE,GL_ONE);glUseProgram(program);
    glUniform1f(locations.w,width*.5f);if(particleCount>0)Lens.drawPointBuffer(locations,show.points,0,particleCount);
    return particleCount;
  }
  FlightSceneryPass scenery(){return scenery;}
  void close(){scenery.release();glDeleteProgram(program);glDeleteProgram(smokeProgram);}
}
