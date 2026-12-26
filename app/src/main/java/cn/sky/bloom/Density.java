package cn.sky.bloom;

/** Virtual simultaneous-burst density, separate from the cadence and spark widths. */
final class Density {
 static final int FAR_KEY=39;
 static boolean extended(int[] o){return o.length<=FAR_KEY||o[FAR_KEY]==1;}
 static boolean cityEnabled(int[] o){
   return (level(o)==6||o.length>CUSTOM_KEY&&level(o)==5)
       && (extended(o)||Show.field(o)>0);
 }
 static int farLimit(int[] o){return level(o)==5?1800:3200;}
 static final int KEY=21, DEFAULT=2, MAX=6, CUSTOM_KEY=38, DEFAULT_FACTOR=25;
 static final int[] UI_LEVELS={0,2,3,4,5,6};
 static final String[] uiNames={"零星","自然","热闹","盛典","全城沸腾","万家齐放"};
 static String label(int[] o){int v=level(o);return uiNames[v<=1?v:v-1];}
 static int uiIndex(int[] o){int v=level(o);return v<=1?v:v-1;}
 static String[] factors(){String[] a=new String[41];for(int i=0;i<a.length;i++)a[i]=(100+i*10)+"%";return a;}
 static float cityFactor(int[] o){
   if(o.length<=CUSTOM_KEY)return 1; // legacy fixture/baseline
   if(level(o)==5)return Quality.level(o)==Quality.LOW?1.25f:1.5f;
   float wanted=1+Observation.value(o,CUSTOM_KEY,DEFAULT_FACTOR,41)*.1f;
   return Math.min(wanted,Quality.level(o)==Quality.LOW?3.4f:Quality.level(o)==Quality.STANDARD?4.3f:5f);
 }

 static final String[] names={"零星 · 1–2 朵","稀疏","标准","热闹","极密","满天","除夕 · 万家齐放"};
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
