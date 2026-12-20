# -*- coding: utf-8 -*-
import json, os, sys

BASE = r'D:\IDEA\shop'
JSON = os.path.join(BASE, 'src', 'main', 'resources', 'data', 'products.json')

# id -> 图片实际颜色（经逐张看图核对）
COLOR = {
    3: '深蓝色', 19: '米白色', 27: '米白色', 51: '黑色', 59: '棕色',
    179: '棕色', 275: '浅黄色', 379: '黑色', 435: '米白色', 483: '米白色',
    547: '米白色', 619: '军绿色', 651: '卡其色', 683: '深蓝色', 699: '浅黄色',
    731: '黑色', 739: '米白色', 747: '黑色', 803: '棕色', 859: '米白色',
    939: '卡其色', 947: '深蓝色', 995: '白色',
}

data = json.load(open(JSON, encoding='utf-8'))
changed = 0
for p in data:
    pid = p['id']
    if pid not in COLOR:
        continue
    new = COLOR[pid]
    old = p['spec']
    if old == new:
        continue
    # 1) 名称：末尾旧颜色词替换
    suffix = ' ' + old
    if p['name'].endswith(suffix):
        p['name'] = p['name'][:-len(suffix)] + ' ' + new
    # 2) spec
    p['spec'] = new
    # 3) specOptions 标签同步
    try:
        opts = json.loads(p['specOptions'])
        for opt in opts:
            if opt.get('label') == old:
                opt['label'] = new
        p['specOptions'] = json.dumps(opts, ensure_ascii=False, separators=(',', ':'))
    except Exception as e:
        print(f'WARN id={pid} specOptions parse fail: {e}')
    changed += 1
    print(f"{pid:4d}  {old} -> {new}  | {p['name']}")

json.dump(data, open(JSON, 'w', encoding='utf-8'), ensure_ascii=False, indent=1)
print(f'\nchanged {changed} products, total {len(data)}')
