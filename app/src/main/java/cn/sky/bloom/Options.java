package cn.sky.bloom;

import android.app.*;
import android.content.*;
import android.graphics.drawable.GradientDrawable;
import android.os.*;
import android.view.*;
import android.widget.*;

public class Options extends Activity {
  static String[] labels = {
    "花型", "编排", "水平距离", "配色", "燃放节奏", "拖尾", "音效", "风向", "取景", "方向校正", "镜像", "绽放直径", "火星粗细", "水平范围",
    "仰角"
  };
  static String[][] choices = {
    {"随机混合", "牡丹", "金柳", "双环", "闪烁菊", "椰树"},
    {"单发", "三联", "盛典"},
    {"200 米", "300 米", "450 米"},
    {"缤纷", "香槟金", "冰蓝", "绯红", "青绿"},
    {"舒缓", "标准", "密集"},
    {"短", "标准", "悠长"},
    {"关闭", "轻声", "标准"},
    {"无风", "向左", "向右"},
    {"完整画面", "铺满屏幕"},
    {"自动", "顺时针 90°", "旋转 180°", "逆时针 90°"},
    {"关闭", "左右翻转"},
    {"5 号 · 150 米", "8 号 · 250 米", "10 号 · 280 米", "20 号 · 450 米"},
    {"纤细 · 0.90×", "原版 · 1.00×", "自然 · 1.35×", "丰厚 · 1.60×", "浓烈 · 1.85×"},
    {"正前方", "90° 扇形", "180° 半环", "360° 环绕", "360° 环绕＋头顶"},
    {"随距离自动", "60° 高空", "75° 近顶", "90° 正上方"}
  };
  static int[] def = {0, 1, 1, 0, 1, 1, 2, 0, 0, 0, 0, 2, 2, 4, 0};

  static int[] load(Context c) {
    int[] a = def.clone();
    for (int i = 0; i < a.length; i++)
      a[i] = c.getSharedPreferences("show", 0).getInt("k" + i, a[i]);
    return a;
  }

  static GradientDrawable bg(int color, float r) {
    GradientDrawable g = new GradientDrawable();
    g.setColor(color);
    g.setCornerRadius(r);
    return g;
  }

  int dp(int n) {
    return Math.round(getResources().getDisplayMetrics().density * n);
  }

  TextView row(String s, int size, int color) {
    TextView t = new TextView(this);
    t.setText(s);
    t.setTextSize(size);
    t.setTextColor(color);
    t.setGravity(19);
    t.setPadding(dp(18), dp(16), dp(18), dp(16));
    return t;
  }

  public void onCreate(Bundle b) {
    super.onCreate(b);
    ScrollView scroll = new ScrollView(this);
    scroll.setBackgroundColor(0xff0d101c);
    LinearLayout box = new LinearLayout(this);
    box.setOrientation(1);
    box.setPadding(dp(16), dp(44), dp(16), dp(48));
    scroll.addView(box);
    setContentView(scroll);
    box.addView(row("烟花设置", 30, -1));
    box.addView(row("想站在烟花下方，选「360° 环绕＋头顶」。固定仰角时，水平距离由高度和角度计算。", 14, 0xffaeb7cb));
    int[] a = load(this);
    for (int i : new int[] {12, 13, 14, 0, 11, 2, 1, 3, 4, 5, 6, 7, 8, 9, 10}) {
      final int j = i;
      TextView t = row("", 17, -1);
      if (i >= 12) t.setTextSize(16);
      t.setBackground(bg(i >= 12 ? 0xff293249 : 0xff1c2132, dp(16)));
      LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2);
      p.bottomMargin = dp(7);
      box.addView(t, p);
      Runnable refresh = () -> t.setText(labels[j] + "　 " + choices[j][a[j]] + "  ›");
      refresh.run();
      t.setOnClickListener(
          v ->
              new AlertDialog.Builder(this)
                  .setTitle(labels[j])
                  .setSingleChoiceItems(
                      choices[j],
                      a[j],
                      (d, k) -> {
                        a[j] = k;
                        getSharedPreferences("show", 0).edit().putInt("k" + j, k).apply();
                        refresh.run();
                        d.dismiss();
                      })
                  .show());
    }
    TextView done = row("完成", 18, 0xff191322);
    done.setGravity(17);
    done.setBackground(bg(0xffffcb88, dp(32)));
    done.setOnClickListener(v -> finish());
    box.addView(done);
  }
}
