package cn.sky.bloom;

import java.io.*;

class DomeCheck {
  static void verify(boolean ok, String message) {
    if (!ok) throw new AssertionError(message);
  }

  static Show show(int width, int coverage, int pitch) {
    int[] settings = {2, 1, 1, 1, 1, 1, 2, 2, 0, 0, 0, 2, width, coverage, pitch};
    Show result = new Show(settings, Check.rotation(0), new Sound());
    result.random.setSeed(29);
    result.frame(0, Check.rotation(0), 2.6f, 1.95f);
    return result;
  }

  public static void main(String[] args) throws Exception {
    Show s = show(2, 4, 0);
    boolean[] seen = new boolean[8];
    int overhead = 0;
    for (Show.Shell h : s.shells) {
      if (Math.hypot(h.x, h.y) < 1) {
        overhead++;
        continue;
      }
      int sector = (int) Math.round(Math.atan2(h.x, h.y) * 4 / Math.PI);
      seen[(sector + 8) % 8] = true;
    }
    for (boolean v : seen) verify(v, "missing sector");
    verify(overhead == 1, "missing zenith");
    Show.Shell top = s.shells.get(s.shells.size() - 1);
    float[] sky = Show.upright(0, Math.PI / 2);
    s.m = sky;
    s.points.clear();
    top.draw(top.time);
    verify(
        Math.abs(s.points.get(0)) < .001 && Math.abs(s.points.get(1)) < .001, "overhead position");
    int peak = 0;
    for (int i = 0; i < 210; i++) {
      float t = 3 + i / 20f;
      int n = s.frame(t, Show.upright(2 * t, 1 + .54 * Math.sin(t * 2)), 2.7f, 2f);
      peak = Math.max(peak, n);
      verify(n < 70000, "point budget");
      for (int k = 0; k < n * 8; k += 1792) verify(Float.isFinite(s.points.get(k)), "projection");
    }
    for (int pitch = 1; pitch <= 3; pitch++) {
      Show w = show(2, 0, pitch);
      verify(
          Math.abs(Math.toDegrees(Math.atan2(w.height, w.dist)) - (45 + 15 * pitch)) < .01,
          "elevation");
    }
    float prev = 0;
    for (int i = 0; i < 5; i++) {
      Show w = show(i, 0, 0);
      w.points.clear();
      w.dot(0, 300, 298.5f, 2, 0xffffff, 1, 0);
      verify(w.points.get(2) > prev, "width order");
      prev = w.points.get(2);
    }
    Mix mix = new Mix();
    for (int i = 0; i < 13; i++)
      mix.read(i, new FileInputStream("app/src/main/assets/" + i + ".pcm"));
    mix.play(.1f, 1, .84f, .84f, 1.05f);
    short[] buf = new short[2048];
    double left = 0, right = 0, late = 0;
    for (int pos = 0; pos < 3 * Mix.RATE; pos += 1024) {
      mix.render(pos, 1024, buf);
      for (int j = 0; j < 1024; j++) {
        if (pos + j < 4410) verify(buf[2 * j] == 0 && buf[2 * j + 1] == 0, "early sound");
        left += Math.abs((int) buf[2 * j]);
        right += Math.abs((int) buf[2 * j + 1]);
        if (pos + j > Mix.RATE * 2) late += Math.abs((int) buf[2 * j]);
      }
    }
    verify(right > left && late > 0, "stereo decay");
    System.out.println(
        "Pass: 8 sectors + zenith, pitch, width, stereo delay and decay. Peak=" + peak);
  }
}
