package cn.sky.bloom;

import java.util.Arrays;

class IntensityPresetCheck {
  static void check(boolean yes,String message){if(!yes)throw new AssertionError(message);}
  static final int[] KEYS={1,4,13,15,Density.KEY,Density.CUSTOM_KEY,Density.FAR_KEY,
      GroundEffects.ENABLE,GroundEffects.DENSITY,GroundShow.MODE,GroundShow.PATTERN};
  static final int[] HOT={2,2,4,5,6,40,1,1,2,2,4};
  static final int[] NORMAL={1,1,4,4,2,Density.DEFAULT_FACTOR,1,1,1,0,0};
  static void assertPreset(int[] o,int[] values,int mode) {
    for(int i=0;i<KEYS.length;i++)check(o[KEYS[i]]==values[i],"preset key "+KEYS[i]);
    check(o[Presets.PRESET]==0,"theme not cleared");
    check(IntensityPreset.state(o)==mode,"derived preset state");
  }
  static void assertPersonal(int[] o,int[] original) {
    for(int i=0;i<o.length;i++){
      boolean managed=i==Presets.PRESET;
      for(int key:KEYS)managed|=i==key;
      if(!managed)check(o[i]==original[i],"unrelated preference modified "+i);
    }
  }
  public static void main(String[] args) {
    for(int quality=0;quality<3;quality++)for(int type=0;type<4;type++){
      int[] original={6,0,2,3,0,2,0,2,1,3,1,3,4,1,3,1,3,4,2,1,5,0,1,
          quality,1,3,2,1,2,0,1,2,0,0,0,0,1,2,1,0,type,0x11,2,2,1,1,1};
      int[] o=original.clone();
      IntensityPreset.apply(o,IntensityPreset.HOT);
      assertPreset(o,HOT,IntensityPreset.HOT);assertPersonal(o,original);
      check(Density.cityEnabled(o)&&Density.farLimit(o)==3200,"city range");
      check(GroundShow.active(o)&&GroundEffects.enabled(o)&&GroundEffects.density(o)==2,"ground layer");
      float cap=new float[]{3.4f,4.3f,5f}[quality];
      check(Math.abs(Density.cityFactor(o)-cap)<.001f,"quality cap");
      check(Density.factors()[o[Density.CUSTOM_KEY]].equals("500%"),"selected maximum");
      int[] persisted=Arrays.copyOf(o,o.length);
      assertPreset(persisted,HOT,IntensityPreset.HOT);
      for(int i=0;i<KEYS.length;i++){
        int[] custom=persisted.clone();custom[KEYS[i]]=NORMAL[i]!=HOT[i]?NORMAL[i]:HOT[i]-1;
        check(IntensityPreset.state(custom)==IntensityPreset.CUSTOM,"manual customization "+KEYS[i]);
      }
      int[] custom=persisted.clone();custom[Presets.PRESET]=1;
      check(IntensityPreset.state(custom)==IntensityPreset.CUSTOM,"manual theme");
      IntensityPreset.apply(persisted,IntensityPreset.STANDARD);
      assertPreset(persisted,NORMAL,IntensityPreset.STANDARD);assertPersonal(persisted,original);
      IntensityPreset.apply(persisted,IntensityPreset.HOT);
      assertPreset(persisted,HOT,IntensityPreset.HOT);assertPersonal(persisted,original);
    }
    check(IntensityPreset.state(new int[24])==IntensityPreset.CUSTOM,"incomplete legacy options");
    System.out.println("PASS hottest, standard, all four starting types, preserved preferences, 500% selected and quality caps, restored option state");
  }
}
