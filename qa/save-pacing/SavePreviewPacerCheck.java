package cn.sky.bloom;
public final class SavePreviewPacerCheck {
  static void check(boolean v) { if (!v) throw new AssertionError(); }
  public static void main(String[] args) {
    for (int hz : new int[]{5, 10, 15, 24, 30, 60, 120}) {
      SavePreviewPacer p = new SavePreviewPacer();
      int drawn = 0;
      for (int i = 0; i < hz * 75; i++) {
        long t = i * 1_000_000_000L / hz;
        if (!p.skip(true, t)) drawn++;
      }
      check(drawn <= 750 && drawn >= Math.min(hz, 7) * 75);
      if (hz <= 10) check(drawn == hz * 75);
      for (int i = 0; i < 900; i++) check(!p.skip(false, 0));
      check(!p.skip(true, 0));
      check(p.skip(true, 99_999_999));
      check(!p.skip(true, 100_000_000));
      check(!p.skip(true, 1));
      check(!p.skip(false, 0));
      check(!p.skip(true, 2));
      System.out.println(hz + " Hz: idle preview " + drawn + "/" + (hz*75));
    }
  }
}
