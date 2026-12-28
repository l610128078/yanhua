package cn.sky.bloom;

import java.util.Random;

/** Deterministic synthetic display samples; not an actual GLES image test. */
final class CinematicSparkCheck {
  static int checks;
  static void verify(boolean ok,String message){checks++;if(!ok)throw new AssertionError(message);}
  static boolean eq(float a,float b){return Float.floatToIntBits(a)==Float.floatToIntBits(b);}
  static void same(CinematicSpark.Frame a,CinematicSpark.Frame b){
    verify(a.count==b.count,"count deterministic");
    for(int i=0;i<a.count;i++){
      verify(a.layer[i]==b.layer[i]&&a.color[i]==b.color[i],"identity deterministic");
      verify(eq(a.size[i],b.size[i])&&eq(a.gain[i],b.gain[i])&&eq(a.alpha[i],b.alpha[i]),"value deterministic");
      verify(eq(a.offsetX[i],b.offsetX[i])&&eq(a.offsetY[i],b.offsetY[i]),"anchor deterministic");
    }
  }
  static int find(CinematicSpark.Frame a,int kind){
    for(int i=0;i<a.count;i++)if(a.layer[i]==kind)return i;
    return -1;
  }
  static void bounded(CinematicSpark.Frame a,int cap,float primaryGain,float referenceGain){
    verify(a.count>=0&&a.count<=Math.min(4,Math.max(0,cap)),"reserved slots only");
    float mainEnergy=0;int mask=0;
    for(int i=0;i<a.count;i++){
      verify((mask&(1<<a.layer[i]))==0,"unique layers");mask|=1<<a.layer[i];
      verify((a.color[i]&0xff000000)==0,"RGB24");
      verify(Float.isFinite(a.size[i])&&a.size[i]>0&&a.size[i]<=4096,"finite size");
      verify(Float.isFinite(a.alpha[i])&&a.alpha[i]>=0&&a.alpha[i]<=1,"alpha bounded");
      verify(Float.isFinite(a.gain[i])&&a.gain[i]>=.007f&&a.gain[i]<=8,"finite gain");
      verify(Float.isFinite(a.offsetX[i])&&Float.isFinite(a.offsetY[i])&&Math.abs(a.offsetX[i])<2&&Math.abs(a.offsetY[i])<2,"bounded display offset");
      if(a.layer[i]==CinematicSpark.DUST)
        verify(a.gain[i]<=Math.min(8,Math.max(0,referenceGain))*.085f+.00001f,"dust strength cap");
      else{
        mainEnergy+=a.gain[i];
        verify(eq(a.offsetX[i],0)&&eq(a.offsetY[i],0),"head anchor unchanged");
      }
    }
    verify(mainEnergy<=Math.min(8,Math.max(0,primaryGain))+.00001f,"head energy bounded");
  }
  public static void main(String[] args){
    CinematicSpark.Frame a=new CinematicSpark.Frame(),b=new CinematicSpark.Frame();
    int gold=0xffbe67,other=0x354acd;float size=3.2f,gain=1.57f;
    // Fixed source A/B samples: legacy, raw art, low quality, single slot.
    for(int style=0;style<=2;style++){
      for(int rgb:new int[]{gold,other,0x000000,0xffffff}){
        for(int mode=0;mode<4;mode++){
          CinematicSpark.sample(a,mode!=0,mode==1,style,mode==2?0:2,mode==3?1:4,.31f,size,rgb,gain,0,917);
          verify(a.count==1&&a.layer[0]==0&&a.color[0]==rgb&&eq(size,a.size[0])&&eq(gain,a.gain[0]),"legacy/single-slot pass-through");
        }
      }
      CinematicSpark.sample(a,true,false,style,2,4,.31f,size,gold,gain,gain,917);
      verify(a.count==3&&a.layer[0]==0&&a.layer[1]==1&&a.layer[2]==2,"body/core/halo layers");
      verify(a.color[0]==gold&&a.color[2]==gold,"body and halo palette colour");
      verify(a.size[1]<a.size[0]&&a.size[2]>a.size[0],"core tighter and halo broader");
      verify(a.gain[1]/(a.size[1]*a.size[1])>a.gain[0]/(a.size[0]*a.size[0]),"core higher display luminance per area");
      bounded(a,4,gain,gain);
    }
    int willowDust=0,crownDust=0;
    for(long seed=0;seed<128;seed++){
      for(int style=1;style<=2;style++){
        // Shared checkpoints sampled without different-frame-count state.
        for(int frame=0;frame<=30;frame++){
          float phase=frame/30f*1.23f;
          float source=phase<1?gain*(1-phase):0;
          CinematicSpark.sample(a,true,false,style,2,4,phase,size,gold,source,gain,seed);
          CinematicSpark.sample(b,true,false,style,2,4,(frame*2)/60f*1.23f,size,gold,source,gain,seed);
          same(a,b);bounded(a,4,source,gain);
        }
        CinematicSpark.sample(a,true,false,style,2,4,1.01f,size,gold,0,gain,seed);
        int dust=find(a,CinematicSpark.DUST);
        if(dust>=0){
          if(style==1)willowDust++;else crownDust++;
          verify(a.count==1&&a.size[dust]<size,"detached decoration outlasts primary display");
          CinematicSpark.sample(b,true,false,style,2,4,1.011f,size,gold,0,gain,seed);
          verify(b.count==1&&Math.abs(a.gain[dust]-b.gain[0])<.02f&&Math.abs(a.offsetX[dust]-b.offsetX[0])<.02f&&Math.abs(a.offsetY[dust]-b.offsetY[0])<.02f,"continuous analytic decoration");
        }
        CinematicSpark.sample(a,true,false,style,2,4,CinematicSpark.END_PHASE,size,gold,0,gain,seed);
        verify(a.count==0,"finite decoration lifetime");
      }
    }
    verify(willowDust>0&&crownDust>0&&willowDust<128&&crownDust<128,"stable subset of sample sparks");
    Random random=new Random(442398);
    for(int i=0;i<25000;i++){
      float phase=random.nextFloat()*1.32f,source=random.nextFloat()*12,ref=random.nextFloat()*12;
      int cap=random.nextInt(8)-1,q=random.nextInt(4),family=random.nextInt(3);
      int color=random.nextInt(0x1000000);float radius=.05f+random.nextFloat()*12;long seed=random.nextLong();
      CinematicSpark.sample(a,true,false,family,q,cap,phase,radius,color,source,ref,seed);
      bounded(a,cap,source,ref);
      CinematicSpark.sample(b,true,false,family,q,cap,phase,radius,color,source,ref,seed);
      same(a,b);
    }
    for(float invalid:new float[]{Float.NaN,Float.POSITIVE_INFINITY,Float.NEGATIVE_INFINITY,-1}){
      CinematicSpark.sample(a,true,false,1,2,4,invalid,size,gold,gain,gain,1);verify(a.count==0,"invalid phase");
      CinematicSpark.sample(a,true,false,1,2,4,.4f,invalid,gold,gain,gain,1);verify(a.count==0,"invalid size");
      CinematicSpark.sample(a,true,false,1,2,4,.4f,size,gold,invalid,invalid,1);verify(a.count==0,"invalid gain");
    }
    CinematicSpark.sample(a,true,false,1,2,0,.2f,size,gold,gain,gain,1);verify(a.count==0,"zero budget clears frame");
    System.out.println("CinematicSparkCheck PASS assertions="+checks+" willowDust="+willowDust+" crownDust="+crownDust+" sharedFrames="+(128*2*31));
  }
}
