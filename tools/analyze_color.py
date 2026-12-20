# -*- coding: utf-8 -*-
import json, os
from PIL import Image

BASE = r'D:\IDEA\shop'
JSON = os.path.join(BASE, 'src', 'main', 'resources', 'data', 'products.json')
IMGDIR = os.path.join(BASE, 'src', 'main', 'resources', 'static', 'images', 'products')

ids = [3,19,27,51,59,83,179,211,219,275,299,379,435,443,483,547,579,595,619,651,659,
       683,699,707,731,739,747,755,771,803,859,875,907,915,939,947,995]

# 标准颜色词 -> 参考 RGB（粗略）
REF = {
    '黑色': (28,28,28), '自然黑': (38,34,32),
    '白色': (245,245,242), '米白色': (238,230,214), '米色': (230,218,192),
    '卡其色': (178,158,120), '奶茶色': (196,164,132), '奶咖色': (150,118,96),
    '棕色': (120,78,52), '深棕色': (86,54,38),
    '深蓝色': (36,58,96), '藏青色': (30,40,64), '海军蓝': (42,66,104),
    '浅蓝色': (150,180,210),
    '浅灰色': (190,188,184), '深灰色': (96,96,96), '深空灰': (72,74,78), '银色': (176,178,180),
    '豆沙色': (178,116,108), '酒红色': (110,40,46), '裸粉色': (224,186,178),
}

def nearest(rgb):
    best, bd = None, 1e18
    for name, ref in REF.items():
        d = sum((a-b)**2 for a, b in zip(rgb, ref))
        if d < bd:
            bd, best = d, name
    return best, bd

def main_color(path):
    im = Image.open(path).convert('RGB')
    w, h = im.size
    # 裁中间主体区域，去掉边角背景
    im = im.crop((int(w*0.18), int(h*0.18), int(w*0.82), int(h*0.82)))
    im = im.resize((64, 64))
    px = list(im.getdata())
    # 过滤接近纯白/纯灰背景的像素，保留有色彩或较深的主体
    body = []
    for r, g, b in px:
        mx, mn = max(r,g,b), min(r,g,b)
        if mx > 235 and (mx-mn) < 18:   # 白背景
            continue
        body.append((r,g,b))
    if not body:
        body = px
    n = len(body)
    avg = tuple(round(sum(c[i] for c in body)/n) for i in range(3))
    return avg

data = json.load(open(JSON, encoding='utf-8'))
by = {p['id']: p for p in data}
for i in ids:
    p = by[i]
    img = os.path.join(IMGDIR, os.path.basename(p['imgUrl']))
    avg = main_color(img)
    near, dist = nearest(avg)
    print(f"{i:4d} | {p['category']:6s} | spec={p['spec']:6s} | avg={avg} | near={near}")
