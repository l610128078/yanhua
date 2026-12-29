package cn.sky.bloom;

import java.util.HashSet;

class SettingSectionsCheck {
  static void check(boolean yes,String msg){if(!yes)throw new AssertionError(msg);}
  public static void main(String[] args){
    HashSet<Integer> seen=new HashSet<>(), expected=new HashSet<>();
    for(int k:SettingHelp.ORDER)expected.add(k);
    check(SettingSections.TITLES.length==SettingSections.KEYS.length,"missing category");
    check(SettingSections.DESCRIPTIONS.length==SettingSections.KEYS.length,"missing summary");
    for(int[] group:SettingSections.KEYS)for(int k:group)check(seen.add(k),"duplicate "+k);
    check(seen.equals(expected),"missing setting");
    check(!SettingSections.hasPage(SettingSections.HOME)&&!SettingSections.hasPage(8),"invalid page");
    int[] a=new int[59];
    for(int mode=0;mode<4;mode++){
      a[GroundShow.MODE]=mode;
      check(SettingSections.visible(GroundShow.MODE,a),"mode unreachable");
      check(SettingSections.visible(GroundShow.MASK,a)==GroundShow.active(a),"ground picker state");
      check(SettingSections.visible(0,a)==(mode!=GroundShow.ONLY),"air picker state");
      check(SettingSections.visible(34,a)==(mode!=3),"ground smoke state");
      check(SettingSections.visible(21,a)==(mode!=GroundShow.ONLY),"density state");
      for(int key=Show.TRAIL_DENSITY_KEY;key<=Show.ASCENT_RATIO_KEY;key++)check(SettingSections.visible(key,a)==(mode!=GroundShow.ONLY),"trail settings state");
      check(SettingSections.visible(Show.ASCENT_COLOR_KEY,a)==(mode!=GroundShow.ONLY),"ascent color setting state");
      check(SettingSections.visible(CinematicStyle.MODE,a)&&SettingSections.visible(CinematicStyle.PALETTE,a),"cinematic setting accessible even without giant");
      check(SettingSections.visible(ArtDistance.MODE,a),"art distance accessible");
      check(SettingSections.visible(23,a)&&SettingSections.visible(19,a),"media settings hidden");
    }
    a[GroundShow.MODE]=0;
    a[Opening.KEY]=0;check(!SettingSections.visible(Opening.SAVE,a),"unavailable intro");
    a[Opening.KEY]=1;check(SettingSections.visible(Opening.SAVE,a),"missing intro");
    a[Observation.KEY]=Observation.CUSTOM;
    for(int k=Observation.GROUND_HEIGHT;k<=Observation.CUSTOM_HEIGHT;k++)
      check(SettingSections.visible(k,a)==(k==Observation.heightKey(a)),"selected height");
    check(SettingSections.visible(Observation.CUSTOM_RANGE,a),"custom range");
    a[HorizonMask.KEY]=HorizonMask.MANUAL;
    check(SettingSections.visible(HorizonMask.OFFSET,a),"manual horizon");
    a[Density.KEY]=6;check(SettingSections.visible(Density.CUSTOM_KEY,a)&&SettingSections.visible(Density.FAR_KEY,a),"city detail");
    System.out.println("All 65 settings routed exactly once; conditional visibility and category boundaries verified");
  }
}
