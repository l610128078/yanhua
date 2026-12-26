# 天幕烟花 · SkyBloom

用 Android 后置相机拍一场虚拟烟花。点火后转动手机，烟花留在原来的方向。双指缩放查看细节，再点一次结束，选择是否把画面和烟花声保存到相册。

**Android 10+ · Java · Camera2 · OpenGL ES 2.0 · 离线运行**

[下载 v1.4 签名 APK](https://github.com/l610128078/yanhua/raw/main/downloads/SkyBloom-1.4.apk) · [带声音的离线演示](https://github.com/l610128078/yanhua/raw/main/downloads/SkyBloom-1.4-Preview.mp4) · [项目交接与验收](HANDOVER.md) · [版本记录](CHANGELOG.md)

## 第一次使用

1. 允许相机权限，竖屏对准夜空。根据提示调整仰角，点火时的水平方向决定首发位置。
2. 默认模拟水平距离 300 米、直径 280 米的 10 号礼花。大花可以超出屏幕。捏合缩小，点左上角回到 1 倍，或转动手机看边缘。
3. 再次点按结束，选择保存或放弃。相册路径为 Movies/SkyBloom。最长录制 180 秒，视频不包含按钮或麦克风录音。
4. 点右上角设置，或长按应用图标进入烟花设置。可调花型、编排、尺寸、距离、颜色、节奏、拖尾、音量、风向及相机校正。

## 看成片的烟花

演示采用「方圆 1200 米 / 360° 环绕＋头顶 / 盛典 / 密集 / 10 号」。用 1 倍、仰角约 20° 看远处低空连发，水平转动看不同区域，再抬头看主花。默认使用 1200 米、热闹、标准节奏。手机负载偏高时可选「疏朗」或缩小方位。

燃放半径按你与每朵花中心的水平距离计算，可选 300、500、800、1200、1600 米。主花距离受半径限制，配花在不同距离和高度错开升空。关闭半径可恢复原编排。

## 看头顶和四周

默认选择 **360° 环绕＋头顶**。先朝前上方约 45° 看第一朵，再抬头看正上方，转身能看见其他方向错时绽放。想专看头顶，选「正前方」加「90° 正上方」。固定仰角会按高度反算距离，要用距离控制构图请选择「随距离自动」。

火星粗细可调 0.90× 至 1.85×，默认 1.35×。想看更饱满的金色拖尾，试试金柳、1.60×、悠长。粗细不改变烟花直径。戴耳机能更清楚地听到左右方向和爆响后的回声。

演示使用模拟姿态和深色背景。应用按传感器估算相对方向，暂不识别建筑物遮挡、行走位移或实际地理坐标。若要拍全景，优先尝试 450 米、完整画面、1 倍。

## 开发

用 Android Studio 打开仓库根目录。建议 JDK 17、SDK Platform 35，使用仓库里的 Gradle 8.9 Wrapper。Windows PowerShell 可执行 `.\gradlew.bat :app:assembleDebug`。

```bash
git clone https://github.com/l610128078/yanhua.git
cd yanhua
bash scripts/check.sh
./gradlew :app:assembleDebug
```

调试包在 `app/build/outputs/apk/debug/`，签名与上面的下载包不同。保留旧版时请在另一台测试机上使用调试包。覆盖升级、离线构建、密钥保管与排错见 [HANDOVER.md](HANDOVER.md)。

## 仓库约定

- [提交问题](https://github.com/l610128078/yanhua/issues/new/choose)时请附机型、Android 版本与复现步骤，并遮盖隐私。
- [Android 构建](https://github.com/l610128078/yanhua/actions/workflows/android.yml)配置为主分支推送、PR 和手动触发。CI 仅生成调试包。
- [文件校验值](SHA256SUMS)对应 v1.2 至 v1.4 下载文件。源码、音频来源见 [交接文档](HANDOVER.md#资源与权限)。
- 项目源码尚未指定对外授权协议。音效与 Gradle Wrapper 按各自来源条款使用。
