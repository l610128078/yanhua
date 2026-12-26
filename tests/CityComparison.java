package cn.sky.bloom;
import java.io.*;
import java.nio.*;
/** Original silent numerical preview; no reference video frames or audio are used. */
class CityComparison {
  static void write(DataOutputStream out,FloatBuffer f,int n)throws IOException{
    out.writeInt(n);
    byte[] data=new byte[n*32];
    ByteBuffer.wrap(data).order(ByteOrder.nativeOrder()).asFloatBuffer().put(f.duplicate());
    out.write(data);
  }
  public static void main(String[] args)throws Exception{
    int[] o=DensityCheck.opts(5,4,5);o[0]=0;o[3]=0;o[18]=2;o[6]=0;
    int[] c=o.clone();c[21]=6;
    Show[] scenes={new Show(o,Show.upright(0,.10),null),new Show(c,Show.upright(0,.10),null)};
    for(Show s:scenes){s.random.setSeed(570);s.cityRandom.setSeed(9173);}
    DataOutputStream out=new DataOutputStream(new BufferedOutputStream(System.out));
    int rate=20,warmup=100,frames=160;
    for(int i=0;i<warmup+frames;i++){
      float t=i/(float)rate;
      double yaw=.35*Math.sin((t-5)*.23);
      double pitch=Math.toRadians(5+3*Math.sin((t-5)*.42));
      float[] pose=Show.upright(yaw,pitch);
      for(Show s:scenes){
        int n=s.frame(t,pose,2.2f,1.69f);
        if(i>=warmup){write(out,s.smokePoints,s.smokeCount);write(out,s.points,n);}
      }
    }
    out.flush();
  }
}
