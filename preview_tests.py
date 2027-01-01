"""Offline regression checks for preview discovery and selection."""
import contextlib
import io
import json
import sys
import tempfile
from email.message import Message
from pathlib import Path
from unittest.mock import patch

sys.path.insert(0,str(Path('src/main/assets').resolve()))
import save

class Data(io.BytesIO):
    def __init__(self,url,body,mime):
        super().__init__(body)
        self.url=url
        self.headers=Message()
        self.headers['Content-Type']=mime
        self.headers['Content-Length']=str(len(body))

def catalog(url):
    result=save.discover(url,'lib')
    for n,row in enumerate(result,1):
        row['number']=n
    return json.loads(json.dumps(result))

def main():
    page='https://www.xiaohongshu.com/discovery/item/previewtest'
    photos=[dict(url=f'https://test/image-{i}',infoList=[dict(url=f'https://test/preview-{i}',imageScene='H5_PRV')]) for i in range(1,4)]
    photos[1]['stream']={'h264':[{'masterUrl':'https://test/live'}]}
    note={'type':'normal','imageList':photos}
    body='window.__INITIAL_STATE__='+json.dumps({'noteData':{'data':{'noteData':note}}})
    calls=[]
    def fetch(url,ref=''):
        calls.append(url)
        if url==page: return Data(page,body.encode(),'text/html')
        if url.endswith('live'): return Data(url,b'0000ftypisom'+bytes(48),'video/mp4')
        return Data(url,b'\xff\xd8\xff'+url.encode(),'image/jpeg')
    with tempfile.TemporaryDirectory() as td,contextlib.chdir(td),patch.object(save,'get',fetch):
        rows=catalog(page)
        assert calls==[page] and not list(Path('.').iterdir())
        assert [r['kind'] for r in rows]==['image','image','motion','image']
        assert rows[1]['previews'][0]==rows[2]['previews'][0]=='https://test/preview-2'
        calls.clear()
        save.selected([rows[1]],'lib')
        assert calls==['https://test/image-2'] and list(Path('.').iterdir())==[Path('002.jpg')]
        calls.clear()
        save.selected([rows[2]],'lib')
        assert calls==['https://test/live'] and Path('003.mp4').exists()
        save.selected([rows[0],rows[3]],'lib')
        assert {p.name for p in Path('.').iterdir()}=={'001.jpg','002.jpg','003.mp4','004.jpg'}
        calls.clear()
        mixed={'mediaDetails':[{'type':'photo','media_url_https':'https://test/photo'},{'type':'video','media_url_https':'https://test/poster','video_info':{'variants':[{'url':'https://test/live','content_type':'video/mp4','bitrate':32}]}}]}
        with patch.object(save,'x_post',return_value=mixed):
            result=catalog('https://x.com/test/status/123')
        assert not calls and [r['kind'] for r in result]==['image','video']
        assert result[1]['previews']==['https://test/poster']
        save.selected([result[1]],'lib')
        assert calls==['https://test/live']
    with patch.object(save,'YoutubeDL') as yt:
        dl=yt.return_value.__enter__.return_value
        dl.extract_info.return_value={'entries':[{'id':'a','thumbnail':'https://test/1'},{'id':'b','thumbnail':'https://test/2'}]}
        rows=catalog('https://youtu.be/example')
        assert dl.extract_info.call_args.kwargs['download'] is False
        save.save_one(rows[1],'lib')
        opts=yt.call_args.args[0]
        assert opts['playlist_items']=='2' and opts['outtmpl']=='clip-002.%(ext)s'
        assert opts['match_filter']({'id':'a'}) and not opts['match_filter']({'id':'b'})
    def slides(url,ref=''):
        if 'slidesinfo' in url:
            photos=[{'url_list':['https://test/photo'],'video':False},
                    {'url_list':['https://test/pic'],'video':{'play_addr':{'url_list':['https://test/live']}}},
                    {'url_list':['https://test/plain']},
                    {'url_list':['https://test/last'],'video':{'play_addr_h264':{'url_list':['https://test/live']}}}]
            return Data(url,json.dumps({'aweme_details':[{'aweme_id':'123','images':photos}]}).encode(),'application/json')
        return fetch(url,ref)
    with tempfile.TemporaryDirectory() as td,contextlib.chdir(td),patch.object(save,'get',slides):
        rows=catalog('https://www.iesdouyin.com/share/slides/123/')
        assert not list(Path('.').iterdir())
        assert [r['sourceIndex'] for r in rows if r['kind']=='motion']==[2,4]
        save.selected([rows[-1]],'lib')
        assert list(Path('.').iterdir())==[Path('006.mp4')]
        assert save.motion_urls({'livePhoto':{'media':{'stream':{'h265':[{'master_url':'https://test/live','height':'unknown'}]}}}})==['https://test/live']
    print('Preview isolation, selection, remaining items and mixed media OK')

if __name__=='__main__':
    main()

