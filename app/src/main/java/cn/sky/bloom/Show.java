package cn.sky.bloom;

import java.nio.*;
import java.util.*;

class Show {
  final FloatBuffer points =
      ByteBuffer.allocateDirect(70000 * 32).order(ByteOrder.nativeOrder()).asFloatBuffer();
  final Random random = new Random();
  final ArrayList<Shell> shells = new ArrayList<>();
  final int[] opt;
  final float dist, wind, tail, volume, height, diameter;
  // Japan Pyrotechnics Association, Hanabi Nyumon (2026), p.17.
  static final int[] HEIGHT = {200, 280, 300, 450},
      DIAMETER = {150, 250, 280, 450},
      RANGE = {200, 300, 450};

  static final float[] WIDTH = {.9f, 1, 1.35f, 1.60f, 1.85f};
  final float thickness;
  final int coverage, field;
  static final int[] FIELD = {0, 300, 500, 800, 1200, 1600};

  static int field(int[] o) {
    return o.length > 15 ? FIELD[o[15]] : 0;
  }

  static float mainRange(int[] o) {
    return field(o) == 0 ? RANGE[o[2]] : Math.min(field(o), RANGE[o[2]]);
  }

  final double heading;
  int wave;

  static double elevation(int[] o) {
    if (o.length > 14 && o[14] != 0) return Math.toRadians(o[14] == 1 ? 60 : o[14] == 2 ? 75 : 90);
    return Math.atan2(HEIGHT[o[11]] - 1.5, mainRange(o));
  }

  static float[] upright(double a, double pitch) {
    float c = (float) Math.cos(a),
        s = (float) Math.sin(a),
        v = (float) Math.sin(pitch),
        u = (float) Math.cos(pitch);
    return new float[] {c, -s * v, -s * u, -s, -c * v, -c * u, 0, u, -v};
  }

  final float[] origin;
  final Sound sound;
  static final int[] colors = {
    0xffbe74, 0x799cff, 0xff2641, 0x48ffc3, 0xffe2aa, 0xff9461, 0xffedd9
  };
  float next, fx, fy, illumination;
  int soundIndex;
  int maxTrail;
  float[] m;

  Show(int[] o, float[] rotation, Sound s) {
    opt = o;
    field = field(o);
    height = HEIGHT[o[11]] - 1.5f;
    diameter = DIAMETER[o[11]];
    double azimuth =
        Math.hypot(rotation[2], rotation[5]) > .02
            ? Math.atan2(-rotation[2], -rotation[5])
            : Math.atan2(-rotation[3], rotation[0]);
    heading = azimuth;
    coverage = o.length > 13 ? o[13] : 0;
    thickness = WIDTH[o.length > 12 ? o[12] : 2];
    origin = upright(azimuth, elevation(o));
    sound = s;
    dist =
        o.length > 14 && o[14] > 0
            ? (o[14] == 3 ? 0 : (float) (height / Math.tan(elevation(o))))
            : mainRange(o);
    wind = new float[] {0, -5, 5}[o[7]];
    tail = .58f + .42f * o[5];
    volume = o[6] * .41f;
  }

  float rand() {
    return random.nextFloat();
  }

  void dot(float x, float y, float z, float size, int c, float power, float haze) {
    stroke(x, y, z, size, c, power, haze, 0, 0, 0);
  }

  void stroke(
      float x,
      float y,
      float z,
      float size,
      int c,
      float power,
      float haze,
      float dx,
      float dy,
      float dz) {
    if (power < .007 || points.remaining() < 8) return;
    if (haze == 0) size *= thickness;
    float depth = -(m[2] * x + m[5] * y + m[8] * z);
    if (depth < 5) return;
    float a = fx * (m[0] * x + m[3] * y + m[6] * z) / depth,
        b = fy * (m[1] * x + m[4] * y + m[7] * z) / depth;
    float r = size * Math.abs(fx) / depth;
    if (Math.abs(a) > 1 + r || Math.abs(b) > 1 + r) return;
    float k = power / 255;
    points
        .put(a)
        .put(b)
        .put(haze > 0 ? -r : r)
        .put((c >> 16 & 255) * k)
        .put((c >> 8 & 255) * k)
        .put((c & 255) * k);
    if (dx == 0 && dy == 0 && dz == 0) {
      points.put(0).put(0);
      return;
    }
    // Project a short luminous segment including foreshortening.
    float dd = m[2] * dx + m[5] * dy + m[8] * dz;
    float sx = (m[0] * dx + m[3] * dy + m[6] * dz + a / fx * dd) * Math.signum(fx) / size;
    float sy = -(m[1] * dx + m[4] * dy + m[7] * dz + b / fy * dd) / size;
    float norm = (float) Math.sqrt(sx * sx + sy * sy);
    float scale = norm > 3 ? 3 / norm : 1;
    points.put(sx * scale).put(sy * scale);
  }

  class Shell {
    float x, y, z, time, radius, life;
    int type, col, n;
    float[] star;
    boolean pop, up, crack;
    float distance, delay, lean;
    float crackDelay, rate;
    int boom;
    float[] basis;
    float scale, transmission;

    Shell(float start, float side, float level, double bearing, float range) {
      this(start, side, level, bearing, range, 1);
    }

    Shell(float start, float side, float level, double bearing, float range, float scale) {
      this.scale = scale;
      basis = upright(bearing, Math.atan2(height + level, range));
      crackDelay = .24f + rand() * .56f;
      rate = .93f + rand() * .15f;
      int pick = 1 + random.nextInt(5);
      if (pick == soundIndex) pick = pick % 5 + 1;
      boom = soundIndex = pick;
      type = opt[0] == 0 ? 1 + random.nextInt(5) : opt[0];
      col = opt[3] == 0 ? colors[random.nextInt(colors.length)] : colors[opt[3] - 1];
      if (scale < 1 && opt[0] == 0 && type == 3 && rand() < .78f) type = rand() < .5f ? 1 : 2;
      if (type == 2 && opt[3] == 0) col = colors[0];
      delay = 3.45f * (float) Math.sqrt((height + level) / 300) + rand() * .16f;
      time = start + delay;
      lean = rand() * 13 - 6;
      radius = diameter * .5f * scale;
      life = (type == 2 ? 3.92f : 2.67f) * (.78f + .22f * tail);
      x = basis[0] * side - basis[3] * range;
      y = basis[3] * side + basis[0] * range;
      z = height + level;
      distance = (float) Math.sqrt(x * x + y * y + z * z);
      n = type == 5 ? 312 : type == 3 ? 324 : type == 2 ? 440 : 608;
      transmission = field == 0 ? 1 : (float) Math.exp(-Math.max(0, distance - 300) * .00043);
      if (scale < 1)
        n = type == 3 ? 324 : Math.max(100, (int) (n * scale * Math.min(1, 620 / distance)));
      star = new float[n * 5];
      float tilt = rand() * 3;
      for (int i = 0; i < n; i++) {
        double a = rand() * 6.283185;
        float h = rand() * 2 - 1, r = (float) Math.sqrt(1 - h * h);
        float u = (float) Math.cos(a) * r, v = (float) Math.sin(a) * r, w = h;
        if (type == 3) {
          a = (i + rand() * .28) * Math.PI / 81;
          u = (float) Math.cos(a);
          v = (float) Math.sin(a) * (i < 162 ? .43f : .93f);
          w = (float) Math.sin(a) * (i < 162 ? .9f : -.36f);
          float q = u;
          u = q * (float) Math.cos(tilt) - v * (float) Math.sin(tilt);
          v = q * (float) Math.sin(tilt) + v * (float) Math.cos(tilt);
        }
        if (type == 5) {
          a = i % 13 * 6.283 / 13 + rand() * .11 + tilt;
          u = (float) Math.cos(a);
          v = (float) Math.sin(a) + .32f;
          w = rand() * .15f;
        }
        float speed =
            radius
                * (type == 3 ? .98f + rand() * .02f : .88f + rand() * .12f)
                * (i % 6 == 0 && type != 3 ? .51f : 1);
        int j = i * 5;
        for (int k = 0; k < 3; k++)
          star[j + k] = speed * (basis[k * 3] * u + basis[k * 3 + 1] * v + basis[k * 3 + 2] * w);
        star[j + 3] = life * (.55f + rand() * .57f);
        star[j + 4] = rand();
      }
    }

    boolean visible() {
      float depth = -(m[2] * x + m[5] * y + m[8] * z);
      float angle =
          (float) Math.atan(Math.hypot(1 / fx, 1 / fy))
              + (float) Math.asin(Math.min(.98f, (radius * 1.18f + 24) / distance));
      return depth > distance * Math.cos(angle);
    }

    void draw(float now) {
      float t = now - time;

      if (t < -delay) return;
      float pan = (m[0] * x + m[3] * y + m[6] * z) / distance;
      float gain =
          volume
              * (.91f + .013f * lean)
              * Math.min(1.16f, (float) Math.sqrt(390 / distance))
              * (coverage >= 3 ? .68f : opt[1] == 2 ? .74f : .91f);
      if (field > 0) gain *= scale * transmission * (coverage >= 3 ? .78f : .86f);
      if (!up && t >= -delay + (float) Math.hypot(x, y) / 343) {
        up = true;
        if (scale >= .63f && (coverage < 3 || lean > 1 || Math.hypot(x, y) < 5))
          sound.play(now, lean > 0 ? 0 : 8, gain * (.13f + .009f * lean), pan, rate * .86f);
      }
      if (!pop && t >= distance / 343) {
        pop = true;
        sound.play(now, boom, gain, pan, rate);
        sound.play(now, 12, gain * transmission * (type == 2 ? .22f : .39f), pan, rate * 1.03f);
      }
      if (!crack && t >= distance / 343 + crackDelay) {
        crack = true;
        if (type == 4 || type == 5 || lean > 0)
          sound.play(
              now, 9 + boom % 3, gain * transmission * (type == 4 ? .55f : .28f), pan * .8f, rate);
      }
      if (t > 5.8f) return;
      if (t < 0) {
        // Reject launch paths behind the camera before drawing their sparks.
        if (-(m[2] * x + m[5] * y) + Math.max(0, -m[8] * z) < -65 && Math.hypot(x, y) > 100) return;
        for (int i = 0; i < 85; i++) {
          float q = t - i * .006f;
          if (q < -delay) break;
          float h = (z + 1.5f) * (q / delay) * (.35f - .65f * q / delay),
              side = q * lean + .16f * (float) Math.sin(9 * q + lean);
          float arc = (Math.abs(x) + Math.abs(y) < 100 ? height * .6f : 0) * (-q / delay);
          float a = x + side * basis[0] - arc * basis[3],
              b = y + side * basis[3] + arc * basis[0],
              c = z + h;
          float v = (1 - i / 85f);
          dot(a, b, c, i == 0 ? 2.3f : .95f, 0xffc589, i == 0 ? 2.5f : rand() * v * v, 0);
          if (i < 5) dot(a, b, c, 9, 0xff9142, .14f * v, 1);
        }
        return;
      }
      if (!visible()) return;
      float flash = scale * transmission * (float) Math.exp(-13 * t);
      dot(x, y, z, 168 * scale, 0xffc18d, .83f * flash, 1);
      dot(x, y, z, 35 * scale, 0xffefc9, 4 * flash, 1);
      // Volumes of residual smoke scatter light from subsequent shells.
      float fog = scale * transmission * (.027f + .092f * illumination) * (1 - t / 5.8f);
      for (int i = 0; i < 44; i++) {
        int j = ((i * 67) % n) * 5;
        float l = .11f + .38f * (1 - (float) Math.exp(-1.25 * t)),
            s = star[j + 4],
            drift = (wind + 1.6f) * t;
        dot(
            x + star[j] * l + drift * origin[0],
            y + star[j + 1] * l + drift * origin[3],
            z + star[j + 2] * l + drift * origin[6] + t * 1.4f,
            23 + 25 * s + t * 7,
            col,
            fog * (.5f + s),
            1);
      }
      boolean willow = type == 2 || type == 5;
      int ideal = (int) ((willow ? 39 : 23) * tail);
      int count = Math.min(ideal, maxTrail);
      if (distance > 800) count = Math.min(count, 10);
      for (int i = 0; i < n; i++) {
        int j = i * 5;
        float seed = star[j + 4], age = t / star[j + 3];
        if (age >= 1) continue;
        float bright = transmission * (float) Math.pow(1 - age, .53) * (.62f + .57f * seed);
        float strobe = (float) Math.sin(seed * 120 + t * (18 + seed * 24));
        if (type == 4 && t > .52f && strobe < .34f) bright *= .055f;
        int color = i % 6 == 0 && type != 3 ? 0xffdda1 : col;
        float history = (willow ? 1.08f : .39f) * tail * (.53f + seed * .73f);
        if (type == 1) history *= .93f;
        float drag = willow ? 1.21f : 1.72f;
        for (int k = 0; k <= count; k++) {
          float u = k / (float) count, q = t - u * (.028f + history * u);
          if (q < 0) break;
          float f = Math.min(1, (1 - (float) Math.exp(-drag * q)) / (willow ? .945f : .96f)),
              drift = (wind + 1) * q * .69f;
          float wobble = (float) Math.sin(q * 6 + seed * 63) * q * .48f;
          float a = x + star[j] * f + origin[0] * (drift + wobble),
              b = y + star[j + 1] * f + origin[3] * (drift + wobble),
              c = z + star[j + 2] * f + origin[6] * (drift + wobble) - 3.92f * q * q + q * 4.7f;
          if (k == 0) {
            dot(a, b, c, 12.6f * thickness, color, .245f * bright, 1);
            float speed = drag * (1 - f) * .022f;
            stroke(
                a,
                b,
                c,
                2.12f,
                color,
                2.2f * bright,
                0,
                star[j] * speed,
                star[j + 1] * speed,
                star[j + 2] * speed + (.1f - .17f * q));
            dot(a, b, c, .76f, 0xfff8de, 1.2f * bright, 0);
            if (type == 4 && strobe > .88f && t > .65f)
              dot(a, b, c, 4, 0xfff4ca, 1.42f * bright, 0);
          } else {
            float sparkle = .63f + .37f * (float) Math.sin(91 * seed + k * 7.8 + t * 15);
            float heat = bright * (1 - u) * sparkle * (willow ? 1.43f : .87f);
            float step = (.028f + 2 * history * u) / count;
            float speed = drag * (1 - f) * step * 1.15f;
            stroke(
                a,
                b,
                c,
                2.05f * (1 - .49f * u),
                u > .56f ? 0xff9e50 : color,
                heat,
                0,
                star[j] * speed,
                star[j + 1] * speed,
                star[j + 2] * speed + step * (4.7f - 7.84f * q));
          }
        }
      }
    }
  }

  // Stratify ground positions so every sector gets depth, even on the first wave.
  void district(float t, float period) {
    int sectors = new int[] {1, 3, 6, 12, 12}[coverage];
    int layers = opt[1] + 2;
    double span = Math.toRadians(new int[] {36, 90, 180, 360, 360}[coverage]);
    double step = span / sectors;
    double shift = coverage >= 3 ? (wave * .382 % 1) * step : 0;
    int stride = coverage >= 3 ? 3 : sectors;
    for (int i = 0; i < sectors; i++) {
      double center = heading + shift + (coverage >= 3 ? i : i - (sectors - 1) * .5) * step;
      float phase = i == 0 ? 0 : rand() * period * .71f;
      boolean primary = coverage >= 3 ? i % stride == 0 : i == sectors / 2;
      if (primary && (dist != 0 || coverage >= 3)) {
        float range = dist == 0 ? height * .56f : dist;
        shells.add(
            new Shell(
                t + (coverage >= 3 ? phase : 0), 0, 0, coverage >= 3 ? center : heading, range));
      }
      // Low salvos fill gaps along the skyline between the larger, higher bursts.
      if (field >= 500 && opt[1] > 0) {
        float far = field * (.73f + .22f * rand());
        int count = opt[1] == 2 && field >= 800 ? 3 : 2;
        for (int k = 0; k < count; k++) {
          double a = center + step * ((k + .25 + .5 * rand()) / count - .5);
          float scale = Math.min(.52f, (84 + rand() * 63) / height);
          float level = height * scale * (1 + .31f * rand()) - height;
          float at = t + ((phase + period * (.46f + .115f * k) + .22f * rand()) % period);
          shells.add(new Shell(at, 0, level, a, far * (.93f + .11f * rand()), scale));
        }
      }
      for (int j = 0; j < layers; j++) {
        float u = (j + .25f + .72f * rand()) / layers;
        float range = field * (.12f + .88f * u);
        // Use smaller shells at lower altitudes, with independent spacing and launch times.
        float scale = (.34f + rand() * .37f) * Math.min(1, field / (height * 1.65f));
        scale = Math.max(.24f, scale);
        float h = height * scale * (1.02f + .38f * rand());
        float offset = ((j + i + wave) % 2 == 0 ? 1 : -1) * (.16f + .32f * rand());
        float start = t + (phase + period * (.64f * (1 - u) + .22f * rand())) % period;
        shells.add(new Shell(start, 0, h - height, center + step * offset, range, scale));
      }
    }
    if (coverage == 4 || dist == 0)
      shells.add(new Shell(t + .7f + rand() * .65f, 0, 0, heading + wave * 1.7, 0));
  }

  int frame(float t, float[] rotation, float horizontal, float vertical) {
    points.clear();
    m = rotation;
    fx = horizontal;
    fy = vertical;
    if (t >= next) {
      int n = new int[] {1, 3, 6}[opt[1]];
      float period = new float[] {6.2f, 4.25f, 3.35f}[opt[4]];
      if (field > 0) district(t, period);
      else if (coverage == 0) {
        for (int i = 0; i < n; i++) {
          float side =
              i == 0
                  ? 0
                  : ((i + 1) / 2)
                      * (i % 2 == 0 ? 1 : -1)
                      * Math.min(diameter * .35f, Math.max(height * .22f, dist * .26f));
          shells.add(
              new Shell(
                  t + i * .53f + rand() * .16f, side, i == 0 ? 0 : rand() * 14 - 7, heading, dist));
        }
      } else {
        boolean around = coverage >= 3;
        int stations = around ? 8 : coverage == 2 ? 5 : 3;
        float ring = dist;
        if (around && ring == 0) ring = height * .58f;
        float span = coverage == 1 ? 90 : 180;
        float offset = wave % 2 == 0 ? 0 : 9f;
        for (int i = 0; i < stations; i++) {
          double bearing =
              heading
                  + Math.toRadians(
                      around
                          ? offset + (i * 3 % 8) * 45
                          : (i % 2 == 0 ? 1 : -1) * ((i + 1) / 2) * span / (stations - 1));
          float at =
              t
                  + i * (opt[1] == 0 ? .62f : opt[1] == 1 ? .31f : .19f)
                  + rand() * (i == 0 ? .07f : .34f);
          float side = ring == 0 ? (float) Math.sin(bearing - heading) * height * .19f : 0;
          shells.add(new Shell(at, side, i == 0 ? 0 : rand() * 23 - 12, bearing, ring));
        }
        if (coverage == 4 || around && dist == 0) {
          shells.add(new Shell(t + .72f + rand() * .45f, 0, 0, heading + wave * 1.7, 0));
          if (opt[1] == 2)
            shells.add(new Shell(t + 2.03f, 0, -8, heading + wave * 1.7 + 1, height * .14f));
        }
        if (around) period = Math.max(3.35f, period);
      }
      wave++;
      next = t + period + rand() * .33f;
    }
    int active = 0;
    illumination = 0;
    for (Shell s : shells)
      if (t >= s.time && (field == 0 || s.visible()))
        illumination =
            Math.max(
                illumination, s.transmission * s.scale * (float) Math.exp(-3.7 * (t - s.time)));
    for (Shell s : shells)
      if (t >= s.time && t - s.time < s.life * 1.13f && s.visible()) active += s.n;
    maxTrail = Math.max(2, 51500 / Math.max(1, active) - 3);
    for (Iterator<Shell> it = shells.iterator(); it.hasNext(); ) {
      Shell s = it.next();
      if (t - s.time > Math.max(5.8, s.distance / 343 + s.crackDelay + .25)) it.remove();
      else s.draw(t);
    }
    int n = points.position() / 8;
    points.flip();
    return n;
  }
}
