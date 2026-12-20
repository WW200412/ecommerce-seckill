# -*- coding: utf-8 -*-
import json, os, io, sys
sys.stdout = io.TextIOWrapper(sys.stdout.buffer, encoding='utf-8')
P = r'D:\IDEA\shop\tools\urls_by_subcat.json'
base = 'https://aka.doubaocdn.com/l/'
batch2 = {
 '双肩背包': ['csuHk5QjYu','DYP5RD6Suj','Tdx5b39RHH','DcjV3kamHt'],
 '发膜护发': ['Uhpn2A7y11','KlZclOZwOS','B0BuyvEd1Z','gCYzR9KUSM'],
 '吐司面包': ['3xOGBol4qV','StoKBSZntL','pSnPBel2Rh','5ckWqUCiuR'],
 '哈密瓜': ['KmbASe76yO','U77rakv1CK','JITJXDO0VF','gFzrHBfoF2'],
 '固态硬盘': ['W4D2TDUAkT','UVq0aAixTY','5N1QPGiyJ4','do19VBfVF7'],
 '圣女果': ['ApZ7jZYd5U','fMbeS5rpbB','kSaKuMcEC5','hYp7BRSFez'],
 '地垫': ['uaMUr4kTvm','zcx7ux92wk','ZU8V3UrLCL','98oNJTGta0'],
 '地毯': ['DUYIBeGMUv','XIuIlKZBW0','EttymR4Url','8nwNFbcWvz'],
 '坚果礼盒': ['S2VtVr2N0d','lMiLZnMCfc','VEGidvvf8r','QoZDeTmxtT'],
 '垃圾袋': ['DxPver3tTN','ouVmCViB9l','e3RPogFlYY','jLClTSrsoV'],
}
data = json.load(open(P, encoding='utf-8')) if os.path.exists(P) else {}
for k, ids in batch2.items():
    data[k] = [base + i for i in ids]
json.dump(data, open(P, 'w', encoding='utf-8'), ensure_ascii=False, indent=1)
print('已合并，当前品类数:', len(data))
