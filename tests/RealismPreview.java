package cn.sky.bloom;
import java.io.*;
import java.nio.*;
class RealismPreview {
 public static void main(String[] args)throws Exception{
  int[] options={30,0,1,0,0,2,0,0,0,0,0,2,3,0,0,0,0,0,0,0,0};
  float[] pose=Show.upright(0,Show.elevation(options));
  Show s=new Show(options,pose,new Sound());
  s.random.setSeed(915);
  DataOutputStream out=new DataOutputStream(new BufferedOutputStream(System.out));
  for(int frame=0;frame<220;frame++){
   int n=s.frame(frame/30f,pose,2.38f,1.90f);
   out.writeInt(n);
   byte[] data=new byte[n*32];
   ByteBuffer.wrap(data).order(ByteOrder.nativeOrder()).asFloatBuffer().put(s.points);
   out.write(data);
  }
  out.flush();
 }
}
