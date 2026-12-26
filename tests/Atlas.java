package cn.sky.bloom;

import java.io.*;
import java.nio.*;

class Atlas {
  public static void main(String[] args) throws Exception {
    DataOutputStream o = new DataOutputStream(new BufferedOutputStream(System.out));
    float[] pose = Check.rotation(0);
    for (int[] group : Flowers.ids)
      for (int id : group) {
        Show s =
            new Show(
                new int[] {id, 0, 1, 0, 1, 1, 0, 0, 0, 0, 0, 2, 2, 0, 0, 0}, pose, new Sound());
        s.random.setSeed(12345 + id);
        s.frame(0, pose, 2.37f, 2.37f);
        float t =
            id == 19 || id == 24
                ? .88f
                : id == 32
                    ? .64f
                    : Flowers.split(id)
                        ? 1.42f
                        : id == 14 ? 1.05f : id == 13 ? 1.28f : id == 2 || id == 12 ? 1.9f : 1.15f;
        int n = s.frame(s.shells.get(0).time + t, pose, 2.37f, 2.37f);
        o.writeInt(n);
        byte[] data = new byte[n * 32];
        ByteBuffer.wrap(data).order(ByteOrder.nativeOrder()).asFloatBuffer().put(s.points);
        o.write(data);
      }
    o.flush();
  }
}
