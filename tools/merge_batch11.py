# -*- coding: utf-8 -*-
import json, os, io, sys
sys.stdout = io.TextIOWrapper(sys.stdout.buffer, encoding='utf-8')
P = r'D:\IDEA\shop\tools\urls_by_subcat.json'
base = 'https://aka.doubaocdn.com/l/'
batch = {
 '香水': ['6Gzr2m5WAW','e68auKV2Hq','gmX0trLUSI','1nBxGb4q11'],
 '肉松饼': ['IjA5pj7edV','tuUxsQx7wV','pUIHL5Sw04','U5ulzwU1bl'],
 '面膜': ['oawuU7vweZ','VeBiNtPrQ8','JwA2sBpqwn','ZGawpGeOfG'],
 '海苔': ['n1ipfMxIxd','H06qVEiWLU','sdM8h1sZRy','0QXYVobZqg'],
 '餐椅坐垫': ['VG5UqZtsn2','oHPjvbdjwm','D7Vxo7Q9vn','39sq2s65uZ'],
 '火龙果': ['wHyrpZ2Mr1','294up9nwp3','ykEQSWXrVo','5dxrchtYFa'],
 '爽肤水': ['srKrUkwXVW','1CtfyQztF4','lVyJNvFSS7','FSoG3vs7oL'],
 '茶叶': ['KtJlY340PB','yL5RPgIPx2','oxodUJBoN9','gHBo6tIviY'],
 '读卡器': ['mxqhIO267V','rEqWyFktyf','5FXEAwsUnK','DkxcJ1Cdix'],
 '苹果': ['qtAgc0nSBF','SxCu2eLwGN','cESzInnWke','niRsIUcbht'],
 '雪梨': ['WkN1Qq9oMY','1wmIElFAur','fF4lDupCwV','UGVViwbZhV'],
}
data = json.load(open(P, encoding='utf-8'))
for k, ids in batch.items():
    data[k] = [base + i for i in ids]
json.dump(data, open(P, 'w', encoding='utf-8'), ensure_ascii=False, indent=1)
print('当前品类数:', len(data))
