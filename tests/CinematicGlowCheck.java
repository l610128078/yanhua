package cn.sky.bloom;

import java.util.Random;

public final class CinematicGlowCheck {
  private static void check(boolean ok, String message) {
    if (!ok) throw new AssertionError(message);
  }

  private static float mapped(float peak, float strength) {
    return peak * CinematicGlow.exposureGain(peak, strength);
  }

  // Identical synthetic input on each run. No camera samples enter either pass.
  private static float burst(int count, float strength) {
    Random random = new Random(93);
    float direct = 0f, halo = 0f;
    for (int i = 0; i < count; i++) {
      float peak = .6f + random.nextFloat();
      direct += peak;
      halo += peak * CinematicGlow.haloGain(peak, strength);
    }
    return mapped(direct + halo, strength);
  }

  public static void main(String[] args) {
    for (float strength : new float[]{0f,-1f,Float.NaN,Float.POSITIVE_INFINITY}) {
      check(CinematicGlow.haloGain(4f,strength)==0f, "disabled halo");
      check(mapped(4f,strength)==4f, "legacy exposure");
    }
    for (float strength : new float[]{.1f,.5f,1f,2f}) {
      float previous = 0f;
      for (int i = 0; i <= 8000; i++) {
        float p = i / 1000f;
        float halo = p * CinematicGlow.haloGain(p,strength);
        float out = mapped(p,strength);
        check(halo>=0f && halo<=1.000001f, "bounded halo");
        if (p<=.5f) check(halo==0f && out==p, "shadows");
        check(out>=previous-1e-6f && out<=1.000001f, "monotone shoulder");
        previous = out;
      }
      check(mapped(4f,strength)>mapped(2f,strength), "highlight separation");
      check(mapped(Float.MAX_VALUE,strength)<=1.000001f, "extreme input");
      check(burst(0,strength)==0f, "empty overlay");
      check(burst(1,strength)<burst(64,strength) && burst(64,strength)<=1f, "overlap");
    }
    check(CinematicGlow.haloGain(.75f,1f)==.5f, "soft threshold");
    check(CinematicGlow.haloGain(.75f,.5f)==.25f, "independent strength");
    check(CinematicGlow.haloGain(Float.NaN,1f)==0f, "invalid halo");
    check(CinematicGlow.exposureGain(Float.POSITIVE_INFINITY,1f)==0f, "invalid peak");
    System.out.println("PASS CinematicGlow: bypass, shadows, extraction, exposure and overlap");
  }
}
