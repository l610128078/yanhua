# 天幕烟花 1.2

在 Android Studio 中打开 Sky 目录。构建环境为 Android SDK 35、JDK 17、Gradle 8.9。使用 gradle :app:assembleDebug 构建自签名调试包。自行编译的签名与预览安装包不同。项目不含签名私钥。

Android 10 以上竖屏使用。打开后允许相机权限，夜晚将镜头对准空旷天空，点火时的水平方向决定燃放方位，按提示调整仰角。再次点按结束，确认保存后在相册或 Movies/SkyBloom 中查看。单段最多 180 秒，切换后台会停止拍摄。长按桌面图标或使用相机页的设置。近距离和盛典模式可能使部分烟花超出取景框。

Camera2 和 OpenGL ES 2.0 同时输出预览和编码画面。按镜头参数估算视场角，使用旋转矢量与相机时间戳匹配。模拟距离并非地理定位。姿态会有漂移，没有平移定位、建筑遮挡或天空分割。部分机型存在镜头畸变、延迟或视频编码尺寸限制。未配备姿态传感器时画面相对手机固定。仅生成烟花声音，不采集环境声。

音效已包含在 assets 中。声源授权和重建流程见下方。tests/Check.java 与 app/src/main/java/cn/sky/bloom/Show.java 可单独用 javac -d out 一起编译后运行 java -cp out cn.sky.bloom.Check。测试用的 Sound 替身只用于桌面测试。Preview.java 记录离线演示的点数据与音效事件。

## 1.1 更新
默认完整显示相机取景，优先 1280×960 后置流。方向校正默认自动，关闭镜像。先提取 SurfaceTexture 变换中的有效裁切，再根据传感器与屏幕方向旋转一次。铺满屏幕会居中裁切，不改变比例。相册中的视频仅保留取景区。FramingCheck.java 和 Framing.java 可用 javac 一起编译，再运行 cn.sky.bloom.FramingCheck 验证旋转、镜像、裁切和四角坐标。

## 现场音效来源
- Kamakura underwater fireworks 2.webm（CC0 1.0），下载为 ref4.webm。https://commons.wikimedia.org/wiki/File:Kamakura_underwater_fireworks_2.webm
- Fireworks.ogg（PDSounds，公有领域），下载为 ref0.ogg。https://commons.wikimedia.org/wiki/File:Fireworks.ogg

在上述两个文件所在目录运行 python /path/to/Sky/sound.py 即可从录音截取、滤波、混音并输出 PCM。需要 FFmpeg、NumPy、SciPy。安装包和预览只使用截取的现场音效。现场录音有少量背景声。烟花为独立程序化渲染，未嵌入参考视频画面。

## 1.2 比例与取景
礼花高度与绽放直径参考日本烟火协会《花火入门》第 17 页，https://www.hanabi-jpa.jp/booklet2026/pageindices/index19.html 。5、8、10、20 号的代表高度依次约为 200、280、300、450 米，代表直径约为 150、250、280、450 米。实际花型、下坠和火星熄灭会改变轮廓。默认 10 号，水平距离 300 米，模拟机位高 1.5 米，主花中心仰角约 45°。按传感器和镜头参数估算投影，不强制把花朵缩入屏幕。升空过程采用演出节奏，音效按声源距离延迟。

预览和录像均支持在取景区双指缩放，默认 1.25 倍，点左上角倍率回到 1 倍。超过 1 倍使用居中数字裁切，最高 4 倍。Android 11 及以上且逻辑后摄开放小于 1 倍变焦时可缩到设备支持的下限。可转动手机查看取景框外的部分，或把水平距离设为 450 米。视频只保存当时的取景范围。离线演示为单发牡丹、300 米、10 号，模拟缩放与转动手机。
