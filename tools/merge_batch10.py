# -*- coding: utf-8 -*-
import json, os, io, sys
sys.stdout = io.TextIOWrapper(sys.stdout.buffer, encoding='utf-8')
P = r'D:\IDEA\shop\tools\urls_by_subcat.json'
base = 'https://aka.doubaocdn.com/l/'
batch = {
 '面霜': ['M2FoklRXee','60WTerr3QP','9JZ52ysJ14','nA6vPnntfk'],
 '草莓': ['nmnqFsKNk9','VDSNblwDNp','DLLRVO5qzD','VVkCVbK2b8'],
 '螺蛳粉': ['nC46iP9OVd','2zpF4oJRVm','WUDYsUZ0eT','cMl7vMQ8E4'],
 '薯片': ['diYXXdSX47','HossyJLaon','ORbO6ZSuoV','oyZjJTToID'],
 '眉笔': ['gLEezWSD3D','37tMJ8GWMU','6lWN6pe3Gf','TDJGJdM5XR'],
 '触控笔': ['q0TpGD3V0A','Jfj3uLFZ9U','V5o8VzPlXW','nLzrOKx8KX'],
 '牛肉干': ['t5AjEAbgx1','y5sgQ1y2Gi','1GvrcVUAlc','UmTXwQkxpZ'],
 '芒果': ['wr0jsNS0LJ','8P7hIJAMSO','4j6BCAmPED','z9HlEmDtiy'],
 '精华液': ['HoIs4nXldJ','eWs6d3nOqF','ndtfKXhMKl','6ee8rhjHoU'],
 '葡萄': ['WiSRlgcQyG','V6sFVVdhF2','OW8sRBf8K7','jbjUAbNJqx'],
}
data = json.load(open(P, encoding='utf-8'))
for k, ids in batch.items():
    data[k] = [base + i for i in ids]
json.dump(data, open(P, 'w', encoding='utf-8'), ensure_ascii=False, indent=1)
print('当前品类数:', len(data))
