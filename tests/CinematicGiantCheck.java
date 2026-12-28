package cn.sky.bloom;

import java.util.Arrays;
import java.util.Random;

final class CinematicGiantCheck {
    private static int count;
    private static void ok(boolean value, String message) {
        count++;
        if (!value) throw new AssertionError(message);
    }

    private static float near(float a, float b) { return Math.abs(a - b); }
    private static boolean bounded(float v, float lo, float hi) {
        return !Float.isNaN(v) && !Float.isInfinite(v) && v >= lo && v <= hi;
    }
    private static CinematicGiant.Frame at(float fraction) {
        return CinematicGiant.sample(true, CinematicGiant.CROWN_KIND,
                fraction * 10f, 2.8f, 10f);
    }

    private static void neutral(CinematicGiant.Frame f) {
        ok(f == CinematicGiant.NEUTRAL && !f.active, "neutral singleton");
        ok(f.ascentGain == 1f && f.coreGain == 1f
                && f.head(Float.NaN) == 1f && f.trail(1f) == 1f, "identity gain");
        ok(f.sparkColor(0x91ff4500, false, .5f) == 0x91ff4500
                && f.coreColor(0x123456, false) == 0x123456, "identity color");
    }

    private static void stages() {
        CinematicGiant.Frame rise = at(-.14f);
        CinematicGiant.Frame burst = at(0f);
        CinematicGiant.Frame shoulder = at(.31f);
        CinematicGiant.Frame cool = at(.69f);
        CinematicGiant.Frame ember = at(.84f);
        ok(rise.active && rise.ascentGain > 1f, "existing rise accent");
        ok(burst.coreGain < 1f && burst.warmMix > .3f, "soft white gold core");
        ok(shoulder.headGain > 1.05f && shoulder.trailGain > 1.05f,
                "secondary broad accent on existing tracks");
        ok(cool.coolMix > .18f && cool.trailGain < 1f, "cooling");
        ok(ember.shimmer > .06f && ember.head(0) != ember.head(.17f),
                "subtle existing head variation");
        neutral(at(1f));
        neutral(at(1.1f));
        neutral(at(-.29f));
        for (int i = 0; i < GiantShow.names.length; i++) {
            neutral(CinematicGiant.sample(false, i, 2, 2.8f, 10));
            if (i != CinematicGiant.CROWN_KIND)
                neutral(CinematicGiant.sample(true, i, 2, 2.8f, 10));
        }
        for (float bad : new float[] {Float.NaN, Float.NEGATIVE_INFINITY, Float.POSITIVE_INFINITY}) {
            neutral(CinematicGiant.sample(true, 4, bad, 2.8f, 10));
            neutral(CinematicGiant.sample(true, 4, .1f, bad, 10));
            neutral(CinematicGiant.sample(true, 4, .1f, 2.8f, bad));
        }
        neutral(CinematicGiant.sample(true, 4, 0, 0, 10));
        neutral(CinematicGiant.sample(true, 4, 0, 2.8f, -1));
        neutral(CinematicGiant.forExisting(null, true, 0));
        // Same age in an existing shorter or longer event has the same
        // envelope. No new event duration is imposed on the renderer.
        CinematicGiant.Frame f1 = CinematicGiant.sample(true, 4, 2.5f, 2, 10);
        CinematicGiant.Frame f2 = CinematicGiant.sample(true, 4, 1.25f, 1, 5);
        ok(f1.headGain == f2.headGain && f1.trailGain == f2.trailGain
                && f1.warmMix == f2.warmMix, "normalized existing lifetime");
    }

    private static void contractOfFrame() {
        Random rand = new Random(761302L);
        float previousCore = 0, previousTail = 0, previousHead = 0;
        for (int i = 0; i <= 3000; i++) {
            float age = i / 3000f;
            CinematicGiant.Frame f = at(age);
            CinematicGiant.Frame repeat = at(age);
            ok(bounded(f.ascentGain, .8f, 1.12f)
                    && bounded(f.coreGain, .79f, 1.06f)
                    && bounded(f.headGain, .9f, 1.12f)
                    && bounded(f.trailGain, .9f, 1.1f)
                    && bounded(f.shimmer, 0, .071f), "bounded stage");
            ok(bounded(f.warmMix, 0, .4f) && bounded(f.coolMix, 0, .23f),
                    "bounded blend weights");
            float seed = rand.nextFloat();
            float head = f.head(seed);
            ok(bounded(head, .85f, 1.17f), "bounded head modulation");
            ok(head == repeat.head(seed) && f.coreGain == repeat.coreGain
                    && f.trailGain == repeat.trailGain,
                    "seed/age deterministic");
            ok(f.trail(0) >= f.trail(.5f) && f.trail(.5f) >= f.trail(1),
                    "along-track taper (no sampling change)");
            ok(bounded(f.trail(0), .9f, 1.1f) && bounded(f.trail(1), .68f, 1.1f)
                    && bounded(f.head(Float.POSITIVE_INFINITY), .85f, 1.17f),
                    "bounded invalid seed and taper");
            int original = rand.nextInt();
            int tinted = f.sparkColor(original, false, rand.nextFloat());
            ok((tinted & 0xff000000) == (original & 0xff000000), "packed high bits unchanged");
            ok(f.sparkColor(original, true, .8f) == original
                    && f.coreColor(original, true) == original, "explicit user RGB untouched");
            ok(f.sparkColor(original, false, Float.NaN) == f.sparkColor(original, false, 0),
                    "invalid tip deterministic");
            if (i != 0) {
                // Event end is an identity overlay; test continuity too.
                // Tail is sampled at a fixed fraction; endpoint disappears
                // only according to the original caller's point lifetime.
                ok(near(f.coreGain, previousCore) < .006f
                        && near(f.trail(.6f), previousTail) < .006f
                        && near(f.head(.42f), previousHead) < .006f, "no abrupt internal jump");
            }
            previousCore = f.coreGain; previousTail = f.trail(.6f); previousHead = f.head(.42f);
            // Preserve a zero-power/expired existing sample.
            ok(0f * f.head(seed) == 0f && 0f * f.trail(.5f) == 0f,
                    "no new emission");
        }
    }

    private static int[] options(int quality, int size, int density, int explicit,
                                 boolean mixed) {
        int[] o = new int[GiantShow.SPARKS + 1];
        o[Quality.KEY] = quality;
        o[GiantShow.KEY] = CinematicGiant.CROWN_KIND;
        o[GiantShow.SIZE] = size;
        o[GiantShow.SPARKS] = density;
        o[GiantShow.TAIL] = 2;
        o[GiantShow.COLOR] = explicit;
        o[GiantShow.MODE] = mixed ? 1 : 0;
        o[GiantShow.MASK] = (1 << 3) | (1 << 4);
        o[GiantShow.LAYOUT] = 1;
        o[5] = 1; o[11] = 1; o[12] = 1;
        o[Show.ASCENT_RATIO_KEY] = 4;
        return o;
    }

    private static void existingContract() {
        // Real baseline GiantShow/Show instances supply event fields. These
        // tests prove the new adapter is read-only, not integrated rendering.
        for (int size = 0; size < GiantShow.sizes.length; size++) {
            for (int quality = 0; quality < 3; quality++) {
                for (int density = 0; density < GiantShow.densities.length; density++) {
                    for (int orientation = 0; orientation < 2; orientation++) {
                        int[] o = options(quality, size, density, 3, true);
                        int[] before = o.clone();
                        float[] pose = Show.upright(0, GiantShow.PITCH);
                        Show s = new Show(o, pose, null);
                        s.fx = orientation == 0 ? 2.4f : 1.15f;
                        s.fy = orientation == 0 ? 1.15f : 2.4f;
                        GiantShow g = new GiantShow(s, 8f, 4, 0, 2);
                        GiantShow other = new GiantShow(s, 8f, 5, 1, 2);
                        int particles = g.count, cap = g.pointBudget;
                        float distance = g.distance, radius = g.radius;
                        float gx = g.x, gy = g.y, gz = g.z;
                        float start = g.start, burst = g.burst, life = g.life;
                        long shells = s.totalShells;
                        float[] coords = g.coords.clone(), offsets = g.offset.clone();
                        CinematicGiant.Frame f = CinematicGiant.forExisting(g, true, burst + life*.31f);
                        ok(f.active, "existing crown receives accent");
                        ok(f.headGain > 1.05f, "actual baseline phase");
                        neutral(CinematicGiant.forExisting(g, false, burst));
                        neutral(CinematicGiant.forExisting(other, true, burst));
                        neutral(CinematicGiant.forExisting(g, true, burst+life+1f));
                        int chosenColor = g.color(0, .4f);
                        ok(f.sparkColor(chosenColor, true, .3f) == chosenColor, "actual override color preserved");
                        ok(GiantShow.simultaneous(o) && GiantShow.pool(o) == ((1<<3)|(1<<4)),
                                "multi-select retained");
                        ok(g.count == particles && g.pointBudget == cap && g.distance == distance
                                && g.radius == radius && g.x == gx && g.y == gy && g.z == gz
                                && g.start == start && g.burst == burst && g.life == life
                                && s.totalShells == shells && Arrays.equals(o, before),
                                "unchanged event size, distance, density, schedule and options");
                        ok(Arrays.equals(coords, g.coords) && Arrays.equals(offsets, g.offset),
                                "unchanged synthetic shape geometry");
                    }
                }
            }
        }
        // Same display overlay for a near and a far existing event (camera
        // projection remains entirely the baseline's responsibility).
        int[] near = options(1, 1, 2, 0, false), far = near.clone();
        near[GiantShow.RANGE] = 8; far[GiantShow.RANGE] = 80;
        Show sn = new Show(near, Show.upright(0, GiantShow.PITCH), null);
        Show sf = new Show(far, Show.upright(0, GiantShow.PITCH), null);
        sn.fx = sf.fx = 2.4f; sn.fy = sf.fy = 1.15f;
        GiantShow gn = new GiantShow(sn, 1f, 4, 0, 1);
        GiantShow gf = new GiantShow(sf, 1f, 4, 0, 1);
        ok(gn.distance != gf.distance && gn.radius == gf.radius, "near/far real baseline fixture");
        for (int i = 0; i < 100; i++) {
            float when = gn.burst + i * gn.life / 100f;
            CinematicGiant.Frame a = CinematicGiant.forExisting(gn, true, when);
            CinematicGiant.Frame b = CinematicGiant.forExisting(gf, true, when);
            ok(a.head(.5f) == b.head(.5f) && a.trail(.3f) == b.trail(.3f)
                    && a.sparkColor(0xffaf60, false, 0) == b.sparkColor(0xffaf60, false, 0),
                    "distance-independent appearance, perspective unmodified");
        }
    }

    public static void main(String[] args) {
        stages();
        contractOfFrame();
        existingContract();
        System.out.println("PASS CinematicGiantCheck " + count + " assertions; crown stages, identity fallback, deterministic fade, original color, baseline event sizes/densities/orientations/multi and distance invariance (no renderer wiring)");
    }
}
