"""Compare archived predictions with a reordered-schema dry run."""
import argparse
import json
import math
from pathlib import Path
import sys

from multi_score import HERE, equal, names, read_log, fmt

POLICIES = ('first >= .75', 'agreement: first >= .75',
            'agreement: either >= .75', 'agreement: both >= .50 and either >= .75',
            'agreement: both >= .75')


def same_calls(a, b):
    return (isinstance(a, list) and isinstance(b, list) and names(a) is not None
            and names(a) == names(b) and len(a) == len(b)
            and all(equal(x.get('arguments'), y.get('arguments')) for x, y in zip(a, b)))


def score(record):
    n = record['raw'].get('confidence')
    return n if type(n) in (int, float) and math.isfinite(n) and 0 <= n <= 1 else None


def usable(record):
    calls = record['raw'].get('function_calls')
    return record['valid'] is True and names(calls) is not None and 1 <= len(calls) <= 2 and score(record) is not None


def accepted(first, second, policy):
    if not usable(first):
        return False
    a = score(first)
    if policy == POLICIES[0]:
        return a >= .75
    if not usable(second) or not same_calls(first['raw'].get('function_calls'), second['raw'].get('function_calls')):
        return False
    b = score(second)
    if policy == POLICIES[1]:
        return a >= .75
    if policy == POLICIES[2]:
        return max(a, b) >= .75
    if policy == POLICIES[3]:
        return min(a, b) >= .50 and max(a, b) >= .75
    return min(a, b) >= .75


def result(row, first, second, policy):
    if not accepted(first, second, policy):
        return 'miss' if row['expected'] else 'no call'
    if not row['expected']:
        return 'false control'
    return 'correct' if same_calls(first['raw'].get('function_calls'), row['expected']) else 'wrong'


def load_data():
    fixture, prior = [], {}
    for name, filename in (('multi', 'multi-42.jsonl'), ('mixed', 'mixed.jsonl')):
        rows = json.loads((HERE / 'chat/app/src/main/res/raw' / (name + '.json')).read_text(encoding='utf-8'))
        observed = [json.loads(x) for x in (HERE / 'results' / filename).read_text(encoding='utf-8').splitlines() if x.strip()]
        lookup = {r['query']: r for r in observed}
        if len(lookup) != len(observed) or len(rows) != len(lookup) or set(lookup) != {r['query'] for r in rows}:
            raise ValueError(f'{name}: fixture and archive do not match')
        if set(prior) & set(lookup):
            raise ValueError('duplicate queries across fixtures')
        for row in rows:
            row['dataset'] = name
        fixture.extend(rows)
        prior.update(lookup)
    return fixture, prior


def report(fixture, prior, new, complete):
    rows = [r for r in fixture if r['query'] in new]
    lines = ['# Reordered-schema agreement dry run', '',
             f"Paired cases: {len(rows)}/{len(fixture)}; completion marker {'present' if complete else 'absent'}. "
             'Unpaired cases are excluded. No actions were executed.', '',
             'All policies return only valid one- or two-call plans. Agreement requires both valid predictions, '
             'identical ordered names and type-exact arguments with case-insensitive string values. '
             'A partial accepted plan for a three-or-more-call prompt is wrong. Overlong leaks count such accepted plans.', '',
             '| Policy | Single correct/wrong/missed | Double correct/wrong/missed | Triple/long overlong leaks | False controls |',
             '|---|---|---|---:|---:|']
    for policy in POLICIES:
        def counts(group):
            out = [result(r, prior[r['query']], new[r['query']], policy) for r in rows if r['group'] == group]
            return '/'.join(str(out.count(x)) for x in ('correct', 'wrong', 'miss'))
        leaks = sum(result(r, prior[r['query']], new[r['query']], policy) == 'wrong' for r in rows if r['group'] in ('triple', 'long'))
        false = sum(result(r, prior[r['query']], new[r['query']], policy) == 'false control' for r in rows if r['group'] == 'control')
        lines.append(f'| {policy} | {counts("single")} | {counts("double")} | {leaks} | {false} |')
    lines += ['', '## Baseline raw examples', '', 'Raw exact low-score and wrong high-score examples are independent of validity and plan length.', '']
    for title, predicate in (('Exact below .75', lambda r, f: bool(r['expected']) and same_calls(f['raw'].get('function_calls'), r['expected']) and score(f) is not None and score(f) < .75),
                             ('Wrong at or above .75', lambda r, f: not same_calls(f['raw'].get('function_calls'), r['expected']) and score(f) is not None and score(f) >= .75)):
        lines += [f'### {title}', '']
        examples = [r for r in rows if predicate(r, prior[r['query']])]
        lines += [f"- {r['query']}: {score(prior[r['query']])}, {fmt(prior[r['query']]['raw'].get('function_calls'))}" for r in examples] or ['- None.']
        lines.append('')
    lines += ['## Paired cases', '', '| Dataset / group / query | Expected | First raw calls | First score / valid | Reordered raw calls | Reordered score / valid | Policy outcomes in table order |', '|---|---|---|---|---|---|---|']
    for r in rows:
        f, s = prior[r['query']], new[r['query']]
        fields = [r['dataset'] + ' / ' + r['group'] + ' / ' + r['query'], fmt(r['expected']), fmt(f['raw'].get('function_calls')), f"{score(f)} / {f['valid']}", fmt(s['raw'].get('function_calls')), f"{score(s)} / {s['valid']}", ', '.join(result(r, f, s, p) for p in POLICIES)]
        lines.append('| ' + ' | '.join(str(x).replace('|', '&#124;').replace('\n', ' ') for x in fields) + ' |')
    missing = [r['query'] for r in fixture if r['query'] not in new]
    if missing:
        lines += ['', '## Missing reordered cases', '', *['- ' + x for x in missing]]
    return '\n'.join(lines) + '\n'


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('transcript', type=Path)
    parser.add_argument('output', type=Path)
    args = parser.parse_args()
    fixture, prior = load_data()
    new, complete = read_log(args.transcript, fixture)
    args.output.write_text(report(fixture, prior, new, complete), encoding='utf-8')


if __name__ == '__main__':
    try:
        main()
    except (OSError, ValueError, KeyError, TypeError) as error:
        print(f'Error: {error}', file=sys.stderr)
        sys.exit(2)
