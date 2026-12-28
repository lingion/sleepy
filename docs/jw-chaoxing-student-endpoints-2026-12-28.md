# 超星综合教务：学生端课表接口核对

核对日期：2026 年 12 月 28 日。范围是课表页与课程数据两个接口在教师端路径和学生端路径上的差异。

## 触发问题

吉林工商学院的教务系统对学生账号请求 `/admin/pkgl/xskb/queryKbForGrdb` 返回 HTTP 400，正文为 `Student Access Denied`。导入脚本原先只在返回 404 或网页时才改走其他接口，因此在第一步就中止，没有请求学生端接口。

## 公开实现的对照

下列内容只用于核对接口路径和参数，没有复制代码。

| 来源 | 课表页 | 课程数据 |
| --- | --- | --- |
| ShiGuangSchedule/shiguang_warehouse（通用脚本及六所学校） | `/admin/pkgl/xskb/queryKbForXsd` | `/admin/xsd/pkgl/xskb/sdpkkbList` |
| ShiGuangSchedule/shiguang_warehouse（WBU） | `/admin/xsd/pkgl/xskb/queryKbForXsd` | `/admin/xsd/pkgl/xskb/sdpkkbList` |
| Kelejun/XATUHelper | `/admin/pkgl/xskb/queryKbForXsd` | `/admin/xsd/pkgl/xskb/sdpkkbList` |
| HaoZai000/edu-ai-dock | `/admin/xsd/pkgl/xskb/queryKbForXsd` | `/admin/xsd/pkgl/xskb/sdpkkbList` |
| tabew/hbut-jw-bot-plugin | `/admin/xsd/pkgl/xskb/queryKbForXsd` | `/admin/xsd/pkgl/xskb/sdpkkbList` |
| annoc/AISchedule | `/admin/pkgl/xskb/queryKbForXsd` | `/admin/pkgl/xskb/sdpkkbList` |

两种路径都有学校在用，所以两种都要尝试。

## 采用的处理

1. 先请求 `queryKbForGrdb`，能用的学校行为不变。
2. 该接口缺失、返回网页或明确拒绝学生时，请求课表页取参数，再请求 `sdpkkbList`。
3. 明确拒绝学生时先试学生端路径，其他情况先试原路径。
4. 其他 HTTP 400、登录失效和网络错误仍按错误报告，不会改走其他接口。

学生端是否存在等价的 `queryKbForGrdb`，没有来源可以证实，因此没有使用。

## 验证边界

`node tools/test-chaoxing-fetch.js` 用离线响应覆盖上述分支。没有使用真实学校账号验证，吉林工商学院学生端接口的实际返回仍需用户导入一次确认。
