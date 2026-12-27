"""Собирает web/index.html в один файл assets/index.html."""
import base64, os
h = open('web/index.html', encoding='utf-8').read()
h = h.replace('__BG__', base64.b64encode(open('web/bg.jpg', 'rb').read()).decode())
h = h.replace('__SERVERS__', open('servers.json', encoding='utf-8').read().strip())
h = h.replace('__NEWS__', open('news.json', encoding='utf-8').read().strip())
os.makedirs('out/assets', exist_ok=True)
open('out/assets/index.html', 'w', encoding='utf-8').write(
    '<!doctype html><meta charset="utf-8"><style>body{margin:0}[hidden]{display:none!important}</style>' + h)
