package cn.sky.bloom;

import android.content.*;
import android.media.*;
import android.net.Uri;
import android.provider.MediaStore;
import android.view.Surface;
import java.io.*;
import java.nio.*;

class Movie {
  File file;
  MediaMuxer mux;
  MediaCodec encoder;
  Surface surface;
  MediaCodec.BufferInfo info = new MediaCodec.BufferInfo();
  int track = -1;
  long base = -1, last = -1;
  Sound audio;
  MicCapture mic;
  final Context context;
  final boolean micRequested;
  boolean micStarted;
  long audioWaitUntil;

  Movie(Context ctx, int w, int h, int[] options) throws Exception {
    context=ctx.getApplicationContext(); micRequested=options[Presets.MIC]==1;
    file = File.createTempFile("sky", ".mp4", ctx.getCacheDir());
    try {
      audio = new Sound(ctx,options);
      MediaFormat f = MediaFormat.createVideoFormat("video/avc", w, h);
      f.setInteger(
          MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface);
      f.setInteger(MediaFormat.KEY_BIT_RATE, 8500000);
      f.setInteger(MediaFormat.KEY_FRAME_RATE, 30);
      f.setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1);
      encoder = MediaCodec.createEncoderByType("video/avc");
      encoder.configure(f, null, null, 1);
      surface = encoder.createInputSurface();
      encoder.start();
      mux = new MediaMuxer(file.getPath(), 0);
      audio.prepare();
      audioWaitUntil=android.os.SystemClock.elapsedRealtimeNanos()+250000000L;
    } catch (Exception e) {
      release();
      file.delete();
      throw e;
    }
  }

  boolean startMic(){
    if(!micRequested)return false;
    if(context.checkSelfPermission(android.Manifest.permission.RECORD_AUDIO)!=0)return false;
    try{mic=new MicCapture(context);micStarted=mic.start();return micStarted;}
    catch(IOException e){android.util.Log.w("Sky","Unable to prepare ambient recording",e);return false;}
  }
  boolean ambientCaptured(){return mic!=null&&mic.available();}
  void cleanup(){file.delete();if(mic!=null)mic.file.delete();}

  void drain(boolean end) throws Exception {
    if (end) encoder.signalEndOfInputStream();
    long limit = System.nanoTime() + 3500000000L;
    while (true) {
      int id = encoder.dequeueOutputBuffer(info, end ? 10000 : 0);
      if (id == -1) {
        if (!end) return;
        if (System.nanoTime() > limit) throw new IOException("编码超时");
      } else if (id == -2) {
        track = mux.addTrack(encoder.getOutputFormat());
        mux.start();
      } else if (id >= 0) {
        if (info.size > 0 && (info.flags & 2) == 0) {
          if (base < 0) base = info.presentationTimeUs;
          info.presentationTimeUs = last = Math.max(last + 1, info.presentationTimeUs - base);
          mux.writeSampleData(track, encoder.getOutputBuffer(id), info);
        }
        encoder.releaseOutputBuffer(id, false);
        if ((info.flags & 4) != 0) return;
      }
    }
  }

  void finish() throws Exception {
    try {
      if(mic!=null)mic.stop();
      drain(true);
      if (last < 0) throw new IOException();
      mux.stop();
    } finally {
      release();
    }
  }

  void release() {
    if(mic!=null)mic.stop();
    if (audio != null) audio.close();
    if (surface != null) surface.release();
    if (encoder != null) encoder.release();
    if (mux != null)
      try {
        mux.release();
      } catch (Exception ignored) {
      }
  }

  void save(Context ctx) throws Exception {
    File a = File.createTempFile("snd", ".mp4", ctx.getCacheDir());
    ContentResolver cr = ctx.getContentResolver();
    Uri uri = null;
    MediaExtractor video = new MediaExtractor(), sound = new MediaExtractor();
    try {
      long endUs = targetEndUs(last);
      audio.encode(a, endUs, ambientCaptured()?mic.file:null);
      video.setDataSource(file.getPath());
      sound.setDataSource(a.getPath());
      video.selectTrack(0);
      sound.selectTrack(0);
      ContentValues cv = new ContentValues();
      cv.put("_display_name", "Sky_" + System.currentTimeMillis() + ".mp4");
      cv.put("mime_type", "video/mp4");
      cv.put("relative_path", "Movies/SkyBloom");
      cv.put("is_pending", 1);
      uri = cr.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, cv);
      if (uri == null) throw new IOException();
      try (android.os.ParcelFileDescriptor fd = cr.openFileDescriptor(uri, "rw")) {
        MediaMuxer dst = new MediaMuxer(fd.getFileDescriptor(), 0);
        try {
          writeTracks(dst, video, sound, endUs);
        } finally {
          dst.release();
        }
      }
      cv.clear();
      cv.put("is_pending", 0);
      if (cr.update(uri, cv, null, null) < 1) throw new IOException();
    } catch (Exception e) {
      if (uri != null) cr.delete(uri, null, null);
      throw e;
    } finally {
      video.release();
      sound.release();
      a.delete();
    }
  }

  // One nominal final frame is already the PCM generation contract. All preceding
  // video timestamps remain the actual camera/encoder timestamps (variable rate).
  static long targetEndUs(long lastVideoPtsUs) {
    return lastVideoPtsUs + 1000000L / 30;
  }

  // Both inputs are ordinary single-track intermediates with track 0 selected.
  static void writeTracks(MediaMuxer dst, MediaExtractor video, MediaExtractor sound,
                          long endUs) throws IOException {
    MediaCodec.BufferInfo info = new MediaCodec.BufferInfo();
    int v = dst.addTrack(video.getTrackFormat(0)), s = dst.addTrack(sound.getTrackFormat(0));
    dst.start();
    ByteBuffer b = ByteBuffer.allocateDirect(4194304);
    while (video.getSampleTime() >= 0 || sound.getSampleTime() >= 0) {
      MediaExtractor e =
          (sound.getSampleTime() < 0
                  || video.getSampleTime() >= 0
                      && video.getSampleTime() <= sound.getSampleTime())
              ? video
              : sound;
      b.clear();
      int n = e.readSampleData(b, 0);
      info.set(0, n, e.getSampleTime(), e.getSampleFlags() & 1);
      dst.writeSampleData(e == video ? v : s, b, info);
      e.advance();
    }
    // MP4 otherwise gives the final video sample the preceding VFR gap (possibly
    // hundreds of ms). A zero-byte EOS sets its end without adding a video frame.
    b.clear();
    info.set(0, 0, endUs, MediaCodec.BUFFER_FLAG_END_OF_STREAM);
    dst.writeSampleData(v, b, info);
    dst.stop();
  }
}
