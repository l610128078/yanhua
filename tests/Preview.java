package cn.sky.bloom;

import java.io.*;
import java.nio.*;

class Preview extends Sound {
  Mix audio = new Mix();

  @Override
  public void play(float t, int id, float gain, float pan, float speed) {
    audio.play(t, id, gain, pan, speed);
  }

  static float smooth(float x) {
    x = Math.max(0, Math.min(1, x));
    return x * x * (3 - 2 * x);
  }

  public static void main(String[] args) throws Exception {
    Preview demo = new Preview();
    for (int i = 0; i < 13; i++)
      demo.audio.read(i, new FileInputStream("app/src/main/assets/" + i + ".pcm"));
    Show s =
        new Show(new int[] {2, 1, 1, 1, 1, 1, 2, 2, 0, 0, 0, 2, 2, 4, 0}, Check.rotation(0), demo);
    s.random.setSeed(275);
    DataOutputStream o = new DataOutputStream(new BufferedOutputStream(System.out));
    for (int i = 0; i < 420; i++) {
      float t = i / 30f;
      double yaw = .014 * Math.sin(2 * t) + Math.PI * smooth((t - 5.4f) / 2.6f);
      double pitch =
          Math.toRadians(
              45
                  + 45 * smooth((t - 4.65f) / 1.26f)
                  - 44 * smooth((t - 6.6f) / 1.75f)
                  + 45 * smooth((t - 10.6f) / 2.35f));
      if (i == 170) s.opt[0] = 1;
      if (i == 310) s.opt[0] = 4;
      int n = s.frame(t, Show.upright(yaw, pitch), 2.28f, 1.71f);
      o.writeInt(n);
      byte[] a = new byte[n * 32];
      ByteBuffer.wrap(a).order(ByteOrder.nativeOrder()).asFloatBuffer().put(s.points);
      o.write(a);
    }
    o.flush();
    try (FileOutputStream f = new FileOutputStream("out/demo.pcm")) {
      short[] block = new short[2048];
      ByteBuffer b = ByteBuffer.allocate(4096).order(ByteOrder.LITTLE_ENDIAN);
      for (int pos = 0; pos < 14 * Mix.RATE; pos += 1024) {
        int n = Math.min(1024, 14 * Mix.RATE - pos);
        demo.audio.render(pos, n, block);
        b.asShortBuffer().put(block);
        f.write(b.array(), 0, n * 4);
      }
    }
  }
}
