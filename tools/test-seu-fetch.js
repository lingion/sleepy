// Offline executable contract for the WebView fetch script. No school network calls.
const assert = require('node:assert/strict');
const fs = require('node:fs');
const vm = require('node:vm');

const source = fs.readFileSync('app/src/main/java/com/lingion/sleepy/ui/screen/imports/JwWebViewLoginScreen.kt', 'utf8');
const start = source.indexOf('private const val WISEDU_FETCH_JS = """');
const end = source.indexOf('"""', start + 'private const val WISEDU_FETCH_JS = """'.length);
assert(start >= 0 && end > start, 'WISEDU_FETCH_JS raw string exists');
const base = source.slice(start + 'private const val WISEDU_FETCH_JS = """'.length, end);
assert(source.includes('school.type == JwProtocol.TYPE_SEU'));
assert(source.includes('evaluateFetchWithTimeout(wv, WISEDU_FETCH_JS.replace('));
const route = source.slice(source.indexOf('if (school.type == JwProtocol.TYPE_SEU)'), source.indexOf('if (school.type == JwProtocol.TYPE_NUIT)'));
const quoted = route.split(String.fromCharCode(10)).map(line => line.trim()).filter(line => line.startsWith(String.fromCharCode(34))).map(line => line.slice(1, line.lastIndexOf(String.fromCharCode(34))));
assert.equal(quoted.length, 4, "SEU route has exact replacement source strings");
assert(base.includes(quoted[0]), 'SEU host guard source must exist in shared script');
assert(base.includes(quoted[2]), 'SEU term selection source must exist in shared script');
let seu = base.replace(
  quoted[0], quoted[1],
);
assert.notEqual(seu, base, 'SEU host guard must be applied');
const rawBlock = route.match(/"""([\s\S]*?)"""/);
assert(rawBlock, 'SEU term override raw string exists');
seu = seu.replace(
  quoted[2], rawBlock[1],
);
assert(seu.includes(rawBlock[1]), 'SEU term selection must be applied');
assert.notEqual(seu, base.replace(quoted[0], quoted[1]), 'SEU term selector must modify script');

async function execute(script, {pathname='/', hostname='ehall.seu.edu.cn', schedule={datas:{xskcb:{rows:[]}}}, status=200, selected=null, frameSelected=null, termRows=[{DM:'2026-2027-1'}], periodRows=null, periodHangs=false, cells=null, cellsHang=false, pageText='', slowMs=0}={}) {
  const calls = [], delays = [];
  let now = 0;
  let bridge;
  const nodes = { '#dqxnxq2': selected };
  const document = {
    querySelector: key => nodes[key] || null,
    querySelectorAll: key => key === 'iframe' && frameSelected ? [{contentDocument:{querySelector: k => k === '#dqxnxq2' ? frameSelected : null}}] : [],
    body:{innerText:pageText},
  };
  const fetch = async (url, options={}) => {
    calls.push({url, options});
    if (url.includes('xskcb/xskcb.do')) now += slowMs;
    if (url.includes('xskcb/xskcb.do')) return {ok:status >= 200 && status < 300, status, text: async()=>typeof schedule === 'string' ? schedule : JSON.stringify(schedule)};
    if (url.includes('jshkcb/jc.do')) {
      if (periodHangs) return new Promise(() => {});
      if (!periodRows) return {ok:false, status:403, json:async()=>{throw new Error('not json')}};
      return {ok:true, status:200, json:async()=>({datas:{jc:{rows:periodRows}}})};
    }
    if (url.includes('getMyTimetables.do')) {
      if (cellsHang) return new Promise(() => {});
      if (!cells) return {ok:false, status:404, json:async()=>{throw new Error('not json')}};
      return {ok:true, status:200, json:async()=>({code:'0',datas:{timetables:cells}})};
    }
    if (url.includes('dqxnxq.do')) return {ok:true, status:200, json:async()=>({datas:{dqxnxq:{rows:termRows}}})};
    return {ok:true,status:200};
  };
  const context = {Date:{now:()=>now}, setTimeout: (callback, delay) => { delays.push(delay); setImmediate(callback); }, location:{pathname,hostname}, document, fetch, window:{__sleepyBridge:{onWiseduResult: value => {bridge=JSON.parse(value)}}}};
  vm.runInNewContext(script, context, {timeout:1000});
  for (let i=0; i<15 && !bridge; i++) await new Promise(resolve=>setImmediate(resolve));
  assert(bridge, 'bridge callback required');
  return {bridge,calls,delays};
}

(async()=>{
  let r=await execute(seu,{schedule:{datas:{}}});
  assert.equal(r.bridge.ok,false,'HTTP 200 missing rows must fail');
  for (const rows of [null, {}, 'login']) {
    r=await execute(seu,{schedule:{datas:{xskcb:{rows}}}});
    assert.equal(r.bridge.ok,false,'non-array rows must fail');
  }
  r=await execute(seu);
  assert.equal(r.bridge.ok,true,'valid empty rows is a valid empty semester');
  assert.deepEqual(JSON.parse(r.bridge.data).datas.xskcb.rows,[]);
  r=await execute(base,{pathname:'/jwapp/sys/wdkb/*default/index.do',hostname:'example.edu.cn',schedule:{datas:{xskcb:{rows:[{KCM:'test'}]}}}});
  assert.equal(r.bridge.ok,true,'shared WISEDU keeps valid nonempty JSON response');
  assert.equal(JSON.parse(r.bridge.data).datas.xskcb.rows.length,1);
  r=await execute(base,{pathname:'/jwapp/sys/wdkb/*default/index.do',hostname:'example.edu.cn',schedule:{datas:{xskcb:{rows:null}}}});
  assert.equal(r.bridge.ok,false,'shared WISEDU rejects invalid rows');
  r=await execute(seu,{schedule:'<html>login</html>'});
  assert.equal(r.bridge.ok,false,'login HTML must fail');
  r=await execute(seu,{status:403});
  assert.equal(r.bridge.ok,false,'HTTP 403 must fail');
  r=await execute(seu,{selected:{value:'2027-2028-1'},termRows:[{DM:'2026-2027-1'},{DM:'2027-2028-1'}]});
  assert.equal(r.bridge.ok,true,'selected school term succeeds');
  assert.equal(r.calls.find(c=>c.url.includes('xskcb/xskcb.do')).options.body,'XNXQDM=2027-2028-1');
  r=await execute(seu,{frameSelected:{value:'2027-2028-1'},termRows:[{DM:'2026-2027-1'},{DM:'2027-2028-1'}]});
  assert.equal(r.bridge.ok,true,'same-origin iframe term succeeds');
  assert.equal(r.calls.find(c=>c.url.includes('xskcb/xskcb.do')).options.body,'XNXQDM=2027-2028-1');
  r=await execute(base,{pathname:'/',hostname:'other.edu.cn'});
  assert.equal(r.bridge.ok,false,'shared WISEDU rejects unrelated root portal');

  // 节次时间：页面没有显示时，课表照常导入，节次来自教务的节次接口。
  const wdkb={pathname:'/jwapp/sys/wdkb/*default/index.do',hostname:'example.edu.cn'};
  const ten=['08:00-08:45','08:50-09:35','09:55-10:40','10:45-11:30','11:35-12:20','13:30-14:15','14:20-15:05','15:25-16:10','16:15-17:00','17:05-17:50']
    .map((v,i)=>({DM:String(i+1),KSSJ:v.split('-')[0],JSSJ:v.split('-')[1]}));
  r=await execute(base,{...wdkb,periodRows:[...ten].reverse()});
  assert.deepEqual(r.bridge.periods.map(p=>p.node),[1,2,3,4,5,6,7,8,9,10],'all ten periods in order');
  assert.deepEqual(r.bridge.periods[9],{node:10,start:'17:05',end:'17:50'});
  r=await execute(base,{...wdkb,periodRows:ten,pageText:'1 08:00~08:45'});
  assert.equal(r.bridge.periods.length,10,'a partly displayed page does not hide the other periods');
  r=await execute(base,{...wdkb,periodRows:ten.slice(0,2),pageText:'1 08:10~08:55\n2 09:00~09:45'});
  assert.equal(r.bridge.periods[0].start,'08:10','times shown on the page win when it is as complete');
  r=await execute(base,{...wdkb,periodRows:[{DM:'1',KSSJ:'8:00:00',JSSJ:'8:45:00'},{DM:'2',KSSJ:'',JSSJ:null},{DM:'x',KSSJ:'09:00',JSSJ:'09:45'}]});
  assert.deepEqual(r.bridge.periods,[{node:1,start:'08:00',end:'08:45'}],'times are normalized and unusable rows dropped');
  r=await execute(base,{...wdkb,periodRows:[...ten,{DM:'1',KSSJ:'08:30',JSSJ:'09:15'}]});
  assert.deepEqual(r.bridge.periods,[],'two different bell schedules are never guessed between');
  r=await execute(base,{...wdkb,pageText:'1 08:00~08:45'});
  assert.equal(r.bridge.ok,true,'a refused period endpoint does not fail the timetable');
  assert.deepEqual(r.bridge.periods,[{node:1,start:'08:00',end:'08:45'}]);
  r=await execute(base,{...wdkb,periodHangs:true});
  assert.equal(r.bridge.ok,true,'a hanging period endpoint does not fail the timetable');
  assert(r.delays.includes(4000),'the period endpoint normally gets four seconds');
  r=await execute(base,{...wdkb,periodHangs:true,cellsHang:true,slowMs:16500});
  assert.equal(r.bridge.ok,true);
  assert(r.delays.length > 0 && r.delays.every(d=>d <= 1000),'a slow portal leaves the extra endpoints only the time before the capture deadline');

  // 每周教师：网页课表自己的接口逐周逐节给出教师，随课表一起交给解析器。
  const schedule={datas:{xskcb:{rows:[{KCM:'test'}]}}};
  r=await execute(base,{...wdkb,schedule,cells:[{JXBID:'A1',ZC:12,XQ:2,JC:3,JSM:'教师乙',BJMC:'不需要的班级'}]});
  assert.equal(r.calls.find(c=>c.url.includes('getMyTimetables.do')).options.body,'XNXQDM=2026-2027-1','teachers come from the same term');
  assert.deepEqual(JSON.parse(r.bridge.data).datas.timetables,[{JXBID:'A1',ZC:12,XQ:2,JC:3,JSM:'教师乙'}]);
  assert.equal(JSON.parse(r.bridge.data).datas.xskcb.rows.length,1,'the timetable rows are kept');
  for (const options of [{}, {cellsHang:true}, {cells:{}}, {cells:[]}]) {
    r=await execute(base,{...wdkb,schedule,...options});
    assert.equal(r.bridge.ok,true,'a missing weekly teacher list does not fail the timetable');
    assert.equal(r.bridge.data,JSON.stringify(schedule),'the timetable response is passed on unchanged');
  }
  console.log('SEU and WISEDU fetch executable contract: 25 cases passed');
})().catch(error=>{console.error(error);process.exitCode=1});
