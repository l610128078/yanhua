package cn.sky.bloom;
import java.util.Arrays;
class FlowerInfoCheck {
  static void require(boolean x,String msg){if(!x)throw new AssertionError(msg);}
  public static void main(String[] args){
    require(FlowerInfo.description.length==Flowers.names.length,"one description per flower");
    int[] source={Flowers.CUSTOM,2,1,0,2,2,2,2,0,0,0,2,3,4,0,5,77,123,2,1,1};
    int[] before=source.clone();
    for(int id=1;id<Flowers.names.length;id++){
      require(FlowerInfo.describe(id).length()>12,"text "+id);
      int[] o=FlowerInfo.previewOptions(source,id);
      require(Arrays.equals(source,before),"selection unchanged");
      require(o[0]==id&&o[1]==0&&o[6]==0&&o[13]==0&&o[15]==0&&o[18]==0&&o[19]==0&&o[20]==0,"isolated");
      require(o[2]==source[2]&&o[11]==source[11]&&o[12]==source[12]&&o[5]==source[5],"render preferences");
      float[] pose=Show.upright(0,Show.elevation(o));
      Show s=new Show(o,pose,null);
      s.frame(0,pose,2.1f,2.1f);s.next=Float.MAX_VALUE;
      require(s.shells.size()==1&&s.shells.get(0).type==id,"single preview "+id);
      float at=s.shells.get(0).time+1.2f;
      int count=s.frame(at,pose,2.1f,2.1f);
      require(count>0&&count<70000,"renderable "+id);
    }
    System.out.println("48 descriptions and isolated single-flower preview passed.");
  }
}
