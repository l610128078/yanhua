package cn.sky.bloom;

/**
 * Display-only parameter overlay for the existing virtual gold-crown sample
 * (GiantShow kind 4, 锦冠金柳).  It does not schedule, move, spawn, resize, or
 * extend any scene event or particle.  The integrator applies these factors
 * to the existing draw calls and their current point budget, before exposure.
 * No device, material, audio, or settings dependencies.
 */
final class CinematicGiant {
    static final int CROWN_KIND = 4;
    private static final int WHITE_GOLD = 0xfff1d4;
    private static final int AMBER = 0xffa758;
    private static final int SILVER_GOLD = 0xffdfaf;

    /** One immutable snapshot per existing event/frame, never per particle. */
    static final class Frame {
        final boolean active;
        final float ascentGain, coreGain;
        final float headGain, trailGain, shimmer;
        final float warmMix, coolMix;
        final float age;

        private Frame(boolean active, float ascentGain, float coreGain,
                      float headGain, float trailGain, float shimmer,
                      float warmMix, float coolMix, float age) {
            this.active = active;
            this.ascentGain = ascentGain;
            this.coreGain = coreGain;
            this.headGain = headGain;
            this.trailGain = trailGain;
            this.shimmer = shimmer;
            this.warmMix = warmMix;
            this.coolMix = coolMix;
            this.age = age;
        }

        // Existing heads only: deterministic, small late variation.
        // Multiplicative so an extinguished point cannot be made visible.
        float head(float particleSeed) {
            if (!active) return 1f;
            float seed = unit(particleSeed);
            double wave = Math.sin((age * 9.0 + seed * 5.0) * 2.0 * Math.PI);
            return headGain * (1f + shimmer * (float) wave);
        }

        // tailFraction: 0 at head, 1 at tip of existing samples.  This does
        // not change sample count, length, width, coordinates or trail phase.
        float trail(float tailFraction) {
            if (!active) return 1f;
            float tip = unit(tailFraction);
            return trailGain * (1f - .25f * tip * tip * (1f - age));
        }

        // Existing colors only; explicit user colors and high RGB bits
        // (if an adapter uses them) are preserved exactly.
        int coreColor(int rgb, boolean explicitColor) {
            return active && !explicitColor ? mix(rgb, WHITE_GOLD, warmMix) : rgb;
        }

        int sparkColor(int rgb, boolean explicitColor, float tailFraction) {
            if (!active || explicitColor) return rgb;
            float tip = unit(tailFraction);
            int hot = mix(rgb, WHITE_GOLD, warmMix * (1f - .65f * tip));
            int cooled = mix(hot, AMBER, coolMix * (.45f + .55f * tip));
            return mix(cooled, SILVER_GOLD, shimmer * .6f * (1f - tip));
        }
    }

    static final Frame NEUTRAL = new Frame(false, 1f, 1f, 1f, 1f,
            0f, 0f, 0f, 0f);

    /** Adapter consumes existing event fields as-is. Never mutates GiantShow. */
    static Frame forExisting(GiantShow event, boolean cinematic, float now) {
        return event == null ? NEUTRAL : sample(cinematic, event.kind,
                now - event.burst, event.burst - event.start, event.life);
    }

    /**
     * Time is relative to the EXISTING burst. Existing ascent and lifetime
     * are read-only inputs, not target durations. An expired, invalid, or
     * non-crown event receives the exact old-style identity overlay.
     * Within the existing lifetime: warm rise, soft white-gold core, gold
     * head and tail, one broad secondary accent, then quiet cooling/embers.
     */
    static Frame sample(boolean cinematic, int existingKind, float sinceBurst,
                        float ascentDuration, float life) {
        if (!cinematic || existingKind != CROWN_KIND
                || !finite(sinceBurst) || !finite(ascentDuration)
                || !finite(life) || ascentDuration <= 0f || life <= 0f
                || sinceBurst < -ascentDuration || sinceBurst >= life) {
            return NEUTRAL;
        }
        if (sinceBurst < 0f) {
            float t = unit(1f + sinceBurst / ascentDuration);
            // gentle rise accent; already existing ascent remains authoritative
            float accent = bell(t, 0f, .50f, 1f);
            return new Frame(true, 1f + .10f * accent, 1f, 1f, 1f,
                    0f, .13f * accent, 0f, 0f);
        }

        float age = unit(sinceBurst / life);
        float early = 1f - smooth(0f, .17f, age);
        float secondary = bell(age, .16f, .31f, .49f);
        float cooling = bell(age, .36f, .69f, 1f);
        float ember = bell(age, .61f, .84f, 1f);
        float finish = 1f - smooth(.82f, 1f, age);

        // Limit to modest intensity multipliers. Shared exposure/palette
        // composition belongs to VIS-STYLE. No additive particles or flash.
        float core = 1f - .20f * early + .04f * secondary;
        float head = 1f + (.07f * early + .09f * secondary - .06f * cooling) * finish;
        float trail = 1f + (.08f * secondary - .09f * cooling) * finish;
        return new Frame(true, 1f, core, head, trail, .07f * ember,
                .39f * early + .10f * secondary, .22f * cooling, age);
    }

    private static float bell(float v, float start, float center, float end) {
        return smooth(start, center, v) * (1f - smooth(center, end, v));
    }

    private static float smooth(float lo, float hi, float x) {
        float t = unit((x - lo) / (hi - lo));
        return t * t * (3f - 2f * t);
    }

    private static boolean finite(float v) {
        return !Float.isNaN(v) && !Float.isInfinite(v);
    }

    private static float unit(float f) {
        return finite(f) ? Math.max(0f, Math.min(1f, f)) : 0f;
    }

    private static int mix(int a, int b, float weight) {
        float t = unit(weight);
        int r = Math.round(((a >>> 16) & 255) * (1f - t) + ((b >>> 16) & 255) * t);
        int g = Math.round(((a >>> 8) & 255) * (1f - t) + ((b >>> 8) & 255) * t);
        int blue = Math.round((a & 255) * (1f - t) + (b & 255) * t);
        return (a & 0xff000000) | (r << 16) | (g << 8) | blue;
    }

    private CinematicGiant() {}
}
