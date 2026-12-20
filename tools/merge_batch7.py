# -*- coding: utf-8 -*-
import json, os, io, sys
sys.stdout = io.TextIOWrapper(sys.stdout.buffer, encoding='utf-8')
P = r'D:\IDEA\shop\tools\urls_by_subcat.json'
base = 'https://aka.doubaocdn.com/l/'
batch = {
 '洁面乳': ['wOLKdYKPnN','TNazWcQwj5','BPE5VzWdwo','8C5t9ScA40'],
 '洗发水': ['cupjwrin6b','NA5ZMFwcfq','P20cLdwgpS','6SinJZ6yAb'],
 '洗手液': ['AVMlAJpLHh','V62yfc2Os1','xsTOn6i96B','RGbPqL5Yu4'],
 '洗洁精': ['BU4KjjINaV','8eqZXkUy8i','flrMOcqe9r','SGoD3rCV64'],
 '洗衣液': ['2gM3nQDZld','GLUVlrWIK2','zRSWzzynEc','WyKPYEo1D7'],
 '牙膏牙刷': ['r9yE5enbRG','fF7d2XYEPz','UTkQYq7fEB','RqKqp2UPwU'],
 '润唇膏': ['OJTnS3yLxN','2euSLJsOlO','CZy5oQaWBa','EAHbARsDhW'],
 '清洁喷雾': ['tAYYSsvkPT','VHOwVy6P5X','VWUJr6QUMD','7EaIlYOwlV'],
 '眼影盘': ['RcaGVjmuyS','IwU7LH2yuj','xrT9sH9Tst','sQPzzHjeXr'],
 '粉底液': ['TX3CVV89P5','zxPkBlgtJB','nnbS2lCQXA','TcGR2bva0h'],
}
data = json.load(open(P, encoding='utf-8'))
for k, ids in batch.items():
    data[k] = [base + i for i in ids]
json.dump(data, open(P, 'w', encoding='utf-8'), ensure_ascii=False, indent=1)
print('当前品类数:', len(data))
