package cn.sky.bloom;

public final class CinematicPaletteCheck {
  private static void check(boolean ok,String message){
    if(!ok)throw new AssertionError(message);
  }

  public static void main(String[] args){
    String[] labels={"原配色","皇家鎏金","冰晶银蓝","樱花绯红","翡翠流金","紫罗星河","赤焰金雨","极光幻彩","香槟玫瑰"};
    int[] colours={0xffbe74,0x799cff,0xff2641,0x48ffc3,0xffe2aa,0x94ab18e2,0,0xffffffff};
    check(CinematicPalette.values().length==labels.length,"palette count");
    for(int id=0;id<labels.length;id++){
      CinematicPalette p=CinematicPalette.fromId(id);
      check(p.id==id&&labels[id].equals(p.label),"id "+id);
      for(int c:colours){
        int last=p.sample(c,-1,false);
        for(int i=0;i<=1000;i++){
          float age=i/1000f;
          int rgb=p.sample(c,age,false);
          check(rgb==p.sample(c,age,false),"determinism");
          check((rgb>>>24)==(c>>>24),"alpha");
          check(p.sample(c,age,true)==c,"image original");
          if(id==0)check(rgb==c,"legacy fixed or mixed");
          for(int shift=0;shift<=16;shift+=8)
            check(Math.abs(((last>>shift)&255)-((rgb>>shift)&255))<=4,"discontinuity");
          last=rgb;
        }
        check(last==p.sample(c,2,false),"end clamp");
        for(float invalid:new float[]{Float.NaN,Float.POSITIVE_INFINITY,Float.NEGATIVE_INFINITY})
          check(p.sample(c,invalid,false)==c,"invalid age");
      }
    }
    for(int id:new int[]{-1,9,Integer.MAX_VALUE})
      check(CinematicPalette.fromId(id)==CinematicPalette.ORIGINAL,"unknown ID");
    CinematicPalette p=CinematicPalette.ROYAL_GOLD;
    check(p.sample(0,0,false)==0xfff9e4&&p.sample(0,.12f,false)==0xffcf69
        &&p.sample(0,.65f,false)==0xef952f&&p.sample(0,1,false)==0xac451a,"gold stages");
    System.out.println("PASS 8 palettes, original colours, image fidelity, alpha and continuity");
  }
}
