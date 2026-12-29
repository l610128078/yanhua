package cn.sky.bloom;

import android.app.Instrumentation;
import android.media.MediaCodec;
import android.media.MediaExtractor;
import android.media.MediaFormat;
import android.media.MediaMuxer;
import java.io.*;
import java.nio.ByteBuffer;

// Uses the real final Movie writer and platform MP4 writer/extractor. The tiny
// test-only AVC/AAC clip contains 5 generated grayscale cards and a short tone.
final class MovieTailInstrumented {
  private static void check(boolean ok, String message) {
    if (!ok) throw new AssertionError(message);
  }

  private static MediaExtractor open(File f, int track) throws IOException {
    MediaExtractor e = new MediaExtractor();
    try { e.setDataSource(f.getPath()); e.selectTrack(track); return e; }
    catch (IOException | RuntimeException error) { e.release(); throw error; }
  }

  // Native negative control: omit terminal EOS, as the old MP4 remux did.
  private static void makeInput(File fixture, int srcTrack, File out, long[] pts)
      throws Exception {
    MediaExtractor e = open(fixture, srcTrack);
    try {
      MediaMuxer m = new MediaMuxer(out.getPath(), MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4);
      try {
        int t = m.addTrack(e.getTrackFormat(srcTrack));
        m.start();
        ByteBuffer b = ByteBuffer.allocateDirect(16384);
        MediaCodec.BufferInfo info = new MediaCodec.BufferInfo();
        int count = 0;
        while (e.getSampleTime() >= 0) {
          b.clear(); int size = e.readSampleData(b, 0);
          check(size > 0, "empty fixture sample");
          long time = pts == null ? e.getSampleTime() : pts[count];
          info.set(0, size, time, e.getSampleFlags() & MediaExtractor.SAMPLE_FLAG_SYNC);
          m.writeSampleData(t, b, info);
          count++; e.advance();
        }
        check(pts == null ? count > 20 : count == pts.length, "bad fixture sample count " + count);
        m.stop();
      } finally { m.release(); }
    } finally { e.release(); }
  }

  private static long duration(File file, int track) throws Exception {
    MediaExtractor e = open(file, track);
    try { return e.getTrackFormat(track).getLong(MediaFormat.KEY_DURATION); }
    finally { e.release(); }
  }

  private static int sameSamples(File source, File out, int destTrack) throws Exception {
    MediaExtractor a = open(source, 0);
    try {
      MediaExtractor b = open(out, destTrack);
      try {
        ByteBuffer x = ByteBuffer.allocateDirect(16384), y = ByteBuffer.allocateDirect(16384);
        int count = 0;
        while (a.getSampleTime() >= 0 && b.getSampleTime() >= 0) {
          long ap = a.getSampleTime(), bp = b.getSampleTime();
          // At most one destination track tick: 90kHz video / 44.1kHz audio.
          check(Math.abs(ap - bp) <= (destTrack == 0 ? 12 : 23), "changed PTS " + ap + "/" + bp);
          check(a.getSampleFlags() == b.getSampleFlags(), "changed flags");
          x.clear(); y.clear();
          int nx = a.readSampleData(x, 0), ny = b.readSampleData(y, 0);
          check(nx > 0 && nx == ny, "changed packet size");
          x.position(0); x.limit(nx); y.position(0); y.limit(ny);
          check(x.equals(y), "changed compressed bytes");
          a.advance(); b.advance(); count++;
        }
        check(a.getSampleTime() < 0 && b.getSampleTime() < 0, "inserted or lost samples");
        return count;
      } finally { b.release(); }
    } finally { a.release(); }
  }

  static void run(Instrumentation i) throws Exception {
    File dir = i.getTargetContext().getCacheDir();
    File fixture = File.createTempFile("vfr-fixture", ".mp4", dir);
    File audio = File.createTempFile("vfr-audio", ".mp4", dir);
    File video = File.createTempFile("vfr-video", ".mp4", dir);
    File dest = File.createTempFile("vfr-result", ".mp4", dir);
    try {
      try (InputStream in = i.getContext().getAssets().open("movie-tail-fixture.mp4");
           OutputStream out = new FileOutputStream(fixture)) {
        byte[] buf = new byte[4096]; int n;
        while ((n = in.read(buf)) != -1) out.write(buf, 0, n);
      }
      makeInput(fixture, 1, audio, null);
      long expectedEnd = 1033333L, lastPts = 1000000L;
      check(Movie.targetEndUs(lastPts) == expectedEnd, "changed nominal audio target");
      for (long gap : new long[]{33333L, 300000L, 600000L}) {
        makeInput(fixture, 0, video, new long[]{0, 100000, 300000, lastPts-gap, lastPts});
        long implicit = duration(video, 0), a = duration(audio, 0);
        check(Math.abs(implicit - (lastPts + gap)) <= 1000L, "implicit VFR tail " + implicit);
        if (gap > 33333L) check(implicit - a > 250000L, "old control should fail A/V gate");
        MediaExtractor v = open(video, 0);
        try {
          MediaExtractor s = open(audio, 0);
          try {
            MediaMuxer m = new MediaMuxer(dest.getPath(), MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4);
            try { Movie.writeTracks(m, v, s, Movie.targetEndUs(lastPts)); }
            finally { m.release(); }
          } finally { s.release(); }
        } finally { v.release(); }
        long fixed = duration(dest, 0), fixedAudio = duration(dest, 1);
        check(Math.abs(fixed - expectedEnd) <= 1000L, "wrong explicit VFR endpoint " + fixed);
        check(Math.abs(fixedAudio-a) <= 1000L && Math.abs(fixed-fixedAudio) <= 30000L,
            "changed AAC or bad endpoint " + fixed + "/" + fixedAudio);
        check(sameSamples(video, dest, 0) == 5 && sameSamples(audio, dest, 1) > 20,
            "missing fixture packets");
        android.util.Log.i("SkyBloom", "VFR tail us: gap=" + gap + " old=" + implicit
            + " new=" + fixed + " audio=" + fixedAudio + " AVC/AAC payloads+PTS preserved");
      }
    } finally { fixture.delete(); audio.delete(); video.delete(); dest.delete(); }
  }
}
