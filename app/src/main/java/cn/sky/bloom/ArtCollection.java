package cn.sky.bloom;

import java.io.*;
import java.util.*;

/** Local-only bounded library. Image entries contain points, not source files. */
final class ArtCollection {
  static final int MAX=24, MAGIC_V2=0x53424132, MAGIC_V3=0x53424133, MAGIC=0x53424134;
  static final int MAX_BYTES=MAX*(SparkArt.LIMIT*12+256)+16;
  static final class Entry {
    final String label;
    final SparkArt art;
    final boolean enabled,main;
    final int seconds,azimuth;
    Entry(String label,SparkArt art,boolean enabled){this(label,art,enabled,5,false);}
    Entry(String label,SparkArt art,boolean enabled,int seconds,boolean main){
      this(label,art,enabled,seconds,main,art==null?0:art.azimuth);
    }
    Entry(String label,SparkArt art,boolean enabled,int seconds,boolean main,int azimuth){
      if(art==null||label==null||label.isEmpty()||label.length()>64||seconds<3||seconds>10)
        throw new IllegalArgumentException("invalid work");
      this.label=label;this.art=art.withDuration(seconds).withAzimuth(azimuth);this.azimuth=azimuth;this.enabled=enabled;this.seconds=seconds;this.main=main;
    }
    Entry enabled(boolean value){return new Entry(label,art,value,seconds,main);}
    Entry timing(int value){return new Entry(label,art,enabled,value,main);}
    Entry main(boolean value){return new Entry(label,art,enabled,seconds,value);}
    Entry azimuth(int value){return new Entry(label,art,enabled,seconds,main,value);}
  }
  final ArrayList<Entry> entries=new ArrayList<>();
  boolean enabled;
  int activeCount(){
    if(!enabled)return 0;
    int n=0;for(Entry entry:entries)if(entry.enabled)n++;
    return n;
  }
  SparkArt[] active(){
    int n=activeCount();if(n==0)return null;
    SparkArt[] result=new SparkArt[n];int at=0;
    for(Entry entry:entries)if(entry.enabled)result[at++]=entry.art;
    return result;
  }
  boolean add(String label,SparkArt art){
    if(entries.size()>=MAX)return false;
    entries.add(new Entry(label,art,true));enabled=true;return true;
  }
  void set(int i,boolean on){
    entries.set(i,entries.get(i).enabled(on));
    if(on)enabled=true;
  }
  void all(){for(int i=0;i<entries.size();i++)entries.set(i,entries.get(i).enabled(true));enabled=true;}
  void azimuth(int i,int value){entries.set(i,entries.get(i).azimuth(value));}
  void duration(int i,int seconds){entries.set(i,entries.get(i).timing(seconds));}
  void main(int i,boolean value){
    Entry selected=entries.get(i);
    if(value){
      for(int k=0;k<entries.size();k++){
        Entry work=entries.get(k);
        if(work.art.color==selected.art.color&&work.main)entries.set(k,work.main(false));
      }
      enabled=true;
    }
    entries.set(i,entries.get(i).main(value));
  }
  SparkArt main(boolean picture){
    if(!enabled)return null;
    for(Entry work:entries)if(work.main&&work.art.color==picture)return work.art;
    return null;
  }
  static ArtCollection legacy(int mode,SparkArt text,String caption,SparkArt image){
    ArtCollection out=new ArtCollection();
    if(text!=null)out.entries.add(new Entry(caption==null||caption.trim().isEmpty()?"文字":caption,text,mode!=2));
    if(image!=null)out.entries.add(new Entry("图片",image,mode!=1));
    out.enabled=mode>=1&&mode<=3;
    return out;
  }
  byte[] bytes()throws IOException{
    if(entries.size()>MAX)throw new IOException("Too many works");
    ByteArrayOutputStream buffer=new ByteArrayOutputStream();
    DataOutputStream out=new DataOutputStream(buffer);
    out.writeInt(MAGIC);out.writeBoolean(enabled);out.writeByte(entries.size());
    for(Entry entry:entries){
      out.writeUTF(entry.label);out.writeBoolean(entry.enabled);out.writeByte(entry.seconds);out.writeBoolean(entry.main);out.writeByte(entry.azimuth);
      byte[] data=entry.art.bytes();out.writeInt(data.length);out.write(data);
    }
    if(buffer.size()>MAX_BYTES)throw new IOException("Library too large");
    return buffer.toByteArray();
  }
  static ArtCollection read(byte[] data)throws IOException{
    if(data==null||data.length>MAX_BYTES)throw new IOException("Library too large");
    DataInputStream in=new DataInputStream(new ByteArrayInputStream(data));
    int magic=in.readInt();if(magic!=MAGIC&&magic!=MAGIC_V3&&magic!=MAGIC_V2)throw new IOException("Unknown library");
    ArtCollection collection=new ArtCollection();
    collection.enabled=in.readBoolean();
    int count=in.readUnsignedByte();if(count>MAX)throw new IOException("Too many works");
    try{
      boolean textMain=false,pictureMain=false;
      for(int i=0;i<count;i++){
        String label=in.readUTF();boolean enabled=in.readBoolean();
        int seconds=magic==MAGIC_V2?5:in.readUnsignedByte();
        boolean main=magic==MAGIC_V2?false:in.readBoolean();
        int azimuth=magic==MAGIC?in.readUnsignedByte():ArtDistance.INHERIT;
        int size=in.readInt();
        if(size<5||size>5+12*SparkArt.LIMIT||size>in.available())throw new IOException("Invalid work length");
        byte[] art=new byte[size];in.readFully(art);
        SparkArt work=SparkArt.read(art);
        if(main){
          if(work.color?pictureMain:textMain)throw new IOException("Multiple main works of same type");
          if(work.color)pictureMain=true;else textMain=true;
        }
        collection.entries.add(new Entry(label,work,enabled,seconds,main,azimuth));
      }
    }catch(IllegalArgumentException bad){throw new IOException("Invalid work",bad);}
    if(in.available()!=0)throw new IOException("Trailing bytes");
    return collection;
  }
}
