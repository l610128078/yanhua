package cn.sky.bloom;

import java.util.Random;

final class CinematicBloomCheck {
  private static int checks;

  private static void check(boolean yes, String label) {
    checks++;
    if (!yes) throw new AssertionError(label);
  }

  private static float sample(int flower, int id, float band, float t) {
    return CinematicBloom.weight(true, flower, 2027L, id, band, t, 1f);
  }

  public static void main(String[] args) {
    float[] invalid = {Float.NaN, Float.NEGATIVE_INFINITY, Float.POSITIVE_INFINITY, -1f, 0f};
    for (float bad : invalid) {
      check(CinematicBloom.weight(true, 2, 4L, 2, 0f, .1f, bad) == 0f, "invalid lifetime");
      check(CinematicBloom.weight(false, 2, 4L, 2, bad, bad, bad) == 1f, "legacy identity");
    }
    for (float bad : new float[]{Float.NaN, Float.NEGATIVE_INFINITY, Float.POSITIVE_INFINITY, -1f, 1f, 2f}) {
      check(sample(2, 0, .5f, bad) == 0f, "outside spark lifetime");
    }
    for (int flower : new int[]{-2, 0, Flowers.CUSTOM, Integer.MAX_VALUE})
      check(sample(flower, 7, .3f, .66f) == 1f, "non-ordinary passthrough");

    for (int flower = 1; flower < Flowers.names.length; flower++) {
      for (int id = 0; id < 6; id++) {
        float prev = 0f;
        for (int frame = 0; frame <= 256; frame++) {
          float t = frame / 256f, band = id / 5f;
          float a = sample(flower, id, band, t);
          check(a >= 0f && a <= 1f, "finite and bounded");
          if (frame > 0) check(Math.abs(prev - a) < .08f, "continuous envelope");
          prev = a;
        }
      }
    }
    for (int id = 0; id < 100; id++) {
      float inner = sample(2, id, .1f, .09f), outer = sample(2, id, .95f, .09f);
      check(inner > outer + .25f && outer > 0f, "visible silhouette before outer peak");
      check(sample(2, id, .8f, .65f) > sample(1, id, .8f, .65f), "willow holds mantle longer");
      check(sample(2, id, Float.NaN, .2f) == sample(2, id, .5f, .2f), "unspecified radius");
      check(sample(2, id, -1f, .2f) == sample(2, id, 0f, .2f), "low band clamped");
      check(sample(2, id, Float.POSITIVE_INFINITY, .2f) == sample(2, id, 1f, .2f), "high band clamped");
    }

    int pulseCount = 0;
    for (int id = 0; id < 256; id++) {
      float peak = 0f;
      for (int n = 830; n <= 895; n++) peak = Math.max(peak, sample(2, id, .8f, n / 1000f));
      if (peak > .24f) pulseCount++;
      check(sample(2, id, .8f, .999f) < .001f, "embers extinguish");
    }
    check(pulseCount > 20 && pulseCount < 112, "sparse ember accents");

    // Same scheduled event and baseline geometry at different sampling frequencies, in
    // reverse seek order as well: the timeline owns the event; this sampler owns no clock.
    Random baseline = new Random(32027), cinematic = new Random(32027);
    for (int n = 0; n < 120; n++) {
      int type = n == 0 ? 2 : Flowers.choose(0, baseline, 1f);
      int sameType = n == 0 ? 2 : Flowers.choose(0, cinematic, 1f);
      check(type == sameType, "unchanged event selection");
      float age = baseline.nextFloat() * 3f;
      check(age == cinematic.nextFloat() * 3f, "unchanged event clock");
      int count = Flowers.number(type, 120);
      float[] oldShape = new float[3], newShape = new float[3];
      for (int i = 0; i < count; i++) {
        for (int j = 0; j < 3; j++) {
          oldShape[j] = baseline.nextFloat();
          newShape[j] = cinematic.nextFloat();
        }
        float seed = baseline.nextFloat(), other = cinematic.nextFloat();
        Flowers.shape(type, i, count, oldShape, seed, .47f);
        float alpha = CinematicBloom.weight(true, type, n, i, newShape[0], age, 3.5f);
        Flowers.shape(type, i, count, newShape, other, .47f);
        check(alpha > 0 && alpha <= 1f, "ordinary branch retained");
        for (int j = 0; j < 3; j++) check(oldShape[j] == newShape[j], "shape and RNG preserved");
      }
    }
    float[] forward = new float[121];
    for (int f = 0; f <= 120; f++)
      forward[f] = CinematicBloom.weight(true, 2, 171L, 19, .6f, f / 30f, 4f);
    for (int f = 240; f >= 0; f--) {
      float value = CinematicBloom.weight(true, 2, 171L, 19, .6f, f / 60f, 4f);
      if ((f & 1) == 0) check(value == forward[f / 2], "30/60 Hz seek equivalence");
    }
    System.out.println("PASS CinematicBloomCheck: " + checks + " checks; " + pulseCount
        + "/256 late accents; 120 deterministic event/shape fixtures; 121 common 30/60 Hz samples");
  }
}
