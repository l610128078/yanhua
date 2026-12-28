package cn.sky.bloom;

import java.io.*;
import java.util.*;

/** Local-only bounded library. Image entries contain points, not source files. */
final class ArtCollection {
  static final int MAX=24, MAGIC=0x53424132;
  static final int MAX_BYTES=MAX*(SparkArt.LIMIT*12+256)+16;
  static final class Entry {
    final String label;
    final SparkArt art;
    final boolean enabled;
    Entry(String label,SparkArt art,boolean enabled){
      if(art==null||label==null||label.isEmpty()||label.length()>64)
        throw new IllegalArgumentException("invalid work");
      this.label=label;this.art=art;this.enabled=enabled;
    }
    Entry enabled(boolean value){return new Entry(label,art,value);}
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
      out.writeUTF(entry.label);out.writeBoolean(entry.enabled);
      byte[] data=entry.art.bytes();out.writeInt(data.length);out.write(data);
    }
    if(buffer.size()>MAX_BYTES)throw new IOException("Library too large");
    return buffer.toByteArray();
  }
  static ArtCollection read(byte[] data)throws IOException{
    if(data==null||data.length>MAX_BYTES)throw new IOException("Library too large");
    DataInputStream in=new DataInputStream(new ByteArrayInputStream(data));
    if(in.readInt()!=MAGIC)throw new IOException("Unknown library");
    ArtCollection collection=new ArtCollection();
    collection.enabled=in.readBoolean();
    int count=in.readUnsignedByte();if(count>MAX)throw new IOException("Too many works");
    try{
      for(int i=0;i<count;i++){
        String label=in.readUTF();boolean enabled=in.readBoolean();int size=in.readInt();
        if(size<5||size>5+12*SparkArt.LIMIT||size>in.available())throw new IOException("Invalid work length");
        byte[] art=new byte[size];in.readFully(art);
        collection.entries.add(new Entry(label,SparkArt.read(art),enabled));
      }
    }catch(IllegalArgumentException bad){throw new IOException("Invalid work",bad);}
    if(in.available()!=0)throw new IOException("Trailing bytes");
    return collection;
  }
}
