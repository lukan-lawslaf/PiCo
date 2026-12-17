"""Score recorded multi-call instrumentation output against the fixture."""
import argparse
import json
import math
from pathlib import Path
import sys

HERE = Path(__file__).parent
FIXTURE = HERE / 'chat/app/src/main/res/raw/multi.json'
TOOLS = HERE.parent / 'app/src/main/assets/tools.json'
GROUPS = ('single', 'double', 'triple', 'long', 'control')


def equal(left, right):
    if type(left) is not type(right):
        return False
    if isinstance(left, str):
        return left.casefold() == right.casefold()
    if isinstance(left, list):
        return len(left) == len(right) and all(equal(a, b) for a, b in zip(left, right))
    if isinstance(left, dict):
        return left.keys() == right.keys() and all(equal(left[k], right[k]) for k in left)
    return left == right


def names(calls):
    if not isinstance(calls, list) or any(not isinstance(c, dict) for c in calls):
        return None
    return [c.get('name') for c in calls]


def analyze(row, record, cutoff):
    raw = record['raw']
    calls = raw.get('function_calls')
    target = row['expected']
    name_match = names(calls) == names(target)
    exact = name_match and isinstance(calls, list) and len(calls) == len(target) and all(
        equal(a.get('arguments'), b['arguments']) for a, b in zip(calls, target))
    confidence = raw.get('confidence')
    accepted = (record['valid'] is True and type(confidence) in (int, float)
                and math.isfinite(confidence) and cutoff / 100 <= confidence <= 1
                and isinstance(calls, list) and len(calls) > 0)
    if not target:
        outcome = 'false call' if accepted else 'no call'
    elif not accepted:
        outcome = 'miss'
    else:
        outcome = 'exact' if exact else 'wrong'
    return name_match, exact, outcome


def read_log(path, fixture):
    raw = path.read_bytes()
    text = raw.decode('utf-16' if raw.startswith(b'\xff\xfe') else 'utf-8-sig')
    known = {r['query'] for r in fixture}
    records = {}
    for line in text.splitlines():
        prefix = 'INSTRUMENTATION_STATUS: multi='
        if not line.startswith(prefix):
            continue
        try:
            record = json.loads(line[len(prefix):])
        except json.JSONDecodeError as error:
            raise ValueError(f'invalid multi record: {error}') from error
        query = record.get('query')
        if query not in known or query in records:
            raise ValueError(f'unknown or duplicate query: {query!r}')
        if not isinstance(record.get('raw'), dict) or type(record.get('valid')) is not bool:
            raise ValueError(f'missing raw object or valid boolean: {query!r}')
        records[query] = record
    return records, 'INSTRUMENTATION_CODE: -1' in text


def fmt(obj):
    return json.dumps(obj, ensure_ascii=False, sort_keys=True).replace('|', '&#124;').replace('\n', ' ')


def report(fixture, records, completed, baseline):
    matched = [r for r in fixture if r['query'] in records]
    lines = ['# Multi-call dry-run scoring', '',
             f"Observed {len(matched)} of {len(fixture)} selected fixture cases; "
             f"instrumentation completion marker {'present' if completed else 'absent'}. "
             f"{'Baseline-compatible cases only. ' if baseline else ''}"
             'Missing cases are excluded from scores. No tool execution is measured.', '',
             'Names require exact ordered matches. Arguments require ordered, type-exact matches with case-insensitive strings. '
             'Acceptance requires the recorded structural/schema validation flag and an inclusive confidence cutoff.', '',
             '| Group | Gate | Observed | Exact | Wrong | Missed | False controls |',
             '|---|---:|---:|---:|---:|---:|---:|']
    for group in ('all',) + GROUPS:
        subset = [r for r in matched if group == 'all' or r['group'] == group]
        for cutoff in (75, 70):
            outcomes = [analyze(r, records[r['query']], cutoff)[2] for r in subset]
            lines.append(f"| {group} | {cutoff}% | {len(subset)} | {outcomes.count('exact')} | {outcomes.count('wrong')} | {outcomes.count('miss')} | {outcomes.count('false call')} |")
    lines += ['', '## Before validation or confidence filtering', '', '| Group | Cases | Ordered names | Ordered names and typed arguments |', '|---|---:|---:|---:|']
    for group in ('all actions', 'multi', *GROUPS):
        subset = [r for r in matched if r['group'] == group or
                  (group == 'multi' and len(r['expected']) > 1) or (group == 'all actions' and r['expected'])]
        scores = [analyze(r, records[r['query']], 75) for r in subset]
        lines.append(f"| {group} | {len(scores)} | {sum(s[0] for s in scores)} | {sum(s[1] for s in scores)} |")
    lines += ['', '## Cases', '', '| Group and query | Expected | Raw calls | Confidence | Valid | Raw validation | Names match | Names and arguments match | 75% | 70% |', '|---|---|---|---|---|---|---|---|---|---|']
    for r in matched:
        rec = records[r['query']]; raw = rec['raw']
        n, exact, a = analyze(r, rec, 75); _, _, b = analyze(r, rec, 70)
        values = [r['group'] + ': ' + r['query'], fmt(r['expected']), fmt(raw.get('function_calls')),
                  fmt(raw.get('confidence')), str(rec['valid']), fmt(raw.get('validation')),
                  str(n), str(exact), a, b]
        lines.append('| ' + ' | '.join(str(v).replace('|', '&#124;').replace('\n', ' ') for v in values) + ' |')
    missing = [r['query'] for r in fixture if r['query'] not in records]
    if missing:
        lines += ['', '## Missing cases', '', *['- ' + q for q in missing]]
    return '\n'.join(lines) + '\n'


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('log', type=Path)
    parser.add_argument('output', type=Path)
    parser.add_argument('--baseline', action='store_true', help='select cases using only original 27 tools')
    parser.add_argument('--mixed', action='store_true', help='score the separate mixed-language-style English examples')
    args = parser.parse_args()
    fixture = json.loads((FIXTURE.with_name('mixed.json') if args.mixed else FIXTURE).read_text(encoding='utf-8'))
    records, completed = read_log(args.log, fixture)
    if args.baseline:
        original = {t['name'] for t in json.loads(TOOLS.read_text(encoding='utf-8')) if t.get('family') != 'demo'}
        fixture = [r for r in fixture if all(c['name'] in original for c in r['expected'])]
    args.output.write_text(report(fixture, records, completed, args.baseline), encoding='utf-8')


if __name__ == '__main__':
    try:
        main()
    except (OSError, ValueError, KeyError, TypeError) as error:
        print(f'Error: {error}', file=sys.stderr)
        sys.exit(2)
