# Stud.IP 个人课表

在个人课表页选择学期后导入。应用读取当前用户、所选学期的授课日期和该学期的课表。学校必须开放相应的 REST 接口，并允许当前登录会话访问。

## 协议依据

[Stud.IP 源码镜像](https://github.com/tleilax/studip-trunk) 中的 `app/routes/Schedule.php` 按星期返回课程，`app/models/calendar/schedule.php` 使用从周一开始的零基列号。即使响应缺少周一，键 `1` 仍表示周二。`app/routes/Semester.php` 提供 `seminars_begin` 和 `seminars_end`。导入按德国当地日期计算周次。

接口返回典型周，导入后需核对隔周课、临时停课和节假日。缺少授课期或学期不匹配时，无法确定对应周次。

## 相关资料

[Stud.IP-App](https://github.com/tareksander/Stud.IP-App)、[StudIPAndroidApp](https://github.com/elan-ev/StudIPAndroidApp) 和 [stud-ip-scraper](https://github.com/RedstoneMedia/stud-ip-scraper) 提供客户端实现参考。[接口文档译本](https://github.com/nod3zer0/studip-docs-translated) 的许可尚未确认。实际字段以服务端路由和数据模型为准。
