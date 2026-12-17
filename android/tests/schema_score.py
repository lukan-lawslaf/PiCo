"""Compare schema-only instrumentation captures with the archived first pass."""
import argparse
import base64
import json
from pathlib import Path
import re
import sys

from needle_score import typed_equal
from threshold_sweep import LEVELS, TESTS, decide, show


def load_baseline():
    path = TESTS / 'results' / 'thresholds.jsonl'
    rows = [json.loads(line) for line in path.read_text(encoding='utf-8').splitlines() if line.strip()]
    if len(rows) != 59 or len({r['query'] for r in rows}) != 59:
        raise ValueError('Archived baseline must contain 59 unique cases')
    return rows


def load_capture(path, baseline):
    raw = path.read_bytes()
    log = raw.decode('utf-16' if raw.startswith(b'\xff\xfe') else 'utf-8-sig')
    items = re.findall(r'^INSTRUMENTATION_STATUS: trial(\d+)=(\S+)', log, re.M)
    if not re.search(r'^INSTRUMENTATION_CODE: -1\s*$', log, re.M) or len(items) != len(baseline):
        raise ValueError(f'{path}: incomplete capture ({len(items)} of {len(baseline)})')
    rows = []
    for i, ((idx, encoded), prior) in enumerate(zip(items, baseline)):
        row = json.loads(base64.b64decode(encoded, validate=True))
        if int(idx) != i + 100 or row['query'] != prior['query']:
            raise ValueError(f'{path}: unexpected case {idx}')
        if not isinstance(row.get('variant'), str) or not row['variant']:
            raise ValueError(f'{path}: missing variant at {idx}')
        if not isinstance(row.get('first'), dict) or not isinstance(row['first'].get('raw'), dict):
            raise ValueError(f'{path}: missing raw first pass at {idx}')
        if any(type(row['first'].get(k)) is not bool for k in ('schema', 'grounded')) or type(row.get('veto')) is not bool:
            raise ValueError(f'{path}: missing boolean checks at {idx}')
        row['expected'] = prior['expected']
        rows.append(row)
    if len({r['variant'] for r in rows}) != 1:
        raise ValueError(f'{path}: mixed variants')
    return rows


def counts(rows, threshold):
    outcomes = [(r, decide(r, threshold, False)) for r in rows]
    good = sum(r['expected'] is not None and s == 'exact' for r, (_, s) in outcomes)
    wrong = sum(r['expected'] is not None and s == 'wrong' for r, (_, s) in outcomes)
    missed = sum(r['expected'] is not None and p == 'none' for r, (p, _) in outcomes)
    false = sum(r['expected'] is None and p != 'none' for r, (p, _) in outcomes)
    return good, wrong, missed, false


def state(row):
    path, result = decide(row, 75, False)
    return 'none' if path == 'none' else ('false call' if row['expected'] is None else result)


def display(row):
    mapped = show(row['first'])
    if isinstance(row.get('native'), dict):
        mapped += ' · native ' + show({'raw': row['native']})
    return mapped


def cell(value):
    return str(value).replace('|', '&#124;').replace('\n', ' ')


def report(baseline, captures):
    print('# First-pass comparison on CMF Phone 2 Pro\n')
    print('B changes function descriptions. C adds argument descriptions. D renames four tools or fields. '
          'E adds grammar bounds and native call and launch triggers. F adds the camera. G keeps the original '
          'names with updated descriptions, constraints, triggers and camera. H disables the native triggers in G. '
          'I restores the three original timer descriptions in G. J restricts matched requests to one tool in Java. '
          'The first installed build also enforces the original rule match for app and dialer proposals. '
          'The final live build moves all three timer tools to the end of the same list.\n')
    print('37 action requests and 22 non-action controls. Camera prompts are tested separately. '
          'Exact requires the expected name and type-exact arguments. No retries or execution are scored.\n')
    print('| Capture | Gate | Raw exact | Validated exact | Wrong commands | Missed commands | False calls on controls |')
    print('|---|---:|---:|---:|---:|---:|---:|')
    for label, rows in [('Archived baseline', baseline)] + captures:
        for threshold in LEVELS:
            exact=sum(r["expected"] is not None and typed_equal(r["first"]["raw"].get("function_calls"),[r["expected"]]) for r in rows)
            print('| ' + ' | '.join(map(str, (cell(label), f'{threshold}%', exact, *counts(rows, threshold)))) + ' |')
    for label, rows in captures:
        print(f'\n## {label} · 75% case details\n')
        print('Includes changed decisions or calls, all screen prompts, and accepted false calls. '
              'Native output is shown separately when supplied.\n')
        print('| Prompt | Archived raw | Archived decision | Trial raw | Trial decision |')
        print('|---|---|---|---|---|')
        for old, new in zip(baseline, rows):
            changed = (state(old) != state(new) or not typed_equal(
                old['first']['raw'].get('function_calls'), new['first']['raw'].get('function_calls')))
            if changed or 'screen' in new['query'].lower() or new in rows[26:29] or state(new) == 'false call':
                print('| ' + ' | '.join(cell(x) for x in (new['query'], display(old), state(old), display(new), state(new))) + ' |')


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('logs', type=Path, nargs='+')
    args = parser.parse_args()
    baseline = load_baseline()
    captures = []
    for path in args.logs:
        rows = load_capture(path, baseline)
        name = "First installed" if path.name == "schema-first.txt" else rows[0]["variant"]
        captures.append((f"{name} ({path.name})", rows))
    report(baseline, captures)


if __name__ == '__main__':
    try:
        main()
    except (OSError, ValueError, KeyError, TypeError) as error:
        print(f'Error: {error}', file=sys.stderr)
        sys.exit(2)
