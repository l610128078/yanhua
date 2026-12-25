package cn.sky.bloom;

class FramingCheck {
  static void near(float a, float b) {
    if (Math.abs(a - b) > .001f) throw new AssertionError(a + " vs " + b);
  }

  public static void main(String[] args) {
    int tests = 0;
    // From raw upper-left sensor coordinates, apply all four possible
    // producer transforms, with a small asymmetric crop.
    for (int prior = 0; prior < 4; prior++) {
      float[] m = new float[16];
      m[10] = m[15] = 1;
      int[] co = {1, 0, -1, 0}, si = {0, 1, 0, -1};
      m[0] = co[prior] * .98f;
      m[4] = -si[prior] * .98f;
      m[1] = -si[prior] * .96f;
      m[5] = -co[prior] * .96f;
      m[12] = .497f - (m[0] + m[4]) / 2;
      m[13] = .507f - (m[1] + m[5]) / 2;
      Framing.normalize(m);
      float[] original = m;
      for (float zoom : new float[] {1, 1.25f, 2, 4}) {
        m = original.clone();
        Framing.zoom(m, zoom);
        for (int rotation = 0; rotation < 360; rotation += 90)
          for (boolean fill : new boolean[] {false, true})
            for (boolean flip : new boolean[] {false, true}) {
              Framing f = new Framing(921, 2048, 1280, 960, rotation, 960, fill, flip);
              if (f.width > 921 || f.height > 2048) throw new AssertionError();
              near(f.width * f.fx, f.height * f.fy);
              if (!fill) near(f.width / (float) f.height, rotation % 180 == 0 ? 4f / 3 : .75f);
              for (int k = 0; k < 16; k += 4) {
                float x = f.corners[k] * (flip ? -1 : 1), y = f.corners[k + 1];
                float u = f.corners[k + 2], v = f.corners[k + 3];
                float sx = (m[0] * u + m[4] * v + m[12] - .497f) / .98f * 1280;
                float sy = (m[1] * u + m[5] * v + m[13] - .507f) / .96f * 960;
                int r = rotation / 90;
                float dx = co[r] * sx - si[r] * sy, dy = si[r] * sx + co[r] * sy;
                float scale = zoom * f.fx * f.width / 1920;
                near(dx * scale, x * f.width / 2);
                near(dy * scale, -y * f.height / 2);
                tests++;
              }
            }
      }
    }
    System.out.println("Camera projection passed: " + tests + " corners");
  }
}
