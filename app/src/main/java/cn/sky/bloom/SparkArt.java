package cn.sky.bloom;

import java.io.*;

/** Normalized local burst coordinates. Android pixels start at the top left. */
final class SparkArt {
  static final int LIMIT=1600;
  final float[] x,y;
  final int[] rgb;
  final boolean color;
  final int seconds,azimuth;
  SparkArt(int size,boolean color){
    x=new float[size];y=new float[size];rgb=new int[size];this.color=color;seconds=5;azimuth=ArtDistance.INHERIT;
  }
  private SparkArt(SparkArt source,int seconds,int azimuth){
    x=source.x;y=source.y;rgb=source.rgb;color=source.color;this.seconds=seconds;this.azimuth=azimuth;
  }
  SparkArt withDuration(int value){
    int duration=Math.max(3,Math.min(10,value));
    return duration==seconds?this:new SparkArt(this,duration,azimuth);
  }
  SparkArt withAzimuth(int value){
    if(value<0||value>ArtDistance.FRONT)throw new IllegalArgumentException("invalid azimuth");
    return value==azimuth?this:new SparkArt(this,seconds,value);
  }
  static String lines(String raw){
    String s=raw.trim().replace("\r","");
    if(s.isEmpty()||s.codePointCount(0,s.length())>13)throw new IllegalArgumentException();
    if(!s.contains("\n")&&s.codePointCount(0,s.length())>6){
      int at=s.offsetByCodePoints(0,(s.codePointCount(0,s.length())+1)/2);
      s=s.substring(0,at)+"\n"+s.substring(at);
    }
    String[] parts=s.split("\n",-1);
    if(parts.length>2)throw new IllegalArgumentException();
    for(String line:parts)if(line.trim().isEmpty()||line.codePointCount(0,line.length())>6)
      throw new IllegalArgumentException();
    return s;
  }
  static int diff(int a,int b){
    int d=Math.abs((a>>>24)-(b>>>24));
    for(int k=0;k<=16;k+=8)d=Math.max(d,Math.abs(((a>>k)&255)-((b>>k)&255)));
    return d;
  }
  // Text, image silhouette or image contrast edges. Transparent pixels never emit.
  static SparkArt sample(int[] p,int w,int h,boolean image,boolean outline){return sample(p,w,h,image,outline,true);}
  static SparkArt sampleMasked(int[] p,int w,int h){return sample(p,w,h,true,false,false);}
  private static SparkArt sample(int[] p,int w,int h,boolean image,boolean outline,boolean backgroundCheck){
    int[] selected=new int[p.length];
    int count=0,left=w,right=-1,top=h,bottom=-1;
    int bg=p[0];boolean flat=true;
    for(int i:new int[]{w-1,p.length-w,p.length-1})if(diff(p[i],bg)>40)flat=false;
    for(int j=0;j<h;j++)for(int i=0;i<w;i++){
      int k=j*w+i,c=p[k];
      if((c>>>24)<100)continue;
      if(image&&backgroundCheck&&flat&&diff(c,bg)<36)continue;
      if(outline){
        int e=Math.max(diff(c,i>0?p[k-1]:c),diff(c,i+1<w?p[k+1]:c));
        e=Math.max(e,Math.max(diff(c,j>0?p[k-w]:c),diff(c,j+1<h?p[k+w]:c)));
        if(e<42)continue;
      }
      selected[count++]=k;
      left=Math.min(left,i);right=Math.max(right,i);top=Math.min(top,j);bottom=Math.max(bottom,j);
    }
    if(count<8)throw new IllegalArgumentException("No visible shape");
    int size=Math.min(count,LIMIT);
    SparkArt art=new SparkArt(size,image);
    float unit=1.88f/Math.max(1,Math.max(right-left,bottom-top));
    java.util.Random random=new java.util.Random(912);
    for(int i=0;i<size;i++){
      int lo=i*count/size,hi=(i+1)*count/size;
      int k=selected[lo+random.nextInt(hi-lo)];
      art.x[i]=(k%w-(left+right)*.5f)*unit;
      art.y[i]=((top+bottom)*.5f-k/w)*unit;
      int c=p[k],r=(c>>16)&255,g=(c>>8)&255,b=c&255;
      int peak=Math.max(r,Math.max(g,b));
      art.rgb[i]=peak<32?0xffc678:((r*255/peak)<<16)|((g*255/peak)<<8)|(b*255/peak);
    }
    return art;
  }
  // Use the trimmed layout and spark budget, never the file resolution.
  float sizeFactor(){
    if(!color)return 1;
    float xExtent=0,yExtent=0;
    for(int i=0;i<x.length;i++){
      xExtent=Math.max(xExtent,Math.abs(x[i]));yExtent=Math.max(yExtent,Math.abs(y[i]));
    }
    float ratio=Math.max(xExtent,yExtent)/Math.max(.01f,Math.min(xExtent,yExtent));
    float wide=Math.min(.20f,Math.max(0,(ratio-1.4f)*.13f));
    float dense=Math.min(.12f,Math.max(0,(x.length-650)*.00013f));
    return 1+Math.min(.28f,wide+dense);
  }
  byte[] bytes()throws IOException{
    ByteArrayOutputStream buffer=new ByteArrayOutputStream();
    DataOutputStream out=new DataOutputStream(buffer);
    out.writeInt(rgb.length);out.writeBoolean(color);
    for(int i=0;i<rgb.length;i++){out.writeFloat(x[i]);out.writeFloat(y[i]);out.writeInt(rgb[i]);}
    return buffer.toByteArray();
  }
  static SparkArt read(byte[] data)throws IOException{
    DataInputStream input=new DataInputStream(new ByteArrayInputStream(data));
    int n=input.readInt();
    if(n<8||n>LIMIT||data.length!=5+12*n)throw new IOException();
    SparkArt art=new SparkArt(n,input.readBoolean());
    for(int i=0;i<n;i++){
      art.x[i]=input.readFloat();art.y[i]=input.readFloat();art.rgb[i]=input.readInt();
      if(!(Math.abs(art.x[i])<=1&&Math.abs(art.y[i])<=1))throw new IOException();
    }
    return art;
  }
}
