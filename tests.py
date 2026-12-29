import os,sys,tempfile,json,io,base64
from pathlib import Path
from unittest.mock import patch
from email.message import Message
sys.path.insert(0,str(Path('src/main/assets').resolve()))
import save
from yt_dlp.extractor import gen_extractor_classes
from yt_dlp_ejs.yt.solver import core
assert len(core())>5000
for link in ('https://www.douyin.com/video/6961737553342991651','https://www.xiaohongshu.com/explore/6411cf99000000001300b6d9','https://www.youtube.com/watch?v=jNQXAC9IVRw','https://weibo.com/7827771738/N4xlMvjhI','https://x.com/SpaceX/status/2077785645645209727'):
    print(next(c.ie_key() for c in gen_extractor_classes() if c.suitable(link) and c.ie_key()!='Generic'))
img=base64.b64decode('iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mP8/x8AAwMCAO+jRZkAAAAASUVORK5CYII=')
class Response(io.BytesIO):
    def __init__(self,url,data):
        super().__init__(data)
        self.url=url
        self.headers=Message()
        self.headers['Content-Type']='image/png'
        self.headers['Content-Length']=str(len(data))
def fake(url,ref=''):
    if 'xiaohongshu' in url:
        return Response(url,b'<script>window.__INITIAL_STATE__={"note":{"noteDetailMap":{"abc":{"note":{"imageList":[{"urlDefault":"https://test/1"},{"urlDefault":"https://test/2"}]}}}}}</script>')
    return Response(url,img)
cwd=os.getcwd()
with tempfile.TemporaryDirectory() as td,patch.object(save,'get',fake):
    os.chdir(td)
    try:
        save.album('https://www.xiaohongshu.com/explore/abc')
        assert Path('001.png').read_bytes()==Path('002.png').read_bytes()==img
        assert save.normalize('https://www.iesdouyin.com/share/video/123/')=='https://www.douyin.com/video/123'
    finally: os.chdir(cwd)
print('OK')

def auto_tests():
    import contextlib
    def run(link,expected):
        with tempfile.TemporaryDirectory() as temp:
            with contextlib.chdir(temp):
                save.auto(link,'lib')
                files=sorted(Path('.').glob('*.png'))
                assert len(files)==expected and all(f.read_bytes()==img for f in files),link
    with patch.object(save,'get',fake),patch.object(save,'video') as video:
        run('https://www.xiaohongshu.com/explore/abc',2)
        run('https://example.com/noextension',1)
        with patch.object(save,'douyin',return_value={'images':[{'url_list':['https://test/one']},{'url_list':['https://test/two']}]}):
            run('https://www.douyin.com/note/456',2)
        video.assert_not_called()
        with patch.object(save,'rednote',return_value=({'type':'video','imageList':[{}]},save.Metadata())):
            run('https://www.xiaohongshu.com/explore/def',0)
        run('https://youtu.be/jNQXAC9IVRw',0)
        assert video.call_count==2
        video.side_effect=ValueError('Fresh cookies are needed')
        with patch.object(save,'pictures',return_value=[['https://test/one']]):
            run('https://weibo.com/100/abc',1)
            run('https://x.com/abc/status/123',1)
        assert '登录' not in save.explain(video.side_effect)
        assert '登录' in save.explain(Exception('Sign in to view'))
        assert '网络' in save.explain(Exception('SSL failure'))
    with patch.object(save,'get',return_value=Response('https://www.iesdouyin.com/share/note/789/?a=b',b'')):
        assert save.normalize('https://v.douyin.com/short/')=='https://www.douyin.com/video/789'
    with patch.object(save,'get',return_value=Response('https://www.xiaohongshu.com/discovery/item/abc?xsec_token=a%2Bb',b'')):
        assert save.normalize('https://xhslink.com/a/b').endswith('abc?xsec_token=a%2Bb')
    print('AUTO OK')
auto_tests()
