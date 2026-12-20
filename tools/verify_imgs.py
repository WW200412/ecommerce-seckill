# -*- coding: utf-8 -*-
import json, os, io, sys, glob
sys.stdout = io.TextIOWrapper(sys.stdout.buffer, encoding='utf-8')
RES = r'D:\IDEA\shop\src\main\resources'
IMGDIR = os.path.join(RES, 'static', 'images', 'products')
products = json.load(open(os.path.join(RES, 'data', 'products.json'), encoding='utf-8'))
print('商品总数:', len(products))

real = 0; svg = 0; missing = 0; bad = 0
bad_list = []
for p in products:
    rel = p['imgUrl']
    if rel.lower().endswith('.svg'):
        svg += 1
        continue
    path = os.path.join(RES, 'static', rel.lstrip('/').replace('/', os.sep))
    if not os.path.exists(path):
        missing += 1; bad_list.append((p['id'], rel, 'missing')); continue
    sz = os.path.getsize(path)
    with open(path, 'rb') as f:
        head = f.read(3)
    if sz < 8000 or head[:2] not in (b'\xff\xd8', b'\x89P', b'RI'):
        bad += 1; bad_list.append((p['id'], rel, f'bad {sz} {head.hex()}')); continue
    real += 1

print('真实图:', real, '兜底svg:', svg, '缺失:', missing, '无效:', bad)
exts = {}
for f in os.listdir(IMGDIR):
    e = os.path.splitext(f)[1].lower()
    exts[e] = exts.get(e, 0) + 1
print('目录文件类型统计:', exts)
if bad_list:
    print('异常样例:', bad_list[:10])
