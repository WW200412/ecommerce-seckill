# -*- coding: utf-8 -*-
"""生成配图清单 plan.json：子品类 -> 搜索词 + 商品 id 列表"""
import json, collections, io, sys, os

sys.stdout = io.TextIOWrapper(sys.stdout.buffer, encoding='utf-8')
sys.path.insert(0, os.path.dirname(__file__))
from mapping import SUBCAT, match

SRC = r'D:\IDEA\shop\src\main\resources\data\products.json'
OUT = r'D:\IDEA\shop\tools\plan.json'

with open(SRC, encoding='utf-8') as f:
    products = json.load(f)

plan = collections.defaultdict(lambda: {'search': '', 'ids': []})
unmatched = []
for p in products:
    sub = match(p['name'], p.get('spec', ''))
    if sub is None:
        unmatched.append(p['id'])
        continue
    plan[sub]['search'] = SUBCAT[sub]['search']
    plan[sub]['ids'].append(p['id'])

with open(OUT, 'w', encoding='utf-8') as f:
    json.dump({k: v for k, v in plan.items()}, f, ensure_ascii=False, indent=1)

print('子品类数:', len(plan))
print('未归类:', len(unmatched), unmatched[:10])
total = sum(len(v['ids']) for v in plan.values())
print('已归类商品:', total)
for sub, v in sorted(plan.items(), key=lambda x: -len(x[1]['ids'])):
    print(f'{sub:12s} {len(v["ids"]):3d}  {v["search"]}')
