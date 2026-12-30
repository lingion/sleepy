# Glasmio 图标裁剪

`shrink.py`、`test_shrink.py` 和 `glasmio-0.1.6.txt` 来自
[XiaoTong6666/uihelper 的 74d039b](https://github.com/XiaoTong6666/uihelper/tree/74d039b4b544a284ee8f08f6e09eb48abf8ae941/gradle/sfcompose)，
按上游 [Apache-2.0](../../app/src/main/assets/third_party/notices/Kyant-Backdrop-Apache-2.0.txt) 声明保留。
Sleepy 在脚本和测试中增加了输入、输出目录重叠检查。输出目录会在重新生成前清空，须使用独立的构建目录。
构建无需检出 Duck 或载入 uihelper 运行库。

Glasmio 0.1.7 的 SFCompose 图标归档与上游保留清单中记录的 0.1.6 索引指纹一致。
Debug 保留完整归档。Release 和 Benchmark 扫描应用源码和资源，在合并后的 assets 中保留库内符号、应用引用的符号以及对应的语言和 RTL 变体。
动态生成的名称需在 `app/src/main/assets/glasmio/sfcompose-keep/sleepy.txt` 中每行声明一个名称或匹配模式。

升级 Glasmio 时运行 `python third-party/uihelper-sfcompose/test_shrink.py` 和
`./gradlew :app:shrinkReleaseGlassSymbols`。如果归档指纹变化，请核对上游保留清单及格式后再更新。
