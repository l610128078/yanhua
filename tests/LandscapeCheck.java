package cn.sky.bloom;

class LandscapeCheck {
  public static void main(String[] args) {
    for (int rotation : new int[]{90, 270}) {
      for (int sensor : new int[]{90, 270}) {
        for (int width : new int[]{1920, 2400, 2560}) {
          for (boolean fill : new boolean[]{true, false}) {
            Framing f = new Framing(width, 1080, 1280, 960,
                (sensor + 360 - rotation) % 360, 960, fill, false);
            int[] size = ScreenLayout.recordSize(f.width, f.height);
            if (size[0] <= size[1]) throw new AssertionError("portrait recording");
            if (Math.abs(size[0] * (double) f.height / size[1] / f.width - 1) > .03)
              throw new AssertionError("video aspect");
            if (fill && (f.width != width || f.height != 1080))
              throw new AssertionError("landscape fill");
          }
        }
      }
    }
    System.out.println("Landscape preview and recording passed on both sides.");
  }
}
