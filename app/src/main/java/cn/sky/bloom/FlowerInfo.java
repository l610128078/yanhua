package cn.sky.bloom;

/** Visual descriptions, not instructions for physical pyrotechnics. */
final class FlowerInfo {
 static final String[] description={
    "",
    "最经典的圆形烟花，彩色火星从中心向四周散开，慢慢熄灭。",
    "金色光丝像柳枝一样垂下来，在空中留得比较久。",
    "两道光环一起向外扩散，从不同角度看形状会变。",
    "花球散开后，火星一闪一闪，像满天星星。",
    "长长的光尾从中心伸出去，像椰树的叶子。",
    "火星拖着长尾向外散开，像一朵菊花，之后慢慢下落。",
    "内外两层一起绽放，内芯和外圈颜色不同。",
    "三层光圈依次散开，能看到明显的内外层次。",
    "同一个花球里有两种颜色，换个角度就能看到不同的分布。",
    "火星一边向四周散开，一边慢慢变色。",
    "多瓣花朵向外展开，颜色不断变化。这是创意花型。",
    "金色长尾铺开后缓缓垂下，像一顶皇冠。",
    "光尾聚成一束向下垂，像马尾。",
    "金色或银白色火星不停向下落，像光做的瀑布。",
    "几束亮光向上呈扇形散开，慢慢熄灭。",
    "细长的光尾交错，像一张网。",
    "几道银色光束像扇子一样打开，慢慢变暗。",
    "大花绽放后又开出许多小花，一层接一层。",
    "光迹散开后又分叉，能看到好几段分裂。",
    "主花炸开后还有一轮闪光，亮点接连熄灭。",
    "许多小花球分开绽放，像层层叠叠的菊花。",
    "大花的中心和周围又开出小花。",
    "两朵相近的花先后炸开，能明显看到两次绽放。",
    "金色光尾分叉，像向四周伸出的树枝。",
    "几束烟花错开绽放，像在相互追赶。",
    "火星各自游动、翻转，像四散的鱼。",
    "小火星四处乱飞，像一群小虫子。",
    "火星拖着光尾缓缓飘落，像落叶。",
    "火星各自留下弯弯的尾巴，不是整朵烟花一起转。",
    "参考真实的空中旋转星（Tourbillon）。每颗火星单独旋转、散开，拖着金色或银白色的短尾。",
    "每颗火星沿自己的小螺旋飞出去，留下弯曲的光尾。",
    "两组光束朝相反方向展开，像一对翅膀。这是创意花型。",
    "上面是发亮的伞形花冠，下面拖着细长的光丝，像水母。",
    "火星沿一个圆环散开，换个角度看可能像椭圆。",
    "三个大小不同的圆环逐渐展开。",
    "一朵花球外面套着倾斜的光环，像土星。",
    "几个倾斜的光环交织，像原子轨道。这是创意花型。",
    "星点铺在倾斜的圆盘上。这是创意花型。",
    "中央亮环向四周散出光点，像日冕。这是创意花型。",
    "几条弧形光带组成旋涡星系。这是创意花型，不会出现在普通随机混合中。",
    "火星连成爱心，从正面看最清楚。",
    "火星沿五角星的轮廓展开，慢慢熄灭。",
    "圆环、眼睛和嘴巴组成笑脸，正面看得最清楚。",
    "两侧对称的火星像蝴蝶翅膀，正面看最清楚。",
    "星点组成几瓣梅花。这是创意图案。",
    "六个方向的光点组成雪花。这是创意图案。",
    "四片发光的叶子组成四叶草。这是创意图案。",
    "火星组成弯弯的新月。这是创意图案。"
  };
 static String describe(int id){return id>0&&id<description.length?description[id]:"";}
 static boolean stylized(int id){return id==11||id==32||id==37||id==38||id==39||id==40||id>=45;}
 static int[] previewOptions(int[] source,int id){
   int[] o=source.clone();
   if(o.length>GiantShow.KEY)o[GiantShow.KEY]=0;
   o[0]=id;o[1]=0;o[4]=0;o[6]=0;o[13]=0;o[14]=0;o[15]=0;
   if(o.length>Presets.SMOKE)o[Presets.SMOKE]=0;
   if(o.length>Presets.PRESET)o[Presets.PRESET]=0;
   if(o.length>Presets.MIC)o[Presets.MIC]=0;
   if(o.length>Density.KEY)o[Density.KEY]=Density.DEFAULT;
   if(o.length>Observation.KEY)o[Observation.KEY]=Observation.GROUND;
   if(o.length>GroundEffects.ENABLE)o[GroundEffects.ENABLE]=0;
   if(o.length>HorizonMask.KEY)o[HorizonMask.KEY]=HorizonMask.OFF;
   if(o.length>GroundShow.MODE)o[GroundShow.MODE]=0;
   return o;
 }
}
