# -*- coding: utf-8 -*-
import json, os, io, sys
sys.stdout = io.TextIOWrapper(sys.stdout.buffer, encoding='utf-8')
P = r'D:\IDEA\shop\tools\urls_by_subcat.json'
base = 'https://aka.doubaocdn.com/l/'
batch = {
 '巧克力': ['um1yMUKU3M','5Fvm2lTIUE','N5zajUrB1O','ZM7sWmKexF'],
 '平板拖把': ['RX5EPdU0WN','QWXU34dPbU','xjMjT5cGTv','15V5p8w7Gk'],
 '床上四件套': ['0yleuKMW2Z','M9fQWh5lhe','tHhjVxFzvg','Qy15fFIHpn'],
 '手机支架': ['UHHKxzsUwb','Q8VQpJGrXC','Kv6JqFyupu','O2B9yMXjbr'],
 '托特包': ['N8Nn9KZ8Tt','GeZMmGF2gu','eENwyTaQqj','9QcezDahKf'],
 '护手霜': ['eHh5wAGsNV','w402gwIlKM','dfZwZTKLd1','rzpHN4WDev'],
 '护眼台灯': ['66PNFd2E50','e1x7M2ad75','XQuEfMfQFv','YbVhAQpDHy'],
 '抱枕靠垫': ['qyrzb9qxMQ','LRQXxs9UcZ','12YOnOZuxR','zxIB6VgMvL'],
 '挂画壁挂': ['tX6oj4qvtf','Q3txUbNzZs','NWlzgavzmy','FSap96mFKo'],
 '指甲油': ['JUxb2dj7hT','7hgboG5F6W','ZVVBcnV8Tc','xf7WLPkoeV'],
}
data = json.load(open(P, encoding='utf-8'))
for k, ids in batch.items():
    data[k] = [base + i for i in ids]
json.dump(data, open(P, 'w', encoding='utf-8'), ensure_ascii=False, indent=1)
print('当前品类数:', len(data))
