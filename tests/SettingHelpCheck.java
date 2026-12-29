package cn.sky.bloom;

import java.util.HashSet;

class SettingHelpCheck {
  public static void main(String[] args) {
    int[] options = new int[Show.ASCENT_COLOR_KEY+1];
    HashSet<Integer> seen = new HashSet<>();
    for (int key : SettingHelp.ORDER) {
      if (!seen.add(key)) throw new AssertionError("duplicate visible setting " + key);
      String help = SettingHelp.describe(key, options);
      if (help.length() < 15) throw new AssertionError("missing setting explanation " + key);
    }
    for (int key = 0; key <= Show.ASCENT_COLOR_KEY; key++) {
      if ((key != 16 && key != 17 && key != 61 && key != 62 && key != ArtDistance.MIN && key != ArtDistance.MAX) != seen.contains(key))
        throw new AssertionError("incorrect visible setting list " + key);
    }
    String regular = SettingHelp.describe(1, options);
    options[15] = 4;
    if (regular.equals(SettingHelp.describe(1, options))
        || !SettingHelp.describe(1, options).contains("疏朗"))
      throw new AssertionError("region layout help did not update");
    options[14] = 2;
    if (!SettingHelp.describe(2, options).contains("随距离自动"))
      throw new AssertionError("disabled range lacks recovery instructions");
    if (!SettingHelp.describe(19, options).contains("只在点火录像期间"))
      throw new AssertionError("microphone privacy guidance missing");
    System.out.println("All 65 visible settings explained; dependent help verified");
  }
}
