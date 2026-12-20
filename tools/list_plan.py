# -*- coding: utf-8 -*-
import json, io, sys
sys.stdout = io.TextIOWrapper(sys.stdout.buffer, encoding='utf-8')
p = json.load(open(r'D:\IDEA\shop\tools\plan.json', encoding='utf-8'))
keys = sorted(p.keys())
for i, k in enumerate(keys):
    print(f'{i}\t{k}\t{p[k]["search"]}')
