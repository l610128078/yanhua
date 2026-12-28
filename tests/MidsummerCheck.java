package cn.sky.bloom;

import java.util.Arrays;

class MidsummerCheck {
  static void check(boolean b) {
    if (!b) throw new AssertionError();
  }

  public static void main(String[] args) {
    int peak = 0;
    for (int quality = 0; quality < 3; quality++) {
      int[] o = Arrays.copyOf(DensityCheck.opts(2, 2, 3), 24);
      Presets.apply(o, 5);
      o[23] = quality;
      float[] m = Show.upright(0, Show.elevation(o));
      Show s = new Show(o, m, null);
      s.random.setSeed(880);
      boolean crossed = false, rain = false, finale = false;
      java.util.HashSet<Integer> palette=new java.util.HashSet<>();
      for (int i = 0; i < 340; i++) {
        float t = i * .1f;
        int n = s.frame(t, m, 1.54f, 2.31f);
        check(n < 70000 && s.smokeCount < 4096);
        peak = Math.max(n, peak);
        for (int j = 0; j < n * 8; j += 127) check(Float.isFinite(s.points.get(j)));
        for (Show.Shell h : s.shells) {
          if (t < h.time) continue;
          check(Math.hypot(h.x, h.y) <= s.field + .1f);
          rain |= h.curtain;
          crossed |= h.cross != 0;
          finale |= h.type == 12;
          check(Arrays.stream(Show.colors).anyMatch(c->c==h.col));
          palette.add(h.col);
        }
      }
      check(crossed && rain && finale && s.wave >= 9 && palette.size()>=4);
      o[18] = 0;
      s = new Show(o, m, null);
      s.frame(0, m, 1.54f, 2.31f);
      s.frame(4, m, 1.54f, 2.31f);
      check(s.smokeCount == 0);
    }
    System.out.println(
        "Midsummer: all quality levels, curtains, fans, finale, smoke off; peak=" + peak);
  }
}
