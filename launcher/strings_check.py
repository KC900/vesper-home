#!/usr/bin/env python3
"""Checks Vesper's on-screen text: res/values/strings.xml (English) and translations/values-<lang>/strings.xml.

    python3 launcher/strings_check.py              check everything; exit 1 on a fault (build.sh runs this first)
    python3 launcher/strings_check.py --notes      the same, and list what each draft still lacks
    python3 launcher/strings_check.py --offered    print the languages the build takes in (translations/OFFERED)
    python3 launcher/strings_check.py --sync       bring every translation file in line with the English
    python3 launcher/strings_check.py --rename old_name new_name
                                                   the English renamed a text: its translations move to the new name
                                                   (rename it in res/values/strings.xml and in the code first)
    python3 launcher/strings_check.py --drop name ...
                                                   the English dropped a text: drop its translations too
    python3 launcher/strings_check.py --reviewed nl remote_title ...
                                                   after updating those texts: record that they match today's English
    python3 launcher/strings_check.py --new pt     start a translation file for another language
    python3 launcher/strings_check.py --xml-uses   list the texts Android's own XML shows (the host checks use it)
    python3 launcher/strings_check.py --apk BADGING RESOURCES
                                                   (build.sh) the built app, from `aapt2 dump badging` and `aapt2 dump
                                                   resources`: exactly the offered languages, each with every text
    python3 launcher/strings_check.py --selftest   show that each rule catches what it's for, in every language

A translation file has, right above each text, the English it was translated from, in a comment ("en: ..."; a plural
has one per quantity, "en one: ..."). When the English changes, that comment no longer matches, and the translation
counts as outdated until someone updates it and runs --reviewed (or copies the new English into the comment). Sync
never writes that comment over an existing translation: only a translator can say a text matches the English. A
translator's own note goes in a comment above those; it's kept and never compared. Nothing goes inside a <plurals>.
Sync never drops a translation on its own: a translated text the English no longer has stops it until it's named in
--rename or --drop. --reviewed changes nothing but the comments it's asked to, so the file must be in step first.
Sync writes nothing until every file reads back whole, and then replaces each file in one step.

A language is built into the app only once it's listed in translations/OFFERED, after two independent reviews.
Until then a TV in that language shows English, as before. An offered language must be complete and up to date. A
draft may have untranslated and outdated texts, but never a broken one: a broken placeholder can crash a screen.
All text lives in res/values/strings.xml and translations/: no other file in res/ may define text. Android's own XML
(the manifest, res/xml, styles) shows a text as it's written, so it may only use texts with nothing to fill in.

The text rules are deliberately narrow, so that this checker, the host checks and Android all read a text the same
way: UTF-8, no markup, no leading or trailing spaces, no double spaces, something visible, and only the escapes
\\n \\' \\" and \\\\. Placeholders are %s and %d, numbered (%1$s, %2$d, from 1, in plain digits) when there's more
than one; a line break is \\n, never %n. A formatted="false" text shows its % signs as they are, so it may hold a
plain % but nothing shaped like a placeholder. Needs Python 3.8 or newer.
"""
import os
import re
import shutil
import sys
import tempfile
import unicodedata
import xml.etree.ElementTree as ET

HERE = os.path.dirname(os.path.abspath(__file__))

# Android's plural categories that a language uses for whole numbers: (needed, allowed as well).
# A language that isn't listed can't be offered or drafted: look up its rules first (CLDR) and add a line.
# French, Spanish, Italian and Portuguese "many" is for millions (newer Android); without it Android uses "other".
PLURALS = {
    'nl': ({'one', 'other'}, set()),
    'fr': ({'one', 'other'}, {'many'}),
    'es': ({'one', 'other'}, {'many'}),
    'pl': ({'one', 'few', 'many', 'other'}, set()),
    'de': ({'one', 'other'}, set()),
    'it': ({'one', 'other'}, {'many'}),
    # Brazilian Portuguese, in values-pt so a TV set to Portugal's Portuguese gets it too. 0 counts as "one" here.
    'pt': ({'one', 'other'}, {'many'}),
}
NAMES = {'nl': 'Dutch (Nederlands)', 'fr': 'French (Français)', 'pl': 'Polish (Polski)', 'es': 'Spanish (Español)',
         'de': 'German (Deutsch)', 'it': 'Italian (Italiano)', 'pt': 'Brazilian Portuguese (Português do Brasil)'}
QUANTITIES = ('zero', 'one', 'two', 'few', 'many', 'other')
# Not shown: the language a file's texts are in ("en" in the English, the file's own code in a translation).
# Vesper names languages and countries in it (Tr.locale).
LANGUAGE_MARK = 'tr_language'
NAME = re.compile(r'[a-z][a-z0-9_]*\Z')
DIR = re.compile(r'values-([a-z]{2,3})\Z')
TOKEN = re.compile(r'%(?:([0-9]+)\$)?(.)?')
HISTORY = re.compile(r'en(?: (zero|one|two|few|many|other))?: ')
ESCAPES = {'n': '\n', "'": "'", '"': '"', '\\': '\\'}
TEXT_TAGS = ('string', 'plurals', 'string-array', 'array')
# A % that a formatted="false" text would show as it is, though it reads like a placeholder ("%s", "%1$d", "%q").
SHAPED = re.compile(r'%(?:[0-9]+\$)?[A-Za-z]')
# A reference from Android's XML to one of the app's texts: @string/x, @com.vesper.home:string/x, @*string/x.
REF = re.compile(r'@\*?(?:([A-Za-z][A-Za-z0-9_.]*):)?(string|plurals)/([A-Za-z0-9_.]+)\Z')
DECLARED = re.compile(rb'<\?xml[^>]*?encoding\s*=\s*["\']([A-Za-z0-9._-]+)["\']')
# Characters that take up a letter's place but show nothing (Hangul and Braille fillers).
BLANKS = set('ᅟᅠㅤﾠ⠀')


class Text:
    """One string, or one item of a plural, as written in the file."""

    def __init__(self, raw, where):
        self.raw = raw
        self.where = where


class Entry:
    def __init__(self, name, kind, where):
        self.name = name
        self.kind = kind            # 'string' or 'plurals'
        self.where = where
        self.texts = {}             # quantity ('' for a string) -> Text, in file order
        self.formatted = True
        self.translatable = True
        self.notes = []             # a translator's comments above it: kept, never compared
        self.history = []           # the "en: ..." comments above it: the English it was translated from

    def filled(self):
        return bool(self.texts) and all(x.raw for x in self.texts.values())


class Entries(dict):
    """The file's entries by name, in order, and the comments after the last one."""
    trailing = ()


def load(path, problems, comments=True):
    """The top element of a UTF-8 XML file, or None (the problem said)."""
    shown = os.path.relpath(path, HERE)
    try:
        with open(path, 'rb') as f:
            data = f.read()
        declared = DECLARED.match(data)
        if declared and declared.group(1).lower().replace(b'_', b'-') not in (b'utf-8', b'utf8'):
            problems.append('%s: save it as UTF-8 (it says %s)' % (shown, declared.group(1).decode('ascii')))
            return None
        data.decode('utf-8')
        parser = ET.XMLParser(target=ET.TreeBuilder(insert_comments=comments))
        parser.feed(data)
        return parser.close()
    except UnicodeDecodeError as e:
        problems.append('%s: not UTF-8 (save it as UTF-8): %s' % (shown, e))
    except (ET.ParseError, OSError) as e:
        problems.append('%s: not readable as XML: %s' % (shown, e))
    return None


def parse(path, problems):
    """The file's entries. A file that can't be read at all gives None."""
    root = load(path, problems)
    if root is None:
        return None
    shown = os.path.relpath(path, HERE)
    if root.tag != 'resources':
        problems.append('%s: the outer element must be <resources>' % shown)
        return None
    if root.attrib:
        problems.append('%s: <resources> takes no attributes' % shown)
    if (root.text or '').strip():
        problems.append('%s: text outside any entry: "%s"' % (shown, root.text.strip()))
    entries, pending = Entries(), []
    for child in root:
        if (child.tail or '').strip():
            problems.append('%s: text outside any entry, after %s: "%s"'
                            % (shown, 'a comment' if child.tag is ET.Comment else child.get('name') or child.tag, child.tail.strip()))
        if child.tag is ET.Comment:
            pending.append((child.text or '').strip())
            continue
        where = '%s: %s' % (shown, child.get('name') or child.tag)
        name = child.get('name')
        if child.tag not in ('string', 'plurals'):
            problems.append('%s: only <string> and <plurals> belong here' % where)
            pending = []
            continue
        if not name or not NAME.match(name):
            problems.append('%s: a name is lower case letters, digits and _' % where)
            pending = []
            continue
        if name in entries:
            problems.append('%s: the same name twice' % where)
            pending = []
            continue
        e = Entry(name, child.tag, where)
        for c in pending:
            (e.history if HISTORY.match(c) else e.notes).append(c)
        pending = []
        e.formatted = child.get('formatted', 'true') != 'false'
        e.translatable = child.get('translatable', 'true') != 'false'
        extra = set(child.attrib) - {'name', 'formatted', 'translatable'}
        if extra:
            problems.append('%s: attributes this checker doesn\'t know: %s' % (where, ', '.join(sorted(extra))))
        if child.tag == 'string':
            if len(child):
                problems.append('%s: no markup inside a text' % where)
            e.texts[''] = Text(child.text or '', where)
        else:
            if (child.text or '').strip():
                problems.append('%s: text outside an <item>' % where)
            for item in child:
                if item.tag is ET.Comment:
                    problems.append('%s: a comment inside a <plurals>: put notes above it' % where)
                    continue
                q = item.get('quantity')
                if item.tag != 'item' or q not in QUANTITIES:
                    problems.append('%s: a plural holds <item quantity="..."> with one of %s' % (where, ', '.join(QUANTITIES)))
                    continue
                if q in e.texts:
                    problems.append('%s: quantity "%s" twice' % (where, q))
                    continue
                if set(item.attrib) != {'quantity'}:
                    problems.append('%s %s: an <item> takes quantity="..." only' % (where, q))
                if len(item):
                    problems.append('%s %s: no markup inside a text' % (where, q))
                if (item.tail or '').strip():
                    problems.append('%s: text outside an <item>' % where)
                e.texts[q] = Text(item.text or '', '%s %s' % (where, q))
        entries[name] = e
    entries.trailing = pending
    return entries


def decode(text, problems):
    """The text as it shows on screen. Anything outside the narrow rules is a problem, by where it is."""
    raw = text.raw
    if raw != raw.strip():
        problems.append('%s: no spaces at the start or end' % text.where)
    if '\n' in raw or '\t' in raw or '\r' in raw:
        problems.append('%s: a line break is written \\n, never typed' % text.where)
    if '  ' in raw:
        problems.append('%s: no double spaces (Android joins them)' % text.where)
    if raw[:1] in ('@', '?'):
        problems.append('%s: a text can\'t start with @ or ? (Android reads that as a reference)' % text.where)
    out, i = [], 0
    while i < len(raw):
        ch = raw[i]
        if ch == '\\':
            nxt = raw[i + 1] if i + 1 < len(raw) else ''
            if nxt not in ESCAPES:
                problems.append('%s: \\%s isn\'t one of \\n \\\' \\" \\\\' % (text.where, nxt))
                return None
            out.append(ESCAPES[nxt])
            i += 2
            continue
        if ch in '\'"':
            problems.append('%s: write %s as \\%s' % (text.where, ch, ch))
            return None
        out.append(ch)
        i += 1
    return ''.join(out)


def visible(shown):
    """Something shows on screen: not only spaces, joiners and other invisible characters (joiners inside a word are
    fine)."""
    return any(not c.isspace() and c not in BLANKS and unicodedata.category(c) not in ('Cc', 'Cf', 'Mn', 'Me') for c in shown)


def placeholders(shown, where, formatted, problems):
    """{index: 's' or 'd'} for the text, or None when its % signs are wrong."""
    if not formatted:
        m = SHAPED.search(shown)
        if m:
            problems.append('%s: formatted="false" shows "%s" on screen as it is: nothing fills it in (a plain %% sign is fine)'
                            % (where, m.group(0)))
            return None
        return {}
    found, numbered, plain = {}, 0, 0
    for m in TOKEN.finditer(shown):
        index, conv = m.group(1), m.group(2)
        if conv == '%' and index is None:
            continue
        if conv not in ('s', 'd'):
            problems.append('%s: "%s" isn\'t a placeholder: use %%s, %%d or %%1$s (plain digits); a line break is \\n; '
                            'a %% sign in a text without placeholders needs formatted="false"' % (where, m.group(0)))
            return None
        if index is None:
            plain += 1
            index = plain
        else:
            numbered += 1
            index = int(index)
            if index < 1:
                problems.append('%s: placeholders count from %%1$' % where)
                return None
        if index in found and found[index] != conv:
            problems.append('%s: %%%d$ is used as both %%s and %%d' % (where, index))
            return None
        found[index] = conv
    if numbered and plain:
        problems.append('%s: number every placeholder, or none' % where)
        return None
    if plain > 1:
        problems.append('%s: more than one placeholder: number them (%%1$s, %%2$d) so a translation can reorder them' % where)
        return None
    if not found and '%' in shown:
        problems.append('%s: a %% sign in a text without placeholders needs formatted="false"' % where)
        return None
    return found


def show(args):
    return '[' + ', '.join('%d%s' % (i, c) for i, c in sorted(args.items())) + ']' if args else 'none'


def plural_item_args(args, every, where, problems):
    """A plural's other items may leave out the count (%1$), never anything else."""
    wanted = {i: c for i, c in every.items() if i != 1}
    have = {i: c for i, c in args.items() if i != 1}
    if have != wanted or (1 in args and args[1] != every.get(1)):
        problems.append('%s: placeholders %s, the English has %s (only the count, %%1$, may be left out here)'
                        % (where, show(args), show(every)))


class Shape:
    """What a text needs to keep in any language."""

    def __init__(self, shown, args):
        self.args = args
        self.breaks = shown.count('\n')
        self.dots = shown.endswith('\u2026')


def english(root, problems):
    entries = parse(os.path.join(root, 'res', 'values', 'strings.xml'), problems)
    if entries is None:
        return None
    for e in entries.values():
        e.shapes = {}
        for q, t in e.texts.items():
            shown = decode(t, problems)
            if shown is None:
                continue
            if not shown:
                problems.append('%s: empty' % t.where)
            elif not visible(shown):
                problems.append('%s: nothing visible (only spaces or invisible characters)' % t.where)
            if '--' in t.raw:
                problems.append('%s: no "--" in English (it goes into the translators\' comments)' % t.where)
            args = placeholders(shown, t.where, e.formatted, problems)
            if args is not None:
                # In a plural %1$ is the count; a text may leave it out and show the number another way (%2$s:
                # "31,482 votes", with the TV's separators), the count then only picks the form.
                start = 2 if e.kind == 'plurals' and 1 not in args else 1
                if args and sorted(args) != list(range(start, max(args) + 1)):
                    problems.append('%s: placeholders %s: number them 1, 2, 3 without gaps' % (t.where, show(args)))
                e.shapes[q] = Shape(shown, args)
        if e.kind == 'plurals':
            if set(e.texts) - {'one', 'other'}:
                problems.append('%s: English uses "one" and "other" only' % e.where)
            if 'other' not in e.texts:
                problems.append('%s: a plural needs "other"' % e.where)
            elif 'other' in e.shapes:
                for q, s in e.shapes.items():
                    if q != 'other':
                        plural_item_args(s.args, e.shapes['other'].args, e.texts[q].where, problems)
    mark = entries.get(LANGUAGE_MARK)
    if mark is None or mark.kind != 'string' or not mark.translatable or mark.texts[''].raw != 'en':
        problems.append('res/values/strings.xml: %s must be there, translatable, and say en (the language of these texts)'
                        % LANGUAGE_MARK)
    return entries


def expected_history(e):
    if e.kind == 'string':
        return ['en: ' + e.texts[''].raw]
    return ['en %s: %s' % (q, e.texts[q].raw) for q in QUANTITIES if q in e.texts]


def offered(root, problems):
    path = os.path.join(root, 'translations', 'OFFERED')
    langs = []
    if not os.path.exists(path):
        return langs
    for n, line in enumerate(open(path, encoding='utf-8').read().split('\n'), 1):
        line = line.split('#', 1)[0].strip()
        if not line:
            continue
        if line not in PLURALS:
            problems.append('translations/OFFERED line %d: "%s" has no plural rules in strings_check.py' % (n, line))
        elif not os.path.exists(os.path.join(root, 'translations', 'values-' + line, 'strings.xml')):
            problems.append('translations/OFFERED line %d: "%s" has no translations/values-%s/strings.xml' % (n, line, line))
        elif line in langs:
            problems.append('translations/OFFERED line %d: "%s" twice' % (n, line))
        else:
            langs.append(line)
    return langs


def languages(root, problems):
    base = os.path.join(root, 'translations')
    found = []
    if not os.path.isdir(base):
        return found
    for d in sorted(os.listdir(base)):
        full = os.path.join(base, d)
        if not os.path.isdir(full):
            continue
        m = DIR.match(d)
        if not m:
            problems.append('translations/%s: a language folder is values-<code>, like values-nl' % d)
        elif m.group(1) not in PLURALS:
            problems.append('translations/%s: no plural rules for "%s" in strings_check.py yet' % (d, m.group(1)))
        elif not os.path.exists(os.path.join(full, 'strings.xml')):
            problems.append('translations/%s: no strings.xml' % d)
        else:
            found.append(m.group(1))
    return found


def scan_res(root, problems):
    """Every values folder the build compiles: text is only allowed in res/values/strings.xml."""
    res = os.path.join(root, 'res')
    for d in sorted(os.listdir(res)) if os.path.isdir(res) else []:
        if d != 'values' and not d.startswith('values-'):
            continue
        for f in sorted(os.listdir(os.path.join(res, d))):
            if d == 'values' and f == 'strings.xml':
                continue
            path = os.path.join(res, d, f)
            if not f.endswith('.xml'):
                continue
            top = load(path, problems, comments=False)
            if top is None:
                continue
            for child in top:
                if child.tag in TEXT_TAGS or (child.tag == 'item' and child.get('type') in TEXT_TAGS):
                    problems.append('res/%s/%s: %s: on-screen text belongs in res/values/strings.xml '
                                    '(translations in translations/)' % (d, f, child.get('name') or child.tag))


def xml_files(root):
    """The XML Android reads besides the text itself: the manifest and every .xml under res/."""
    found = []
    manifest = os.path.join(root, 'AndroidManifest.xml')
    if os.path.exists(manifest):
        found.append(manifest)
    res = os.path.join(root, 'res')
    for d in sorted(os.listdir(res)) if os.path.isdir(res) else []:
        if not os.path.isdir(os.path.join(res, d)):
            continue
        for f in sorted(os.listdir(os.path.join(res, d))):
            if f.endswith('.xml') and not (d == 'values' and f == 'strings.xml'):
                found.append(os.path.join(res, d, f))
    return found


def xml_uses(root, en, problems):
    """The texts Android's own XML shows ({'string/name', 'plurals/name'}), from every attribute and element text.
    XML shows a text as it's written: it can't fill in a placeholder or pick a plural's form, so those are problems."""
    used, app = set(), 'com.vesper.home'
    for path in xml_files(root):
        top = load(path, problems, comments=False)
        if top is None:
            continue
        if os.path.basename(path) == 'AndroidManifest.xml':
            app = top.get('package') or app
        shown = os.path.relpath(path, root)
        for el in top.iter():
            for value in list(el.attrib.values()) + [el.text or '']:
                m = REF.match(value.strip())
                if not m or m.group(1) not in (None, app):
                    continue
                kind, name = m.group(2), m.group(3)
                used.add(kind + '/' + name)
                e = en.get(name) if en is not None else None
                if kind == 'plurals':
                    problems.append('%s: @plurals/%s: XML can\'t pick a plural\'s form or fill in its count: show it '
                                    'from Java, through Tr.n' % (shown, name))
                elif e is not None and e.kind == 'string' and e.formatted and '' in e.shapes and e.shapes[''].args:
                    problems.append('%s: @string/%s has placeholders, which XML shows as they are: show it from Java, '
                                    'through Tr.s' % (shown, name))
    return used


def read_text(path, what, problems):
    try:
        with open(path, encoding='utf-8') as f:
            return f.read()
    except (OSError, UnicodeDecodeError) as e:
        problems.append('can\'t read %s (%s): %s' % (path, what, e))
        return None


def apk_languages(badging, problems):
    """The languages of every resource in the built app, from `aapt2 dump badging` ("locales: '--_--' 'nl' 'sr-Latn'"),
    which tells a language from a UI mode (car-VE, the language, from car, the car dock)."""
    for line in badging.split('\n'):
        if line.startswith('locales:'):
            return {re.split('[-_]', tag)[0] for tag in re.findall(r"'([^']*)'", line) if tag != '--_--'}
    problems.append('aapt2 dump badging has no "locales:" line: can\'t tell which languages the app holds')
    return None


def apk_texts(dump):
    """{'string/name': {configuration, ...}} from `aapt2 dump resources` ('' is the default, English)."""
    texts, current = {}, None
    for line in dump.split('\n'):
        m = re.match(r'    resource 0x[0-9a-fA-F]+ ([a-z-]+)/(\S+)', line)
        if m:
            current = m.group(1) + '/' + m.group(2) if m.group(1) in ('string', 'plurals') else None
            if current:
                texts[current] = set()
            continue
        # a configuration has no spaces ("nl", "b+sr+Latn", "land-v21"); aapt2 indents a text's later lines the
        # same way, and one of those may start with something in brackets
        m = re.match(r'      \(([A-Za-z0-9+_-]*)\) ', line)
        if m and current:
            texts[current].add(m.group(1))
    return texts


def check_apk(root, badging_path, resources_path, problems):
    """The built app holds exactly the offered languages, whatever kind of resource brought one in, and has every text
    in English and in each offered language: nothing more, nothing less."""
    want = set(offered(root, problems))
    badging = read_text(badging_path, 'aapt2 dump badging', problems)
    dump = read_text(resources_path, 'aapt2 dump resources', problems)
    en = english(root, problems)
    if badging is None or dump is None or en is None:
        return
    have = apk_languages(badging, problems)
    if have is not None:
        for lang in sorted(have - want):
            problems.append('the app holds %s, which isn\'t offered' % lang)
        for lang in sorted(want - have):
            problems.append('%s is offered but the app doesn\'t hold it' % lang)
    texts = apk_texts(dump)
    expected = {e.kind + '/' + n for n, e in en.items()}
    for key in sorted(expected - set(texts)):
        problems.append('the app has no %s' % key)
    for key in sorted(set(texts) - expected):
        problems.append('the app has %s, which res/values/strings.xml hasn\'t' % key)
    for key, configs in sorted(texts.items()):
        if '' not in configs:
            problems.append('the app has no English for %s' % key)
        for c in sorted(configs - {''} - want):
            problems.append('the app has %s for "%s", which isn\'t an offered language' % (key, c))
    for lang in sorted(want):
        missing = sorted(n for n, e in en.items() if e.translatable and lang not in texts.get(e.kind + '/' + n, ()))
        if missing:
            problems.append('%s is offered, but the app has no %s for %d texts: %s'
                            % (lang, NAMES.get(lang, lang), len(missing), ', '.join(missing)))


def check_language(root, lang, en, is_offered, problems, notes, for_sync=False, path=None):
    """Faults in one translation file go to problems; untranslated and outdated texts in a draft go to notes.
    for_sync: texts no longer in the English aren't faults here (sync decides what happens to them).
    path: another copy of the file to read (sync's new one)."""
    path = path or os.path.join(root, 'translations', 'values-' + lang, 'strings.xml')
    entries = parse(path, problems)
    if entries is None:
        return None
    gaps = problems if is_offered else notes
    needed, allowed = PLURALS[lang]
    untranslated = outdated = 0
    for name, t in entries.items():
        e = en.get(name)
        if e is None or not e.translatable:
            if not for_sync:
                problems.append('%s: %s' % (t.where, 'not in the English (gone, or misspelt)' if e is None
                                            else 'the English is marked translatable="false"'))
            continue
        if e.kind != t.kind:
            problems.append('%s: the English is a <%s>' % (t.where, e.kind))
            continue
        if e.formatted != t.formatted:
            problems.append('%s: formatted="false" must match the English' % t.where)
        if t.kind == 'plurals':
            extra = set(t.texts) - needed - allowed
            if extra:
                problems.append('%s: %s doesn\'t use %s' % (t.where, lang, ', '.join(sorted(extra))))
        if not t.filled() or (t.kind == 'plurals' and not needed <= set(t.texts)):
            untranslated += 1
            gaps.append('%s: not translated yet' % t.where)
        if t.history != expected_history(e):
            outdated += 1
            gaps.append('%s: the English has changed since it was translated (or its "en:" comment is missing): '
                        'update the text, then run --reviewed %s %s\n      was: %s\n      now: %s'
                        % (t.where, lang, name, ' | '.join(t.history) if t.history else '(no "en:" comment)',
                           ' | '.join(expected_history(e))))
        every = {}
        for s in e.shapes.values():
            every.update(s.args)
        ref = e.shapes.get('' if e.kind == 'string' else 'other')
        for q, x in t.texts.items():
            if not x.raw:
                continue
            shown = decode(x, problems)
            if shown is None:
                continue
            if not visible(shown):
                problems.append('%s: nothing visible (only spaces or invisible characters): leave it empty until it\'s translated' % x.where)
            if name == LANGUAGE_MARK and shown != lang:
                problems.append('%s: write this file\'s language code, %s: Vesper names languages and countries in the '
                                'language it says' % (x.where, lang))
            args = placeholders(shown, x.where, t.formatted, problems)
            if args is None or ref is None:
                continue
            if e.kind == 'string' or q == 'other':
                if args != ref.args:
                    problems.append('%s: placeholders %s, the English has %s' % (x.where, show(args), show(ref.args)))
            else:
                plural_item_args(args, every, x.where, problems)
            if shown.count('\n') != ref.breaks:
                problems.append('%s: %d line breaks, the English has %d' % (x.where, shown.count('\n'), ref.breaks))
            if shown.endswith('\u2026') != ref.dots:
                problems.append('%s: the \u2026 at the end must match the English' % x.where)
    for name, e in en.items():
        if e.translatable and name not in entries:
            untranslated += 1
            gaps.append('%s: %s missing' % (os.path.relpath(path, HERE), name))
    return untranslated, outdated


def run(root):
    """(problems, notes, summary lines)."""
    problems, notes, lines = [], [], []
    en = english(root, problems)
    scan_res(root, problems)
    langs = languages(root, problems)
    on = offered(root, problems)
    if en is None:
        return problems, notes, lines
    xml_uses(root, en, problems)
    for lang in langs:
        got = check_language(root, lang, en, lang in on, problems, notes)
        if got:
            lines.append('%s: %s, %d untranslated, %d outdated' % (lang, 'offered' if lang in on else 'draft', got[0], got[1]))
    return problems, notes, lines


# ------------------------------------------------------------------ writing translation files

def xml_text(s):
    return s.replace('&', '&amp;').replace('<', '&lt;').replace('>', '&gt;')


def comment(s):
    return '<!-- %s -->' % s


def header(lang):
    return ('<?xml version="1.0" encoding="utf-8"?>\n'
            '<!--\n'
            '    Vesper Home in %s.\n'
            '    Right above each text is the English it was translated from ("en: ..."). Change only the text between the tags.\n'
            '    When the English changes, the checker says so: update the text, then copy the new English into its\n'
            '    "en:" comment (launcher/strings_check.py can do that for you: see the top of that file).\n'
            '    A note of your own goes in a comment above the "en:" ones. Nothing goes inside a <plurals>.\n'
            '    Keep %%s, %%d and %%1$s as they are: they are filled in on screen. Write \' as \\\' and a line break as \\n.\n'
            '    This file is built into Vesper only once the language is listed in translations/OFFERED.\n'
            '-->\n'
            '<resources>\n') % NAMES.get(lang, lang)


def write_language(lang, en, old, reviewed=()):
    """The file as it should be: the English order, every translation and note kept. The "en:" comment is today's
    English only for a text with nothing translated yet, or one named in reviewed; any other keeps the comment it had,
    or none, so it stays outdated until a translator says otherwise."""
    needed = PLURALS[lang][0]
    out = [header(lang)]
    for name, e in en.items():
        if not e.translatable:
            continue
        t = old.get(name) if old else None
        if t is None or not any(x.raw for x in t.texts.values()) or name in reviewed:
            history = expected_history(e)
        else:
            history = t.history
        block = ['    ' + comment(c) for c in (t.notes if t is not None else [])]
        block += ['    ' + comment(c) for c in history]
        attrs = '' if e.formatted else ' formatted="false"'
        if e.kind == 'string':
            raw = t.texts[''].raw if t is not None and '' in t.texts else ''
            if name == LANGUAGE_MARK and not raw:
                raw = lang  # not for translators: the file's own language, filled in
            block.append('    <string name="%s"%s>%s</string>' % (name, attrs, xml_text(raw)))
        else:
            block.append('    <plurals name="%s"%s>' % (name, attrs))
            have = dict(t.texts) if t is not None else {}
            for q in QUANTITIES:
                if q in have or q in needed:
                    raw = have[q].raw if q in have else ''
                    block.append('        <item quantity="%s">%s</item>' % (q, xml_text(raw)))
            block.append('    </plurals>')
        out.append('\n'.join(block) + '\n\n')
    trailing = getattr(old, 'trailing', ())
    if trailing:
        out.append(''.join('    %s\n' % comment(c) for c in trailing))
    else:
        out[-1] = out[-1].rstrip('\n') + '\n'
    out.append('</resources>\n')
    return ''.join(out)


def lost(lang, old, new, en, reviewed):
    """What a rewrite would lose of a file: a translation, a note, or the English a text was translated from."""
    out = []
    if new is None:
        return ['%s: the new file doesn\'t read back' % lang]
    for name, t in (old or {}).items():
        if name not in en or not en[name].translatable:
            continue
        n = new.get(name)
        if n is None:
            out.append('%s: %s would be lost' % (lang, name))
            continue
        for q, x in t.texts.items():
            if x.raw and (q not in n.texts or n.texts[q].raw != x.raw):
                out.append('%s: %s%s: the translation would change' % (lang, name, ' ' + q if q else ''))
        if n.notes != t.notes:
            out.append('%s: %s: a note would change' % (lang, name))
        if name not in reviewed and any(x.raw for x in t.texts.values()) and n.history != t.history:
            out.append('%s: %s: the English it was translated from would change' % (lang, name))
    return out


def sync(root, only=None, reviewed=None, rename=None, drop=()):
    """Brings the translation files in line with the English. reviewed=(lang, names): records only those texts as
    reviewed (the file must be in step already). rename=(old, new): the English renamed a text; its translations
    move along. drop: texts the English dropped whose translations go too. Writes nothing while any file has a fault,
    while a translated text the English no longer has isn't named in rename or drop, or while a new file wouldn't
    read back whole; then replaces each file in one step."""
    problems, ignore = [], []
    en = english(root, problems)
    scan_res(root, problems)
    every = languages(root, problems)
    offered(root, problems)
    langs = [only] if only else every
    olds, befores = {}, {}
    if en is not None:
        xml_uses(root, en, problems)
        current = {n for n, e in en.items() if e.translatable}
        if rename:
            if rename[0] in current:
                problems.append('--rename: %s is still in the English' % rename[0])
            if rename[1] not in current:
                problems.append('--rename: %s isn\'t in the English' % rename[1])
        for name in drop:
            if name in current:
                problems.append('--drop: %s is in the English: only a text the English dropped can go' % name)
        found = set()
        for lang in langs:
            path = os.path.join(root, 'translations', 'values-' + lang, 'strings.xml')
            if not os.path.exists(path):
                continue
            with open(path, 'rb') as f:
                befores[lang] = f.read()
            before = len(problems)
            check_language(root, lang, en, False, problems, ignore, for_sync=True)
            old = parse(path, [])
            if old is None or len(problems) > before:
                continue
            if rename and rename[0] in old and rename[1] in current:
                t = old.pop(rename[0])
                found.add(rename[0])
                if rename[1] in old and any(x.raw for x in old[rename[1]].texts.values()):
                    problems.append('%s: both %s and %s hold a translation: keep one by hand first' % (lang, rename[0], rename[1]))
                elif t.kind != en[rename[1]].kind:
                    problems.append('%s: %s is a <%s>, the English %s a <%s>' % (lang, rename[0], t.kind, rename[1], en[rename[1]].kind))
                else:
                    t.name = rename[1]
                    old[rename[1]] = t
            for name in [n for n in old if n not in current]:
                t = old.pop(name)
                if name in drop:
                    found.add(name)
                elif any(x.raw for x in t.texts.values()):
                    problems.append('%s: %s holds a translation but isn\'t in the English. If the English renamed it, run '
                                    '--rename %s <new name>; if it\'s gone for good, --drop %s' % (lang, name, name, name))
            olds[lang] = old
        unknown = sorted(set(drop) - found) + ([rename[0]] if rename and rename[0] not in found else [])
        if unknown and not problems:
            problems += ['no translation holds %s (misspelt?)' % name for name in unknown]
    if reviewed and en is not None:
        lang, names = reviewed
        old = olds.get(lang)
        for name in names:
            t = (old or {}).get(name)
            if name not in en or not en[name].translatable:
                problems.append('%s: no such text in the English' % name)
            elif t is None or not t.filled() or (t.kind == 'plurals' and not PLURALS[lang][0] <= set(t.texts)):
                problems.append('%s: %s isn\'t translated yet, so there\'s nothing to mark as reviewed' % (lang, name))
        if old is not None and write_language(lang, en, old).encode('utf-8') != befores.get(lang):
            problems.append('%s isn\'t in step with the English (a text added, gone or moved): run --sync first, '
                            'then --reviewed, which changes nothing but the comments it\'s asked to' % lang)
    names = set(reviewed[1]) if reviewed else set()
    temps, made = [], []
    try:
        if not problems and en is not None:
            for lang in langs:
                text = write_language(lang, en, olds.get(lang), names).encode('utf-8')
                path = os.path.join(root, 'translations', 'values-' + lang, 'strings.xml')
                if text == befores.get(lang):
                    continue
                folder = os.path.dirname(path)
                if not os.path.isdir(folder):
                    os.makedirs(folder)
                    made.append(folder)
                fd, tmp = tempfile.mkstemp(prefix='.strings-', suffix='.xml', dir=folder)
                with os.fdopen(fd, 'wb') as f:
                    f.write(text)
                temps.append((lang, tmp, path))
                # it must read back whole before anything is replaced: no fault, nothing lost
                p = []
                check_language(root, lang, en, False, p, [], path=tmp)
                p += lost(lang, olds.get(lang), parse(tmp, []), en, names)
                problems += ['%s, as sync would write it: %s' % (lang, x) for x in p]
        if problems or en is None:
            for p in problems:
                print('PROBLEM ' + p)
            print('Nothing written: fix the problems first.')
            return 1
        for lang, tmp, path in temps:
            os.replace(tmp, path)
        temps = []
    finally:
        for _, tmp, _ in temps:
            if os.path.exists(tmp):
                os.remove(tmp)
        for folder in made:
            if os.path.isdir(folder) and not os.listdir(folder):
                os.rmdir(folder)
    for lang in langs:
        changed = befores.get(lang) != write_language(lang, en, olds.get(lang), names).encode('utf-8')
        print('%s: %s%s%s%s' % (lang, 'written' if changed else 'unchanged',
                                ('; reviewed: ' + ', '.join(sorted(names))) if names else '',
                                ('; renamed %s to %s' % rename) if rename and changed else '',
                                ('; dropped: ' + ', '.join(sorted(drop))) if drop and changed else ''))
    return 0


# ------------------------------------------------------------------ the self test

EN = '''<?xml version="1.0" encoding="utf-8"?>
<resources>
    <string name="tr_language">en</string>
    <!-- a section heading -->
    <string name="a11y">Accessibility</string>
    <string name="title">Remote buttons</string>
    <string name="open">Open %s</string>
    <string name="pair">%1$s: %2$d</string>
    <string name="add">Add a button\u2026</string>
    <string name="two">One line.\\nAnother line.</string>
    <string name="its">It\\'s here</string>
    <string name="pct" formatted="false">100% sure</string>
    <string name="brand" translatable="false">Vesper</string>
    <plurals name="count">
        <item quantity="one">%d button</item>
        <item quantity="other">%d buttons</item>
    </plurals>
    <plurals name="files">
        <item quantity="one">%1$d file in %2$s</item>
        <item quantity="other">%1$d files in %2$s</item>
    </plurals>
</resources>
'''
BASE = {'a11y': 'Toegankelijkheid', 'title': 'Knoppen', 'open': '%s openen', 'pair': '%2$d: %1$s', 'add': 'Knop toevoegen\u2026',
        'two': 'Een regel.\\nNog een regel.', 'its': 'Het is hier', 'pct': '100% zeker'}
FORMS = {'count': {'one': '%d knop', 'few': '%d knopy', 'many': '%d knopów', 'other': '%d knoppen'},
         'files': {'one': '%1$d bestand in %2$s', 'few': '%1$d pliki w %2$s', 'many': '%1$d plików w %2$s', 'other': '%1$d bestanden in %2$s'}}


def quiet(f, *args, **kw):
    """f(*args) without its printing (the self test's sync runs)."""
    return said(f, *args, **kw)[0]


def said(f, *args, **kw):
    """(f(*args), what it printed)."""
    import contextlib
    import io
    out = io.StringIO()
    with contextlib.redirect_stdout(out):
        result = f(*args, **kw)
    return result, out.getvalue()


def snapshot(root):
    """Every file under translations/, byte for byte (also what isn't a translation, like a stray temporary file)."""
    files = {}
    for d, _, names in os.walk(os.path.join(root, 'translations')):
        for n in names:
            with open(os.path.join(d, n), 'rb') as f:
                files[os.path.relpath(os.path.join(d, n), root)] = f.read()
    return files


def selftest():
    failures = []
    base = tempfile.mkdtemp(prefix='strings-check-')
    try:
        def lay(offered_text='', edit=None, en_text=EN):
            """A small project: English, every language complete and up to date, and an edit to one file."""
            root = tempfile.mkdtemp(dir=base)
            os.makedirs(os.path.join(root, 'res', 'values'))
            open(os.path.join(root, 'res', 'values', 'strings.xml'), 'w', encoding='utf-8').write(en_text)
            p = []
            en = english(root, p)
            assert not p, p
            for lang in PLURALS:
                old = {}
                for name, e in en.items():
                    if not e.translatable:
                        continue
                    t = Entry(name, e.kind, name)
                    t.history = expected_history(e)
                    t.formatted = e.formatted
                    if e.kind == 'string':
                        t.texts[''] = Text(lang if name == LANGUAGE_MARK else BASE[name], name)
                    else:
                        for q in sorted(PLURALS[lang][0]):
                            t.texts[q] = Text(FORMS[name][q], name)
                    old[name] = t
                os.makedirs(os.path.join(root, 'translations', 'values-' + lang))
                text = write_language(lang, en, old)
                if edit and edit[0] == lang:
                    assert edit[1] in text, ('the edit must apply', lang, edit[1])
                    text = text.replace(edit[1], edit[2], 1)
                open(os.path.join(root, 'translations', 'values-' + lang, 'strings.xml'), 'w', encoding='utf-8').write(text)
            open(os.path.join(root, 'translations', 'OFFERED'), 'w', encoding='utf-8').write('# offered\n' + offered_text)
            return root

        def expect(label, root, problem=None, note=None):
            problems, notes, _ = run(root)
            if problem is None and problems:
                failures.append('%s: expected no problem, got %s' % (label, problems))
            if problem is not None and not any(problem in p for p in problems):
                failures.append('%s: expected a problem with "%s", got %s' % (label, problem, problems))
            if note is not None and not any(note in n for n in notes):
                failures.append('%s: expected a note with "%s", got %s' % (label, note, notes))

        good = lay(offered_text=''.join(l + '\n' for l in PLURALS))
        expect('a good set, all offered', good)
        problems, notes, lines = run(good)
        if notes or lines != ['%s: offered, 0 untranslated, 0 outdated' % l for l in sorted(PLURALS)]:
            failures.append('a good set: notes %s, summary %s' % (notes, lines))
        problems, notes, lines = run(lay())
        if problems or notes or lines != ['%s: draft, 0 untranslated, 0 outdated' % l for l in sorted(PLURALS)]:
            failures.append('a good set, drafts: problems %s, notes %s, summary %s' % (problems, notes, lines))

        # every rule, in every language: (label, old, new, the problem when offered or a draft, the note in a draft)
        broken = [
            ('a name the English lacks', 'name="title"', 'name="titel"', 'not in the English'),
            ('%s for %d', '%2$d: %1$s', '%2$s: %1$s', 'placeholders'),
            ('a placeholder lost', '%s openen', 'Openen', 'placeholders none, the English has [1s]'),
            ('a placeholder too many', '>Knoppen<', '>Knoppen %s<', 'placeholders'),
            ('%n', '>Knoppen<', '>Knoppen%n<', 'isn\'t a placeholder'),
            ('a lone %', '%s openen', '%s openen 100%', 'isn\'t a placeholder'),
            ('another digit', '%2$d: %1$s', '%2$d: %\u0661$s', 'isn\'t a placeholder'),
            ('index zero', '%2$d: %1$s', '%2$d: %0$s', 'count from'),
            ('numbered and not', '%2$d: %1$s', '%2$d: %s', 'number every placeholder'),
            ('an apostrophe', 'Het is hier', 'Het\'s hier', 'write \' as \\\''),
            ('a quote', 'Het is hier', 'Het "is" hier', 'write " as \\"'),
            ('an unknown escape', 'Het is hier', 'Het\\tis hier', 'isn\'t one of'),
            ('a typed line break', 'Een regel.\\n', 'Een regel.\n', 'never typed'),
            ('one line break less', 'Een regel.\\nNog', 'Een regel. Nog', 'line breaks'),
            ('the ellipsis', 'Knop toevoegen\u2026', 'Knop toevoegen', 'at the end'),
            ('a space at the end', '>Knoppen<', '>Knoppen <', 'start or end'),
            ('a double space', 'Het is hier', 'Het  is hier', 'double spaces'),
            ('a reference', '>Knoppen<', '>@string/x<', 'start with @'),
            ('markup', '>Knoppen<', '><b>Knoppen</b><', 'no markup'),
            ('a name twice', '<string name="title">', '<string name="title">x</string>\n    <string name="title">', 'twice'),
            ('string or plural', '<string name="title">Knoppen</string>',
             '<plurals name="title"><item quantity="other">Knoppen</item></plurals>', 'is a <string>'),
            ('formatted', 'name="pct" formatted="false"', 'name="pct"', 'formatted="false" must match'),
            ('not translatable', '</resources>', '<string name="brand">Vesper</string>\n</resources>', 'translatable="false"'),
            ('not XML', '</resources>', '', 'not readable'),
            ('a quantity no language here uses', '<item quantity="other">%d knoppen',
             '<item quantity="zero">%d knopjes</item>\n        <item quantity="other">%d knoppen', 'doesn\'t use zero'),
            ('the count lost in other', '%d knoppen', 'knoppen', 'placeholders'),
            ('the title lost in one', '%1$d bestand in %2$s', '%1$d bestand', 'only the count'),
            ('a comment inside a plural', '        <item quantity="one">%d knop',
             '        <!-- note -->\n        <item quantity="one">%d knop', 'inside a <plurals>'),
            ('text after a closing tag', '>Knoppen</string>', '>Knoppen</string> van de afstandsbediening', 'outside any entry'),
            ('text after a comment', '<!-- en: Remote buttons -->', '<!-- en: Remote buttons --> Knoppen', 'outside any entry'),
            ('text before the first entry', '<resources>\n', '<resources>\nKnoppen\n', 'outside any entry'),
            ('an attribute on <resources>', '<resources>', '<resources lang="nl">', 'takes no attributes'),
            ('an attribute on an item', '<item quantity="one">%d knop', '<item quantity="one" note="x">%d knop', 'quantity="..." only'),
            ('nothing visible', '>Knoppen<', '>&#x200B;<', 'nothing visible'),
            ('only a no-break space', '>Knoppen<', '> <', 'nothing visible'),
            ('only a combining mark', '>Knoppen<', '>́<', 'nothing visible'),
            ('only a filler', '>Knoppen<', '>ㅤ<', 'nothing visible'),
            ('a placeholder in a formatted="false" text', '>100% zeker<', '>100% zeker %1$s<', 'shows "%1$s"'),
            ('%q in a formatted="false" text', '>100% zeker<', '>%q zeker<', 'shows "%q"'),
        ]
        gaps = [
            ('one missing', '        <item quantity="one">%d knop</item>\n', '', 'not translated yet'),
            ('empty', '>Knoppen<', '><', 'not translated yet'),
            ('a missing name', '    <string name="title">Knoppen</string>\n', '', 'title missing'),
            ('changed English', '<!-- en: Remote buttons -->', '<!-- en: Remote button list -->', 'has changed'),
            ('a changed English plural', '<!-- en other: %d buttons -->', '<!-- en other: %d keys -->', 'has changed'),
            ('no "en:" comment', '    <!-- en: Remote buttons -->\n', '', 'has changed'),
        ]
        fine = [
            ('one may leave the count out', '%d knop<', 'Eén knop<'),
            ('a note of your own', '    <!-- en: Remote buttons -->', '    <!-- context: the settings row -->\n    <!-- en: Remote buttons -->'),
            ('a trailing note', '</resources>', '    <!-- the end -->\n</resources>'),
            ('a joiner inside a word', '>Knoppen<', '>Knop‍pen<'),
            ('a plain % in a formatted="false" text', '>100% zeker<', '>100 % zeker<'),
        ]
        for lang in sorted(PLURALS):
            offer = lang + '\n'
            for label, old, new, problem in broken:
                expect('%s, %s offered' % (label, lang), lay(offer, (lang, old, new)), problem)
                expect('%s, %s draft' % (label, lang), lay('', (lang, old, new)), problem)
            for label, old, new, gap in gaps:
                expect('%s, %s offered' % (label, lang), lay(offer, (lang, old, new)), gap)
                expect('%s, %s draft: a note' % (label, lang), lay('', (lang, old, new)), None, gap)
            for label, old, new in fine:
                expect('%s, %s' % (label, lang), lay(offer, (lang, old, new)))
        expect('few missing in an offered Polish', lay('pl\n', ('pl', '        <item quantity="few">%d knopy</item>\n', '')),
               'not translated yet')
        expect('many is fine in French', lay('fr\n', ('fr', '<item quantity="other">%d knoppen', '<item quantity="many">%d de knoppen</item>\n        <item quantity="other">%d knoppen')))
        expect('but not in Dutch', lay('nl\n', ('nl', '<item quantity="other">%d knoppen', '<item quantity="many">%d de knoppen</item>\n        <item quantity="other">%d knoppen')),
               'doesn\'t use many')
        for lang in sorted(PLURALS):
            wrong = 'nl' if lang != 'nl' else 'fr'
            for offer in (lang + '\n', ''):
                expect('another language\'s code, %s %s' % (lang, 'offered' if offer else 'draft'),
                       lay(offer, (lang, '>%s<' % lang, '>%s<' % wrong)), 'language code')
                expect('the English code, %s %s' % (lang, 'offered' if offer else 'draft'),
                       lay(offer, (lang, '>%s<' % lang, '>en<')), 'language code')
        mark_root = lay()
        mark_en = english(mark_root, [])
        for lang in sorted(PLURALS):
            if '<string name="%s">%s</string>' % (LANGUAGE_MARK, lang) not in write_language(lang, mark_en, {}):
                failures.append('a new draft in %s: its language mark is filled in' % lang)
        expect('offered without rules', lay(offered_text='sv\n'), 'no plural rules')
        root = lay()
        shutil.rmtree(os.path.join(root, 'translations', 'values-es'))
        open(os.path.join(root, 'translations', 'OFFERED'), 'w', encoding='utf-8').write('es\n')
        expect('offered, file gone', root, 'has no translations/values-es')
        expect('offered twice', lay(offered_text='nl\nnl\n'), 'twice')

        # the English
        english_root = tempfile.mkdtemp(dir=base)
        os.makedirs(os.path.join(english_root, 'res', 'values'))
        for label, text, problem in (
                ('two plain placeholders', EN.replace('%1$s: %2$d', '%s: %d'), 'number them'),
                ('no language mark', EN.replace('    <string name="tr_language">en</string>\n', ''), LANGUAGE_MARK),
                ('a language mark that isn\'t en', EN.replace('name="tr_language">en<', 'name="tr_language">nl<'), LANGUAGE_MARK),
                ('a language mark not to translate', EN.replace('name="tr_language">', 'name="tr_language" translatable="false">'),
                 LANGUAGE_MARK),
                ('a gap in the numbers', EN.replace('%1$s: %2$d', '%1$s: %3$d'), 'without gaps'),
                ('a text that starts at %2$', EN.replace('%1$s: %2$d', '%2$s: %3$d'), 'without gaps'),
                ('a plural that skips the count and %2$', EN.replace('%1$d files in %2$s', '%3$s files'), 'without gaps'),
                ('a % without formatted="false"', EN.replace(' formatted="false">100%', '>100%'), 'formatted="false"'),
                ('"--" in English', EN.replace('Remote buttons', 'Remote -- buttons'), 'no "--"'),
                ('a plural without other', EN.replace('<item quantity="other">%d buttons</item>', ''), 'needs "other"'),
                ('few in English', EN.replace('<item quantity="other">%d buttons', '<item quantity="few">%d buttons</item><item quantity="other">%d buttons'), '"one" and "other" only'),
                ('the title lost in the English one', EN.replace('%1$d file in %2$s', '%1$d file'), 'only the count'),
                ('empty English', EN.replace('>Remote buttons<', '><'), 'empty'),
                ('invisible English', EN.replace('>Remote buttons<', '>​⁠<'), 'nothing visible'),
                ('a placeholder in formatted="false" English', EN.replace('>100% sure<', '>100% sure of %s<'), 'shows "%s"'),
                ('English in UTF-16', None, 'UTF-8'),
                ('English said to be Latin-1', EN.replace('encoding="utf-8"', 'encoding="iso-8859-1"').replace('Remote buttons', 'Remote bütton'), 'save it as UTF-8'),
                ('text after an English closing tag', EN.replace('>Remote buttons</string>', '>Remote</string> buttons'), 'outside any entry')):
            if text is None:
                open(os.path.join(english_root, 'res', 'values', 'strings.xml'), 'wb').write(
                    EN.replace('encoding="utf-8"', 'encoding="utf-16"').encode('utf-16'))
                problems = []
                english(english_root, problems)
                if not any(problem in p for p in problems):
                    failures.append('%s: expected "%s", got %s' % (label, problem, problems))
                continue
            open(os.path.join(english_root, 'res', 'values', 'strings.xml'), 'w', encoding='utf-8').write(text)
            problems = []
            english(english_root, problems)
            if not any(problem in p for p in problems):
                failures.append('%s: expected "%s", got %s' % (label, problem, problems))

        # a plural may leave the count (%1$) out everywhere and show the number another way
        shown = EN.replace('%1$d file in %2$s', '%2$s file').replace('%1$d files in %2$s', '%2$s files')
        open(os.path.join(english_root, 'res', 'values', 'strings.xml'), 'w', encoding='utf-8').write(shown)
        problems = []
        english(english_root, problems)
        if problems:
            failures.append('a plural that shows its count as %%2$s: expected no problems, got %s' % problems)

        # text anywhere else in res/
        for folder, f, body, problem in (
                ('values-television', 'strings.xml', '<string name="title">%d boom</string>', 'belongs in res/values/strings.xml'),
                ('values-mcc001-nl', 'strings.xml', '<string name="title">Unchecked</string>', 'belongs in res/values/strings.xml'),
                ('values', 'more.xml', '<plurals name="x"><item quantity="other">x</item></plurals>', 'belongs in res/values/strings.xml'),
                ('values', 'more.xml', '<string-array name="x"><item>x</item></string-array>', 'belongs in res/values/strings.xml'),
                ('values', 'more.xml', '<item name="x" type="string">x</item>', 'belongs in res/values/strings.xml'),
                ('values-television', 'more.xml', '<array name="probe"><item>Unreviewed TV text</item></array>', 'belongs in res/values/strings.xml'),
                ('values', 'more.xml', '<item name="x" type="array">x</item>', 'belongs in res/values/strings.xml'),
                ('values', 'styles.xml', '<style name="x"><item name="android:windowNoTitle">true</item></style>', None)) + tuple(
                (folder, 'strings.xml', '<string name="title">Unchecked</string>', 'belongs in res/values/strings.xml')
                for folder in ('values-night', 'values-v26', 'values-land', 'values-nl', 'values-b+nl', 'values-nl-rBE', 'values-car',
                               'values-ldrtl', 'values-xxhdpi')):
            root = lay()
            os.makedirs(os.path.join(root, 'res', folder), exist_ok=True)
            open(os.path.join(root, 'res', folder, f), 'w', encoding='utf-8').write('<resources>%s</resources>' % body)
            expect('res/%s/%s' % (folder, f), root, problem)

        # Android's own XML shows a text as it's written: only a text with nothing to fill in, never a plural
        android = 'xmlns:android="http://schemas.android.com/apk/res/android"'
        for label, path, body, problem in (
                ('a label with a placeholder', 'AndroidManifest.xml',
                 '<manifest %s package="com.vesper.home"><application android:label=\'@string/open\'/></manifest>' % android, '@string/open has placeholders'),
                ('a plural as a label', 'AndroidManifest.xml',
                 '<manifest %s package="com.vesper.home"><service android:label="@plurals/count"/></manifest>' % android, '@plurals/count'),
                ('the app\'s own package written out', 'AndroidManifest.xml',
                 '<manifest %s package="com.vesper.home"><service android:label="@com.vesper.home:string/pair"/></manifest>' % android, '@string/pair has placeholders'),
                ('a private reference', 'AndroidManifest.xml',
                 '<manifest %s package="com.vesper.home"><service android:label="@*string/open"/></manifest>' % android, '@string/open has placeholders'),
                ('a preference title in a qualified folder', 'res/xml-v26/option.xml',
                 '<PreferenceScreen %s><Preference android:title="@string/open"/></PreferenceScreen>' % android, '@string/open has placeholders'),
                ('a layout', 'res/layout/row.xml', '<TextView %s android:text="@string/open"/>' % android, '@string/open has placeholders'),
                ('a style item', 'res/values/styles.xml',
                 '<resources><style name="x"><item name="android:text">@string/open</item></style></resources>', '@string/open has placeholders'),
                ('a plain text', 'AndroidManifest.xml',
                 '<manifest %s package="com.vesper.home"><service android:label="@string/title"/></manifest>' % android, None),
                ('a formatted="false" text', 'res/xml/a.xml', '<x %s android:title="@string/pct"/>' % android, None),
                ('Android\'s own text', 'res/xml/a.xml', '<x %s android:title="@android:string/ok"/>' % android, None),
                ('a name in a comment', 'res/xml/a.xml', '<x>\n<!-- @string/open @plurals/count -->\n</x>', None)):
            root = lay()
            os.makedirs(os.path.dirname(os.path.join(root, path)), exist_ok=True)
            open(os.path.join(root, path), 'w', encoding='utf-8').write(body)
            expect('XML: %s' % label, root, problem)
        problems = []
        used = xml_uses(root, english(root, problems), problems)
        root = lay()
        open(os.path.join(root, 'AndroidManifest.xml'), 'w', encoding='utf-8').write(
            '<manifest %s package="com.vesper.home"><service android:label="@string/title"/><x android:title="@android:string/ok"/></manifest>' % android)
        problems = []
        if used or xml_uses(root, english(root, problems), problems) != {'string/title'} or problems:
            failures.append('XML: the texts used are the app\'s own, outside comments: %s %s' % (used, problems))

        # the built app: exactly the offered languages, and every text in each
        en_entries = english(lay(), [])

        def dump(langs, skip=(), more=()):
            out = ['Binary APK', 'Package name=com.vesper.home id=7f', '  type drawable id=01 entryCount=1',
                   '    resource 0x7f010000 drawable/icon', '      (nl-xxhdpi) (file) res/drawable-nl-xxhdpi/icon.png type=PNG']
            for i, (name, e) in enumerate(en_entries.items()):
                key = e.kind + '/' + name
                out.append('    resource 0x7f03%04x %s' % (i, key))
                if (key, '') not in skip:
                    out.append('      () "x"' if e.kind == 'string' else '      () (plurals) size=2\n        one="x"\n        other="x"')
                for lang in langs:
                    if e.translatable and (key, lang) not in skip:
                        out.append('      (%s) "y"' % lang)
            return '\n'.join(out + list(more)) + '\n'
        for label, locales, langs, offered_text, problem in (
                ('nothing offered, none built', "locales: '--_--'", (), '', None),
                ('the car dock is no language', "locales: '--_--'", (), '', None),
                ('a language not offered', "locales: '--_--' 'nl'", (), '', 'holds nl'),
                ('a language behind a region', "locales: '--_--' 'nl-BE'", (), '', 'holds nl'),
                ('a language named like the car dock', "locales: '--_--' 'car-VE'", (), '', 'holds car'),
                ('a script', "locales: '--_--' 'sr-Latn'", (), '', 'holds sr'),
                ('a numeric region', "locales: '--_--' 'es-419'", (), '', 'holds es'),
                ('no locales line', 'package: name=\'com.vesper.home\'', (), '', 'no "locales:" line'),
                ('offered and whole', "locales: '--_--' 'nl'", ('nl',), 'nl\n', None),
                ('offered, not built', "locales: '--_--'", (), 'nl\n', 'doesn\'t hold it'),
                ('offered, a text short', "locales: '--_--' 'nl'", ('nl',), 'nl\n', 'has no Dutch'),
                ('a text in another configuration', "locales: '--_--'", ('television',), '', 'isn\'t an offered language'),
                ('a text short in English', "locales: '--_--'", (), '', 'no English for'),
                ('a text the English lacks', "locales: '--_--'", (), '', 'res/values/strings.xml hasn\'t'),
                ('a line of a text in brackets', "locales: '--_--'", (), '', None),
                ('a line of a text in brackets, offered', "locales: '--_--' 'nl'", ('nl',), 'nl\n', None)) + tuple(
                ('%s not offered' % lang, "locales: '--_--' '%s'" % lang, (), '', 'holds %s' % lang)
                for lang in sorted(PLURALS) + ['sv', 'en', 'fil']):
            root = lay(offered_text)
            skip = {('string/title', 'nl')} if 'short' in label and 'Dutch' in (problem or '') else set()
            if label == 'a text short in English':
                skip = {('string/title', '')}
            more = ('    resource 0x7f03ffff string/extra', '      () "z"') if 'lacks' in label else ()
            open(os.path.join(root, 'badging.txt'), 'w', encoding='utf-8').write("package: name='com.vesper.home'\n%s\n" % locales)
            text = dump(langs, skip, more)
            if 'brackets' in label:
                text = text.replace('      () "x"', '      () "First line\n\n      (A line in brackets.) And more\n      (also this)"', 1)
            open(os.path.join(root, 'resources.txt'), 'w', encoding='utf-8').write(text)
            problems = []
            check_apk(root, os.path.join(root, 'badging.txt'), os.path.join(root, 'resources.txt'), problems)
            if (problem is None) != (not problems) or (problem and not any(problem in p for p in problems)):
                failures.append('the app: %s: expected %s, got %s' % (label, problem or 'nothing', problems))

        # sync: in step stays byte for byte; new English arrives empty with its comment; notes stay; an outdated
        # translation stays outdated, also one whose "en:" comment is missing; a broken file is never rewritten
        root = lay(offered_text='nl\n', edit=('nl', '    <!-- en: Accessibility -->', '    <!-- keep it short -->\n    <!-- en: Accessibility -->'))
        nl_path = os.path.join(root, 'translations', 'values-nl', 'strings.xml')
        before = open(nl_path, encoding='utf-8').read()
        if quiet(sync, root) != 0 or open(nl_path, encoding='utf-8').read() != before:
            failures.append('sync changed a file that was in step')
        en_path = os.path.join(root, 'res', 'values', 'strings.xml')
        open(en_path, 'w', encoding='utf-8').write(EN.replace('<string name="open">Open %s</string>', '<string name="new">New text</string>')
                                                   .replace('>Remote buttons<', '>Remote button list<')
                                                   .replace('>It\\\'s here<', '>It\\\'s right here<'))
        text = open(nl_path, encoding='utf-8').read().replace('    <!-- en: It\\\'s here -->\n', '')
        open(nl_path, 'w', encoding='utf-8').write(text)
        # a translated text the English no longer has: sync stops until it's named, and writes nothing
        files = snapshot(root)
        result, out = said(sync, root)
        if result == 0 or snapshot(root) != files or '--drop open' not in out:
            failures.append('sync must stop at a translated text the English dropped, and write nothing: %s' % out)
        if quiet(sync, root, drop=('open',)) != 0:
            failures.append('--drop must drop a text the English dropped')
        after = open(nl_path, encoding='utf-8').read()
        if 'name="open"' in after or '<!-- en: New text -->\n    <string name="new"></string>' not in after:
            failures.append('sync: a dropped text must go and a new one arrive empty with its comment:\n' + after)
        if '<!-- en: Remote buttons -->\n    <string name="title">Knoppen</string>' not in after:
            failures.append('sync must keep an outdated translation and its old comment')
        if '\n    <string name="its">Het is hier</string>' not in after or 'en: It\\\'s right here' in after:
            failures.append('sync must not stamp today\'s English onto a translation that lost its comment:\n' + after)
        if '<!-- keep it short -->\n    <!-- en: Accessibility -->' not in after:
            failures.append('sync must keep a translator\'s note')
        problems, notes, _ = run(root)
        for name in ('title', 'its'):
            if not any(name in p and 'has changed' in p for p in problems):
                failures.append('after sync the offered Dutch must still report %s as outdated: %s' % (name, problems))
        # what changed, in the report itself: the English it was translated from, and today's (Gemini's review)
        if not any('title: the English has changed' in p and '\n      was: en: Remote buttons\n      now: en: Remote button list' in p
                   for p in problems):
            failures.append('an outdated text must show the English it was translated from and today\'s: %s' % problems)
        if not any('its: the English has changed' in p and '\n      was: (no "en:" comment)\n      now: en: It\\\'s right here' in p
                   for p in problems):
            failures.append('an outdated text without its comment must say so, and show today\'s English: %s' % problems)
        if not any('new' in p and 'not translated yet' in p for p in problems):
            failures.append('after sync the offered Dutch must report the new text: %s' % problems)
        # --reviewed: only a translated text, only the ones named, and nothing else changes
        if quiet(sync, root, only='nl', reviewed=('nl', ['new'])) == 0:
            failures.append('--reviewed must refuse a text that isn\'t translated')
        before = open(nl_path, encoding='utf-8').read()
        if quiet(sync, root, only='nl', reviewed=('nl', ['title'])) != 0:
            failures.append('--reviewed must take a translated text')
        after = open(nl_path, encoding='utf-8').read()
        if after != before.replace('<!-- en: Remote buttons -->', '<!-- en: Remote button list -->'):
            failures.append('--reviewed title must change that one comment and nothing else:\n' + after)
        problems, _, _ = run(root)
        if not any('its' in p and 'has changed' in p for p in problems) or any('title' in p and 'has changed' in p for p in problems):
            failures.append('after --reviewed title, its is still outdated and title isn\'t: %s' % problems)
        if quiet(sync, root, only='nl', reviewed=('nl', ['its'])) != 0:
            failures.append('--reviewed must take the other one too')
        after = open(nl_path, encoding='utf-8').read()
        if '<!-- en: It\\\'s right here -->\n    <string name="its">Het is hier</string>' not in after:
            failures.append('--reviewed must record today\'s English:\n' + after)
        problems, _, _ = run(root)
        if any('has changed' in p for p in problems):
            failures.append('after --reviewed nothing is outdated: %s' % problems)
        for label, old, new in (('a broken file', '</resources>', ''), ('a broken text', 'Het is hier', 'Het\'s hier'),
                                ('a broken placeholder', '%s openen', '%q openen'), ('text outside an entry', '>Knoppen</string>', '>Knoppen</string> mee')):
            root = lay(edit=('nl', old, new))
            files = snapshot(root)
            if quiet(sync, root) == 0 or snapshot(root) != files:
                failures.append('sync must refuse %s and leave every file alone' % label)

        # a misspelt name: --reviewed of another text and sync both stop and write nothing; --rename puts it right
        root = lay(edit=('nl', '<string name="title">', '<string name="titel">'))
        files = snapshot(root)
        result, out = said(sync, root, only='nl', reviewed=('nl', ['a11y']))
        if result == 0 or snapshot(root) != files or 'in step' not in out:
            failures.append('--reviewed must stop while the file holds a misspelt name, and write nothing: %s' % out)
        result, out = said(sync, root)
        if result == 0 or snapshot(root) != files or '--rename titel' not in out:
            failures.append('sync must stop at a translated text the English hasn\'t (a misspelt name): %s' % out)
        if quiet(sync, root, rename=('titel', 'title')) != 0 or run(root)[:2] != ([], []):
            failures.append('--rename must move the translation to its name: %s' % (run(root)[:2],))
        # the English renames a text: the translations move along, still matching the English they came from
        root = lay(offered_text='nl\nfr\npl\nes\n')
        open(os.path.join(root, 'res', 'values', 'strings.xml'), 'w', encoding='utf-8').write(EN.replace('name="title"', 'name="heading"'))
        files = snapshot(root)
        if quiet(sync, root) == 0 or snapshot(root) != files:
            failures.append('sync must stop when the English renamed a translated text')
        if quiet(sync, root, rename=('title', 'heading')) != 0 or run(root)[:2] != ([], []) \
                or '<!-- en: Remote buttons -->\n    <string name="heading">Knoppen</string>' not in open(
                    os.path.join(root, 'translations', 'values-pl', 'strings.xml'), encoding='utf-8').read():
            failures.append('--rename must keep every translation, in step: %s' % (run(root)[:2],))
        for label, kw in (('--drop of a text the English has', {'drop': ('title',)}), ('--drop of a name nobody has', {'drop': ('nothing',)}),
                          ('--rename to a name the English lacks', {'rename': ('title', 'nothing')}),
                          ('--rename of a name nobody has', {'rename': ('nothing', 'title')})):
            root = lay()
            files = snapshot(root)
            if quiet(sync, root, **kw) == 0 or snapshot(root) != files:
                failures.append('%s must be refused' % label)
        root = lay()
        for lang in PLURALS:
            p = os.path.join(root, 'translations', 'values-' + lang, 'strings.xml')
            text = open(p, encoding='utf-8').read()
            open(p, 'w', encoding='utf-8').write(text.replace('<string name="title">Knoppen</string>', '<string name="title">Knoppen</string>\n    <string name="gone"></string>'))
        if quiet(sync, root) != 0 or 'name="gone"' in open(os.path.join(root, 'translations', 'values-fr', 'strings.xml'), encoding='utf-8').read():
            failures.append('sync drops an empty text that\'s no longer in the English (nothing is lost)')

        # a plural translated in part keeps the English it came from when the English changes
        root = lay(edit=('nl', '<item quantity="one">%d knop</item>', '<item quantity="one"></item>'))
        open(os.path.join(root, 'res', 'values', 'strings.xml'), 'w', encoding='utf-8').write(EN.replace('%d buttons', '%d keys'))
        if quiet(sync, root) != 0:
            failures.append('sync must take a plural that\'s partly translated')
        if '<!-- en other: %d buttons -->' not in open(os.path.join(root, 'translations', 'values-nl', 'strings.xml'), encoding='utf-8').read():
            failures.append('sync must not stamp today\'s English onto a plural that\'s partly translated')
        if not any('count' in n and 'has changed' in n for n in run(root)[1]):
            failures.append('a partly translated plural stays outdated after sync')
        # --reviewed refuses a plural that lacks a form its language needs
        root = lay(edit=('nl', '        <item quantity="one">%d knop</item>\n', ''))
        files = snapshot(root)
        result, out = said(sync, root, only='nl', reviewed=('nl', ['count']))
        if result == 0 or snapshot(root) != files or 'count isn\'t translated yet' not in out:
            failures.append('--reviewed must refuse a plural without its "one": %s' % out)

        # nothing is written until every file reads back whole: a later file that can't be read, or a new file
        # that would lose a translation, leaves every file as it was, with no temporary file behind
        root = lay()
        open(os.path.join(root, 'res', 'values', 'strings.xml'), 'w', encoding='utf-8').write(
            EN.replace('</resources>', '    <string name="later">Later</string>\n</resources>'))
        fr = os.path.join(root, 'translations', 'values-fr', 'strings.xml')
        text = open(fr, encoding='utf-8').read()
        open(fr, 'wb').write(text.replace('encoding="utf-8"', 'encoding="utf-16"').encode('utf-16'))
        if len(ET.parse(fr).getroot()) < 10:
            failures.append('the French test file must be whole and readable as XML in UTF-16')
        files = snapshot(root)
        if quiet(sync, root) == 0 or snapshot(root) != files:
            failures.append('sync must refuse a file that isn\'t UTF-8 and leave every file, also the one before it, alone')
        if not any('UTF-8' in p for p in run(root)[0]):
            failures.append('the checker must say a file isn\'t UTF-8')
        root = lay()
        open(os.path.join(root, 'res', 'values', 'strings.xml'), 'w', encoding='utf-8').write(
            EN.replace('</resources>', '    <string name="later">Later</string>\n</resources>'))
        files = snapshot(root)
        real = globals()['write_language']

        def losing(lang, *args, **kw):
            text = real(lang, *args, **kw)
            return text.replace('>Knoppen<', '><') if lang == 'pl' else text
        globals()['write_language'] = losing
        try:
            result, out = said(sync, root)
        finally:
            globals()['write_language'] = real
        if result == 0 or snapshot(root) != files or 'title: the translation would change' not in out:
            failures.append('sync must check every new file before it replaces any: %s' % out)

        def adding(lang, *args, **kw):
            text = real(lang, *args, **kw)
            return text.replace('</resources>', '    <string name="stray">Los</string>\n</resources>') if lang == 'pl' else text
        globals()['write_language'] = adding
        try:
            result, out = said(sync, root)
        finally:
            globals()['write_language'] = real
        if result == 0 or snapshot(root) != files or 'stray: not in the English' not in out:
            failures.append('sync must read every new file back as the checker does before it replaces any: %s' % out)
        # the English renamed a text and a translator already filled in the new name: --rename can't pick one
        root = lay()
        open(os.path.join(root, 'res', 'values', 'strings.xml'), 'w', encoding='utf-8').write(EN.replace('name="title"', 'name="heading"'))
        nl = os.path.join(root, 'translations', 'values-nl', 'strings.xml')
        text = open(nl, encoding='utf-8').read().replace('</resources>', '    <string name="heading">Kop</string>\n</resources>')
        open(nl, 'w', encoding='utf-8').write(text)
        files = snapshot(root)
        result, out = said(sync, root, rename=('title', 'heading'))
        if result == 0 or snapshot(root) != files or 'both title and heading hold a translation' not in out:
            failures.append('--rename must not write over a translation: %s' % out)
    finally:
        shutil.rmtree(base, ignore_errors=True)
    for f in failures:
        print('SELFTEST ' + f)
    print('selftest: %s' % ('FAILED' if failures else 'all rules catch what they are for, in every language'))
    return 1 if failures else 0


def main(argv):
    if sys.version_info < (3, 8):
        print('strings_check.py needs Python 3.8 or newer')
        return 1
    root = HERE
    if '--selftest' in argv:
        return selftest()
    if '--sync' in argv:
        return sync(root)
    if '--rename' in argv:
        rest = argv[argv.index('--rename') + 1:]
        if len(rest) != 2:
            print('Use: --rename <old name> <new name>')
            return 1
        return sync(root, rename=(rest[0], rest[1]))
    if '--drop' in argv:
        rest = argv[argv.index('--drop') + 1:]
        if not rest:
            print('Use: --drop <name> [<name> ...]')
            return 1
        return sync(root, drop=tuple(rest))
    if '--reviewed' in argv:
        rest = argv[argv.index('--reviewed') + 1:]
        if len(rest) < 2 or rest[0] not in PLURALS:
            print('Use: --reviewed <language> <name> [<name> ...]')
            return 1
        return sync(root, only=rest[0], reviewed=(rest[0], rest[1:]))
    if '--new' in argv:
        i = argv.index('--new')
        lang = argv[i + 1] if i + 1 < len(argv) else ''
        if lang not in PLURALS:
            print('No plural rules for "%s" yet: add its line to PLURALS in strings_check.py first.' % lang)
            return 1
        if os.path.exists(os.path.join(root, 'translations', 'values-' + lang)):
            print('translations/values-%s exists already; use --sync.' % lang)
            return 1
        return sync(root, only=lang)
    if '--apk' in argv:
        rest = argv[argv.index('--apk') + 1:]
        if len(rest) != 2:
            print('Use: --apk <aapt2 dump badging output> <aapt2 dump resources output>')
            return 1
        problems = []
        check_apk(root, rest[0], rest[1], problems)
        for p in problems:
            print('PROBLEM ' + p)
        return 1 if problems else 0
    if '--xml-uses' in argv:
        problems = []
        en = english(root, problems)
        used = xml_uses(root, en, problems)
        for p in problems:
            print('PROBLEM ' + p, file=sys.stderr)
        for u in sorted(used):
            print(u)
        return 1 if problems else 0
    problems, notes, lines = run(root)
    if '--offered' in argv:
        if problems:
            for p in problems:
                print('PROBLEM ' + p, file=sys.stderr)
            return 1
        for lang in offered(root, []):
            print(lang)
        return 0
    for line in lines:
        print('strings: ' + line)
    if '--notes' in argv:
        for n in notes:
            print('note: ' + n)
    for p in problems:
        print('PROBLEM ' + p)
    return 1 if problems else 0


if __name__ == '__main__':
    sys.exit(main(sys.argv[1:]))
