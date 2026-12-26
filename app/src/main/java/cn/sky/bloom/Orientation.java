package cn.sky.bloom;

import android.app.Activity;
import android.content.pm.ActivityInfo;

final class Orientation {
  static final String KEY = "screenMode";
  static int selected(Activity activity) {
    int mode = activity.getSharedPreferences("show", 0).getInt(KEY, 0);
    return mode == 1 || mode == 2 ? mode : 0;
  }

  static void apply(Activity activity, boolean recording) {
    int mode = selected(activity);
    int request = recording ? ActivityInfo.SCREEN_ORIENTATION_LOCKED
        : mode == 1 ? ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        : mode == 2 ? ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        : ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED;
    if (activity.getRequestedOrientation() != request) activity.setRequestedOrientation(request);
  }
}
