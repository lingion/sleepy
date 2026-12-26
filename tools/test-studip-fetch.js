const assert = require('node:assert/strict');
const fs = require('node:fs');
const vm = require('node:vm');

const source = fs.readFileSync(`${__dirname}/../app/src/main/java/com/lingion/sleepy/ui/screen/imports/JwWebViewLoginScreen.kt`, 'utf8');
const script = source.split('const val STUDIP_FETCH_JS = """')[1].split('"""')[0];
const semester = 'a'.repeat(32);
const user = 'b'.repeat(32);
const dates = {id: semester, seminars_begin: 1694390400, seminars_end: 1702252800};

async function replay(value, metadata = dates, status = 200, finalValue = value) {
    const calls = [];
    const results = [];
    await vm.runInNewContext(script, {
        document: {querySelector: selector => {
            assert.match(selector, /select.*semester_id/);
            const selected = calls.length ? finalValue : value;
            return selected == null ? null : {value: selected};
        }},
        location: {search: '?semester_id=' + 'c'.repeat(32)},
        URLSearchParams,
        fetch: async (url, options) => {
            assert.equal(options.credentials, 'include');
            calls.push(url);
            const body = url.endsWith('/user') ? {user_id: user} : url.includes('/semester/') ? metadata : [{entry: {type: 'sem'}}];
            return {ok: status === 200, status, json: async () => body};
        },
        window: {__sleepyBridge: {onWiseduResult: text => results.push(JSON.parse(text))}},
    });
    assert.equal(results.length, 1);
    return {calls, result: results[0]};
}

async function test() {
    const {calls, result} = await replay(semester);
    assert.equal(result.ok, true);
    assert.deepEqual(calls.sort(), ['/api.php/user', `/api.php/semester/${semester}`, `/api.php/user/${user}/schedule/${semester}`].sort());
    const payload = JSON.parse(result.data);
    assert.equal(payload.semesterBegin, dates.seminars_begin);
    assert.equal(payload.semesterEnd, dates.seminars_end);
    assert.equal(payload.schedule[0].entry.type, 'sem');
    assert.equal((await replay('invalid')).result.ok, false);
    assert.equal((await replay(semester, {})).result.ok, false);
    assert.equal((await replay(semester, dates, 200, 'd'.repeat(32))).result.ok, false);
    assert.equal((await replay(semester, {...dates, seminars_begin: '1694390400'})).result.ok, false);
    assert.equal((await replay(semester, dates, 401)).result.ok, false);
    assert.equal((await replay(null, {...dates, id: 'c'.repeat(32)})).result.ok, true);
}

test().catch(error => {
    console.error(error);
    process.exitCode = 1;
});
