package cn.sky.bloom;

class FramingCheck {
  static void near(float a, float b) {
    if (Math.abs(a - b) > .001f) throw new AssertionError(a + " vs " + b);
  }

  static void verifyZoom(){
    near(Framing.lensRatio(6,8,.75f),1);
    near(Framing.lensRatio(2.25f,6,.75f),.5f);
    near(Framing.lensRatio(9,4,.75f),3);
    near(Framing.lensRatio(15,4,.75f),5);
    near(Framing.lensRatio(15,0,0),1);
    near(Framing.limit(1,20),4);
    near(Framing.limit(5,5),5);
    near(Framing.limit(12,20),10);
    near(Framing.cameraZoom(.5f,.6f,10),.6f);
    near(Framing.cameraZoom(5,1,8),5);
    near(Framing.cameraZoom(4,1,2),2);
    near(Framing.detail(1,1),0);
    near(Framing.detail(4,1),.75f);
    near(Framing.detail(5,5),1);
    for(int i=5;i<=100;i++){
      float target=i*.1f;
      for(float actual:new float[]{.5f,1,2,3,5,10}){
        float scale=actual*Framing.cropZoom(target,actual);
        near(scale,Math.max(actual,target));
        float detail=Framing.detail(scale,actual);
        if(detail<0||detail>1)throw new AssertionError("unbounded detail");
      }
    }
    float[] pose=Show.upright(0,0);
    Show s=new Show(GroundCheck.options(0),pose,null);
    s.m=pose;s.fx=4;s.fy=3;
    for(int i=0;i<2;i++){
      s.zoomDetail=i;
      s.dot(1,24,2,1,0xffffff,.4f,0);
      s.dot(1,24,2,3,0xffffff,.4f,1);
    }
    for(int j=0;j<2;j++)near(s.points.get(j),s.points.get(j+16));
    near(s.points.get(18),.78f*s.points.get(2));
    for(int j=8;j<16;j++)near(s.points.get(j),s.points.get(j+16));
    System.out.println("PASS lens ratios, crop transitions, bounded detail, spark projection and glow");
  }

  public static void main(String[] args) {
    verifyZoom();
    int tests = 0;
    // From raw upper-left sensor coordinates, apply all four possible
    // producer transforms, with a small asymmetric crop.
    for (int prior = 0; prior < 4; prior++) {
      float[] m = new float[16];
      m[10] = m[15] = 1;
      int[] co = {1, 0, -1, 0}, si = {0, 1, 0, -1};
      m[0] = co[prior] * .98f;
      m[4] = -si[prior] * .98f;
      m[1] = -si[prior] * .96f;
      m[5] = -co[prior] * .96f;
      m[12] = .497f - (m[0] + m[4]) / 2;
      m[13] = .507f - (m[1] + m[5]) / 2;
      Framing.normalize(m);
      float[] original = m;
      for (float zoom : new float[] {1, 1.25f, 2, 4}) {
        m = original.clone();
        Framing.zoom(m, zoom);
        for (int rotation = 0; rotation < 360; rotation += 90)
          for (boolean fill : new boolean[] {false, true})
            for (boolean flip : new boolean[] {false, true}) {
              Framing f = new Framing(921, 2048, 1280, 960, rotation, 960, fill, flip);
              if (f.width > 921 || f.height > 2048) throw new AssertionError();
              near(f.width * f.fx, f.height * f.fy);
              if (!fill) near(f.width / (float) f.height, rotation % 180 == 0 ? 4f / 3 : .75f);
              for (int k = 0; k < 16; k += 4) {
                float x = f.corners[k] * (flip ? -1 : 1), y = f.corners[k + 1];
                float u = f.corners[k + 2], v = f.corners[k + 3];
                float sx = (m[0] * u + m[4] * v + m[12] - .497f) / .98f * 1280;
                float sy = (m[1] * u + m[5] * v + m[13] - .507f) / .96f * 960;
                int r = rotation / 90;
                float dx = co[r] * sx - si[r] * sy, dy = si[r] * sx + co[r] * sy;
                float scale = zoom * f.fx * f.width / 1920;
                near(dx * scale, x * f.width / 2);
                near(dy * scale, -y * f.height / 2);
                tests++;
              }
            }
      }
    }
    System.out.println("Camera projection passed: " + tests + " corners");
  }
}
