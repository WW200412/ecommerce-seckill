# -*- coding: utf-8 -*-
import json, os, io, sys
sys.stdout = io.TextIOWrapper(sys.stdout.buffer, encoding='utf-8')
P = r'D:\IDEA\shop\tools\urls_by_subcat.json'
base = 'https://aka.doubaocdn.com/l/'
batch = {
 '牛仔裤': ['PPIo46PWYW','U1SLTHqk4k','mT6xIQl0Vn','aZSrU8dQsE'],
 '短袖T恤': ['g3maULxqaa','gzT9NsMh2E','ngPokLUOQ0','r7kiCxtnhX'],
 '运动长裤': ['Xr5fxoaUHC','6n15rVDv92','QWQ7tSV9qP','iKCxkUiaMt'],
 '针织开衫': ['53cf7wSp2Q','9vkZo8prur','OV4Yxl7XtA','rXFTtHCGDa'],
 '连衣裙': ['RQ6RwMkEWJ','aGZiDUtghj','AUFAwp9Y04','Vp1UlBfCOX'],
 '衬衫': ['iIGwa4tvIu','e6dU3DIOnU','nXC0pzf7D1','pFNkKJucUX'],
 '毛衣': ['6e1LYpiYko','41e78U7M7W','Z3bk3P9NaL','kMObe3Cbjp'],
 '棒球服夹克': ['EG7I3NuWkE','VUEUNOd2xx','aUAijLVMln','dMaWbO7XSI'],
 '灯罩': ['PMqxuHCLmr','TPDL2Jw7XP','gJvT8e7pLS','qoaWf6j0s9'],
 '记忆棉枕头': ['EOsoIS1jGl','tTIo6WSaj5','1cYAcycjPa','OzOrVvUi8w'],
}
data = json.load(open(P, encoding='utf-8'))
for k, ids in batch.items():
    data[k] = [base + i for i in ids]
json.dump(data, open(P, 'w', encoding='utf-8'), ensure_ascii=False, indent=1)
print('当前品类数:', len(data))
