"""Fast pre-check for Kotlin sources (runs in CI before Gradle).

Kotlin block comments NEST: a path like /v1/x/* inside a KDoc opens a second comment that is never closed and
breaks the whole file ("Unclosed comment"). This reports nested '/*', unclosed comments, unterminated raw strings and
unbalanced brackets, with line numbers.

Usage: python3 tools/check_kotlin.py [root ...]    (default: app/src)
"""
import os
import sys


def scan(path):
    s = open(path, encoding="utf-8").read()
    n, i, depth, line, start = len(s), 0, 0, 1, 0
    problems, stack = [], []
    pairs = {")": "(", "]": "[", "}": "{"}
    while i < n:
        c = s[i]
        if c == "\n":
            line += 1
        if depth == 0:
            if s.startswith("//", i):
                j = s.find("\n", i)
                i = n if j < 0 else j
                continue
            if s.startswith("/*", i):
                depth, start, i = 1, line, i + 2
                continue
            if s.startswith('"""', i):
                j = s.find('"""', i + 3)
                if j < 0:
                    problems.append(f"{path}:{line}: raw string tidak ditutup")
                    break
                line += s[i:j].count("\n")
                i = j + 3
                continue
            if c == '"':
                j = i + 1
                while j < n and s[j] not in '"\n':
                    j += 2 if s[j] == "\\" else 1
                i = j + 1
                continue
            if c == "'":
                j = i + 1
                while j < n and s[j] != "'":
                    j += 2 if s[j] == "\\" else 1
                i = j + 1
                continue
            if c in "([{":
                stack.append((c, line))
            elif c in ")]}":
                if not stack or stack.pop()[0] != pairs[c]:
                    problems.append(f"{path}:{line}: kurung '{c}' tidak berpasangan")
                    return problems
            i += 1
            continue
        if s.startswith("/*", i):
            problems.append(f"{path}:{line}: '/*' di dalam komentar (komentar mulai baris {start}); hindari menulis /* dalam KDoc, mis. jalur 'x/*'")
            depth += 1
            i += 2
            continue
        if s.startswith("*/", i):
            depth -= 1
            i += 2
            continue
        i += 1
    if depth > 0:
        problems.append(f"{path}: komentar mulai baris {start} tidak pernah ditutup")
    if stack:
        problems.append(f"{path}:{stack[-1][1]}: kurung '{stack[-1][0]}' tidak ditutup")
    return problems


def main(roots):
    bad = []
    for root in roots:
        for d, _, fs in os.walk(root):
            for f in fs:
                if f.endswith(".kt"):
                    bad += scan(os.path.join(d, f))
    for b in bad:
        print("ERROR", b)
    print(f"{len(bad)} masalah")
    return 1 if bad else 0


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:] or ["app/src"]))
