package cn.sky.bloom;

import android.content.*;
import android.media.*;
import java.io.*;
import java.nio.*;
import java.util.*;

class Sound extends Mix {
  volatile boolean stopped;
  Thread worker;
  long epoch;

  Sound(Context c) throws IOException {
    for (int i = 0; i < 13; i++) read(i, c.getAssets().open(i + ".pcm"));
  }

  @Override
  void play(float t, int id, float gain, float pan, float speed) {
    if (gain <= 0) return;
    super.play(t, id, gain, pan, speed);
    if (worker == null) {
      epoch = android.os.SystemClock.elapsedRealtimeNanos() - (long) (t * 1e9);
      worker = new Thread(this::stream, "FireworkAudio");
      worker.start();
    }
  }

  void stream() {
    AudioTrack player = null;
    try {
      android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_AUDIO);
      int channels = AudioFormat.CHANNEL_OUT_STEREO, format = AudioFormat.ENCODING_PCM_16BIT;
      int bytes = Math.max(4096, AudioTrack.getMinBufferSize(RATE, channels, format));
      player =
          new AudioTrack(
              AudioManager.STREAM_MUSIC, RATE, channels, format, bytes, AudioTrack.MODE_STREAM);
      short[] data = new short[1024];
      int pos = 0;
      synchronized (this) {
        if (!events.isEmpty()) pos = events.get(0).start;
      }
      player.play();
      while (!stopped) {
        int now =
            (int) ((android.os.SystemClock.elapsedRealtimeNanos() - epoch) * RATE / 1000000000L);
        if (pos < now - RATE / 5) pos = now - 1500;
        // Do not mix past an event that has yet to reach the render thread.
        if (pos + 512 > now) {
          android.os.SystemClock.sleep(3);
          continue;
        }
        render(pos, 512, data);
        int off = 0;
        while (off < data.length && !stopped) {
          int wrote = player.write(data, off, data.length - off);
          if (wrote <= 0) return;
          off += wrote;
        }
        pos += 512;
      }
    } catch (RuntimeException e) {
      android.util.Log.w("Sky", "AudioTrack", e);
    } finally {
      if (player != null) player.release();
    }
  }

  void close() {
    stopped = true;
    if (worker != null)
      try {
        worker.join(250);
      } catch (InterruptedException e) {
        Thread.currentThread().interrupt();
      }
  }

  void encode(File target, long us, File ambient) throws Exception {
    MediaFormat f = MediaFormat.createAudioFormat("audio/mp4a-latm", RATE, 2);
    f.setInteger(MediaFormat.KEY_AAC_PROFILE, 2);
    f.setInteger(MediaFormat.KEY_BIT_RATE, 192000);
    MediaCodec c = MediaCodec.createEncoderByType("audio/mp4a-latm");
    MediaMuxer mux = new MediaMuxer(target.getPath(), 0);
    try (InputStream mic=ambient==null?null:new BufferedInputStream(new FileInputStream(ambient))) {
      c.configure(f, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE);
      c.start();
      MediaCodec.BufferInfo info = new MediaCodec.BufferInfo();
      int pos = 0, track = -1, end = (int) (us * RATE / 1000000L);
      first = 0;
      short[] block = new short[2048];
      boolean done = false;
      while (true) {
        int in = done ? -1 : c.dequeueInputBuffer(5000);
        if (in >= 0) {
          ByteBuffer b = c.getInputBuffer(in);
          b.clear();
          b.order(ByteOrder.nativeOrder());
          int n = Math.min(Math.min(1024, b.remaining() / 4), end - pos);
          render(pos, n, block);
          MicMix.add(mic,block,n);
          b.asShortBuffer().put(block, 0, n * 2);
          done = n == 0;
          c.queueInputBuffer(in, 0, n * 4, pos * 1000000L / RATE, done ? 4 : 0);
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
