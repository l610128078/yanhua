package cn.sky.bloom;

import java.nio.FloatBuffer;

/** Check the actual 16.83 s show, including fixed-time smoke and loop carry. */
final class GardenArcCheck {
  static void check(boolean ok,String message){
    if(!ok)throw new AssertionError(message);
  }

  static void flight(){
    GardenShow.Bouquet b=new GardenShow.Bouquet(4711,1,0,0,0,.32f,.28f,GardenShow.GOLD,false);
    GardenShow.Ray ray=new GardenShow.Ray();
    int falling=0;
    for(int i=0;i<49;i++){
      ray.init(b,i);
      float end=Math.min(2f,ray.life);
      float dx=ray.x(b,end,ray.run(end),0)-ray.x(b,1.25f,ray.run(1.25f),0);
      float dy=ray.y(b,end,ray.run(end))-ray.y(b,1.25f,ray.run(1.25f));
      if(dx>.025f&&dy<-.03f)falling++;
      check(ray.run(0)==0&&ray.run(end)>ray.run(1.25f),"travel increases throughout flight");
    }
    check(falling>=40,"lateral motion during descent "+falling);
    System.out.println("Arcing after 1.25 seconds "+falling+"/49");
  }

  static float[] firstPuff(int wind,float at){
    int[] o=GardenCheck.settings(Quality.STANDARD,2);o[7]=wind;
    float[] p=Show.upright(0,Show.elevation(o));Show s=new Show(o,p,null);
    s.frame(0,p,1.65f,2.35f);
    s.smokePoints.clear();s.beginGarden();
    GardenShow show=new GardenShow(new NewYear(s));
    show.deposit(show.flowers.get(0),at);
    FloatBuffer c=s.smokePoints;
    check(c.position()>0,"first emission visible");
    return new float[]{c.get(0),c.get(1),c.get(2),c.get(7)};
  }

  static void deposit(){
    float[] a=firstPuff(0,.33f),b=firstPuff(0,2.7f);
    check(a[3]==b[3]&&b[2]>a[2],"puff expands with a stable texture");
    check(Math.hypot(a[0]-b[0],a[1]-b[1])<.05f,"smoke detached from descending tip");
    check(firstPuff(1,2.7f)[0]<b[0]-.025f&&firstPuff(2,2.7f)[0]>b[0]+.025f,
        "wind acts on the previously emitted puff");
  }

  static int[] snapshot(Show s,float t,float[] pose){
    s.frame(t,pose,1.65f,2.35f);
    GardenAtmosphere.Layers l=s.gardenLayers;
    FloatBuffer a=l.sparks,c=l.clouds;
    int left=0,middle=0,right=0,below=0;
    for(int q=0;q<a.limit();q+=8){
      float x=a.get(q),y=a.get(q+1);
      if(y<-.53f)below++;
      if(x<-.45f)left++;else if(x>.45f)right++;else middle++;
    }
    check(left>150&&right>150&&middle>150&&below>150,"distributed lower flowers at "+t);
    check(a.limit()<70000*8&&c.limit()<4096*8,"streams not clipped by capacity");
    return new int[]{a.limit(),c.limit(),a.hashCode(),c.hashCode()};
  }

  // Use the live projected strokes instead of counting vertices. Subdividing
  // a long vertical chord must not make it weigh more in this comparison.
  static void checkLowerStrokes(){
    int[] o=GardenCheck.settings(Quality.STANDARD,2);
    float[] p=Show.upright(0,Show.elevation(o));Show s=new Show(o,p,null);
    double tangent=Math.tan(Math.toRadians(10)),total=0,vertical=0;
    for(int i=129;i<505;i++){ // 4.3 s through the last frame of the first loop
      s.frame(i/30f,p,1.65f,2.35f);
      FloatBuffer b=s.gardenLayers.sparks;
      for(int j=0;j<b.limit();j+=8){
        float y=b.get(j+1);
        if(y>=-.10f||y< -1f||Math.abs(b.get(j))>1)continue;
        if(Math.max(b.get(j+3),Math.max(b.get(j+4),b.get(j+5)))<.05f)continue;
        float dx=Math.abs(b.get(j+6)),dy=Math.abs(b.get(j+7));
        // At 960 px width, the ideal projected chord length is size * W/2 * axis.
        double pixels=b.get(j+2)*480*Math.hypot(dx,dy);
        if(pixels<.75)continue;
        total+=pixels;
        if(dx<dy*tangent)vertical+=pixels;
      }
    }
    check(total>0&&vertical<.40*total,"lower field regressed to mostly straight rain");
    System.out.printf(java.util.Locale.ROOT,"Lower strokes within 10 degrees of vertical %.3f%%%n",
        100*vertical/total);
  }

  public static void main(String[] args){
    flight();deposit();checkLowerStrokes();
    for(int q=0;q<=2;q++){
      int[] o=GardenCheck.settings(q,2);
      float[] p=Show.upright(0,Show.elevation(o));Show s=new Show(o,p,null);
      for(float t:new float[]{4.3f,6.3f,10,16,16.7f}){
        int[] before=snapshot(s,t,p);
        s.frame(NewYear.GARDEN_PERIOD+.35f,p,1.65f,2.35f);
        check(java.util.Arrays.equals(before,snapshot(s,t,p)),"random seek changed particles at "+t);
      }
      int[] end=snapshot(s,NewYear.GARDEN_PERIOD-.001f,p);
      int[] restart=snapshot(s,NewYear.GARDEN_PERIOD+.001f,p);
      for(int i=0;i<2;i++)check(Math.abs(restart[i]-end[i])<.05f*end[i],"abrupt loop cut");
    }
    System.out.println("PASS garden arcs, fixed smoke, lower frame, seek and loop carry");
  }
}
