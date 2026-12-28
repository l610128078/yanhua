package cn.sky.bloom;

/**
 * Amplitude envelope for an already scheduled ordinary sky spark.
 *
 * The caller retains its positions, emission time, particle life, colour and budget. Multiply
 * its existing opacity by the returned factor, without advancing a Random or the world clock.
 * Pass enabled=false for legacy style, custom works, giant and all non-ordinary layers.
 * radialBand is the spark's original normalized shell radius (0 core, 1 outer mantle),
 * not distance from the viewer; keep it and both identifiers fixed for the spark's lifetime.
 * Sampling by absolute age makes seeks and render-rate changes independent of earlier calls.
 */
final class CinematicBloom {
  private CinematicBloom() {}

  static float weight(boolean enabled, int flower, long burstSeed, int sparkId,
                      float radialBand, float ageSeconds, float lifeSeconds) {
    if (!enabled || flower < 1 || flower >= Flowers.names.length) return 1f;
    if (!(lifeSeconds > 0f) || !Float.isFinite(lifeSeconds)
        || !(ageSeconds >= 0f && ageSeconds < lifeSeconds)) return 0f;

    float t = ageSeconds / lifeSeconds;
    float band = Float.isNaN(radialBand) ? .5f : Math.min(1f, Math.max(0f, radialBand));
    int bits = mix((int) (burstSeed ^ (burstSeed >>> 32)) + sparkId * 0x9e3779b9);
    float variation = (bits & 1023) / 1023f;
    boolean willow = Flowers.longTail(flower);

    // The original outline is visible at ignition, even before an outer layer reaches full light.
    float start = .012f + .10f * band + .012f * variation;
    float rise = smooth(start, start + .105f, t);
    float ignition = .22f + .32f * (1f - band) * (1f - smooth(0f, .12f, t));
    float lit = ignition + (1f - ignition) * rise;
    float after = .10f + .90f * (1f - smooth(willow ? .52f : .38f,
                                              willow ? .82f : .71f, t));
    float light = lit * after;

    // Only a sparse, stable subset of original sparks briefly catches light in the embers.
    if ((bits & 0x3000) == 0) {
      float center = .84f + .045f * variation;
      float pulse = smooth(center - .05f, center, t) * (1f - smooth(center, center + .05f, t));
      light += (1f - light) * .24f * pulse;
    }
    return light * (1f - smooth(.9f, 1f, t));
  }

  private static float smooth(float lo, float hi, float x) {
    float u = Math.min(1f, Math.max(0f, (x - lo) / (hi - lo)));
    return u * u * (3f - 2f * u);
  }

  // Fixed integer shuffle; intentionally never consumes the app's emission RNG.
  private static int mix(int x) {
    x ^= x >>> 16;
    x *= 0x7feb352d;
    x ^= x >>> 15;
    x *= 0x846ca68b;
    return x ^ (x >>> 16);
  }
}
