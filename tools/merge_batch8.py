# -*- coding: utf-8 -*-
import json, os, io, sys
sys.stdout = io.TextIOWrapper(sys.stdout.buffer, encoding='utf-8')
P = r'D:\IDEA\shop\tools\urls_by_subcat.json'
base = 'https://aka.doubaocdn.com/l/'
batch = {
 '蓝牙耳机': ['HcwMpwdBP7','IGWI2lz0NE','87tA35FXUP','Xergrog2wo'],
 '脐橙': ['LUaA5cPv7q','K54IFDlZ8T','UGvkPzeO0m','mpUbr39qjR'],
 '跑步鞋': ['FBq7KRXpn2','qU38AssoKV','pW3KUMwnTP','YS7YFit8BS'],
 '辣条': ['HUC5pL2ImU','LPoGjyA4n9','fmec4RaESL','rNlr2B96z0'],
 '蓝莓': ['shXsoylWwJ','CUA4LuQswo','vyrhL5jNwW','S7zARD4MOK'],
 '瓜子': ['2hBDQbYrb9','7x5APjzlkD','fUV8EIYUXB','AmwYVvV2mY'],
 '燕麦片': ['2qCTJYy9BQ','2wl7qZ6Qxy','5Eyg2JV9tG','b5asS7fN7a'],
 '荔枝': ['uwOwQtRPP7','cIwQfbL5Ko','3oiQIkq4JJ','JuWtAMr1OV'],
 '防晒霜': ['oubFKfUNO4','H9ohKCfS6z','wRaVxpJrrg','ry8MP1XEbB'],
 '蓝牙音箱': ['IJYs2cDYM6','Dw1mSnCyP2','UTzsP0jUDV','cQhG6qCWZx'],
}
data = json.load(open(P, encoding='utf-8'))
for k, ids in batch.items():
    data[k] = [base + i for i in ids]
json.dump(data, open(P, 'w', encoding='utf-8'), ensure_ascii=False, indent=1)
print('当前品类数:', len(data))
