"""网页摘录的个人信息脱敏规则；检查结果只报路径，不输出命中内容。

规则只覆盖有明确格式或标签的个人信息。没有标签的姓名无法可靠识别，
新增摘录时应先裁剪到支撑结论所需的片段，再人工通读。
"""
import re

NAME, PHONE, MAIL = '[姓名]', '[手机号]', '[邮箱]'
QQ, WECHAT, IDENTITY = '[QQ号]', '[微信号]', '[证件号]'

_HAN = '\u4e00-\u9fff'
_SURNAME = '[' + (
    '赵钱孙李周吴郑王冯陈褚卫蒋沈韩杨朱秦尤许何吕施张孔曹严华金魏陶姜戚谢邹喻柏窦章云苏潘葛奚范彭郎鲁韦昌马苗'
    '凤花方俞任袁柳鲍史唐费廉岑薛雷贺倪汤滕殷罗毕郝邬安常乐于傅皮卞齐康伍余元卜顾孟平黄穆萧肖尹姚邵湛汪祁毛狄米贝'
    '明臧计成戴谈宋茅庞熊纪舒屈项祝董梁杜阮蓝闵席季麻强贾路娄危江童颜郭梅盛林刁钟徐邱丘骆高夏蔡田樊胡凌霍虞万'
    '支柯管卢莫房裘缪干解应宗丁宣邓郁单杭洪包诸左石崔吉龚程邢裴陆荣翁荀羊甄曲家封储靳段富巫乌焦巴牧谷车侯蓬全班秋'
    '仲伊宫宁仇栾甘厉武符刘景詹束龙叶司黎薄印白怀蒲卓蔺屠蒙乔胥双闻党翟谭贡申扶冉郦桑桂牛寿通边燕尚农温庄晏柴瞿'
    '阎闫充慕连习艾鱼容向古易廖耿满匡国文寇广东欧沃利师巩聂敖冷辛阚那简饶曾沙鞠丰关蒯相查荆游权付代佟岳帅仝覃郗初'
) + ']'
_PERSON = rf'{_SURNAME}[ \u3000\xa0]{{0,3}}[{_HAN}](?:[ \u3000\xa0]?[{_HAN}])?(?![{_HAN}])'
_LABEL = ('责任编辑|责编|编辑|编审|审核|初审|复审|终审|审稿|签发人|签发|作者|撰稿人|撰稿|供稿|摄影|记者|通讯员|'
          '联系人|联系老师|负责人|发布人|发布者|录入|校对|经办人|姓名')
# 标签后面常见的部门或角色名，不是个人姓名。
_UNIT = re.compile(rf'(?:[处部办院室员系科网站台报局会团组社委]|管理|安全|宣传|国际)$')
_LABELLED = re.compile(rf'((?:{_LABEL})\s*[:：]\s*)({_PERSON}(?:\s*[、,，/]\s*{_PERSON})*)')
_PERSON_RE = re.compile(_PERSON)
_HONORIFIC = re.compile(rf'(?<![{_HAN}\]]){_SURNAME}(?=(?:老师|教授|先生|女士|同学)(?!们))')

_CONTACTS = (
    (re.compile(r'(?<![A-Za-z0-9_.=-])[A-Za-z0-9_][A-Za-z0-9_.+-]{0,63}\s?(?:@+|＠|ⓐ)\s?(?=(?:[A-Za-z0-9-]+\.)+[A-Za-z]{2,})'), MAIL + '@'),
    (re.compile(r'(?<![0-9A-Za-z.])\d{6}(?:19|20)\d{2}(?:0[1-9]|1[0-2])(?:0[1-9]|[12]\d|3[01])\d{3}[\dXx](?![0-9A-Za-z])'), IDENTITY),
    (re.compile(r'(?<![0-9A-Za-z./=_-])1[3-9]\d([ -]?)\d{4}\1\d{4}(?![0-9A-Za-z])|(?<!\d)1[3-9]\d\*{3,}\d{2,4}(?!\d)'), PHONE),
    (re.compile(r'(?i)(QQ(?:号码|号)?\s*[:：]?\s*)[1-9]\d{4,11}(?!\d)'), r'\1' + QQ),
    (re.compile(r'(?<!官方)(微信(?:号|ID)?\s*[:：]\s*)[A-Za-z][\w-]{5,19}'), r'\1' + WECHAT),
)
_URL = re.compile(r'https?://[^\s"\'<>\u3000-\u303f\u4e00-\u9fff\uff00-\uffef]+')


def _redact_plain(text):
    for pattern, replacement in _CONTACTS:
        text = pattern.sub(replacement, text)

    def labelled(match):
        people = _PERSON_RE.sub(
            lambda m: m.group() if _UNIT.search(m.group()) else NAME, match.group(2))
        return match.group(1) + people

    text = _LABELLED.sub(labelled, text)
    return _HONORIFIC.sub(NAME, text)


def redact_personal(text):
    """把摘录中的个人联系方式与带标签的姓名换成占位文字；网址原样保留。"""
    out, start = [], 0
    for match in _URL.finditer(text):
        out += [_redact_plain(text[start:match.start()]), match.group()]
        start = match.end()
    out.append(_redact_plain(text[start:]))
    return ''.join(out)


def redact_tree(value, path=''):
    """就地脱敏所有字符串，返回发生变化的路径。"""
    changed = []
    items = (value.items() if isinstance(value, dict)
             else enumerate(value) if isinstance(value, list) else ())
    for key, item in list(items):
        here = f'{path}/{key}'
        if isinstance(item, str):
            safe = redact_personal(item)
            if safe != item:
                value[key] = safe
                changed.append(here)
        else:
            changed += redact_tree(item, here)
    return changed


def personal_findings(value, path=''):
    """返回仍含个人信息的字段路径；不返回命中内容。"""
    if isinstance(value, str):
        return [path] if redact_personal(value) != value else []
    items = (value.items() if isinstance(value, dict)
             else enumerate(value) if isinstance(value, list) else ())
    return [found for key, item in items for found in personal_findings(item, f'{path}/{key}')]
