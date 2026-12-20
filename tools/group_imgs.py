# -*- coding: utf-8 -*-
import json, os
from collections import defaultdict

BASE = r'D:\IDEA\shop'
JSON = os.path.join(BASE, 'src', 'main', 'resources', 'data', 'products.json')
ids = [3,19,27,51,59,83,179,211,219,275,299,379,435,443,483,547,579,595,619,651,659,
       683,699,707,731,739,747,755,771,803,859,875,907,915,939,947,995]
data = json.load(open(JSON, encoding='utf-8'))
by = {p['id']: p for p in data}
g = defaultdict(list)
for i in ids:
    g[by[i]['imgUrl']].append(i)
for img, lst in g.items():
    print(f"{os.path.basename(img)}  ids={lst}  n={len(lst)}")
print("unique imgs:", len(g), " total:", len(ids))
