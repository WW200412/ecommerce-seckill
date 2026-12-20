# -*- coding: utf-8 -*-
"""按子品类图池下载真实实物图，轮换分配到商品，回写 products.json。
输入：plan.json（子品类->ids）、urls_by_subcat.json（子品类->[图片URL]）
输出：static/images/products/product{id}.jpg，并更新 products.json 的 imgUrl
"""
import json, os, io, sys, shutil, urllib.request, ssl, hashlib, time, glob

sys.stdout = io.TextIOWrapper(sys.stdout.buffer, encoding='utf-8')
ROOT = r'D:\IDEA\shop'
SRC = os.path.join(ROOT, r'src\main\resources\data\products.json')
PLAN = os.path.join(ROOT, r'tools\plan.json')
URLMAP = os.path.join(ROOT, r'tools\urls_by_subcat.json')
IMGDIR = os.path.join(ROOT, r'src\main\resources\static\images\products')
TMP = os.path.join(ROOT, r'tools\imgtmp')

ctx = ssl.create_default_context()
ctx.check_hostname = False
ctx.verify_mode = ssl.CERT_NONE

os.makedirs(IMGDIR, exist_ok=True)
os.makedirs(TMP, exist_ok=True)

plan = json.load(open(PLAN, encoding='utf-8'))
urlmap = json.load(open(URLMAP, encoding='utf-8')) if os.path.exists(URLMAP) else {}
products = json.load(open(SRC, encoding='utf-8'))
by_id = {p['id']: p for p in products}

VALID_MAGIC = {
    b'\xff\xd8\xff': 'jpg',
    b'\x89PNG': 'png',
    b'RIFF': 'webp',
}

def sniff(raw):
    for magic, ext in VALID_MAGIC.items():
        if raw[:len(magic)] == magic:
            return ext
    return None

def download(url, dst):
    req = urllib.request.Request(url, headers={
        'User-Agent': 'Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36',
        'Referer': 'https://www.doubao.com/',
    })
    with urllib.request.urlopen(req, timeout=25, context=ctx) as r:
        raw = r.read()
    if len(raw) < 3000:  # 过小视为占位/无效
        return None, 'too-small'
    ext = sniff(raw)
    if ext is None:
        return None, 'not-image'
    with open(dst, 'wb') as f:
        f.write(raw)
    return ext, len(raw)

POOL_SIZE = 4
report = {'ok': 0, 'fail': 0, 'no_pool': []}
pool_cache = {}

for sub, info in plan.items():
    urls = urlmap.get(sub, [])
    ids = info['ids']
    # 下载本池子品类的有效图
    pool = []
    for url in urls:
        if len(pool) >= POOL_SIZE:
            break
        h = hashlib.md5(url.encode()).hexdigest()[:10]
        # 优先复用已缓存成功的池图（带扩展名），避免短链二次失效
        cached = glob.glob(os.path.join(TMP, f'{sub}_{h}.*'))
        cached = [c for c in cached if os.path.splitext(c)[1] in ('.jpg', '.png', '.webp')]
        if cached:
            pool.append(cached[0])
            continue
        tmp = os.path.join(TMP, f'{sub}_{h}')
        try:
            ext, size = download(url, tmp)
            if ext:
                final = tmp + '.' + ext
                os.rename(tmp, final)
                pool.append(final)
        except Exception as e:
            continue
        time.sleep(0.15)
    if not pool:
        report['no_pool'].append(sub)
        report['fail'] += len(ids)
        continue
    pool_cache[sub] = pool
    # 轮换分配，相邻商品尽量不重复
    for i, pid in enumerate(ids):
        src = pool[i % len(pool)]
        ext = os.path.splitext(src)[1]
        dst = os.path.join(IMGDIR, f'product{pid}{ext}')
        shutil.copyfile(src, dst)
        by_id[pid]['imgUrl'] = f'/images/products/product{pid}{ext}'
        report['ok'] += 1

# 回写 products.json
json.dump(products, open(SRC, 'w', encoding='utf-8'), ensure_ascii=False, indent=1)

print('成功分配:', report['ok'])
print('无可用图池子品类:', len(report['no_pool']))
for s in report['no_pool']:
    print('  -', s, plan[s]['ids'])
