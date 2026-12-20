# -*- coding: utf-8 -*-
import urllib.request, urllib.parse, re, ssl, io, sys, os

sys.stdout = io.TextIOWrapper(sys.stdout.buffer, encoding='utf-8')
ctx = ssl.create_default_context(); ctx.check_hostname=False; ctx.verify_mode=ssl.CERT_NONE

BAD = ['hanyuguoxue', 'font.', 'csdnimg', 'zhimg', 'bing.com/th', 'mm.bing',
       'qixincolor', 'aihanfu', 'minewtech', 'zol-img', 'zhihu.com/question']

def bing_imgs(query, count=20):
    q = urllib.parse.quote(query)
    url = f'https://cn.bing.com/images/search?q={q}&form=HDRSC2&count={count}'
    req = urllib.request.Request(url, headers={
        'User-Agent': 'Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0 Safari/537.36',
        'Accept-Language': 'zh-CN,zh;q=0.9'})
    html = urllib.request.urlopen(req, timeout=20, context=ctx).read().decode('utf-8', 'ignore')
    murls = re.findall(r'murl&quot;:&quot;(.*?)&quot;', html) or re.findall(r'"murl":"(.*?)"', html)
    out = []
    for u in murls:
        u = u.replace('\\/', '/')
        if u.startswith('http') and not any(b in u for b in BAD) and u not in out:
            out.append(u)
    return out

def sniff(raw):
    if raw[:3] == b'\xff\xd8\xff': return 'jpg'
    if raw[:4] == b'\x89PNG': return 'png'
    if raw[:4] == b'RIFF': return 'webp'
    return None

for kw in ['蓝牙耳机 入耳式 产品', '红富士苹果 新鲜 水果']:
    print('===', kw)
    try:
        res = bing_imgs(kw)
        ok = 0
        for u in res[:10]:
            try:
                req = urllib.request.Request(u, headers={'User-Agent': 'Mozilla/5.0'})
                raw = urllib.request.urlopen(req, timeout=15, context=ctx).read()
                ext = sniff(raw)
                tag = f'{ext} {len(raw)//1024}KB' if ext else '无效'
                if ext and len(raw) >= 12000:
                    ok += 1
                print(f'  [{tag}] {u[:90]}')
            except Exception as e:
                print('  [下载失败]', str(e)[:40], u[:70])
        print('  有效候选:', ok)
    except Exception as e:
        print('失败:', e)
