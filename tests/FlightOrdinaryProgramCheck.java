package cn.sky.bloom;
import java.util.*;
final class FlightOrdinaryProgramCheck{
 static void check(boolean b,String why){if(!b)throw new AssertionError(why);}
 static String run(int[] o,int fps){
   Flight f=FlightArtRuntimeCheck.flight(o,null);f.useOrdinaryProgram();
   for(int i=1;i<=fps*12;i++)f.advanceTo(i*1000000L/fps,0,0,0,0);
   StringBuilder b=new StringBuilder();
   for(FlightOrdinaryProgram.Shot q:f.ordinary.shots)b.append(q.id).append('/').append(q.east).append('/').append(q.north).append('/').append(q.up).append('/').append(q.h.type).append('/').append(q.burstUs).append(';');
   return b.toString();
 }
 static Flight first(int[] o){
   Flight f=FlightArtRuntimeCheck.flight(o,null);f.useOrdinaryProgram();return f;
 }
 public static void main(String[] args){
   int[] o=FlightArtRuntimeCheck.options();o[Density.KEY]=2;o[15]=0;o[0]=7;o[13]=3;o[1]=2;
   Flight f=first(o);double minE=1e9,maxE=-1e9,minN=1e9,maxN=-1e9;
   for(FlightOrdinaryProgram.Shot q:f.ordinary.shots){
     check(q.h.type==7,"explicit flower");
     minE=Math.min(minE,q.east);maxE=Math.max(maxE,q.east);minN=Math.min(minN,q.north);maxN=Math.max(maxN,q.north);
   }
   check(minE<0&&maxE>0&&minN<0&&maxN>0,"real 360-degree wave");
   check(run(o,30).equals(run(o,60)),"ordinary wave identity across FPS");
   o[13]=0;o[1]=0;Flight single=first(o);check(single.ordinary.shots.size()==1,"single station");
   o[2]=2;check(Math.hypot(first(o).ordinary.shots.get(0).east,first(o).ordinary.shots.get(0).north)>Math.hypot(single.ordinary.shots.get(0).east,single.ordinary.shots.get(0).north),"ordinary distance");
   Flowers.save(o,Flowers.bit(1)|Flowers.bit(15));o[1]=2;
   for(FlightOrdinaryProgram.Shot q:first(o).ordinary.shots)check(q.h.type==1||q.h.type==15,"custom mask");
   o[GiantShow.KEY]=4;check(first(o).ordinary.shots.isEmpty(),"solo giant");
   System.out.println("FlightOrdinaryProgramCheck PASS: real ordinary 360/near-far/selected flower+mask/cadence, one Show, 30/60-identical events.");
 }
}
