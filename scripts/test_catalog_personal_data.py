"""摘录文本个人信息规则测试；全部使用虚构值。"""
import json
import unittest
from pathlib import Path
from unittest import mock

import batch_url_admissions
import capture_entry_evidence
from catalog_personal_data import personal_findings, redact_personal, redact_tree

DATA = Path(__file__).resolve().parent / 'data'
MOBILE = '139' + '0000' + '0000'


class RedactPersonalTest(unittest.TestCase):
    def check(self, raw, expected):
        self.assertEqual(expected, redact_personal(raw))
        self.assertEqual(expected, redact_personal(expected), '重复执行应不再变化')

    def test_personal_contacts_become_placeholders(self):
        self.check(f'咨询 {MOBILE} 或 139 0000 0000', '咨询 [手机号] 或 [手机号]')
        self.check('手机 139********0000', '手机 [手机号]')
        self.check('邮箱：someone.x@example.com', '邮箱：[邮箱]@example.com')
        self.check('校长信箱someone@example.com', '校长信箱[邮箱]@example.com')
        self.check('电话/someone@example.com', '电话/[邮箱]@example.com')
        self.check('npm/vue@2.6.14/dist', 'npm/vue@2.6.14/dist')
        self.check('邮箱：someone ⓐ example.com', '邮箱：[邮箱]@example.com')
        self.check('QQ：100000001 微信号：synthetic_wx', 'QQ：[QQ号] 微信号：[微信号]')

    def test_labelled_names_become_placeholders(self):
        self.check('联系人：张某某 电话：010-00000000', '联系人：[姓名] 电话：010-00000000')
        self.check('编辑: 李 某 | 审核：王某、赵某某', '编辑: [姓名] | 审核：[姓名]、[姓名]')
        self.check('报名请找 钱老师 登记', '报名请找 [姓名]老师 登记')

    def test_institution_information_stays_unchanged(self):
        for raw in ['地址：北京市某区某路1号 邮编：100000 电话：010-00000000 新生QQ群：100000001',
                    '责任编辑：宣传部 审核：党办', '作者：管理员 全体同学 任课老师', '微信公众号：synthetic_school',
                    '京公网安备 13900000000001号', f'a{MOBILE}b', f'{MOBILE}cd', f'https://example.edu/article/{MOBILE}']:
            self.check(raw, raw)

    def test_findings_name_the_path_without_the_value(self):
        found = personal_findings({'a': [{'observedText': '手机 ' + MOBILE}]})
        self.assertEqual(['/a/0/observedText'], found)

    def test_tree_redaction_reports_changed_paths(self):
        value = {'title': '钱老师', 'links': ['手机 ' + MOBILE]}
        self.assertEqual(['/title', '/links/0'], redact_tree(value))
        self.assertEqual({'title': '[姓名]老师', 'links': ['手机 [手机号]']}, value)


class WriteBoundaryTest(unittest.TestCase):
    def test_capture_redacts_page_text(self):
        def fake_curl(command, **_):
            Path(command[command.index('-D') + 1]).write_text('content-type: text/html; charset=utf-8')
            Path(command[command.index('-o') + 1]).write_text(
                f'<title>甲大学教务 钱老师</title><body>甲大学教务系统 联系人：张某某 {MOBILE}</body>', encoding='utf-8')
            return mock.Mock(returncode=0, stdout=b'200')

        with mock.patch.object(capture_entry_evidence.subprocess, 'run', fake_curl):
            result = capture_entry_evidence.capture('https://example.edu/')
        self.assertEqual('甲大学教务 [姓名]老师', result['title'])
        self.assertIn('甲大学教务系统 联系人：[姓名] [手机号]', result['observedText'])

    def test_probe_record_is_sanitized_before_writing(self):
        safe = batch_url_admissions.sanitize_probe({
            'requestedUrl': 'https://example.edu/?openid=synthetic-open', 'title': '钱老师',
            'redirects': [{'to': 'https://example.edu/;jsessionid=synthetic-session'}]})
        self.assertNotIn('synthetic-', json.dumps(safe))
        self.assertEqual('[姓名]老师', safe['title'])


class StoredEvidenceTest(unittest.TestCase):
    def test_stored_evidence_has_no_personal_data(self):
        paths = [DATA / name for name in (
            'school_location_verified.json', 'school_location_research.json', 'school_location_evidence.json',
            'school_url_evidence.json', 'school_import_admissions.json', 'entry-evidence-captures.jsonl',
            'batch-probes.jsonl', 'wakeup-662-probe-journal.jsonl')]
        paths.append(DATA.parents[1] / 'app/src/main/assets/school_cities.json')
        for path in paths:
            with self.subTest(path.name):
                text = path.read_text(encoding='utf-8')
                value = ([json.loads(line) for line in text.split('\n') if line]
                         if path.suffix == '.jsonl' else json.loads(text))
                self.assertEqual([], personal_findings(value)[:20])


if __name__ == '__main__':
    unittest.main()
