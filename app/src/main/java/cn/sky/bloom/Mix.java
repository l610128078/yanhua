package cn.sky.bloom;

import java.io.*;
import java.nio.*;
import java.util.*;

// One time line for the real-time player and the AAC exporter. Times are sample frames.
class Mix {
  static final int RATE = 44100;
  static final int[] SOURCE_IDS={0,1,2,3,4,5,6,7,8,9,10,11,12,18,19,20,21};
  static final int ATTACK=22;
  final short[][] samples = new short[ATTACK*2][];

  static final int SOURCE=47;
  static boolean field(int[] o){return o.length>SOURCE&&o[SOURCE]==1;}
  boolean recorded;
  static class Hit {
    int start, id, end, leftDelay, rightDelay;
    float speed, left, right;
  }

  final ArrayList<Hit> events = new ArrayList<>();
  final float[] stereo = new float[2048];
  int first;

  final int[] take=new int[FieldAudio.clips.length];
  final int[] occupied=new int[FieldAudio.BANK_SIZE];

  void readField(InputStream main,InputStream extra,InputStream extended)throws IOException{
    try(InputStream a=main;InputStream b=extra;InputStream c=extended){
      loadBank(a,0,12);
      loadBank(b,12,27);
      loadBank(c,27,FieldAudio.BANK_SIZE);
      recorded=true;
    }
  }
  private void loadBank(InputStream input,int firstClip,int limit)throws IOException{
    DataInputStream in=new DataInputStream(input);
    for(int i=firstClip;i<limit;i++){
      int count=Integer.reverseBytes(in.readInt());
      if(count<1000||count>RATE*(i>=27?11:2))throw new IOException("Invalid recording");
      byte[] b=new byte[count*2];
      in.readFully(b);
      short[] clip=samples[i]=new short[count];
      ByteBuffer.wrap(b).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer().get(clip);
    }
    if(in.read()!=-1)throw new IOException("Unexpected recording data");
  }
  private void fieldHit(float t,int request,float gain,float pan){
    int group=request-FieldAudio.BOOM;
    if(group<0||group>=take.length)return; // No fallback to legacy effects.
    int[] ids=FieldAudio.clips[group];
    int when=Math.round(t*RATE)+1;
    for(int i=0;i<ids.length;i++){
      int id=ids[take[group]++%ids.length];
      if(occupied[id]==0||Math.abs(when-occupied[id])>=RATE/24){
        occupied[id]=when;
        float trim=id==27||id==28||id==29?.52f:1;
        add(t,id,gain*FieldAudio.levels[group]*trim,pan,1);
        return;
      }
    }
  }
  void read(int id, InputStream input) throws IOException {
    try (DataInputStream in = new DataInputStream(input)) {
      byte[] buf = new byte[in.available()];
      in.readFully(buf);
      short[] raw = new short[buf.length / 2];
      ByteBuffer.wrap(buf).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer().get(raw);
      short[] s = samples[id] = trimOnset(raw);
      // Short direct reports for simultaneous street bursts. Reuse the real
      // recorded attack, fading out before the shared city reverberation.
      short[] attack=samples[ATTACK+id]=Arrays.copyOf(s,Math.min(s.length,RATE/5));
      for(int j=attack.length/3;j<attack.length;j++){
        float k=(attack.length-1-j)/(float)(attack.length-attack.length/3);
        attack[j]=(short)(attack[j]*k*k*(3-2*k));
      }
      if (id >= 1 && id <= 5) {
        // Spread field-recorded low frequencies across a bank of damped reflections.
        short[] tail = samples[12 + id] = new short[RATE * 3];
        int[] delays = {1987, 2491, 3049, 3733, 4573, 6079};
        float[][] lines = new float[delays.length][];
        float[] memory = new float[delays.length];
        for (int k = 0; k < lines.length; k++) lines[k] = new float[delays[k] + id * 17];
        for (int j = 0; j < tail.length; j++) {
          float inputSample = j < s.length ? s[j] : 0, sum = 0;
          for (int k = 0; k < lines.length; k++) {
            int p = j % lines[k].length;
            memory[k] += .17f * (lines[k][p] - memory[k]);
            lines[k][p] = inputSample + memory[k] * (.81f - .045f * k);
            sum += memory[k];
          }
          tail[j] = (short) Math.max(-32767, Math.min(32767, sum * .28f));
        }
      }
    }
  }

  // The bundled field recordings/textures have different leading silence.
  // Remove only the quiet lead-in, keeping 2 ms of pre-onset samples and
  // a short taper to avoid a discontinuity. Natural attack/tail are retained.
  static short[] trimOnset(short[] raw) {
    int peak=0;
    for(short x:raw)peak=Math.max(peak,Math.abs((int)x));
    if(peak==0)return raw;
    float threshold=Math.max(64,peak*.025f);
    int window=RATE/200, onset=0;
    for(int i=0;i+window<=raw.length;i+=window){
      long energy=0;
      for(int j=i;j<i+window;j++)energy+=(long)raw[j]*raw[j];
      if(energy>=threshold*threshold*window){onset=i;break;}
    }
    int trim=Math.max(0,onset-RATE/500);
    short[] s=Arrays.copyOfRange(raw,trim,raw.length);
    if(trim>0)for(int i=0;i<Math.min(RATE/1000,s.length);i++)s[i]=(short)(s[i]*i/(float)(RATE/1000));
    return s;
  }

  void play(float t, int id, float gain, float pan, float speed) {
    if (gain <= 0) return;
    pan = Math.max(-.93f, Math.min(.93f, pan));
    if(recorded){fieldHit(t,id,gain,pan);return;}
    add(t, id, gain, pan, speed);
    if (id >= 1 && id <= 5) {
      // Diffuse the return and let it cross toward the opposite side.
      add(t + .018f, id + 12, .49f * gain, -pan * .44f, speed * .91f);
      add(t + .105f * speed, id, .195f * gain, -pan * .55f + .17f, speed * .942f);
      add(t + .248f / speed, id, .103f * gain, -.25f + pan * .22f, speed * .869f);
      add(t + .483f * speed, id, .071f * gain, .33f, speed * .816f);
      add(t + .727f / speed, id, .035f * gain, -.35f, speed * .794f);
    }
  }

  synchronized void add(float t, int id, float gain, float pan, float speed) {
    Hit h = new Hit();
    h.start = Math.round(t * RATE);
    h.id = id;
    h.speed = speed;
    h.left = gain * (float) Math.sqrt(1 - pan);
    h.right = gain * (float) Math.sqrt(1 + pan);
    // Interaural path difference (up to ~22 cm), no extra voices.
    if(recorded){
      int delta=Math.round(pan*.00064f*RATE);
      h.leftDelay=Math.max(0,delta);h.rightDelay=Math.max(0,-delta);
    }
    h.end = h.start + h.leftDelay + h.rightDelay + (recorded?samples[id].length:(int) ((samples[id].length - 1) / speed));
    int i = events.size();
    while (i > 0 && events.get(i - 1).start > h.start) i--;
    events.add(i, h);
    first = Math.min(first, i);
  }

  static float tailGain(int id,int remaining){
    int fade=id==32?RATE: id>=27?RATE/9:RATE/100;
    return remaining>=fade?1f:remaining/(float)fade;
  }

  synchronized void render(int pos, int n, short[] output) {
    Arrays.fill(stereo, 0, n * 2, 0f);
    while (first < events.size() && events.get(first).end <= pos) first++;
    for (int i = first; i < events.size(); i++) {
      Hit h = events.get(i);
      if (h.start >= pos + n) break;
      short[] a = samples[h.id];
      int end = Math.min(n, h.end - pos);
      for (int j = Math.max(0, h.start - pos); j < end; j++) {
        if(recorded){
          int k=pos+j-h.start,l=k-h.leftDelay,r=k-h.rightDelay;
          // Preserve the recorded attack and taper the cut, never loop a hit.
          if(l>=0&&l<a.length)stereo[2*j]+=h.left*a[l]*tailGain(h.id,a.length-l);
          if(r>=0&&r<a.length)stereo[2*j+1]+=h.right*a[r]*tailGain(h.id,a.length-r);
          continue;
        }
        float u = (pos + j - h.start) * h.speed;
        int k = (int) u;
        if (k + 1 >= a.length) break;
        float value = a[k] + (a[k + 1] - a[k]) * (u - k);
        stereo[2 * j] += h.left * value;
        stereo[2 * j + 1] += h.right * value;
      }
    }
    for (int j = 0; j < 2 * n; j++) {
      float v = stereo[j], a = Math.abs(v);
      if (a > 21000) v = Math.copySign(21000 + 11500 * (a - 21000) / (a - 9500), v);
      output[j] = (short) v;
    }
  }
}
