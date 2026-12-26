package cn.sky.bloom;

class Sound extends Mix {
  @Override
  void play(float t, int id, float gain, float pan, float rate) {}
}

class Check {
  static float[] rotation(double angle) {
    return Show.upright(angle, Math.atan2(298.5, 300));
  }

  static void check(boolean ok) {
    if (!ok) throw new AssertionError();
  }

  public static void main(String[] args) {
    for (int l = 0; l < 4; l++)
      for (int range = 0; range < 3; range++)
        for (int mode = 0; mode < 3; mode++) {
          int[] o = {1, mode, range, 0, 1, 1, 2, 0, 0, 0, 0, l};
          float[] r = Show.upright(.35, Show.elevation(o));
          Show s = new Show(o, r, new Sound());
          s.random.setSeed(123);
          s.frame(0, r, 2.73f, 2.0475f);
          for (Show.Shell h : s.shells) check(h.radius * 2 == Show.DIAMETER[l]);
          Show.Shell h = s.shells.get(0);
          check(Math.abs(Math.hypot(h.x, h.y) - Show.RANGE[range]) < .01);
          check(h.z + 1.5 == Show.HEIGHT[l]);
          s.frame(h.time, r, 2.73f, 2.0475f);
          check(Math.abs(s.points.get(0)) < .001 && Math.abs(s.points.get(1)) < .001);
          if (mode == 0 && l == 2) {
            float ratio =
                2.73f * h.radius / (float) Math.sqrt(h.distance * h.distance - h.radius * h.radius);
            System.out.printf(
                "Range %.0f m, diameter %.0f m, pitch %.1f deg, width %.1f%%, delay %.2fs%n",
                s.dist,
                2 * h.radius,
                Math.toDegrees(Show.elevation(o)),
                100 * ratio,
                h.distance / 343);
          }
        }
    for (int i = 0; i < 6; i++) {
      Show s = new Show(new int[] {i, 2, 1, 0, 2, 2, 2, 0, 0, 0, 0, 2}, rotation(0), new Sound());
      s.random.setSeed(123);
      int max = 0;
      for (int k = 0; k < 450; k++) {
        int n = s.frame(k / 30f, rotation(0), 3, 1.5f);
        max = Math.max(n, max);
        if (k == 120) {
          s.frame(s.shells.get(0).time, rotation(.1), 3, 1.5f);
          check(s.points.get(0) < -.15);
          check(s.frame(4, Show.upright(Math.PI, 0), 3, 1.5f) == 0);
        }
      }
      System.out.println(i + " max=" + max);
      check(max < 70000);
    }
  }
}
