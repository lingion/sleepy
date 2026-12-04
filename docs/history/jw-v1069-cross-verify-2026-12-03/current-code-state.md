# 当前代码状态

基线：`v1.0.68`（`b0667c896`）。候选：`d6b13e62e`。

## 解析器入口

- 静态脚本：`JwScriptJson.kt`、`JwScriptSource.kt`、`JwScriptMask.kt`、`JwClassicEamsParser.kt`、`JwPostgradSchoolParser.kt`、`JwThuScriptParser.kt`
- ECUPL：`JwEcuplParser.kt`、`JwEcuplScriptParser.kt`、`JwSourcePeriods.kt`
- 本科 HTML：`JwUndergradHtmlParser.kt`
- 目录生成：`scripts/generate_school_catalog.py`、`app/src/main/assets/schools.json`

## 目录实物

v1.0.69 的 `schools.json` 有 2890 行，所有目录行都有 URL。状态为 supported 353、grad_supported 3、unverified 2482、grad_unverified 51。目录使用 116 个协议类型。九个新增有入口条目都保持未验证状态。

## 测试证据

本轮实际执行：

```text
./gradlew :app:testDebugUnitTest --tests JwStaticScriptIdentifierRenameTest --tests JwLegacyScriptBindingTest --tests JwEcuplRenamedScriptIdentifiersTest --tests JwEcuplMixedSourcePeriodsTest --tests JwUndergradHtmlContainerRenameTest --tests JwSixDeclaredProtocolRoutingTest
BUILD SUCCESSFUL

python3 scripts/test_declared_protocol_routes.py
Ran 4 tests in 0.407s
OK
```

归属清单在加入 Glasmio 条目后执行 `python3 scripts/test_attributions.py`，6 个测试通过。
