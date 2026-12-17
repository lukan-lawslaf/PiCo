"""Compare both tool lists on the same phone requests, including unavailable actions."""
import json
from pathlib import Path
from collections import Counter
from agreement_score import HERE, POLICIES, result, same_calls

ROOT = HERE/'results'
RAW = HERE/'chat/app/src/main/res/raw'


def load(filename):
    data = [json.loads(s) for s in (ROOT/filename).read_text(encoding='utf-8-sig').splitlines() if s]
    by_query = {r['query']:r for r in data}
    assert len(by_query)==len(data)
    return by_query


def main():
    lines=['# Needle registry comparison', '',
           'All predictions use fresh context and no intent rules, rewrites or dispatch. Both lists see the same requests, even for missing tools. A match requires exact ordered names and typed arguments, ignoring string case. Two passes require both predictions to pass validation and match, and at least one score of 75% or more. Neither policy accepts arrays longer than two actions. Wrong includes incomplete proposals for longer requests. False controls are counted separately.', '',
           '| Cases | Tools | Passes | Raw exact singles + pairs | Correct proposals | Wrong proposals | False controls |',
           '|---|---:|---:|---:|---:|---:|---:|']
    details=[]
    for label,groups in [('Development (72 singles or pairs, 18 longer, 10 controls)',('multi','mixed')),('Fresh (28 singles or pairs, 4 longer, 8 controls)',('holdout',))]:
        for size in [42,19]:
            counts=[Counter(),Counter()]
            raw=0
            for group in groups:
                rows=json.loads((RAW/(group+'.json')).read_text(encoding='utf8'))
                base=('compact-' if size==19 else 'full-')+group
                first=load({'full-multi':'multi-42','full-mixed':'mixed'}.get(base,base)+'.jsonl')
                reverse_file=ROOT/('reverse-'+base+'.jsonl')
                second=load(reverse_file.name) if reverse_file.exists() else {}
                queries={r['query'] for r in rows}
                assert queries==set(first)
                if second:
                    assert queries==set(second)
                for row in rows:
                    q=row['query']
                    a,b=first[q],second.get(q)
                    if 0<len(row['expected'])<=2 and same_calls(a['raw']['function_calls'],row['expected']):
                        raw+=1
                    outcomes=[]
                    for i,policy in enumerate([POLICIES[0],POLICIES[2]]):
                        if i and not b:
                            continue
                        outcome=result(row,a,b,policy)
                        counts[i][outcome]+=1
                        outcomes.append(outcome)
                    details.append(f"| {size} | {group} | {q} | {a['raw']['confidence']} | {b['raw']['confidence'] if b else '-'} | {' | '.join(outcomes)} |")
            for i,c in enumerate(counts):
                if sum(c.values())==(100 if len(groups)==2 else 40):
                    lines.append(f"| {label} | {size} | {i+1} | {raw} | {c['correct']} | {c['wrong']} | {c['false control']} |")
    print('\n'.join(lines))
    lines+=['','## Per prompt','','| Tools | Group | Query | Original | Reversed | One pass | Two passes |','|---:|---|---|---:|---:|---|---|',*details]
    (ROOT/'registry-check.md').write_text('\n'.join(lines)+'\n',encoding='utf8')


if __name__=='__main__':
    main()
