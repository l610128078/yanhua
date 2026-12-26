# 天幕烟花 · SkyBloom

用 Android 后置相机拍一场虚拟烟花。点火后转动手机，烟花留在原来的方向。双指缩放查看细节，再点一次结束，选择是否把画面和烟花声保存到相册。

**Android 10+ · Java · Camera2 · OpenGL ES 2.0 · 离线运行**

[下载 v1.2 签名 APK](https://github.com/l610128078/yanhua/raw/main/downloads/SkyBloom-1.2.apk) · [带声音的离线演示](https://github.com/l610128078/yanhua/raw/main/downloads/SkyBloom-1.2-Preview.mp4) · [项目交接与验收](HANDOVER.md) · [版本记录](CHANGELOG.md)

## 第一次使用

1. 允许相机权限，竖屏对准夜空。根据提示调整仰角，点火时的水平方向决定燃放位置。
2. 默认模拟水平距离 300 米、直径 280 米的 10 号礼花。大花可以超出屏幕。捏合缩小，点左上角回到 1 倍，或转动手机看边缘。
3. 再次点按结束，选择保存或放弃。相册路径为 Movies/SkyBloom。最长录制 180 秒，视频不包含按钮或麦克风录音。
4. 点右上角设置，或长按应用图标进入烟花设置。可调花型、编排、尺寸、距离、颜色、节奏、拖尾、音量、风向及相机校正。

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
- [文件校验值](SHA256SUMS)固定对应 v1.2 下载文件。源码、音频来源见 [交接文档](HANDOVER.md#资源与权限)。
- 项目源码尚未指定对外授权协议。音效与 Gradle Wrapper 按各自来源条款使用。
