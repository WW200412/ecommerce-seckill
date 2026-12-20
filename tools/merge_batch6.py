# -*- coding: utf-8 -*-
import json, os, io, sys
sys.stdout = io.TextIOWrapper(sys.stdout.buffer, encoding='utf-8')
P = r'D:\IDEA\shop\tools\urls_by_subcat.json'
base = 'https://aka.doubaocdn.com/l/'
batch = {
 '桌布': ['FlsA6oVmQD','C9sGGudbtv','Fs0fQZU0wv','BFE0WErkE2'],
 '桌面风扇': ['nhKkUeCgIH','xJnZwztLen','Hd6N3s9sEb','b9nW98Wkw9'],
 '毛巾': ['V2PVjUIEJr','4nYhkjE4i3','wBuvJLFDli','BnGSUpcfuL'],
 '毛巾被': ['t5q24oTEVi','pIi16Au43O','wk1kYumRW8','76qBAW5MHS'],
 '毛毯': ['70sLByt0fL','1JOVxWktzC','iQrKJBcHEU','zbPrOon2i2'],
 '水蜜桃': ['4TinIO79mG','kh88hjt4Po','Zl6oKnZh1M','byN1yeg41B'],
 '沃柑': ['w9VqjzdbZM','jAZLUWX460','VEeyU4OmVK','OGKvypaVl6'],
 '沐浴露': ['k9lzccxry1','VGEcDymFJ1','t0bRVHpbFQ','0ucBgovWd5'],
 '沙发垫': ['DixUEfB2ti','pEU1UbSAfQ','gAc5bSdJZv','0fRAFnPCEf'],
 '沙田柚子': ['cVPq7kgcOQ','yLsUEtU3gB','sg3dkTJycP','Mi1BhsUjtA'],
}
data = json.load(open(P, encoding='utf-8'))
for k, ids in batch.items():
    data[k] = [base + i for i in ids]
json.dump(data, open(P, 'w', encoding='utf-8'), ensure_ascii=False, indent=1)
print('当前品类数:', len(data))
