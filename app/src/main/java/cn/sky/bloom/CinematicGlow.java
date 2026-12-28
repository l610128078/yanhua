package cn.sky.bloom;

/** Stateless reference curves for a linear, fireworks-only RGB layer.
 * Use max(R,G,B) as peak and one shared multiplier to preserve colour ratios.
 * Keep the camera outside extraction, blur and exposure. Zero strength bypasses both passes.
 */
final class CinematicGlow {
  private CinematicGlow() {}

  private static float unit(float value) {
    return Float.isFinite(value) ? Math.max(0f, Math.min(1f, value)) : 0f;
  }

  /** Multiply RGB by this gain before spatial blur. The source is capped at unit peak. */
  static float haloGain(float peak, float strength) {
    if (!Float.isFinite(peak) || peak <= .5f) return 0f;
    float t = Math.min(1f, (peak - .5f) * 2f);
    return unit(strength) * t * t * (3f - 2f * t) / Math.max(1f, peak);
  }

  /** Apply once to the sum of direct fireworks and blurred halos, before camera composition.
   * The shoulder starts at 0.85 for a subtle effect and 0.65 at full strength.
   * Below it the response is linear. Above it the slope starts at one and tends to zero.
   */
  static float exposureGain(float peak, float strength) {
    float amount = unit(strength);
    if (amount == 0f) return 1f;
    if (!Float.isFinite(peak)) return 0f;
    float knee = .85f - .20f * amount;
    if (peak <= knee) return 1f;
    float room = 1f - knee;
    float excess = peak - knee;
    return (knee + room * (excess / (room + excess))) / peak;
  }
}
