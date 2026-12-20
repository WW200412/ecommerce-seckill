# -*- coding: utf-8 -*-
import json, os, io, sys
sys.stdout = io.TextIOWrapper(sys.stdout.buffer, encoding='utf-8')
P = r'D:\IDEA\shop\tools\urls_by_subcat.json'
base = 'https://aka.doubaocdn.com/l/'
batch = {
 '收纳箱架': ['KO1FjbnyKo','Is1gMNWODK','h24j2ZQJ7u','rTTV2mkfV9'],
 '收音麦克风': ['plrqQhOOa9','K6x9U3mKKr','n7wlufTxn5','ax9J7Fm54s'],
 '数据线': ['7NOXxVJWqp','x7pr7kUxwj','W5tI9IySVN','Df42oTdhfV'],
 '斜挎包': ['jf6cJx9s4V','StFYdKq6Z5','SRGbVnqzCv','ZXjBN2AHmZ'],
 '方便面': ['4u3fW2HSwh','FF7YEwP1sR','3xJSIZ0NGC','H3EVol6zIu'],
 '无线充电器': ['dqvURBEbUU','rV082UVhPL','59GJDFevgg','lY6Xz8AnRB'],
 '智能手表手环': ['XK79ugyWDV','bQUbBUCL6G','V3orAErCV1','PJ8wq2V8MV'],
 '机械键盘': ['0KPbQKunGw','DjMnpJzbCa','JPrYgdJMqE','ChRQFUqmpw'],
 '板鞋': ['P7LqKRw8Wu','dZvBpAd09o','2bApYVL9Im','UtqZ7SYr5t'],
 '果脯蜜饯': ['nOjYujl2Nm','JPEUtpGeBy','DxrxWTtJvi','KetXzkFDWS'],
}
data = json.load(open(P, encoding='utf-8'))
for k, ids in batch.items():
    data[k] = [base + i for i in ids]
json.dump(data, open(P, 'w', encoding='utf-8'), ensure_ascii=False, indent=1)
print('当前品类数:', len(data))
