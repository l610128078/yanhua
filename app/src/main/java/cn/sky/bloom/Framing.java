package cn.sky.bloom;

final class Framing {
  final int width, height;
  final float fx, fy;
  final float[] corners = new float[16];

  Framing(int w, int h, int cw, int ch, int rotation, float focal, boolean fill, boolean mirror) {
    boolean side = rotation % 180 != 0;
    int sw = side ? ch : cw, sh = side ? cw : ch;
    float scale =
        fill ? Math.max(w / (float) sw, h / (float) sh) : Math.min(w / (float) sw, h / (float) sh);
    width = fill ? w : Math.round(sw * scale);
    height = fill ? h : Math.round(sh * scale);
    fx = 2 * focal * scale / width;
    fy = 2 * focal * scale / height;
    int i = 0;
    for (int y = -1; y <= 1; y += 2)
      for (int x = -1; x <= 1; x += 2) {
        float dx = x * width / (2 * scale) * (mirror ? -1 : 1), dy = y * height / (2 * scale);
        float u = rotation == 90 ? -dy : rotation == 270 ? dy : rotation == 180 ? -dx : dx;
        float v = rotation == 90 ? dx : rotation == 270 ? -dx : rotation == 180 ? -dy : dy;
        corners[i++] = x;
        corners[i++] = y;
        corners[i++] = .5f + u / cw;
        corners[i++] = .5f + v / ch;
      }
  }

  // Ask the camera for detail first. The remainder is a centered texture crop.
  static float cameraZoom(float target,float min,float max){
    return Math.max(min,Math.min(max,target));
  }
  static float cropZoom(float target,float delivered){
    // A lens still zoomed in cannot supply pixels outside its current frame.
    return Math.max(1f,target/delivered);
  }
  // Compare horizontal field of view, not focal length alone: sensors differ in size.
  static float lensRatio(float focal,float width,float reference){
    float r=focal/width/reference;
    return Float.isFinite(r)&&r>=.15f&&r<=20f?r:1;
  }
  static float limit(float strongest,float supported){
    return Math.max(4,Math.min(10,Math.min(supported,strongest*1.04f)));
  }
  static float detail(float ratio,float nativeRatio){
    float t=Math.max(0,Math.min(1,(ratio-1)/1.5f));
    float crop=ratio/Math.max(.15f,nativeRatio);
    float rolloff=Math.max(0,Math.min(1,(crop-2.5f)/1.5f));
    return t*t*(3-2*t)*(1-.25f*rolloff*rolloff);
  }

  // Camera2 producers can already include a quarter turn. Retain the buffer
  // crop, but apply sensor orientation only once in the quad above.
  static void zoom(float[] t, float factor) {
    float k = 1f / factor;
    t[12] += t[0] * (1 - k) * .5f;
    t[13] += t[5] * (1 - k) * .5f;
    t[0] *= k;
    t[5] *= k;
  }

  static void normalize(float[] t) {
    float sx = Math.abs(t[0]) + Math.abs(t[4]), sy = Math.abs(t[1]) + Math.abs(t[5]);
    float cx = t[12] + .5f * (t[0] + t[4]), cy = t[13] + .5f * (t[1] + t[5]);
    t[0] = sx;
    t[4] = t[1] = 0;
    t[5] = -sy;
    t[12] = cx - .5f * sx;
    t[13] = cy + .5f * sy;
  }
}
