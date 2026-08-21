#!/usr/bin/env python3
"""
Verifies that every Bukkit symbol a module references exists in a target API.

`core` and `platform-legacy` are compiled against the *oldest* supported Bukkit
API, which guarantees they never reach for something a 1.7.10 server lacks. The
opposite direction has no compiler to enforce it: a method that existed in
1.7.10 and was later *removed* would compile happily and then fail at runtime
on a modern server.

This walks the compiled classes, pulls every `org/bukkit` type and member out
of the constant pool, and resolves each against the target API - following
supertypes, because most calls land on an inherited member.

Usage: verify-api.py <api.jar> <label> <classes-dir-or-plugin-jar>...
"""
import re
import subprocess
import sys
import tempfile
import zipfile
from pathlib import Path

METHOD = re.compile(r'//\s*(?:Interface)?Method\s+(org/bukkit/[\w$/]+)\.([\w$<>]+):(\([^)]*\)\S+)')
FIELD = re.compile(r'//\s*Field\s+(org/bukkit/[\w$/]+)\.([\w$]+):')
CLASSREF = re.compile(r'//\s*class\s+(org/bukkit/[\w$/]+)')
HEADER = re.compile(r'^(?:public |final |abstract |static |)*(?:class|interface|enum)\s+([\w.$]+)(.*)\{', re.M)

# Inherited from java.lang.Object / java.lang.Enum; never declared by Bukkit.
UNIVERSAL = {
    'toString', 'hashCode', 'equals', 'getClass', 'name', 'ordinal',
    'compareTo', 'notify', 'notifyAll', 'wait', 'clone', 'finalize',
    'values', 'valueOf',
}


def batched(items, size):
    for i in range(0, len(items), size):
        yield items[i:i + size]


def plugin_classes(sources, workdir):
    """
    Class files to inspect.

    Accepts directories or a built plugin jar. For a jar, only the plugin's
    own classes are extracted - the relocated Kotlin runtime shaded alongside
    them is not ours to check.
    """
    files = []
    for source in sources:
        path = Path(source)
        if path.suffix == '.jar':
            extracted = Path(workdir) / path.stem
            with zipfile.ZipFile(path) as zf:
                for entry in zf.namelist():
                    if not entry.endswith('.class'):
                        continue
                    if not entry.startswith('dev/iscle/thetowers/'):
                        continue
                    if entry.startswith('dev/iscle/thetowers/libs/'):
                        continue
                    zf.extract(entry, extracted)
            files.extend(extracted.rglob('*.class'))
        else:
            files.extend(path.rglob('*.class'))
    return files


def collect_references(sources, workdir):
    methods, fields, classes = set(), set(), set()
    files = plugin_classes(sources, workdir)
    for chunk in batched(files, 80):
        out = subprocess.run(['javap', '-p', '-c'] + [str(p) for p in chunk],
                             capture_output=True, text=True).stdout
        methods.update(METHOD.findall(out))
        fields.update(FIELD.findall(out))
        classes.update(CLASSREF.findall(out))
    classes.update(o for o, _, _ in methods)
    classes.update(o for o, _ in fields)
    return methods, fields, classes


def build_index(jar):
    """class name -> (set of member names, list of supertypes), for all of org.bukkit."""
    with zipfile.ZipFile(jar) as zf:
        names = [e[:-6] for e in zf.namelist()
                 if e.endswith('.class') and e.startswith('org/bukkit/')]
    index = {}
    for chunk in batched(names, 250):
        out = subprocess.run(
            ['javap', '-p', '-cp', jar] + [n.replace('/', '.') for n in chunk],
            capture_output=True, text=True,
        ).stdout
        current = None
        for line in out.splitlines():
            header = HEADER.match(line.strip())
            if header:
                current = header.group(1).replace('.', '/')
                supers = re.findall(r'[\w.$]+', header.group(2).replace('extends', ' ').replace('implements', ' '))
                index[current] = (set(), [s.replace('.', '/') for s in supers])
                continue
            if current is None:
                continue
            member = re.search(r'([\w$]+)\s*\(', line)
            if member:
                index[current][0].add(member.group(1))
                continue
            field = re.search(r'([\w$]+);\s*$', line)
            if field:
                index[current][0].add(field.group(1))
    return index, set(names)


def declares(index, owner, member, seen=None):
    seen = seen or set()
    if owner in seen or owner not in index:
        return False
    seen.add(owner)
    members, supers = index[owner]
    if member in members:
        return True
    return any(declares(index, s, member, seen) for s in supers)


def main():
    jar, label = sys.argv[1], sys.argv[2]
    with tempfile.TemporaryDirectory(prefix='towers-verify-') as workdir:
        methods, fields, classes = collect_references(sys.argv[3:], workdir)
    index, known = build_index(jar)

    problems = []
    for name in sorted(classes):
        if name not in known:
            problems.append('class %s' % name)
    for owner, name, desc in sorted(methods):
        if owner not in known or name in UNIVERSAL:
            continue
        member = owner.split('/')[-1].split('$')[-1] if name == '<init>' else name
        if name == '<init>':
            member = '<init>'
            if not declares(index, owner, owner.split('/')[-1].split('$')[-1]):
                problems.append('%s.<init>%s' % (owner, desc))
            continue
        if not declares(index, owner, member):
            problems.append('%s.%s%s' % (owner, name, desc))
    for owner, name in sorted(fields):
        if owner not in known or name in UNIVERSAL:
            continue
        if not declares(index, owner, name):
            problems.append('%s.%s (field)' % (owner, name))

    print('%s: checked %d classes, %d methods, %d fields' %
          (label, len(classes), len(methods), len(fields)))
    if problems:
        print('MISSING from %s:' % label)
        for p in problems:
            print('   ', p)
        return 1
    print('OK - every referenced symbol exists in %s' % label)
    return 0


if __name__ == '__main__':
    sys.exit(main())
