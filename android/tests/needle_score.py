"""Score raw Needle JSONL output without using Pico's router or parsers.

Run: python tests/needle_score.py path/to/results.jsonl > report.md
"""
import argparse
import json
import math
import sys


def typed_equal(left, right):
    if type(left) is not type(right):
        return False
    if isinstance(left, dict):
        return left.keys() == right.keys() and all(typed_equal(left[k], right[k]) for k in left)
    if isinstance(left, list):
        return len(left) == len(right) and all(typed_equal(a, b) for a, b in zip(left, right))
    return left == right


def score(row):
    raw, expected = row['raw'], row['expected']
    calls = raw.get('function_calls')
    call = calls[0] if isinstance(calls, list) and len(calls) == 1 and isinstance(calls[0], dict) else None
    name = call.get('name') if call else None
    args = call.get('arguments') if call else None
    function = isinstance(name, str) and bool(name) and name == expected['name']
    exact = function and isinstance(args, dict) and typed_equal(args, expected['arguments'])
    confidence = raw.get('confidence')
    valid_number = type(confidence) in (int, float) and math.isfinite(confidence)
    check = raw.get('validation')
    validation = (isinstance(check, dict) and isinstance(check.get('ungrounded'), list)
                  and not check['ungrounded'] and check.get('negation') is False)
    flags = (raw.get('success') is True and raw.get('type') == 'call' and call is not None
             and isinstance(name, str) and bool(name) and isinstance(args, dict) and validation)
    gates = {t: bool(flags and valid_number and t / 100 <= confidence <= 1) for t in (70, 75, 80, 90)}
    return {'calls': calls, 'function': function, 'exact': exact, 'confidence': confidence,
            'validation': validation, 'flags': flags, 'gates': gates}


def fmt(value):
    return json.dumps(value, ensure_ascii=False, sort_keys=True, allow_nan=False)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('jsonl')
    options = parser.parse_args()
    rows = []
    with open(options.jsonl, encoding='utf-8') as source:
        for line_number, line in enumerate(source, 1):
            if not line.strip():
                continue
            try:
                row = json.loads(line, parse_constant=lambda x: (_ for _ in ()).throw(ValueError(x)))
                if (not isinstance(row, dict) or not isinstance(row.get('query'), str)
                        or not isinstance(row.get('raw'), dict) or not isinstance(row.get('expected'), dict)
                        or not isinstance(row['expected'].get('name'), str) or not row['expected']['name']
                        or not isinstance(row['expected'].get('arguments'), dict)
                        or type(row.get('ms')) not in (int, float) or not math.isfinite(row['ms'])):
                    raise ValueError('expected query, expected name/arguments, raw object, and numeric ms')
                rows.append((row, score(row)))
            except (ValueError, TypeError, KeyError) as error:
                raise ValueError(f'line {line_number}: {error}') from error
    if not rows:
        raise ValueError('no cases')
    print('# Needle-only scoring report\n')
    print('Exact means one call with matching function and full, type-exact arguments. '
          'Gate requires success=true, type=call, one named call with object arguments, '
          'empty validation.ungrounded, validation.negation=false, and confidence within the inclusive threshold–1 range.\n')
    for label, subset in [('All cases', rows), ('Expected arguments', [x for x in rows if x[0]['expected']['arguments']]),
                          ('Expected no arguments', [x for x in rows if not x[0]['expected']['arguments']])]:
        n = len(subset)
        print(f'- {label}: {n} cases; exact {sum(s["exact"] for _, s in subset)}/{n}; '
              f'function alone {sum(s["function"] for _, s in subset)}/{n}.')
    print('\n| Confidence threshold | Accepted | Correct accepted | Wrong accepted | Rejected |')
    print('|---|---:|---:|---:|---:|')
    for t in (70, 75, 80, 90):
        accepted = [s for _, s in rows if s['gates'][t]]
        correct = sum(s['exact'] for s in accepted)
        print(f'| {t}% | {len(accepted)} | {correct} | {len(accepted)-correct} | {len(rows)-len(accepted)} |')
    print('\n## Cases')
    for i, (row, s) in enumerate(rows, 1):
        print(f'\n### {i}. {row["query"].replace(chr(10), " ")}\n')
        print(f'- Expected: `{fmt(row["expected"])}`')
        print(f'- Observed function_calls: `{fmt(s["calls"])}`')
        print(f'- Confidence: `{fmt(s["confidence"])}`; success: `{fmt(row["raw"].get("success"))}`; '
              f'type: `{fmt(row["raw"].get("type"))}`; validation: `{fmt(row["raw"].get("validation"))}`; '
              f'validation passes: {s["validation"]}; time: {row["ms"]} ms.')
        print(f'- Function match: {s["function"]}; exact: {s["exact"]}; '
              + '; '.join(f'{t}% accepted: {s["gates"][t]}' for t in (70, 75, 80, 90))
              + ('; **wrong accepted at 75%**' if s['gates'][75] and not s['exact'] else '') + '.')


if __name__ == '__main__':
    try:
        main()
    except (OSError, ValueError) as error:
        print(f'Error: {error}', file=sys.stderr)
        sys.exit(2)
