package cn.sky.bloom;

import java.util.Random;

/** Select at most one custom slot in each shuffled block of normal launch slots.
 * The independently shuffled work bag gives every enabled design its turn. */
final class ArtMix {
  final Random random;
  final int spacing;
  int slot,mark,remaining;
  SparkArt[] source;
  int[] order;
  int index;
  ArtMix(Random random,int spacing){
    this.random=random;this.spacing=spacing;
    if(spacing<2)throw new IllegalArgumentException();
  }
  SparkArt next(SparkArt[] designs){
    if(designs==null||designs.length==0)return null;
    if(source!=designs){
      source=designs;order=new int[designs.length];index=order.length;remaining=0;
    }
    if(remaining==0){remaining=spacing;slot=0;mark=random.nextInt(spacing);}
    remaining--;
    if(slot++!=mark)return null;
    if(index==order.length){
      for(int i=0;i<order.length;i++)order[i]=i;
      for(int i=order.length-1;i>0;i--){int j=random.nextInt(i+1),v=order[i];order[i]=order[j];order[j]=v;}
      index=0;
    }
    return source[order[index++]];
  }
  // A bounded, spatially stratified subset. Never grow blooms to a screen-size target.
  static int pointCount(SparkArt art,int quality,float distance,float scale){
    int cap=quality==Quality.LOW?550:quality==Quality.HIGH?1200:850;
    float far=distance<=420?1:Math.max(.16f,420/distance);
    float relative=Math.max(.45f,Math.min(1,scale));
    return Math.min(art.rgb.length,Math.max(80,Math.round(cap*far*relative)));
  }
  static int sourceIndex(SparkArt art,int index,int count){
    return count==art.rgb.length?index:Math.min(art.rgb.length-1,(int)(((long)(2*index+1)*art.rgb.length)/(2L*count)));
  }
}
