package com.lingion.sleepy.data.jw

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** JwUndergradCParser：xhtd、xytc、cidp、sdpei、shu、cqu、jmpt、lngd、vatuu、yzzy 十种布局。 */
class JwUndergradCParserTest {
    private fun parse(type: String, html: String) = assertUndergradBImportRoutes(html, type)
    private fun span(name:String,weeks:String,teacher:String="王",building:String="主",room:String="101")=
        "<div class='divOneClass'><span class='spLUName'>$name</span><span class='spTeacherName'>$teacher</span>"+
        "<span class='spWeekInfo'>$weeks</span><span class='spBuilding'>$building</span><span class='spClassroom'>$room</span></div>"

    @Test fun `xhtd five field groups keep blank teachers parity and block nodes`() {
        val html="<table id='kbtable'><tr><td><div id='2-3'><nobr>分析2</nobr><br>类别<br>王<br>第1-5周(单)<br>A<br>"+
            "数字3<br>类别<br><br>第2-4(双)周<br>B</div><div id='16-7'><nobr>远端2</nobr><br>类别<br><br>第5-7(单)周<br>A<br></div></td></tr></table>"
        val actual=parse("xhtd",html)
        assertEquals(listOf(JwCourse("分析2","A","王",3,3,4,1,5,1),JwCourse("数字3","B","",3,3,4,2,4,2),JwCourse("远端2","A","",7,31,32,5,7,1)),actual)
    }

    @Test fun `xytc six seven eleven thirteen token shapes retain the bridge records`() {
        fun cell(tokens:List<String>)="<td>"+tokens.joinToString("&nbsp;")+"</td>"
        val html="<table id='report_tSxsgrkbcx'><tr>"+
            cell(listOf("一","1-3单周","星期1","1-2节","A","王"))+
            cell(listOf("二","2-4双周","忽略","星期2","3-4节","B","李"))+
            cell(listOf("三","5周","星期3","5节","C","陈<br>四","7周","星期4","7节","D","周"))+
            cell(listOf("五","9周","忽略","星期5","9节","E","吴<br>六","11周","忽略","星期6","11节","F","赵"))+"</tr></table>"
        val actual=parse("xytc",html)
        val records=listOf(JwCourse("一","A","王",1,1,2,1,3,1),JwCourse("二","B","李",2,3,4,2,4,2),
            JwCourse("三","C","陈",3,5,5,5,5),JwCourse("四","D","周",4,7,7,7,7),JwCourse("五","E","吴",5,9,9,9,9),JwCourse("六","F","赵",6,11,11,11,11))
        assertEquals(records,actual)
    }

    @Test fun `xytc three bridge fragments use both source length branches`() {
        fun cell(bridge:String)="<td>前课&nbsp;5周&nbsp;星期1&nbsp;1节&nbsp;A&nbsp;$bridge&nbsp;7周&nbsp;星期2&nbsp;3节&nbsp;B&nbsp;李</td>"
        val html="<table id='report_tSxsgrkbcx'><tr>"+cell("王<br>陈<br>后课")+cell("王<br><b>陈</b><br>后课")+"</tr></table>"
        val actual=parse("xytc",html)
        assertEquals(listOf(JwCourse("前课","A","王陈",1,1,1,5,5),JwCourse("后课","B","李",2,3,3,7,7),
            JwCourse("前课","A","王",1,1,1,5,5),JwCourse("陈后课","B","李",2,3,3,7,7)),actual)
    }

    @Test fun `cidp data class is already the first node and circled step is exact`() {
        val html="<div id='scheduleTable'><div class='Content' data-week='7' data-class='3'>"+span("地学2","1-8隔③周")+"<div class='divOneClass'><span class='spWeekInfo'>5周</span></div></div></div>"
        val actual=parse("cidp",html)
        assertEquals(listOf(1,4,7).map { JwCourse("地学2","主101","王",7,3,4,it,it) },actual)
        assertEquals(actual.map { it.copy(startNode=1,endNode=2) },parse("cidp",html.replace("data-class='3'","data-class='1'")))
        assertTrue(parse("cidp",html.replace("③","X")).isEmpty())
    }

    @Test fun `sdpei labelled teaching rows and rowspans keep weekday coordinates`() {
        val html="<table id='tableMain'><tr><th></th></tr><tr><th>第一节</th><td rowspan='2'>"+span("《训练2》","1,3周")+
            "</td><td>"+span("理论","2-4双周","李","副","202")+"</td></tr><tr><th>第二节</th><td>"+span("实践","5周","陈","","C")+
            "</td></tr><tr><th></th><td>忽略说明</td></tr></table>"
        val actual=parse("sdpei",html)
        assertEquals(listOf(JwCourse("训练2","主101","王",1,1,2,1,1),JwCourse("训练2","主101","王",1,1,2,3,3),
            JwCourse("理论","副202","李",2,1,1,2,4,2),JwCourse("实践","C","陈",2,2,2,5,5)),actual)
    }

    @Test fun `shu credits numeric name and separate weekday week sets survive`() {
        val fields=listOf("编号","类别","代数2","2.5","忽略","李","一1-2(1,3周)三5-6(2-6双周)","A")
        val html="<table><tr name='rowclass'>"+fields.joinToString(""){"<td>$it</td>"}+"</tr></table>"
        val actual=parse("shu",html)
        assertEquals(listOf(JwCourse("代数2","A","李",1,1,2,1,1,credit=2.5f),JwCourse("代数2","A","李",1,1,2,3,3,credit=2.5f),
            JwCourse("代数2","A","李",3,5,6,2,6,2,credit=2.5f)),actual)
        // 单双写在周次前面时同样生效，不能退成整学期。
        for((mark,type) in listOf("单" to 1,"双" to 2)) assertEquals(mark,listOf(JwCourse("代数2","A","李",1,1,2,1,5,type,credit=2.5f)),
            parse("shu",html.replace("(1,3周)三5-6(2-6双周)","(${mark}第1-5周)")))
        assertTrue(parse("shu",html.replace("(1,3周)三5-6(2-6双周)","")).isEmpty())
    }

    @Test fun `cqu html explicit time keeps sparse weeks without five day fallback`() {
        fun item(time:String)="<div class='item-box'><div class='item-name'>物理2[代码]</div><div class='item-location'>A</div>"+
            "<div class='item-instr'>王-主讲</div><div class='item-time'>$time</div></div>"
        val html="<div class='print-schedule-table'>"+item("1,3周 31-32节 星期日")+item("5周 1-2节 星期一")+item("1-16周 时间待定")+"</div>"
        val actual=parse("cqu",html)
        assertEquals(listOf(JwCourse("物理2","A","王",7,31,32,1,1),JwCourse("物理2","A","王",7,31,32,3,3),
            JwCourse("物理2","A","王",1,1,2,5,5)),actual)
    }

    @Test fun `jmpt day rowspan expires and note inverse parity do not leak between tokens`() {
        fun row(lead:String,name:String,weeks:String,note:String,instruction:String="不单周")="<tr>$lead"+
            listOf(weeks,"3","4",name,"忽略","李","B",note,instruction,"其他","其他").joinToString(""){"<td>$it</td>"}+"</tr>"
        val html="<table class='admintable'></table><table class='admintable'>"+
            row("<td rowspan='2'>星期三</td>","工程2","第1-4周、8周","限选")+row("","工程3","第8周","实验","每周")+
            row("","错误继承","第10周","")+"</table>"
        val actual=parse("jmpt",html)
        assertEquals(listOf(JwCourse("工程2","B","李",3,3,4,1,4,2,note="限选"),JwCourse("工程2","B","李",3,3,4,8,8,2,note="限选"),
            JwCourse("工程3","B","李",3,3,4,8,8,note="实验")),actual)
    }

    @Test fun `lngd modern and legacy credits are decimal and teacher does not cross courses`() {
        val modern="<div id='root'><div class='kbappTimetableDayColumnRoot___1DlDV'>"+
            "<div class='kbappTimetableCourseRenderCourseItem___MgPtp'><div class='title___3o2RH'>机械2 2学分</div>"+
            "<div class='kbappTimetableCourseRenderCourseItemInfoText___2Zmwu'>1-3周张三 第1节-第2节 A</div></div>"+
            "<div class='kbappTimetableCourseRenderCourseItem___MgPtp'><div class='title___3o2RH'>力学3 2.5学分</div>"+
            "<div class='kbappTimetableCourseRenderCourseItemInfoText___2Zmwu'>5周 第3节-第4节 B</div></div></div></div>"
        val actual=parse("lngd",modern)
        assertEquals(listOf(JwCourse("机械2","A","张三",1,1,2,1,3,credit=2f),JwCourse("力学3","B","",1,3,4,5,5,credit=2.5f)),actual)
        val old="<div id='wdkb-kb'><div class='kbappTimetableContentContainer'><div class='kbappTimetableDayColumnRoot'>"+
            "<div class='kbappTimetableCourseRenderCourseItemContainer'><div class='kbappTimetableCourseRenderCourseItemInfoText'>旧课2 1.5学分</div>"+
            "<div class='kbappTimetableCourseRenderCourseItemInfoText'>2周李四 第5节-第6节 C</div></div></div></div></div>"
        val oldActual=parse("lngd",old)
        assertEquals(listOf(JwCourse("旧课2","C","李四",1,5,6,2,2,credit=1.5f)),oldActual)
    }

    @Test fun `vatuu header offset and parenthesized teacher preserve all four field groups`() {
        val html="<table class='table_border'><tr><td>节次</td><td>星期一</td><td>星期二</td></tr>"+
            "<tr><td>1</td><td>课表提示<br>英语2（王）<br>1,3周<br>A<br><br>英语3(李)<br>2-4双周<br>B<br></td><td></td></tr></table>"
        val actual=parse("vatuu",html)
        assertEquals(listOf(JwCourse("英语2","A","王",1,1,1,1,1),JwCourse("英语2","A","王",1,1,1,3,3),JwCourse("英语3","B","李",1,1,1,2,4,2)),actual)
        assertEquals("首行就是课名",actual,parse("vatuu",html.replace("课表提示<br>","")))
        assertEquals("没有节次列",actual,parse("vatuu",html.replace("<td>节次</td>","").replace("<td>1</td>","")))
        assertTrue(parse("vatuu",html.replace("class='table_border'","class='table_border' id='table3'")).isEmpty())
    }

    @Test fun `yzzy adjacent names with different teachers rooms never blend fields`() {
        fun cell(teacher:String,room:String)="<td><div class='kbcontent'><font onmouseover='kbtc(this);'>护理2</font>"+
            "<font title='周次(节次)'>1,3(周)</font><font title='教室'>$room</font><font title='教师'>$teacher</font></div></td>"
        val html="<table id='timetable'><tr><td>标题</td></tr><tr>"+cell("王","A")+"</tr><tr>"+cell("李","B")+"</tr></table>"
        val actual=parse("yzzy",html)
        assertEquals(listOf(JwCourse("护理2","A","王",1,1,1,1,1),JwCourse("护理2","A","王",1,1,1,3,3),
            JwCourse("护理2","B","李",1,2,2,1,1),JwCourse("护理2","B","李",1,2,2,3,3)),actual)
    }

    @Test fun `declared layouts never manufacture classes from foreign JSON`() {
        for(type in listOf("xhtd","xytc","cidp","sdpei","shu","cqu","jmpt","lngd","vatuu","yzzy"))
            assertTrue(type,parse(type,"""{"courseName":"外来课程","day":1,"startWeek":1,"endWeek":20}""").isEmpty())
    }
}
