package cn.sky.bloom;
import java.util.Arrays;
class IntensityPresetCheck {
 public static void main(String[] args) {
  int[] original={6,0,2,3,0,2,0,2,1,3,1,3,4,1,3,1,3,4,2,1,5,0,1,0};
  int[] o=original.clone();
  IntensityPreset.apply(o,IntensityPreset.HOT);
  if(IntensityPreset.state(o)!=IntensityPreset.HOT||o[21]!=6||o[1]!=2||o[4]!=2||o[13]!=4||o[15]!=5||o[20]!=0)
    throw new AssertionError("hottest preset");
  for(int i=0;i<o.length;i++)if(i!=1&&i!=4&&i!=13&&i!=15&&i!=20&&i!=21&&o[i]!=original[i])
    throw new AssertionError("unrelated preference modified "+i);
  int[] persisted=Arrays.copyOf(o,o.length);
  if(IntensityPreset.state(persisted)!=IntensityPreset.HOT)throw new AssertionError("restored state");
  persisted[4]=1;
  if(IntensityPreset.state(persisted)!=IntensityPreset.CUSTOM)throw new AssertionError("manual customization not reflected");
  IntensityPreset.apply(persisted,IntensityPreset.STANDARD);
  if(IntensityPreset.state(persisted)!=IntensityPreset.STANDARD||persisted[21]!=2||persisted[1]!=1||
      persisted[4]!=1||persisted[13]!=4||persisted[15]!=4)throw new AssertionError("standard restore");
  for(int i=0;i<o.length;i++)if(i!=1&&i!=4&&i!=13&&i!=15&&i!=20&&i!=21&&persisted[i]!=original[i])
    throw new AssertionError("standard changed personal preference "+i);
  System.out.println("One-tap hottest / standard, persisted derived state, customization and preserved mic/camera/sound tested");
 }
}
