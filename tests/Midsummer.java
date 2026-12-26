package cn.sky.bloom;

import java.io.*;
import java.nio.*;

class Midsummer extends Sound {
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
    Midsummer demo = new Midsummer();
    for (int i : Mix.SOURCE_IDS)
      demo.audio.read(i, new FileInputStream("app/src/main/assets/" + i + ".pcm"));
    int[] settings = DensityCheck.opts(2, 2, 3);
    settings[6] = 2;
    settings[7] = 2;
    Presets.apply(settings, 5);
    Show s = new Show(settings, Show.upright(0, .38), demo);
    s.random.setSeed(275);
    DataOutputStream o = new DataOutputStream(new BufferedOutputStream(System.out));
    for (int i = 0; i < 816; i++) {
      float t = i / 24f;
      double pitch = Math.toRadians(19 + 3 * Math.sin(.45 * t));
      int n = s.frame(t, Show.upright(.005 * Math.sin(t * 1.7), pitch), 1.54f, 2.31f);
      o.writeInt(s.smokeCount);
      byte[] smoke = new byte[s.smokeCount * 32];
      ByteBuffer.wrap(smoke).order(ByteOrder.nativeOrder()).asFloatBuffer().put(s.smokePoints);
      o.write(smoke);
      o.writeInt(n);
      byte[] a = new byte[n * 32];
      ByteBuffer.wrap(a).order(ByteOrder.nativeOrder()).asFloatBuffer().put(s.points);
      o.write(a);
    }
    o.flush();
    try (FileOutputStream f = new FileOutputStream("out/demo.pcm")) {
      short[] block = new short[2048];
      ByteBuffer b = ByteBuffer.allocate(4096).order(ByteOrder.LITTLE_ENDIAN);
      for (int pos = 0; pos < 34 * Mix.RATE; pos += 1024) {
        int n = Math.min(1024, 34 * Mix.RATE - pos);
        demo.audio.render(pos, n, block);
        b.asShortBuffer().put(block);
        f.write(b.array(), 0, n * 4);
      }
    }
  }
}
