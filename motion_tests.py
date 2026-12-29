import io,sys,tempfile,contextlib,json
from pathlib import Path
from email.message import Message
from unittest.mock import patch
from PIL import Image
sys.path.insert(0,str(Path('src/main/assets').resolve()))
import save

class Response(io.BytesIO):
    def __init__(self,url,data,mime):
        super().__init__(data)
        self.url=url
        self.headers=Message()
        self.headers['Content-Type']=mime
        self.headers['Content-Length']=str(len(data))

def check():
    frames=[Image.new('RGB',(24,24),c) for c in ('red','blue','green')]
    for fmt in ('GIF','WEBP','PNG'):
        data=io.BytesIO()
        frames[0].save(data,format=fmt,save_all=True,append_images=frames[1:],loop=0,duration=120)
        with tempfile.TemporaryDirectory() as td,contextlib.chdir(td):
            with patch.object(save,'get',return_value=Response('https://test/anim',data.getvalue(),'image/jpeg')):
                output=io.StringIO()
                with contextlib.redirect_stdout(output):save.auto('https://test/anim','lib')
            target=Path('001.'+fmt.lower())
            assert target.read_bytes()==data.getvalue()
            assert 'ANIMATED '+target.name in output.getvalue()
            with Image.open(target) as im:
                assert im.n_frames==3
                for i in range(3):
                    im.seek(i)
                    im.load()
            print(fmt,'3 frames intact')
    page='https://www.xiaohongshu.com/discovery/item/test?xsec_token=example'
    note={'type':'normal','imageList':[{'url':'https://test/a','livePhoto':False},{'infoList':[{'imageScene':'H5_DTL','url':'https://test/b'}],'livePhoto':True,'stream':{'h264':[{'masterUrl':'//test/clip'}]}}]}
    body='<script>window.__INITIAL_STATE__='+json.dumps({'noteData':{'data':{'noteData':note}}})+'</script>'
    def fetch(url,ref=''):
        if url.startswith('https://xhslink.com/'): return Response(page,body.encode(),'text/html')
        if url=='https://test/clip': return Response(url,b'0000ftypisom'+bytes(60),'video/mp4')
        assert url in ('https://test/a','https://test/b'),url
        return Response(url,data.getvalue(),'image/png')
    with tempfile.TemporaryDirectory() as td,contextlib.chdir(td),patch.object(save,'get',fetch):
        save.auto('https://xhslink.com/o/test','lib')
        assert sorted(p.name for p in Path('.').iterdir())==['001.png','002.mp4','002.png']
    print('mobile note and motion pairing OK')
check()
