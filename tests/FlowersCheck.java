package cn.sky.bloom;

import java.util.*;

class FlowersCheck {
  public static void main(String[] args) {
    Set<Integer> seen = new HashSet<>();
    Random random = new Random(412);
    float[] pose = Check.rotation(0);
    for (int g = 0; g < Flowers.ids.length; g++) {
      Set<Integer> selected = new HashSet<>();
      for (int j = 0; j < 200; j++)
        selected.add(Flowers.choose(Flowers.names.length + g, random, 1));
      if (selected.size() != 8) throw new AssertionError();
      for (int id : Flowers.ids[g]) {
        if (!seen.add(id) || !selected.contains(id) || Flowers.label(id).isEmpty())
          throw new AssertionError(id);
        Show s =
            new Show(
                new int[] {id, 0, 1, 0, 1, 1, 2, 0, 0, 0, 0, 2, 2, 0, 0, 0}, pose, new Sound());
        s.random.setSeed(12345 + id);
        s.frame(0, pose, 2.37f, 2.37f);
        Show.Shell h = s.shells.get(0);
        if (h.type != id || Flowers.split(id) != (h.child != null)) throw new AssertionError(id);
        for (int j = 1; j <= 32; j++) {
          int n = s.frame(h.time + j * .1f, pose, 2.37f, 2.37f);
          if (n >= 70000 || j == 14 && n < 100) throw new AssertionError(id);
          for (int k = 0; k < n * 8; k++)
            if (!Float.isFinite(s.points.get(k))) throw new AssertionError(id);
        }
      }
    }
    if (seen.size() != Flowers.names.length - 1) throw new AssertionError();
    for (long pick :
        new long[] {
          1L,
          1L << 47,
          Flowers.bit(3) | Flowers.bit(24) | Flowers.bit(25) | Flowers.bit(48),
          (1L << 48) - 1
        }) {
      int[] options = {0, 2, 1, 0, 2, 1, 0, 0, 0, 0, 0, 2, 2, 4, 0, 4, 0, 0};
      Flowers.save(options, pick);
      if (Flowers.mask(options) != pick) throw new AssertionError();
      Show show = new Show(options, pose, new Sound());
      show.random.setSeed(316);
      long remaining = pick;
      int prev = 0;
      for (int wave = 0; wave < 4; wave++) {
        show.shells.clear();
        show.frame(wave * 7, pose, 2.37f, 2.37f);
        for (Show.Shell h : show.shells) {
          long bit = Flowers.bit(h.type);
          if ((remaining & bit) == 0 || (Long.bitCount(pick) > 1 && h.type == prev))
            throw new AssertionError(h.type);
          remaining &= ~bit;
          if (remaining == 0) remaining = pick;
          prev = h.type;
        }
      }
    }
    System.out.println("Custom mix: single, boundary, across groups and all 48 passed");
    System.out.println("Passed: " + seen.size() + " flowers, 6 themed mixes");
  }
}
