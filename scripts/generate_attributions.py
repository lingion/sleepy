#!/usr/bin/env python3
"""Render the reviewed attribution inventory into repository documentation."""
from pathlib import Path
import argparse
import json

ROOT = Path(__file__).resolve().parents[1]
LOCALES = {
    'values': ('依赖、素材与研究参考', ['源码移植与素材来源', '运行、构建与测试依赖', '运行时依赖', '日历与地理数据', '设计规范与官方资料', '液态玻璃调研', '厂商通知与小组件调研', '后台提醒可靠性调研'],
               '感谢以下项目的作者和维护者。各项的使用范围、证据记录与许可原文见仓库 ACKNOWLEDGEMENTS.md；调研条目不表示已集成。',
               '液态玻璃的背景模块（:kyant-backdrop）基于 SleepDown课程表 修改；原作者：xiaomanjun233；原项目：https://github.com/xiaomanjun233/SleepDown-Schedule 。SleepDown 自有内容采用非商业、源码可见许可 1.1，Kyant 原始代码（2.0.0 基线 bebb11a9）保留 Apache-2.0，本地修改包括 Android 构建配置与 Compose 版本适配。渲染模块（:liquid-glass-runtime）移植 FLClash 的着色器、光学、几何与底栏交互，Kotlin 与 AGSL 移植保留 GPL-3.0。Flutter 超椭圆算法移植保留 BSD-3-Clause。悬浮底栏、顶栏与玻璃控件自 2026-12 起运行于 NEORUAA/Glasmio 0.1.4（Apache-2.0，io.github.neoruaa.glasmio:glasmio-ui），通过 GlasmioChromeBridge 与背景、渲染模块配合。许可与第三方声明原文随应用分发。'),
    'values-zh-rTW': ('相依套件、素材與研究參考', ['原始碼移植與素材來源', '執行、建置與測試相依套件', '執行階段相依套件', '日曆與地理資料', '設計規範與官方資料', '液態玻璃調研', '廠商通知與小工具調研', '背景提醒可靠性調研'],
               '感謝以下專案的作者與維護者。各項使用範圍、證據記錄與授權原文見儲存庫 ACKNOWLEDGEMENTS.md；調研項目不表示已整合。',
               '本專案的液態玻璃由三條來源鏈構成。背景 backdrop 原始碼模組（:kyant-backdrop）基於 SleepDown課程表 修改；原作者：xiaomanjun233；原專案：https://github.com/xiaomanjun233/SleepDown-Schedule；SleepDown 自有內容採用非商業、原始碼可見授權 1.1，Kyant 原始碼（2.0.0 基線 bebb11a9）保留 Apache-2.0，本地修改包括 Android 建置接線與 Compose 版本適配。生產渲染 runtime（:liquid-glass-runtime）移植 FLClash 的著色器、光學、幾何與底欄互動，Kotlin 與 AGSL 移植保留 GPL-3.0。Flutter 超橢圓演算法移植保留 BSD-3-Clause。懸浮底欄、頂欄與玻璃控制項自 2026-12 起運行於 NEORUAA/Glasmio 0.1.4（Apache-2.0，io.github.neoruaa.glasmio:glasmio-ui），由 GlasmioChromeBridge 接線並繼續消費上述 backdrop 與 runtime。授權與第三方聲明原文隨應用程式分發。'),
    'values-en': ('Libraries, assets and research references', ['Source ports and assets', 'Runtime, build and test dependencies', 'Runtime dependencies', 'Calendar and geographic data', 'Design guidance and official documentation', 'Liquid glass research', 'Vendor notification and widget research', 'Background reminder reliability research'],
               'Thank you to the authors and maintainers of these projects. ACKNOWLEDGEMENTS.md in the repository records usage, evidence and license texts. Research references do not imply integration.',
               'The liquid glass in this project comes from three source chains. The backdrop source module (:kyant-backdrop) is modified from SleepDown Schedule by xiaomanjun233: https://github.com/xiaomanjun233/SleepDown-Schedule; SleepDown-owned content uses its source-available non-commercial license 1.1, original Kyant code (2.0.0 baseline bebb11a9) retains Apache-2.0, and local changes include Android build wiring and Compose version adaptation. The production rendering runtime (:liquid-glass-runtime) ports FLClash shaders, optics, geometry and dock interaction; the Kotlin and AGSL ports retain GPL-3.0, and the Flutter superellipse port retains BSD-3-Clause. Since 2026-12 the floating dock, top chrome and glass controls run on NEORUAA/Glasmio 0.1.4 (Apache-2.0, io.github.neoruaa.glasmio:glasmio-ui), wired through GlasmioChromeBridge and still consuming the backdrop and runtime above. Original license texts and third-party notices are bundled with the app.'),
    'values-ja': ('ライブラリ、素材、調査資料', ['移植コードと素材の出典', '実行・ビルド・テストの依存ライブラリ', '実行時依存ライブラリ', 'カレンダーと地理データ', 'デザイン指針と公式資料', 'リキッドグラスの調査', 'メーカー通知とウィジェットの調査', 'バックグラウンド通知の信頼性調査'],
               '各プロジェクトの作者とメンテナーに感謝します。利用範囲、根拠、ライセンス原文はリポジトリの ACKNOWLEDGEMENTS.md に記載しています。調査対象であることは組み込みを意味しません。',
               '本プロジェクトのリキッドグラスは三つのソースチェーンで構成されます。背景 backdrop ソースモジュール（:kyant-backdrop）は xiaomanjun233 の SleepDown Schedule を基に変更しています：https://github.com/xiaomanjun233/SleepDown-Schedule。SleepDown 独自の内容には非商用・ソース公開ライセンス 1.1 が適用され、Kyant の原コード（2.0.0 ベースライン bebb11a9）には Apache-2.0 が維持され、ローカルの変更は Android ビルド設定と Compose バージョン対応を含みます。本番レンダリング runtime（:liquid-glass-runtime）は FLClash のシェーダー、光学、ジオメトリ、ドック操作を移植しており、Kotlin・AGSL 移植には GPL-3.0、Flutter の超楕円アルゴリズム移植には BSD-3-Clause が維持されます。フローティングドック、トップクロームとガラスコントロールは 2026-12 以降 NEORUAA/Glasmio 0.1.4（Apache-2.0、io.github.neoruaa.glasmio:glasmio-ui）上で動作し、GlasmioChromeBridge で接続され、上記の backdrop と runtime を引き続き利用します。ライセンスと第三者声明の原文をアプリに同梱しています。'),
    'values-es': ('Bibliotecas, recursos y referencias', ['Código portado y recursos', 'Dependencias de ejecución, compilación y pruebas', 'Dependencias de ejecución', 'Datos de calendario y geografía', 'Guías de diseño y documentación oficial', 'Investigación sobre cristal líquido', 'Investigación de notificaciones y widgets', 'Fiabilidad de recordatorios en segundo plano'],
               'Gracias a los autores y responsables de estos proyectos. ACKNOWLEDGEMENTS.md documenta el uso, las pruebas de procedencia y las licencias. Una referencia de investigación no implica integración.',
               'El cristal líquido de este proyecto procede de tres cadenas de origen. El módulo de backdrop (:kyant-backdrop) se modificó a partir de SleepDown Schedule, de xiaomanjun233: https://github.com/xiaomanjun233/SleepDown-Schedule; el contenido propio de SleepDown utiliza su licencia no comercial de código visible 1.1, el código original de Kyant (línea base 2.0.0 bebb11a9) conserva Apache-2.0, y los cambios locales incluyen la configuración de Android y la adaptación de Compose. El runtime de renderizado (:liquid-glass-runtime) porta los sombreadores, la óptica, la geometría y la interacción del dock de FLClash; las adaptaciones a Kotlin y AGSL conservan GPL-3.0 y la de las superelipses de Flutter conserva BSD-3-Clause. Desde 2026-12 el dock flotante, la barra superior y los controles de cristal funcionan sobre NEORUAA/Glasmio 0.1.4 (Apache-2.0, io.github.neoruaa.glasmio:glasmio-ui), conectados mediante GlasmioChromeBridge y consumiendo el backdrop y el runtime anteriores. La aplicación incluye las licencias originales y los avisos de terceros.'),
}
# The protocol audit includes both indirect and negative research candidates.
for locale, label in {
    'values': '教务协议调研补充', 'values-zh-rTW': '教務協定調研補充',
    'values-en': 'Additional academic-system research', 'values-ja': '教務システム調査の補足',
    'values-es': 'Investigación adicional de sistemas académicos',
}.items():
    LOCALES[locale][1].append(label)
LOCALES['values-zh-rCN'] = LOCALES['values']


def evidence_link(path):
    file = Path(path)
    label = file.name
    if file.parent.name and file.name in {'README.md', 'build.gradle.kts', 'REUSE.md', 'attribution-candidates.json'}:
        label = f'{file.parent.name}/{file.name}'
    return f'[{label}]({path})'


def render(manifest):
    entries = manifest['entries']
    groups = manifest['groups']
    legacy = json.loads((ROOT / 'docs/attribution-audit/legacy-credits.json').read_text(encoding='utf-8'))
    contributors = '、'.join(['lingion'] + [c['title'] for c in legacy['contributors']])
    outputs = {}
    lines = ['# 引用来源与致谢', '',
             '感谢为 Sleepy 提供源码、数据、协议资料、设计参考和反馈的作者、维护者与使用者。', '',
             f'按 {manifest["audited_at"]} 的仓库基线 [`{manifest["baseline"]}`](https://github.com/lingion/sleepy/commit/{manifest["baseline"]}) 核对了 {len(entries)} 项来源。'
             '表格区分源码移植、构建与运行依赖、工具、数据和调研资料。调研记录包括未采用的方案。上游核验日期及方法见清单中各项的 `verification` 字段。', '',
             '[源码与素材](#源码移植与素材来源) · [依赖与工具](#运行构建与测试依赖) · [运行时依赖](#运行时依赖) · [数据](#日历与地理数据) · [教务调研](#教务协议调研补充) · [随包声明](#随包保留的许可与声明)', '',
             '## 源码来源声明', '', LOCALES['values'][3], '',
             'SleepDown 的历史获取修订未记录。2026-11-14 比对的 42 个运行时文件与 README 均与修订 `d02898140327796946f2b140cb3ca87390595810` 一致，详见 [UPSTREAM.json](third-party/kyant-backdrop/UPSTREAM.json)。'
             '定制部分的分发许可兼容性仍未确认。ChinaGeoJson 的 MIT 许可适用于仓库代码，DataV 数据的再分发授权仍待确认。', '',
             '## 贡献者与既有教务致谢', '',
             f'感谢 {contributors}，以及提供学校样本、真机测试、问题反馈、翻译和使用建议的同学。', '',
             '[完整贡献历史](https://github.com/lingion/sleepy/graphs/contributors)与[问题及反馈](https://github.com/lingion/sleepy/issues)保留持续更新的记录。dependabot 依赖维护记录见仓库提交历史。', '',
             f'感谢 WakeUp、WakeupSchedule_BUPT、拾光、[LumaSchedule](https://github.com/Junyxor/LumaSchedule) 和各校维护者。'
             f'另有 {len(legacy["foundational"])} 组跨校参考、{len(legacy["schools"])} 组逐校致谢和 {len(legacy["locales"])} 套语言声明。部分上游也在下文按实际用途列出。', '',
             '- [官网开源许可与致谢](https://sleepy.is-my.app/licenses/)',
             '- [历史学校、协议与六语言声明](docs/attribution-audit/legacy-credits.json)',
             '- [解析器来源说明](app/src/main/assets/PARSERS_NOTICE.json)',
             '- [拾光脚本许可](app/src/main/assets/third_party/shiguang/LICENSE-MIT.txt)',
             '- [学校及协议研究归档](docs/history/)',
             '- [WakeUp 目录引用记录](docs/wakeup-catalog-absorb-2026-10-28/attribution-candidates.json)', '',
             '## 清单维护', '',
             '来源表与随包文件清单来自 [ATTRIBUTIONS.json](app/src/main/assets/ATTRIBUTIONS.json)，贡献者与历史教务记录来自 [legacy-credits.json](docs/attribution-audit/legacy-credits.json)。'
             '修改后运行 `python scripts/generate_attributions.py` 生成本文，再运行 `python scripts/test_attributions.py` 检查链接、许可文件和官网导出。详见[核对与维护说明](docs/attribution-audit/verification.md)。', '',
             '许可证栏沿用上游声明或历史核验记录，未确认的条目不推定为可复用。项目名保留引用时的署名，链接指向已核实的迁移地址。', '']
    for group, label in zip(groups, LOCALES['values'][1], strict=True):
        lines += ['## ' + label, '', '| 项目与作者 | 许可记录 | 用途 | 本仓库依据 |', '| --- | --- | --- | --- |']
        for x in entries:
            if x['group'] != group: continue
            ev = '、'.join(evidence_link(p) for p in x['evidence'])
            project = x['project']
            if x['verification']['status'] == 'unverified':
                source = f'{project}（历史地址未确认）'
            else:
                source = f'[{project}]({x["url"]})'
                if x['verification']['status'] == 'archived-evidence' and x['kind'] == 'research':
                    source += '（历史记录，未确认可访问）'
            cells = [f'{source}，{x["author"]}', x['license'], x['usage'], ev]
            lines.append('| ' + ' | '.join(c.replace('|', '\\|').replace('\n', ' ') for c in cells) + ' |')
        lines.append('')
    lines += ['## 厂商与平台资料', '',
              '[完整平台资料引用索引](docs/attribution-audit/platform-sources.md)逐条链接到现有仓库中的研究记录，覆盖 Android、Apple、华为、荣耀、小米、OPPO、一加、realme、vivo、魅族、三星及相关社区资料。索引保留历史出处，不宣称所有页面目前可访问。', '',
              '[液态玻璃原始研究来源](docs/attribution-audit/glass-research-sources.md)保留 Apple 设计指导、AOSP 模糊处理与 Kyant 文档。', '',
              '[后台提醒调研](docs/architecture/migration-cource-reminder-reliability.md)还记录了下列简称，原始资料不足以确定唯一仓库或许可。感谢这些项目的维护者。', '',
              '、'.join(manifest['unresolved_names']), '',
              '## 随包保留的许可与声明', '',
              '以下文件位于 Android assets 中，随应用分发。SleepDown 第三方声明保留上游原文，描述的是上游项目的依赖范围，不表示 Sleepy 引入了其中的全部依赖。', '']
    lines += [f'- [{Path(n["path"]).name}](app/src/main/assets/{n["path"]})' for n in manifest['notices']]
    lines += ['', '更多出处见 [Kyant 模块](third-party/kyant-backdrop/README.md)、[FLClash 许可](third-party/notices/FLClash-GPL-3.0.txt)和[地理数据出处](app/src/main/assets/school_city_boundaries.source.json)。', '']
    outputs[ROOT / 'ACKNOWLEDGEMENTS.md'] = '\n'.join(lines)
    return outputs


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--check', action='store_true')
    args = parser.parse_args()
    manifest = json.loads((ROOT / 'app/src/main/assets/ATTRIBUTIONS.json').read_text(encoding='utf-8'))
    stale = []
    for path, content in render(manifest).items():
        if args.check:
            if not path.exists() or path.read_text(encoding='utf-8') != content: stale.append(str(path.relative_to(ROOT)))
        else:
            path.write_text(content, encoding='utf-8')
    if stale:
        raise SystemExit('Attribution outputs are stale: ' + ', '.join(stale))
    print(f'Attributions {"verified" if args.check else "generated"}: {len(manifest["entries"])} entries.')


if __name__ == '__main__':
    main()
