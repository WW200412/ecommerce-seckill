# -*- coding: utf-8 -*-
import json, os, io, sys
sys.stdout = io.TextIOWrapper(sys.stdout.buffer, encoding='utf-8')
RES = r'D:\IDEA\shop\src\main\resources'
products = json.load(open(os.path.join(RES, 'data', 'products.json'), encoding='utf-8'))
bad = []
for p in products:
    rel = p['imgUrl']
    path = os.path.join(RES, 'static', rel.lstrip('/').replace('/', os.sep))
    sz = os.path.getsize(path)
    if sz < 8000:
        bad.append((p['id'], p['category'], p['name'], sz))
for b in bad:
    print(b)
print('共', len(bad))
