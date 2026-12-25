package cn.sky.bloom;

import java.nio.*;
import java.util.*;

class Show {
  final FloatBuffer points =
      ByteBuffer.allocateDirect(70000 * 24).order(ByteOrder.nativeOrder()).asFloatBuffer();
  final Random random = new Random();
  final ArrayList<Shell> shells = new ArrayList<>();
  final int[] opt;
  final float dist, wind, tail, volume, height, diameter;
  // Japan Pyrotechnics Association, Hanabi Nyumon (2026), p.17.
  static final int[] HEIGHT = {200, 280, 300, 450},
      DIAMETER = {150, 250, 280, 450},
      RANGE = {200, 300, 450};

  static double elevation(int[] o) {
    return Math.atan2(HEIGHT[o[11]] - 1.5, RANGE[o[2]]);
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
    height = HEIGHT[o[11]] - 1.5f;
    diameter = DIAMETER[o[11]];
    double azimuth =
        Math.hypot(rotation[2], rotation[5]) > .02
            ? Math.atan2(-rotation[2], -rotation[5])
            : Math.atan2(-rotation[3], rotation[0]);
    origin = upright(azimuth, elevation(o));
    sound = s;
    dist = RANGE[o[2]];
    wind = new float[] {0, -5, 5}[o[7]];
    tail = .58f + .42f * o[5];
    volume = o[6] * .47f * (float) Math.sqrt(255 / dist);
  }

  float rand() {
    return random.nextFloat();
  }

  void dot(float x, float y, float z, float size, int c, float power, float haze) {
    if (power < .009 || points.remaining() < 6) return;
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
  }

  class Shell {
    float x, y, z, time, radius, life;
    int type, col, n;
    float[] star;
    boolean pop, up, crack;
    float distance, delay, lean;

    Shell(float start, float side, float level) {
      type = opt[0] == 0 ? 1 + random.nextInt(5) : opt[0];
      col = opt[3] == 0 ? colors[random.nextInt(colors.length)] : colors[opt[3] - 1];
      if (type == 2 && opt[3] == 0) col = colors[0];
      delay = 3.45f * (float) Math.sqrt(height / 300) + rand() * .16f;
      time = start + delay;
      lean = rand() * 13 - 6;
      radius = diameter * .5f;
      life = (type == 2 ? 3.92f : 2.67f) * (.78f + .22f * tail);
      x = origin[0] * side - origin[3] * dist;
      y = origin[3] * side + origin[0] * dist;
      z = height + level;
      distance = (float) Math.sqrt(dist * dist + side * side + z * z);
      n = type == 5 ? 312 : type == 3 ? 324 : type == 2 ? 440 : 608;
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
          star[j + k] = speed * (origin[k * 3] * u + origin[k * 3 + 1] * v + origin[k * 3 + 2] * w);
        star[j + 3] = life * (.55f + rand() * .57f);
        star[j + 4] = rand();
      }
    }

    void draw(float now) {
      float t = now - time;

      if (t < -delay) return;
      if (!up && t >= -delay + (float) Math.hypot(x, y) / 343) {
        up = true;
        sound.play(now, lean > 0 ? 0 : 8, volume * .23f);
      }
      if (!pop && t >= distance / 343) {
        pop = true;
        sound.play(now, 1 + (soundIndex++ % 5), volume * (opt[1] == 2 ? .67f : .92f));
      }
      if (!crack && t >= distance / 343 + .42f) {
        crack = true;
        if (type == 4 || type == 5 || lean > 4)
          sound.play(now, soundIndex % 2 == 0 ? 6 : 7, volume * .38f);
      }
      if (t < 0) {
        for (int i = 0; i < 85; i++) {
          float q = t - i * .006f;
          if (q < -delay) break;
          float h = (z + 1.5f) * (q / delay) * (.35f - .65f * q / delay),
              side = q * lean + .16f * (float) Math.sin(9 * q + lean);
          float a = x + side * origin[0], b = y + side * origin[3], c = z + h + side * origin[6];
          float v = (1 - i / 85f);
          dot(a, b, c, i == 0 ? 2.3f : .95f, 0xffc589, i == 0 ? 2.5f : rand() * v * v, 0);
          if (i < 5) dot(a, b, c, 9, 0xff9142, .14f * v, 1);
        }
        return;
      }
      float flash = (float) Math.exp(-13 * t);
      dot(x, y, z, 168, 0xffc18d, .83f * flash, 1);
      dot(x, y, z, 35, 0xffefc9, 4 * flash, 1);
      // Volumes of residual smoke scatter light from subsequent shells.
      float fog = (.019f + .076f * illumination) * (1 - t / 5.8f);
      for (int i = 0; i < 44; i++) {
        int j = ((i * 67) % n) * 5;
        float l = .11f + .38f * (1 - (float) Math.exp(-1.25 * t)),
            s = star[j + 4],
            drift = (wind + 1.6f) * t;
        dot(
            x + star[j] * l + drift * origin[0],
            y + star[j + 1] * l + drift * origin[3],
            z + star[j + 2] * l + drift * origin[6] + t * 1.4f,
            18 + 18 * s + t * 6,
            col,
            fog * (.5f + s),
            1);
      }
      boolean willow = type == 2 || type == 5;
      int ideal = (int) ((willow ? 39 : 23) * tail);
      int count = Math.min(ideal, maxTrail);
      for (int i = 0; i < n; i++) {
        int j = i * 5;
        float seed = star[j + 4], age = t / star[j + 3];
        if (age >= 1) continue;
        float bright = (float) Math.pow(1 - age, .53) * (.62f + .57f * seed);
        float strobe = (float) Math.sin(seed * 120 + t * (18 + seed * 24));
        if (type == 4 && t > .52f && strobe < .34f) bright *= .055f;
        int color = i % 6 == 0 && type != 3 ? 0xffdda1 : col;
        float history = (willow ? 1.08f : .39f) * tail * (.53f + seed * .73f);
        if (type == 1) history *= .65f;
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
            dot(a, b, c, 10.6f, color, .25f * bright, 1);
            dot(a, b, c, 1.95f, color, 2.35f * bright, 0);
            dot(a, b, c, .76f, 0xfff8de, 1.2f * bright, 0);
            if (type == 4 && strobe > .88f && t > .65f)
              dot(a, b, c, 4, 0xfff4ca, 1.42f * bright, 0);
          } else {
            float sparkle = .63f + .37f * (float) Math.sin(91 * seed + k * 7.8 + t * 15);
            float heat = bright * (1 - u) * sparkle * (willow ? 1.43f : .87f);
            dot(a, b, c, 1.72f, u > .46f ? 0xff9e50 : color, heat, 0);
          }
        }
      }
    }
  }

  int frame(float t, float[] rotation, float horizontal, float vertical) {
    points.clear();
    m = rotation;
    fx = horizontal;
    fy = vertical;
    if (t >= next) {
      int n = new int[] {1, 3, 6}[opt[1]];
      for (int i = 0; i < n; i++) {
        float side =
            i == 0
                ? 0
                : ((i + 1) / 2) * (i % 2 == 0 ? 1 : -1) * Math.min(diameter * .35f, dist * .26f);
        shells.add(new Shell(t + i * .55f, side, i == 0 ? 0 : rand() * 14 - 7));
      }
      next = t + new float[] {6.2f, 4.25f, 3.35f}[opt[4]];
    }
    int active = 0;
    illumination = 0;
    for (Shell s : shells)
      if (t >= s.time) illumination = Math.max(illumination, (float) Math.exp(-3.7 * (t - s.time)));
    for (Shell s : shells) if (t >= s.time && t - s.time < s.life * 1.13f) active += s.n;
    maxTrail = Math.max(4, 56000 / Math.max(1, active) - 3);
    for (Iterator<Shell> it = shells.iterator(); it.hasNext(); ) {
      Shell s = it.next();
      if (t - s.time > 5.8) it.remove();
      else s.draw(t);
    }
    int n = points.position() / 6;
    points.flip();
    return n;
  }
}
