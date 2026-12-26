package cn.sky.bloom;

class FieldCheck extends Sound {
  int reports;

  @Override
  void play(float time, int id, float gain, float pan, float rate) {
    if (id >= 1 && id <= 5) reports++;
  }

  static void require(boolean ok) {
    if (!ok) throw new AssertionError("field geometry, projection or audio");
  }

  public static void main(String[] args) {
    float[] view = Show.upright(.43, .35);
    int peak = 0;
    for (int index = 1; index <= 5; index++) {
      int[] settings = {0, 2, 2, 0, 2, 2, 2, 1, 0, 0, 0, 3, 4, 4, 0, index};
      FieldCheck audio = new FieldCheck();
      Show show = new Show(settings, view, audio);
      show.random.setSeed(53);
      show.frame(0, view, 2.3f, 1.72f);
      boolean[][] sectors = new boolean[12][3];
      int overhead = 0;
      Show.Shell far = null;
      for (Show.Shell h : show.shells) {
        double r = Math.hypot(h.x, h.y);
        require(r <= show.field + .01);
        require(Math.abs(Math.hypot(r, h.z) - h.distance) < .01);
        if (r < 1) {
          overhead++;
          continue;
        }
        if (far == null || h.distance > far.distance) far = h;
        int zone =
            (12 + (int) Math.round((Math.atan2(h.x, h.y) - show.heading) * 6 / Math.PI)) % 12;
        sectors[zone][r < show.field * .35 ? 0 : r < show.field * .78 ? 1 : 2] = true;
      }
      require(overhead == 1);
      for (boolean[] bands : sectors) for (boolean found : bands) require(found);
      float arrival = far.time + far.distance / 343;
      far.draw(arrival - .01f);
      require(audio.reports == 0);
      far.draw(arrival + .01f);
      require(audio.reports == 1);
      for (int i = 0; i < 90; i++) {
        float t = i * .16f;
        int n = show.frame(t, Show.upright(t * 1.1, .76 + .74 * Math.sin(t)), 1.9f, 1.42f);
        require(n < 70000);
        peak = Math.max(n, peak);
      }
    }
    System.out.println("Field: 5 radii, 12 sectors, 3 depth bands, delayed reports. Peak=" + peak);
  }
}
