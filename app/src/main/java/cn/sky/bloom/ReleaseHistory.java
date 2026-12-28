package cn.sky.bloom;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.Reader;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** The same version record packaged from the repository's CHANGELOG.md. */
final class ReleaseHistory {
  static final String ASSET="changelog.md";
  static final Pattern HEADER=Pattern.compile("^##\\s+([0-9]+(?:\\.[0-9]+){1,3}(?:-beta\\.[1-9][0-9]{0,5})?)\\s+·\\s+versionCode\\s+([0-9]+)(.*)$");
  static final int MAX_CHARS=262144,MAX_ENTRIES=256;
  static final class Entry {
    final String version,status,notes;final long code;
    Entry(String v,long c,String s,String n){version=v;code=c;status=s;notes=n;}
    boolean matches(String query){
      String term=query.trim().toLowerCase(java.util.Locale.ROOT);
      return title().toLowerCase(java.util.Locale.ROOT).contains(term)
          ||notes.toLowerCase(java.util.Locale.ROOT).contains(term);
    }
    String title(){return "v"+version+(status.isEmpty()?"":" "+status);}
  }
  static List<Entry> read(Reader source)throws IOException{
    BufferedReader r=new BufferedReader(source);ArrayList<Entry> entries=new ArrayList<>();
    String version=null,status="",line;long code=Long.MAX_VALUE;int chars=0;
    StringBuilder notes=new StringBuilder();
    while((line=r.readLine())!=null){
      chars+=line.length()+1;if(chars>MAX_CHARS)throw new IOException("Version history is too long");
      if(line.startsWith("## ")){
        Matcher m=HEADER.matcher(line);
        if(!m.matches())throw new IOException("Invalid version heading");
        if(version!=null)add(entries,version,code,status,notes);
        long next;
        try{next=Long.parseLong(m.group(2));}catch(NumberFormatException e){throw new IOException("Invalid version code");}
        if(next<=0||next>=code)throw new IOException("Version history must be in descending versionCode order");
        version=m.group(1);status=m.group(3).trim();code=next;notes.setLength(0);
      }else if(version!=null){
        String t=line.trim();
        if(t.isEmpty()){if(notes.length()>0&&notes.charAt(notes.length()-1)!='\n')notes.append('\n');continue;}
        if(notes.length()>0&&notes.charAt(notes.length()-1)!='\n')notes.append('\n');
        notes.append(t.startsWith("- ")?"• "+t.substring(2):t);
      }
    }
    if(version!=null)add(entries,version,code,status,notes);
    if(entries.isEmpty())throw new IOException("Empty version history");
    return Collections.unmodifiableList(entries);
  }
  private static void add(ArrayList<Entry> entries,String v,long c,String s,StringBuilder n)throws IOException{
    String body=n.toString().trim();if(body.isEmpty()||entries.size()>=MAX_ENTRIES)throw new IOException("Empty or excessive version history");
    entries.add(new Entry(v,c,s,body));
  }
  static Entry current(List<Entry> entries,long installed){
    for(Entry entry:entries)if(entry.code==installed)return entry;return null;
  }
  static List<Entry> previous(List<Entry> entries,long installed){
    ArrayList<Entry> old=new ArrayList<>();for(Entry entry:entries)if(entry.code<installed)old.add(entry);
    return Collections.unmodifiableList(old);
  }
  private ReleaseHistory(){}
}
