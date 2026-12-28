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
    final double bearing;final float range,side,level,scale,distance;
    Plan(double bearing,float range,float side,float level,float scale){this(bearing,range,side,level,scale,Float.NaN);}
    Plan(double bearing,float range,float side,float level,float scale,float distance){this.bearing=bearing;this.range=range;this.side=side;this.level=level;this.scale=scale;this.distance=distance;}
  }
  static double projectionScore(Show s,Plan p,SparkArt art){
    double bearing=Observation.bearing(s.opt,s.heading,p.bearing);
    float range=s.coverage==4&&p.range==0?0:Observation.range(s.opt,p.range);
    float x=(float)(Math.sin(bearing)*range+Math.cos(bearing)*p.side),y=(float)(Math.cos(bearing)*range-Math.sin(bearing)*p.side);
    float z=p.level==0&&p.side==0&&p.scale==1?Show.mainRise(s.opt):Observation.relativeGround(s.opt,x,y,s.heading)+Math.max(5,s.height+p.level+1.5f);
    ArtDistance.Position pos=ArtDistance.place(s.opt,s.heading,x,y,z,p.distance,ArtDistance.mainAngle(s.opt,art,s.heading,x,y));
    x=pos.x;y=pos.y;z=pos.z;
    float[] m=s.m;float depth=-(m[2]*x+m[5]*y+m[8]*z);if(depth<=5)return -2;
    float px=s.fx*(m[0]*x+m[3]*y+m[6]*z)/depth,py=s.fy*(m[1]*x+m[4]*y+m[7]*z)/depth;
    if(Math.abs(px)>1.25f||Math.abs(py)>1.25f)return -1;
    // Test a stratified subset of the actual strokes. A square bounding
    // box gives misleading scores for long text, holes and enlarged images.
    float size=s.diameter*.5f*p.scale*art.sizeFactor();
    double facing=Math.hypot(x,y)<.01?bearing:Math.atan2(x,y);
    float[] basis=Show.upright(facing,Math.atan2(z,Math.hypot(x,y)));
    int samples=Math.min(64,art.rgb.length);
    float visible=0;
    for(int i=0;i<samples;i++){
      int src=ArtMix.sourceIndex(art,i,samples);
      float u=art.x[src]*size*(s.opt[10]==1?-1:1),v=art.y[src]*size;
      float a=x+basis[0]*u+basis[1]*v,b=y+basis[3]*u+basis[4]*v,c=z+basis[6]*u+basis[7]*v;
      float distance=-(m[2]*a+m[5]*b+m[8]*c);
      if(distance<=5)continue;
      float sx=s.fx*(m[0]*a+m[3]*b+m[6]*c)/distance;
      float sy=s.fy*(m[1]*a+m[4]*b+m[7]*c)/distance;
      if(Math.abs(sx)>1||Math.abs(sy)>1)continue;
      visible+=s.foreground!=null?s.foreground.visibility(sx,sy):s.horizon==null?1:s.horizon.visibility(sx,sy,distance,s.eye);
    }
    return visible/samples;
  }
  static Plan plan(Show s,boolean picture,boolean both,SparkArt art){
    boolean portrait=Math.abs(s.fy/s.fx)<.88f;
    // Initial composition from the ordinary firing range and launch altitude.
    // A pair uses separate firing stations rather than a two-dimensional HUD.
    float range=both&&s.dist<20?Math.max(65,s.height*.52f):s.dist;
    float dir=picture?1:-1,scale=both?.67f:1;
    float side=both?dir*Math.min(s.diameter*(portrait?.26f:.62f),Math.max(20,range*.36f)):0;
    float level=both?(portrait?(picture?-.29f:.22f)*s.diameter:0):0;
    float distance=ArtDistance.choose(s.opt,s.artRangeRandom);
    Plan ideal=new Plan(s.heading,range,side,level,scale,distance);
    // If the initial lens is looking into usable sky, choose among nearby
    // physical firing positions. Never reposition a launched shell afterward.
    double best=projectionScore(s,ideal,art);Plan result=ideal;
    if(best>=.999||best<=-2)return ideal;
    for(int i=-1;i<=1;i++)for(int j=-1;j<=1;j++){
      if(i==0&&j==0)continue;
      Plan p=new Plan(s.heading+i*.115,range,side,level+j*Math.min(34,s.height*.12f),scale,distance);
      double score=projectionScore(s,p,art)-.075*(Math.abs(i)+Math.abs(j));
      if(score>best){best=score;result=p;}
    }
    return result;
  }
  void launch(Show s,float time){
    if(launched||!Float.isFinite(s.fx)||!Float.isFinite(s.fy)||Math.abs(s.fx)<.01f||Math.abs(s.fy)<.01f)return;
    launched=true;boolean both=text!=null&&picture!=null;
    if(text!=null){Plan p=plan(s,false,both,text);textShell=s.new Shell(time,p.side,p.level,p.bearing,p.range,p.scale,41,text,true,p.distance);s.shells.add(textShell);}
    if(picture!=null){Plan p=plan(s,true,both,picture);pictureShell=s.new Shell(time+.38f,p.side,p.level,p.bearing,p.range,p.scale,41,picture,true,p.distance);s.shells.add(pictureShell);}
  }
  int draw(Show s,float time){int start=s.points.position()/8;
    if(textShell!=null)textShell.draw(time);if(pictureShell!=null)pictureShell.draw(time);
    lastPoints=s.points.position()/8-start;return lastPoints;
  }
}
