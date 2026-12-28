package cn.sky.bloom;

import java.util.Random;

/** Main artworks are real, one-shot airborne shells. The initial firing
 * position is picked once; rotation, zoom and dragging only change projection.
 * After the burst forms, the sparks stay at their world coordinates and twinkle. */
final class MainArt {
  static final int MAX_POINTS=10000,MAX_HELD_POINTS=4000;
  static final float HOLD=1.65f;
  final SparkArt text,picture;
  Show.Shell textShell,pictureShell;
  boolean launched;
  int lastPoints;
  MainArt(SparkArt text,SparkArt picture,Random ignored){this.text=text;this.picture=picture;}
  static final class Plan {
    final double bearing;final float range,side,level,scale;
    Plan(double bearing,float range,float side,float level,float scale){this.bearing=bearing;this.range=range;this.side=side;this.level=level;this.scale=scale;}
  }
  static double projectionScore(Show s,Plan p){
    double bearing=Observation.bearing(s.opt,s.heading,p.bearing);
    float range=s.coverage==4&&p.range==0?0:Observation.range(s.opt,p.range);
    float x=(float)(Math.sin(bearing)*range+Math.cos(bearing)*p.side),y=(float)(Math.cos(bearing)*range-Math.sin(bearing)*p.side);
    float z=p.level==0&&p.side==0&&p.scale==1?Show.mainRise(s.opt):Observation.relativeGround(s.opt,x,y,s.heading)+Math.max(5,s.height+p.level+1.5f);
    float[] m=s.m;float depth=-(m[2]*x+m[5]*y+m[8]*z);if(depth<=5)return -2;
    float px=s.fx*(m[0]*x+m[3]*y+m[6]*z)/depth,py=s.fy*(m[1]*x+m[4]*y+m[7]*z)/depth;
    if(Math.abs(px)>1.25f||Math.abs(py)>1.25f)return -1;
    float size=s.diameter*.5f*p.scale;
    float hw=Math.abs(s.fx)*size/depth,hh=Math.abs(s.fy)*size/depth;
    float visible=0;
    for(int i=-1;i<=1;i++)for(int j=-1;j<=1;j++){
      float u=px+i*hw*.75f,v=py+j*hh*.75f;
      if(Math.abs(u)>1||Math.abs(v)>1)continue;
      visible+=s.foreground!=null?s.foreground.visibility(u,v):s.horizon==null?1:s.horizon.visibility(u,v,depth,s.eye);
    }
    return visible/9f;
  }
  static Plan plan(Show s,boolean picture,boolean both){
    boolean portrait=Math.abs(s.fy/s.fx)<.88f;
    // Initial composition from the ordinary firing range and launch altitude.
    // A pair uses separate firing stations rather than a two-dimensional HUD.
    float range=both&&s.dist<20?Math.max(65,s.height*.52f):s.dist;
    float dir=picture?1:-1,scale=both?.67f:1;
    float side=both?dir*Math.min(s.diameter*(portrait?.26f:.62f),Math.max(20,range*.36f)):0;
    float level=both?(portrait?(picture?-.29f:.22f)*s.diameter:0):0;
    Plan ideal=new Plan(s.heading,range,side,level,scale);
    // If the initial lens is looking into usable sky, choose among nearby
    // physical firing positions. Never reposition a launched shell afterward.
    double best=projectionScore(s,ideal);Plan result=ideal;
    if(best<0||s.foreground==null&&s.horizon==null)return ideal;
    for(int i=-1;i<=1;i++)for(int j=-1;j<=1;j++){
      if(i==0&&j==0)continue;
      Plan p=new Plan(s.heading+i*.115,range,side,level+j*Math.min(34,s.height*.12f),scale);
      double score=projectionScore(s,p)-.075*(Math.abs(i)+Math.abs(j));
      if(score>best){best=score;result=p;}
    }
    return result;
  }
  void launch(Show s,float time){
    if(launched||!Float.isFinite(s.fx)||!Float.isFinite(s.fy)||Math.abs(s.fx)<.01f||Math.abs(s.fy)<.01f)return;
    launched=true;boolean both=text!=null&&picture!=null;
    if(text!=null){Plan p=plan(s,false,both);textShell=s.new Shell(time,p.side,p.level,p.bearing,p.range,p.scale,41,text,true);s.shells.add(textShell);}
    if(picture!=null){Plan p=plan(s,true,both);pictureShell=s.new Shell(time+.38f,p.side,p.level,p.bearing,p.range,p.scale,41,picture,true);s.shells.add(pictureShell);}
  }
  int draw(Show s,float time){int start=s.points.position()/8;
    if(textShell!=null)textShell.draw(time);if(pictureShell!=null)pictureShell.draw(time);
    lastPoints=s.points.position()/8-start;return lastPoints;
  }
}
