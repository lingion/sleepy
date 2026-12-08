const assert = require('node:assert/strict');
const fs = require('node:fs');
const test = require('node:test');
const vm = require('node:vm');

const source = fs.readFileSync('app/src/main/java/com/lingion/sleepy/ui/screen/imports/JwWebViewLoginScreen.kt', 'utf8');
const script = source.match(/const val EAMS5_FETCH_JS = """([\s\S]*?)"""/)[1];
const prefix = '/eams5-student';
const timetable = prefix + '/for-std/course-table';
const fixture = fs.readFileSync('app/src/test/resources/jw/fixtures/eams5/course-table-info.sample.html', 'utf8');

async function capture(html, finalUrl = timetable) {
  const requests = [];
  const results = [];
  async function fetch(url, options) {
    requests.push({url, options});
    const body = url === timetable ? html : '{}';
    return {ok: true, url: url === timetable ? finalUrl : url, text: async () => body};
  }
  vm.runInNewContext(script.replaceAll('__EAMS5_PREFIX__', prefix), {
    location: {hostname: 'jxglstu.hfut.edu.cn'},
    fetch,
    window: {__sleepyBridge: {onWiseduResult: json => results.push(JSON.parse(json))}},
  });
  await new Promise(resolve => setImmediate(resolve));
  assert.equal(results.length, 1, 'each capture must produce one terminal callback');
  return {result: results[0], requests};
}

test('the WebView uses the student ID from supported course pages in its schedule request', async () => {
  for (const [html, id] of [
    [fixture, 2024210001],
    ['var studentId="2024210001";', 2024210001],
    ["{studentId:'A102', name:'Course'}", 'A102'],
    ['{studentId: "A102", name: "Course"}', 'A102'],
    ['studentId=2024210001;', 2024210001],
    ['/api?studentId=2024210001&biz=23', 2024210001],
  ]) {
    const {result, requests} = await capture(html);
    assert.equal(result.ok, true, html);
    assert.equal(requests[1].url, timetable + '/info/' + id);
    const datum = requests.at(-1);
    assert.equal(datum.url, prefix + '/ws/schedule-table/datum');
    assert.equal(datum.options.method, 'POST');
    assert.equal(JSON.parse(datum.options.body).studentId, id);
  }
});

test('a course-info redirect supplies an ID when the HTML contains none', async () => {
  const {result, requests} = await capture('', timetable + '/info/1234');
  assert.equal(result.ok, true);
  assert.equal(JSON.parse(requests.at(-1).options.body).studentId, 1234);
});

test('expired login and missing IDs stop before any schedule request', async () => {
  for (const [html, url, reason] of [
    [fixture, prefix + '/login', /登录态已失效/],
    [fixture, '/student/login?refer=home', /登录态已失效/],
    ['', timetable, /未取到 studentId/],
    ['var studentIdType = 12;', timetable, /未取到 studentId/],
  ]) {
    const {result, requests} = await capture(html, url);
    assert.equal(result.ok, false);
    assert.match(result.err, reason);
    assert.deepEqual(requests.map(request => request.url), [timetable]);
  }
});
