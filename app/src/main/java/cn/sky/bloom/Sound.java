package cn.sky.bloom;

import android.content.*;
import android.media.*;
import java.io.*;
import java.nio.*;
import java.util.*;

class Sound {
  static final int RATE = 44100;

  static class Hit {
    int start, id;
    float gain;
  }

  ArrayList<Hit> hits = new ArrayList<>();
  short[][] samples = new short[9][];
  ArrayList<AudioTrack> players = new ArrayList<>();

  Sound(Context c) throws IOException {
    for (int i = 0; i < samples.length; i++)
      try (InputStream in = c.getAssets().open(i + ".pcm")) {
        byte[] bytes = new byte[in.available()];
        new DataInputStream(in).readFully(bytes);
        samples[i] = new short[bytes.length / 2];
        ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer().get(samples[i]);
      }
  }

  void play(float t, int id, float gain) {
    if (gain == 0) return;
    Hit h = new Hit();
    h.id = id;
    h.start = (int) (RATE * t);
    h.gain = Math.min(1, gain);
    hits.add(h);
    try {
      for (Iterator<AudioTrack> it = players.iterator(); it.hasNext(); ) {
        AudioTrack p = it.next();
        if (p.getPlaybackHeadPosition() >= p.getBufferSizeInFrames()) {
          p.release();
          it.remove();
        }
      }
      while (players.size() >= 14) players.remove(0).release();
      short[] a = samples[id];
      AudioTrack p =
          new AudioTrack(
              AudioManager.STREAM_MUSIC,
              RATE,
              AudioFormat.CHANNEL_OUT_MONO,
              AudioFormat.ENCODING_PCM_16BIT,
              a.length * 2,
              AudioTrack.MODE_STATIC);
      players.add(p);
      p.write(a, 0, a.length);
      p.setVolume(h.gain);
      p.play();
    } catch (Exception ignored) {
    }
  }

  void close() {
    for (AudioTrack p : players) p.release();
    players.clear();
  }

  void encode(File target, long us) throws Exception {
    MediaFormat f = MediaFormat.createAudioFormat("audio/mp4a-latm", RATE, 1);
    f.setInteger(MediaFormat.KEY_AAC_PROFILE, 2);
    f.setInteger(MediaFormat.KEY_BIT_RATE, 128000);
    MediaCodec c = MediaCodec.createEncoderByType("audio/mp4a-latm");
    MediaMuxer mux = new MediaMuxer(target.getPath(), 0);
    try {
      c.configure(f, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE);
      c.start();
      MediaCodec.BufferInfo info = new MediaCodec.BufferInfo();
      int pos = 0, track = -1, end = (int) (us * RATE / 1000000L), first = 0;
      boolean done = false;
      while (true) {
        int in = done ? -1 : c.dequeueInputBuffer(5000);
        if (in >= 0) {
          ByteBuffer b = c.getInputBuffer(in);
          b.clear();
          b.order(ByteOrder.nativeOrder());
          int n = Math.min(Math.min(1024, b.remaining() / 2), end - pos);
          while (first < hits.size() && hits.get(first).start + RATE * 5 < pos) first++;
          for (int j = 0; j < n; j++) {
            float v = 0;
            for (int k = first; k < hits.size(); k++) {
              Hit h = hits.get(k);
              int r = pos + j - h.start;
              if (r < 0) break;
              if (r < samples[h.id].length) v += samples[h.id][r] * h.gain;
            }
            b.putShort((short) Math.max(-32767, Math.min(32767, v)));
          }
          done = n == 0;
          c.queueInputBuffer(in, 0, n * 2, pos * 1000000L / RATE, done ? 4 : 0);
          pos += n;
        }
        int out = c.dequeueOutputBuffer(info, done ? 10000 : 0);
        if (out == -2) {
          track = mux.addTrack(c.getOutputFormat());
          mux.start();
        }
        if (out >= 0) {
          if ((info.flags & 2) == 0 && info.size > 0)
            mux.writeSampleData(track, c.getOutputBuffer(out), info);
          c.releaseOutputBuffer(out, false);
          if ((info.flags & 4) != 0) break;
        }
      }
      mux.stop();
    } finally {
      c.release();
      mux.release();
    }
  }
}
