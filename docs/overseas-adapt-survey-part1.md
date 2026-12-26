# Ellucian Banner 个人课表

在学校入口登录后，打开 Student Detail Schedule，使用“导入此页”。解析器读取课程详情表及其后面的上课时间表。每次遇到新的课程详情时，先结束上一门课程的匹配，避免缺表时把后续课程的时间分给前一门课。

## 格式依据

- 麦吉尔大学的 [minervaclient](https://github.com/minervaclient/minervaclient) 在 `minervaclient/sched_parse.py` 中处理个人课表。日期示例为 `Sep 04, 2023`。
- 圣玛丽大学的 [Self-Service](https://github.com/Glavin001/Self-Service) 在 `lib/getCoursesSchedule.js` 中读取包含课型列的时间表，日期示例为 `03-SEP-2014`。
- [banner-notifications](https://github.com/ralacher/banner-notifications) 用于了解 Banner 成绩页面。个人课表的字段依据来自前两项。

## 导入范围

解析器按上课日和起止日期计算每个星期几的首末周，以最早有效日期范围所在周的周一为第一周起点。分段授课时请在确认页核对开学日期。未确定时间的 TBA、候补、退课和无法确认的注册状态均跳过。每行上课安排单独解析，课程使用实际钟点。
