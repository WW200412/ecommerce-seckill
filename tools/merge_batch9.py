# -*- coding: utf-8 -*-
import json, os, io, sys
sys.stdout = io.TextIOWrapper(sys.stdout.buffer, encoding='utf-8')
P = r'D:\IDEA\shop\tools\urls_by_subcat.json'
base = 'https://aka.doubaocdn.com/l/'
batch = {
 '香蕉': ['0k6IKqEmhW','5jNx9m1Q0B','4aBwz3zjG7','3DUokz2NrF'],
 '钱包': ['5kIiCt2Cdf','ZjQLgoraGn','lv1vTrvOHD','CYtSIe5UbN'],
 '蜂蜜': ['xqWlET2UZt','FWiYNM28uD','ZXnVfWGrDO','rVnGyTBtfC'],
 '运动鞋': ['yCAAZS3t0l','8V0BqSQhGy','KIn2cwURQ6','Ui9WsEspyI'],
 '衣架': ['kVbMvKUVBI','ySe9zSEQY3','uJojZVE0aw','if5I22aB9l'],
 '饼干': ['JWeZbtOjjJ','QsPYmUOwNe','nVnvVCiFa2','GhgUr3sNH3'],
 '身体乳': ['BhnLbU515s','bxlz54Vg2F','m0UOsMrj2A','z5NWxLSRl1'],
 '腰包': ['ihNaUJchiY','DXBYFaIGxZ','Mdrlw4wLLe','KrqWIFedEf'],
 '窗帘': ['7TsiD0A9Wo','g8Eyi3De0p','3f0J6wstHj','kpVhB5yVgG'],
 '老爹鞋': ['2Eq3lgfMrC','Uhu9Zqoapx','xPO8L9FplY','eI7K4lCtV9'],
}
data = json.load(open(P, encoding='utf-8'))
for k, ids in batch.items():
    data[k] = [base + i for i in ids]
json.dump(data, open(P, 'w', encoding='utf-8'), ensure_ascii=False, indent=1)
print('当前品类数:', len(data))
