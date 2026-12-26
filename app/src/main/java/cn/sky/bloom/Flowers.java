package cn.sky.bloom;

import java.util.Random;

final class Flowers {
  static final String[] group = {"经典礼花", "长尾流光", "多段绽放", "灵动轨迹", "环形与星系", "图案花火"};
  static final int[][] ids = {
    {1, 4, 6, 7, 8, 9, 10, 11},
    {2, 5, 12, 13, 14, 15, 16, 17},
    {18, 19, 20, 21, 22, 23, 24, 25},
    {26, 27, 28, 29, 30, 31, 32, 33},
    {3, 34, 35, 36, 37, 38, 39, 40},
    {41, 42, 43, 44, 45, 46, 47, 48}
  };
  static final String[] names =
      ("随机混合 牡丹 金柳 双环 闪烁菊 椰树 菊花 八重芯 三重芯 半割染 变色牡丹 万花筒 锦冠 马尾 瀑布 虎尾 蛛网 银扇 千轮菊 十字分裂 爆裂星 冠菊 花中花 双层雷 金丝分叉"
           + " 追逐花束 飞鱼 蜂群 落叶 游蛇 旋转星 螺旋彗星 双翼飞梭 水母 圆环 三重环 土星 原子轨道 星盘 日冕 螺旋星系 爱心 五角星 笑脸 蝴蝶 梅花 雪花 四叶草"
           + " 新月")
          .split(" ");

  static final int CUSTOM = 100;

  static long mask(int[] opt) {
    return opt.length < 18 ? 0 : ((long) (opt[17] & 0xffffff) << 24) | (opt[16] & 0xffffff);
  }

  static long bit(int id) {
    return 1L << (id - 1);
  }

  static void save(int[] opt, long mask) {
    if (mask == 0) throw new IllegalArgumentException();
    opt[0] = CUSTOM;
    opt[16] = (int) mask & 0xffffff;
    opt[17] = (int) (mask >>> 24) & 0xffffff;
  }

  static final class Bag {
    long left, all;
    int last;

    Bag(long mask) {
      all = mask;
    }

    int next(Random r) {
      if (left == 0) left = all;
      long pool = left;
      if (last != 0 && Long.bitCount(pool) > 1) pool &= ~bit(last);
      int skip = r.nextInt(Long.bitCount(pool));
      while (skip-- > 0) pool &= pool - 1;
      last = Long.numberOfTrailingZeros(pool) + 1;
      left &= ~bit(last);
      return last;
    }
  }

  static String label(int id) {
    if (id == CUSTOM) return "自选混合";
    return id < names.length ? names[id] : group[id - names.length] + " · 随机";
  }

  static final int[] realisticClassic={1,4,6,7,8,9,10};
  static final int[] realisticTails={2,5,12,13,14,15,17};
  static final int[] realisticSplit={18,19,20,21,22,24,25};
  static final int[] realisticMotion={26,27,28,29,30,31,33,34,35,36};
  static final int[] realisticPatterns={41,42,43,44};
  static int choose(int choice, Random r, float scale) {
    if (choice > 0 && choice < names.length) return choice;
    if (choice >= names.length) return ids[choice - names.length][r.nextInt(8)];
    // Default random mix prioritizes familiar real-world silhouettes; creative
    // galaxies and graphic patterns remain available in explicit group/custom selections.
    int k=r.nextInt(100);
    if(k<45)return realisticClassic[r.nextInt(realisticClassic.length)];
    if(k<75)return realisticTails[r.nextInt(realisticTails.length)];
    if(k<89)return realisticSplit[r.nextInt(realisticSplit.length)];
    if(k<97||scale<1)return realisticMotion[r.nextInt(realisticMotion.length)];
    return realisticPatterns[r.nextInt(realisticPatterns.length)];
  }

  static float cos(double a) {
    return (float) Math.cos(a);
  }

  static float sin(double a) {
    return (float) Math.sin(a);
  }

  static boolean longTail(int t) {
    return t == 2 || t == 5 || t >= 12 && t <= 17 || t == 24 || t == 33;
  }

  static boolean split(int t) {
    return t >= 18 && t <= 25;
  }

  static float splitTime(int t) {
    return t == 23 ? 1.12f : t == 22 ? .82f : t == 20 ? .91f : .64f;
  }

  static float waitTime(int t, int i) {
    return splitTime(t) + (t == 25 ? (i % 12) * .083f : t == 20 ? (i % 32) * .011f : 0);
  }

  static int number(int type, int n) {
    if (type <= 5) return n;
    if (type >= 41) return Math.max(156, Math.min(n, 300));
    if (type >= 26 && type <= 33) return Math.min(n, type == 28 ? 140 : type==30?56:84);
    if (type == 34) return Math.min(n, 160);
    return n;
  }

  // Local coordinates use right, up and depth axes of the burst.
  static void shape(int type, int i, int n, float[] out, float seed, float tilt) {
    double tau = Math.PI * 2, a = tau * i / n;
    float u = out[0], v = out[1], w = out[2], x = cos(a), y = sin(a), j = seed - .5f;
    float r = 1;
    int k = i % 3;
    switch (type) {
      case 6:
        r = .95f + .05f * seed;
        break;
      case 7:
        r = i % 4 == 0 ? .42f : 1;
        break;
      case 8:
        r = k == 0 ? .3f : k == 1 ? .65f : 1;
        break;
      case 9:
        r = .97f;
        break;
      case 10:
        r = .77f + .23f * seed;
        break;
      case 11:
        r = .76f + .23f * cos(8 * Math.atan2(v, u));
        break;
      case 12:
        v = .76f * v + .26f;
        r = .81f + .19f * seed;
        break;
      case 13:
        u = u * .45f + v * .22f;
        v = .22f + .8f * v;
        w *= .25f;
        break;
      case 14:
        u = x;
        v = -.14f - .68f * seed;
        w = y * .15f;
        break;
      case 15:
        u = (i % 5 - 2) * .37f + j * .05f;
        v = 1 - u * u * .64f;
        w *= .1f;
        r = .65f + .35f * seed;
        break;
      case 16:
        a = tau * (i % 21) / 21 + .025f * j + tilt;
        u = cos(a);
        v = sin(a);
        w *= .08f;
        r = .55f + .45f * seed;
        break;
      case 17:
        a = (i % 17 - 8) * .175 + j * .027;
        u = sin(a);
        v = cos(a);
        w *= .05f;
        break;
      case 18:
      case 19:
      case 20:
      case 21:
      case 22:
      case 23:
      case 24:
      case 25:
        int groups =
            type == 18
                ? 13
                : type == 19
                    ? 16
                    : type == 20
                        ? 32
                        : type == 21 ? 9 : type == 22 ? 7 : type == 23 ? 2 : type == 24 ? 18 : 12;
        int g = i % groups;
        a = g * tau / groups + (type == 23 ? 0 : tilt);
        r =
            type == 18
                ? .33f + .45f * ((g * 7) % 13) / 12f
                : type == 20
                    ? .48f + .32f * sin(g * 37)
                    : type == 22 ? (g == 0 ? 0 : .72f) : type == 23 ? .38f : .71f;
        u = cos(a);
        v = sin(a);
        w = .16f * sin(g * 49);
        if (type == 21) v = .36f + .37f * v;
        if (type == 25) {
          u = (g - 5.5f) / 6;
          v = .86f - .76f * u * u;
        }
        break;
      case 26:
        r = .5f + .4f * seed;
        break;
      case 27:
        r = .35f + .4f * seed;
        break;
      case 28:
        u *= .88f;
        v *= .34f;
        break;
      case 29:
      case 30:
      case 31:
        // The incoming vector is already distributed in 3D. Preserve that
        // geometry instead of arranging every spark on the spokes of a wheel.
        r=(type==31?.45f:.34f)+.57f*seed;
        break;
      case 32:
        u = (i % 2 == 0 ? 1 : -1) * (.56f + .4f * seed);
        v *= .38f;
        w *= .12f;
        break;
      case 33:
        u = x * .72f;
        v = i % 2 == 0 ? Math.abs(y) * .64f : -seed * .76f;
        w *= .23f;
        break;
      case 34:
        u = x;
        v = y;
        w = 0;
        break;
      case 35:
        u = x;
        v = y;
        w = 0;
        r = .37f + k * .315f;
        break;
      case 36:
        if (i % 2 == 0) {
          u = x;
          v = .23f * y + .26f * x;
          w = .55f * y;
        } else r = .45f;
        break;
      case 37:
        a = k * tau / 3;
        u = x * cos(a) - y * .32f * sin(a);
        v = x * sin(a) + y * .32f * cos(a);
        w = y * .55f;
        break;
      case 38:
        u = x;
        v = y * .34f;
        w = y * .87f;
        r = .18f + .82f * seed;
        break;
      case 39:
        u = x;
        v = y;
        w = 0;
        r = i % 2 == 0 ? .49f : .61f + .38f * seed;
        break;
      case 40:
        r = .09f + .91f * i / n;
        a = (i % 3) * tau / 3 + r * 5;
        u = cos(a) + j * .1f;
        v = sin(a) + j * .1f;
        w *= .13f;
        break;
      case 41:
        u = y * y * y;
        v = (13 * x - 5 * cos(2 * a) - 2 * cos(3 * a) - cos(4 * a) + 2) / 17;
        w = 0;
        break;
      case 42:
        double t = 10.0 * i / n;
        int b = (int) t;
        float f = (float) (t - b), l = b % 2 == 0 ? 1 : .43f;
        a = b * tau / 10;
        u = (1 - f) * l * sin(a) + f * (1.43f - l) * sin(a + tau / 10);
        v = (1 - f) * l * cos(a) + f * (1.43f - l) * cos(a + tau / 10);
        w = 0;
        break;
      case 43:
        u = x;
        v = y;
        w = 0;
        if (k == 1) {
          u = .57f * x;
          v = -.10f - .48f * Math.abs(y);
        }
        if (i % 9 == 2) {
          u = (i % 2 == 0 ? .36f : -.36f) + .065f * x;
          v = .32f + .1f * y;
        }
        break;
      case 44:
        r = .24f + .81f * Math.abs(sin(2 * a)) * (y > 0 ? 1 : .73f);
        u = x;
        v = y;
        w = 0;
        break;
      case 45:
        r = .69f + .26f * sin(5 * a);
        if (i % 7 == 0) r = .18f;
        u = x;
        v = y;
        w = 0;
        break;
      case 46:
        a = i % 6 * tau / 6;
        r = .1f + .9f * seed;
        float branch =
            i / 6 % 3 == 0 ? 0 : (i / 6 % 3 == 1 ? 1 : -1) * Math.max(0, r - .58f) * .67f;
        u = cos(a) - branch * sin(a);
        v = sin(a) + branch * cos(a);
        w = 0;
        break;
      case 47:
        r = .14f + .84f * Math.abs(sin(2 * a));
        u = x;
        v = y;
        w = 0;
        break;
      case 48:
        a = (i % 2 == 0 ? 1.02 : 1.55) + (i / (double) n) * (tau - 2 * (i % 2 == 0 ? 1.02 : 1.55));
        u = i % 2 == 0 ? cos(a) : .51f + .88f * cos(a);
        v = sin(a) * (i % 2 == 0 ? 1 : .85f);
        w = 0;
        break;
    }
    out[0] = r * u;
    out[1] = r * v;
    out[2] = r * w;
    if ((type>=34&&type<=48)&&Math.abs(w)<.0001f) out[2]+=(seed-.5f)*.035f;
  }
}
