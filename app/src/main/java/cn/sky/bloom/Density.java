package cn.sky.bloom;

/** Virtual simultaneous-burst density, separate from the cadence and spark widths. */
final class Density {
 static final int KEY=21, DEFAULT=2, MAX=6;
 static final String[] names={"零星 · 1–2 朵","稀疏","自然 · 旧版标准","热闹","极密","满天 · 多层覆盖","除夕 · 万家齐放"};
 static int level(int[] o){return o.length>KEY?Math.max(0,Math.min(MAX,o[KEY])):DEFAULT;}
 static int layers(int nominal,int level){
   switch(level){case 1:return Math.max(1,nominal-2);case 3:return nominal+1;case 4:return Math.min(6,nominal+2);case 5:return Math.min(7,nominal+3);default:return nominal;}
 }
 static int skyline(int nominal,int level){
   return level<=1?0:level==2?nominal:Math.min(4,nominal+(level>=4?2:1));
 }
 static int extra(int level,int coverage) {
   if(level<=2)return 0;
   int fronts=coverage>=3?2:1;
   return (level==3?5:level==4?13:26)*fronts;
 }
}
