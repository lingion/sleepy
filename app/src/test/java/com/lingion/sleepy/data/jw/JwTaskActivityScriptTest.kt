package com.lingion.sleepy.data.jw

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Test

/** TaskActivity 脚本课表:变量名、声明方式和空白任意变化,课程字段不变;注释、字符串和无关赋值不产生课程。 */
class JwTaskActivityScriptTest {

    private fun best(type: String, source: String) = JwParserRegistry.selectBest(source, type).first
    private fun resource(path: String) = javaClass.classLoader!!.getResource(path)!!.readText()

    private fun rename(source: String, vararg names: String) = names.foldIndexed(source) { i, text, name ->
        text.replace(Regex("\\b${Regex.escape(name)}\\b"), "变量_$i")
    }

    // ---- 经典树维 ----

    private val classic = """
        var table0 = new CourseTable(2026,84);
        var unitCount = 13;
        var actTeachers = [{id:1,name:"甲老师"},{id:2,name:"乙老师"}];
        var courseNameLessonNo = "实验(甲),专题";
        activity = new TaskActivity(ids.join(','),names.join(','),"C1",this.courseNameLessonNo,"R1","A;101","0101");
        index = 2 * unitCount + 11;
        table0.activities[index][0] = activity;
        index = 2 * unitCount + 12;
        table0.activities[index][1] = activity;
        table0.marshalTable();"""

    @Test
    fun `classic EAMS result survives renamed bindings and lexical changes`() {
        val renamed = rename(classic, "table0", "unitCount", "actTeachers", "courseNameLessonNo", "activity", "index")
        val spaced = classic.replace("new TaskActivity(", "new /* note */ TaskActivity (\n")
            .replace("unitCount = 13;", "unitCount = /*stride*/\n 13\n")
            .replace("index = 2 * unitCount + 11", "index = /*slot*/ 2 *\n unitCount +\n 11")
        val expected = listOf(1, 3).map { JwCourse("实验(甲),专题", "A;101", "甲老师/乙老师", 3, 12, 13, it, it) }
        for (script in listOf(classic, renamed, renamed.replace("var ", "let "), renamed.replace("var ", "const "), spaced)) {
            assertEquals(script, expected, best("classic_eams", "<script>$script</script>"))
        }
    }

    @Test
    fun `classic EAMS ignores examples and stops at marshalTable`() {
        val regexTask = """new TaskActivity("T","王","C","假课","R","A","01")"""
        for (page in listOf(
            "<pre>$classic</pre>",
            "<script>/*$classic*/</script>",
            "<script>const example=${JSONObject.quote(classic)};</script>",
            "<script>const stride=12;const pattern=/$regexTask/;slot=0*stride+0;table.marshalTable();</script>",
        )) assertEquals(page, emptyList<JwCourse>(), JwClassicEamsParser(page).generateCourseList())
        val source = """<script>var unitCount = 12;
            activity = new TaskActivity("1","王","C1","课程","R1","A","01");
            index = 0 * unitCount + 0;
            table0.marshalTable(2,1,20);
            menu = 6 * unitCount + 5;</script>"""
        assertEquals(listOf(JwCourse("课程", "A", "王", 1, 1, 1, 1, 1)), best("classic_eams", source))
    }

    @Test
    fun `classic EAMS reads school captures but not fragments without a period matrix`() {
        assertEquals(
            (1..18).map { JwCourse("思想道德与法治(tb1130012.04)", "b201(南校区)", "张老师", 3, 1, 1, it, it) },
            best("classic_eams", resource("jw/fixtures/classic_eams/nwupl-task-activity.html")),
        )
        // 立信片段的 table0 是空对象:没有学期起点和节次表,不得猜周次和节次。
        assertEquals(emptyList<JwCourse>(),
            JwClassicEamsParser(resource("jw/fixtures/classic_eams/lixin-new-activity.html")).generateCourseList())
        val nankai = resource("jw/fixtures/classic_eams/nankai-course-table-action.html")
        val expected = JwClassicEamsParser(nankai).generateCourseList()
        assertEquals(35, expected.size)
        val renamed = rename(nankai, "unitCount", "index", "actTeachers", "actTeacherName", "table0")
            .replace("南开大学 综合教务管理系统", "教学服务")
        assertEquals(expected, best("classic_eams", renamed))
    }

    @Test
    fun `teacher expressions resolve to the referenced array`() {
        val staff = """const staff=[{name:"甲老师"},{name:"乙老师"}];"""
        val loop = "const staffNames=[];for (let k=0;k<staff.length;k++) { staffNames.push(staff[k].name); }"
        for ((declarations, teachers) in listOf(
            "const menu=[1,2];" to "\"甲老师/乙老师\"",
            staff + loop to "staffNames.join(',')",
            "$staff const staffNames=[\"甲老师\",\"乙老师\"];" to "staffNames.join(',')",
            staff to "staff.map(p => p.name).join(',')",
        )) {
            val html = """<script>const slots=13, courseTitle="实验,甲"; $declarations const other=[{name:"无关菜单"}];
                event = new TaskActivity("T",$teachers,"C",courseTitle,"R","A101","01");
                slot = 2 * slots + 11; timetable.activities[slot].push(event);
                slot = 2 * slots + 12; timetable.activities[slot].push(event);
                timetable.marshalTable(1,1,2);</script>"""
            assertEquals(teachers, listOf(JwCourse("实验,甲", "A101", "甲老师/乙老师", 3, 12, 13, 1, 1)), best("classic_eams", html))
        }
    }

    private fun titled(declarations: String, title: String = "title") = """<script>const stride=12;$declarations
        event=new TaskActivity("T","王","C",$title,"R","A","01");
        slot=0*stride+0;table.activities[slot][0]=event;table.marshalTable();</script>"""

    @Test
    fun `course titles use the value at assignment time`() {
        for ((declarations, title) in listOf(
            "const title='实验'+',甲';" to "title",
            "let original='实验,甲';const title=original;original='另一个';" to "title",
            "let title=('实验'+(',甲'));" to "title",
            "let part='实验';let title=part;part='其他';title+=',甲';" to "title",
            "let title='实验';title += (',甲');" to "title",
            "state . first='实验';const title=state . first+',甲';" to "title",
            "state . title='实验,甲';" to "state . title",
            "const fraction=4/2;const title='实验,甲';" to "title",
        )) assertEquals(declarations, listOf(JwCourse("实验,甲", "A", "王", 1, 1, 1, 1, 1)),
            JwClassicEamsParser(titled(declarations, title)).generateCourseList())
        for (statement in listOf("title=getFromServer();", "title+=getFromServer();", "title=missing;", "title=missing+'甲';")) {
            assertEquals(statement, emptyList<JwCourse>(),
                JwClassicEamsParser(titled("let title='过期课程';$statement")).generateCourseList())
        }
    }

    @Test
    fun `member paths select the real stride and slot`() {
        val html = """<script>state . periods = 13;
            event = new TaskActivity("1","王","2","绘图","3","A","0101");
            state . slot = 2 * state.periods + 11;
            timetable.activities[state.slot][0] = event;
            menu.slot = 0 * state.periods + 0;
            state.slot = 2 * state . periods + 12;
            timetable.activities[state . slot][0] = event;
            timetable.marshalTable();</script>"""
        assertEquals(listOf(1, 3).map { JwCourse("绘图", "A", "王", 3, 12, 13, it, it) }, best("classic_eams", html))
    }

    @Test
    fun `seven argument activities also parse through the Kingo declaration`() {
        val source = """<script>var unitCount=14; var activity=null;
            activity = new TaskActivity("01","甲老师","C01","实验(一)","R01","A101","0111");
            index=1*unitCount+9; index=1*unitCount+10; index=3*unitCount+13;
            table0.marshalTable(1,1,3);</script>"""
        val expected = (1..3).flatMap { week ->
            listOf(2 to 10..11, 4 to 14..14).map { (day, nodes) ->
                JwCourse("实验(一)", "A101", "甲老师", day, nodes.first, nodes.last, week, week)
            }
        }.toSet()
        for (type in listOf("classic_eams", JwProtocol.TYPE_KINGO_NEW)) {
            assertEquals(type, expected, JwImportViewModel.parseHtmlStatic(source, type).first.toSet())
        }
        val invented = source.replace(Regex("new TaskActivity\\(.*\\);"), "new TaskActivity('课程','教师','教室','111');")
        assertEquals("四参数形态不存在", emptyList<JwCourse>(), WakeUpCompat.parseKingoTaskActivity(invented))
    }

    // ---- 上海商学院 ----

    @Test
    fun `SIMC takes the week origin from the marshal call of its own table`() {
        fun page(marshal: String) = """<script>const slots=14;
            event=new TaskActivity("T","甲老师","C","实验","R","A101","10");
            slot=0*slots+0; timetable.activities[slot].push(event); $marshal</script>"""
        val expected = listOf(JwCourse("实验", "A101", "甲老师", 1, 1, 1, 1, 1, startTime = "08:30", endTime = "09:15"))
        for (marshal in listOf(
            "timetable /* receiver */ . marshalTable ( 1, 1, 2 )",
            "table.marshalTable(2,1,2); timetable.marshalTable(1,1,2);",
        )) assertEquals(marshal, expected, JwSimcParser(page(marshal)).generateCourseList())
        for (marshal in listOf("/*table.marshalTable(1,1,2);*/", "const example='table.marshalTable(1,1,2);';")) {
            assertEquals(marshal, emptyList<JwCourse>(), JwSimcParser(page(marshal)).generateCourseList())
        }
    }

    // ---- 旧树维 ----

    private fun old(args: String, insertion: String = "slot = 0 * stride + 2;grid.activities[slot][0]=session;") =
        """<script>let session=null;const title="专题";const teachers=[{"name":"王"}];
            session = new TaskActivity($args);${insertion}grid.marshalTable();index=4*stride+8;</script>"""

    @Test
    fun `old Shuwei keeps each argument schema and only the inserted slot`() {
        fun lesson(name: String, week: Int) = JwCourse(name, "A", "王", 1, 3, 3, week, week)
        val five = "\"id\",\"专题\",\"roomId\",\"A\",\"010\""
        val seven = "\"id\",\"专题(旧)\",\"roomId\",\"A\",\"010\",\"extra\",\"甲组\""
        val eleven = "\"id\",\"专题(旧)\",\"roomId\",\"A\",\"010\",\"extra\",\"x\",\"y\",\"甲组\",\"z\",\"q\""
        val real = "slot = 0 * stride + 2;grid.activities[slot][0]=session;"
        for ((page, expected) in listOf(
            old("\"id\",title,\"roomId\",\"A\",\"01010\"") to listOf(lesson("专题", 1), lesson("专题", 3)),
            old(seven) to listOf(lesson("专题(甲组)", 1)),
            old(eleven) to listOf(lesson("专题(甲组)", 1)),
            old(five, "unrelated=4*stride+8;$real") to listOf(lesson("专题", 1)),
            old(five, "${real}other=4*stride+8;grid.activities[other][0]=unrelated;") to listOf(lesson("专题", 1)),
            old(five, "slot = 0 * stride + 2;") to listOf(lesson("专题", 1)), // 没有写入语句时取打包前的坐标
        )) assertEquals(page, expected, best("shuwei_old", page))
    }

    @Test
    fun `old Shuwei title accumulator replaces only an unambiguous placeholder`() {
        fun page(accumulators: String, title: String) = """<script>$accumulators
            let 当前活动 = null;
            当前活动 = new TaskActivity("id","$title","roomId","A","010");
            当前索引 = 0 * 每日节数 + 2;
            当前表.marshalTable();</script>"""
        val one = "let 课程标题 = \"专题\";\n课程标题 += \"2\";"
        val two = "$one\nlet 页面标题 = \"教务\";\n页面标题 += \"系统\";"
        for ((source, name) in listOf(page(one, "占位") to "专题2", page(two, "明确课程") to "明确课程")) {
            val parser = JwPostgradSchoolParser(source, "shuwei_old")
            assertEquals(source, listOf(JwCourse(name, "A", "", 1, 3, 3, 1, 1)), parser.generateCourseList())
            assertEquals(100, parser.confidence())
        }
    }

    // ---- 华东政法 ----

    @Test
    fun `ECUPL calls survive renaming and reject unrelated or detached activities`() {
        val source = resource("jw/ecupl_script_sample.html")
        val expected = JwEcuplScriptParser(source).generateCourseList()
        assertEquals(4, expected.distinctBy { it.name to it.day }.size)
        val first = "addActivityByTime(activity,1,800,940);"
        for (changed in listOf(
            rename(source, "activity"),
            source.replace("\"", "'"),
            source.replace("newActivity(", "newActivity (\n").replace("addActivityByTime(", "addActivityByTime ( "),
            source.replace("new CourseTable(", "new /* table */ CourseTable ( "),
            source.replace(first, "addActivityByTime(unrelated,7,800,940);$first"),
        )) assertEquals(changed, expected, JwEcuplScriptParser(changed).generateCourseList())
        val body = source.substringAfter("<script language=\"JavaScript\">").substringBefore("</script>")
        for (changed in listOf("<script>/*$body*/</script>", source.replace("var activity;", "</script><script>var activity;"))) {
            assertEquals(changed, emptyList<JwCourse>(), JwEcuplScriptParser(changed).generateCourseList())
        }
    }

    @Test
    fun `annual ECUPL binds any table name and keeps its week origin`() {
        val source = """<table class="listTable"><tr><td>课程</td></tr></table>
            <script>var table0=new CourseTable(2024,84); var unitCount=12;
            activity=new TaskActivity("T1","王老师","C1","法学(C1)","R1","A101","${"0".repeat(35)}11");
            index=2*unitCount+4; index=2*unitCount+5; table0.marshalTable(36,1,20);</script>"""
        for (page in listOf(source, rename(source, "table0", "unitCount", "activity", "index"))) {
            assertEquals(page, listOf(1, 2).map { JwCourse("法学(C1)", "A101", "王老师", 3, 5, 6, it, it) },
                JwEcuplParser(page).generateCourseList())
        }
    }
}
