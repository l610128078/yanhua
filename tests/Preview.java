package cn.sky.bloom;

import java.io.*;
import java.nio.*;

class Preview extends Sound {
  public void play(float t, int id, float v) {
    System.err.println(t + " " + id + " " + v);
  }

  static float smooth(float x) {
    x = Math.max(0, Math.min(1, x));
    return x * x * (3 - 2 * x);
  }

  public static void main(String[] args) throws Exception {
    Show s =
        new Show(new int[] {1, 0, 1, 0, 1, 1, 2, 0, 0, 0, 0, 2}, Check.rotation(0), new Preview());
    s.random.setSeed(275);
    DataOutputStream o = new DataOutputStream(new BufferedOutputStream(System.out));
    for (int i = 0; i < 300; i++) {
      float t = i / 30f;
      float zoom = 1.25f - .25f * smooth(t - 4.4f) + .85f * smooth(t - 7.8f);
      float pan = .24f * smooth(t - 8.35f);
      int n =
          s.frame(
              t,
              Check.rotation(pan + .016 * Math.sin(t * 1.5) + .012 * Math.sin(t * .68)),
              2.73f * zoom,
              2.0475f * zoom);
      o.writeInt(n);
      byte[] a = new byte[n * 24];
      ByteBuffer.wrap(a).order(ByteOrder.nativeOrder()).asFloatBuffer().put(s.points);
      o.write(a);
    }
    o.flush();
  }
}
