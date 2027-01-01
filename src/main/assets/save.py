import sys, os, glob, json, re, shutil, html, urllib.request as http
from urllib.parse import urlsplit
from functools import lru_cache
sys.path[:0] = glob.glob(os.path.join(os.path.dirname(os.path.abspath(__file__)), '*.whl'))
from yt_dlp import YoutubeDL
from yt_dlp.utils import js_to_json

UA = 'Mozilla/5.0 (Linux; Android 13; Pixel 7) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36'
def get(url, ref=''):
    if url.startswith('http://'):
        url='https://'+url[7:]
    if not url.startswith('https://'):
        raise ValueError('请使用网页链接')
    return http.urlopen(http.Request(url,headers={'User-Agent':UA,'Referer':ref,'Accept-Encoding':'identity'}),timeout=20)

def site(url):
    host=urlsplit(url).hostname or ''
    for d in ('douyin.com','iesdouyin.com','xiaohongshu.com','xhslink.com','weibo.com','weibo.cn','t.cn','x.com','twitter.com','t.co','youtube.com','youtu.be'):
        if host==d or host.endswith('.'+d):
            return d
    return ''

_landing={}

def normalize(url):
    url=html.unescape(url.strip())
    if site(url) in ('xhslink.com','t.cn','t.co') or urlsplit(url).hostname in ('v.douyin.com','video.weibo.com.cn','weibo.cn','sinaurl.cn','share.xiaohongshu.com'):
        with get(url) as f:
            url=f.url
            if site(url)=='xiaohongshu.com':
                if urlsplit(url).path.startswith(('/404/','/login')):
                    raise ValueError('小红书链接无效，请重新分享')
                _landing.clear()
                _landing[url]=f.read(8*1024*1024).decode('utf-8','replace')
    if site(url) in ('douyin.com','iesdouyin.com'):
        m=re.search(r'(?:/(?:video|note|slides)/|modal_id=)(\d+)',url)
        if m and '/slides/' in urlsplit(url).path: return 'https://www.douyin.com/slides/'+m[1]
        if m: return 'https://www.douyin.com/video/'+m[1]
    if site(url)=='xiaohongshu.com' and not urlsplit(url).path.startswith('/discovery/item/'):
        url=re.sub(r'^https?://[^/]+/(?:user/profile/[^/]+/|explore/|discovery/item/)','https://www.xiaohongshu.com/explore/',url)
    return url

def state(page, key):
    m=re.search(re.escape(key)+r'\s*=\s*',page)
    if not m: raise ValueError('分享页面没有公开数据')
    raw=page[m.end():].split('</script>',1)[0]
    try: return json.JSONDecoder().raw_decode(raw)[0]
    except ValueError: return json.JSONDecoder().raw_decode(js_to_json(raw))[0]

@lru_cache(maxsize=1)
def slides_detail(ident):
    if not ident.isdigit(): return None
    api=('https://www.iesdouyin.com/web/api/v2/aweme/slidesinfo/'
         '?aweme_ids=%5B'+ident+'%5D&aid=6383&reflow_source=reflow_page&request_source=200')
    try:
        with get(api,'https://www.iesdouyin.com/share/slides/'+ident+'/') as f:
            data=json.load(f)
        for item in data.get('aweme_details') or []:
            if str(item.get('aweme_id'))==ident and item.get('images'):
                return item
    except (OSError,ValueError,AttributeError,TypeError): pass
    return None

@lru_cache(maxsize=1)
def douyin(url):
    ident=urlsplit(url).path.split('/')[-1]
    if '/slides/' in urlsplit(url).path:
        detail=slides_detail(ident)
        if detail: return detail
    for path in ('video','note'):
        try:
            with get('https://www.iesdouyin.com/share/'+path+'/'+ident+'/') as f:
                data=state(f.read().decode(),'_ROUTER_DATA')
            for v in data['loaderData'].values():
                if not isinstance(v,dict): continue
                info=v.get('videoInfoRes') or v.get('noteInfoRes') or {}
                if info.get('item_list'):
                    item=info['item_list'][0]
                    if item.get('images') or item.get('image_post_info'):
                        detail=slides_detail(ident)
                        if detail and len(detail['images'])>=len(item.get('images') or []):
                            return detail
                    return item
        except Exception: continue
    detail=slides_detail(ident)
    if detail: return detail
    raise ValueError('抖音分享页不可用')

from html.parser import HTMLParser
class Metadata(HTMLParser):
    def __init__(self):
        super().__init__()
        self.images=[]
        self.videos=[]
    def handle_starttag(self,tag,attrs):
        if tag!='meta': return
        a=dict(attrs)
        key=a.get('property') or a.get('name')
        u=a.get('content','')
        if key in ('og:video','og:video:url','og:video:secure_url'): self.videos.append(u)
        if key in ('og:image','og:image:url'): self.images.append(u)

@lru_cache(maxsize=1)
def rednote(url):
    key=urlsplit(url).path.rstrip('/').split('/')[-1]
    first=None
    for page in dict.fromkeys([url,url.replace('/explore/','/discovery/item/'),url.replace('/discovery/item/','/explore/')]):
        try:
            body=_landing.pop(page,None)
            if not body:
                with get(page) as f:
                    if urlsplit(f.url).path.startswith(('/404/','/login')): continue
                    body=f.read().decode('utf-8','replace')
            meta=Metadata()
            meta.feed(body)
            try: data=state(body,'__INITIAL_STATE__')
            except ValueError: data={}
            mobile=(data.get('noteData') or {}).get('data') or {}
            notes=(data.get('note') or {}).get('noteDetailMap') or {}
            note=(notes.get(key) or {}).get('note') or mobile.get('noteData') or mobile.get('note') or {}
            if not (note or meta.images or meta.videos): continue
            if not note.get('imageList') and note.get('images_list'): note['imageList']=note['images_list']
            photos=note.get('imageList') or []
            if first and photos:
                original,oldmeta=first
                if not original.get('imageList'): return note,meta
                # Match related media by image identity, never by a compacted video index.
                by_id={v.get(k):v for v in photos if isinstance(v,dict) for k in ('traceId','fileId','file_id') if isinstance(v.get(k),str) and v[k]}
                for im in original['imageList']:
                    other=next((by_id[im[k]] for k in ('traceId','fileId','file_id') if isinstance(im.get(k),str) and im[k] in by_id),None)
                    if other and not motion_urls(im,True) and motion_urls(other,True):
                        im['livePhotoInfo']=other
                return first
            if not first: first=(note,meta)
            if photos and any((im.get('livePhoto') or im.get('live_photo')) and not motion_urls(im,True) for im in photos): continue
            if note: return first
        except (OSError,AttributeError,ValueError): continue
    if first: return first
    raise ValueError('小红书链接无效，请重新分享')

def candidates(values):
    return list(dict.fromkeys(html.unescape(u.strip()) for u in values
                if isinstance(u,str) and u.strip().startswith(('http://','https://','//'))))

def image_urls(im):
    info=[x for x in im.get('infoList') or [] if isinstance(x,dict)]
    urls=[im.get(k) for k in ('gifUrl','animatedUrl','originalUrl','urlDefault','url')]
    urls.extend(x.get('url') for x in info if x.get('imageScene') in ('H5_DTL','WB_DFT'))
    urls.extend(x.get('url') for x in info)
    urls.append(im.get('urlPre'))
    urls=candidates(urls)
    return sorted(urls,key=lambda u:not re.search(r'[.](gif|apng)($|[?!])|format[=/](gif|apng)',u,re.I))

def stream_urls(stream):
    def quality(x):
        try: return int(float(x or 0))
        except (ValueError,TypeError,OverflowError): return 0
    ranked=[]
    def visit(node,depth=0):
        if depth>7: return
        if isinstance(node,list):
            for v in node: visit(v,depth+1)
        elif isinstance(node,dict):
            rank=(quality(node.get('height')),quality(node.get('avgBitrate') or node.get('bit_rate')))
            for k in ('masterUrl','master_url','playUrl','play_url','url','url_list','urlList','backupUrls','backup_urls'):
                values=node.get(k)
                for u in values if isinstance(values,list) else [values]:
                    if isinstance(u,str): ranked.append((rank,u))
            for k,v in node.items():
                if k not in ('cover','images','thumbnail','poster','image') and isinstance(v,(dict,list)):
                    visit(v,depth+1)
        elif isinstance(node,str) and node.lstrip().startswith(('{','[')):
            try: visit(json.loads(node),depth+1)
            except ValueError: pass
    visit(stream)
    return candidates(u for _,u in sorted(ranked,key=lambda x:x[0],reverse=True))

def motion_urls(im,xhs=False):
    if not isinstance(im,dict): return []
    urls=[]
    def collect(obj,depth=0):
        if depth>5: return
        if isinstance(obj,str) and obj.lstrip().startswith('{'):
            try: obj=json.loads(obj)
            except ValueError: return
        if not isinstance(obj,dict): return
        consumer=obj.get('consumer')
        if xhs and isinstance(consumer,dict):
            key=consumer.get('originVideoKey') or consumer.get('origin_video_key')
            if isinstance(key,str) and key: urls.append('https://sns-video-bd.xhscdn.com/'+key.lstrip('/'))
        for k in ('videoUrl','video_url','livePhotoUrl','live_photo_url','playUrl','play_url','masterUrl','master_url'):
            urls.append(obj.get(k))
        for k in ('stream','streams','play_addr','play_addr_h264','playAddr','bit_rate','bitRate','videoPlayAddr'):
            urls.extend(stream_urls(obj.get(k)))
        for k in ('video','livePhoto','live_photo','livePhotoInfo','live_photo_info','videoInfo','video_info','media','mediaV2'):
            value=obj.get(k)
            if isinstance(value,str) and value.startswith(('http://','https://','//')): urls.append(value)
            else: collect(value,depth+1)
    collect(im)
    return candidates(urls)

def motion_groups(url):
    d=site(url)
    if d=='xiaohongshu.com':
        note,_=rednote(url)
        images=note.get('imageList') or []
    elif d=='douyin.com':
        item=douyin(url)
        images=item.get('images') or (item.get('image_post_info') or {}).get('images') or []
    elif d in ('weibo.cn','weibo.com'):
        data=weibo_post(url)
        info=data.get('pic_infos') or {}
        keys=[k for k in data.get('pic_ids') or [] if k in info] or list(info)
        images=[info[k] for k in keys] if info else data.get('pics') or []
    else: return
    for im in images:
        try: links=motion_urls(im,d=='xiaohongshu.com')
        except (ValueError,AttributeError,TypeError,KeyError): links=[]
        yield links

@lru_cache(maxsize=1)
def weibo_post(url):
    key=urlsplit(url).path.rstrip('/').split('/')[-1]
    if not key.isalnum(): return {}
    with get('https://weibo.com/ajax/statuses/show?id='+key,'https://weibo.com/') as f:
        return json.load(f)

@lru_cache(maxsize=1)
def x_post(url):
    from yt_dlp.extractor.twitter import TwitterIE
    match=re.search(r'/status(?:es)?/([0-9]+)',url)
    if not match: return {}
    with YoutubeDL({'quiet':True}) as dl:
        return TwitterIE(dl)._call_syndication_api(match[1])

def pictures(url):
    d=site(url)
    if d=='xiaohongshu.com':
        note,meta=rednote(url)
        images=note.get('imageList')
        if not images: return [[u] for u in dict.fromkeys(meta.images)]
        return [image_urls(im) for im in images]
    if d=='douyin.com':
        item=douyin(url)
        photos=item.get('images') or (item.get('image_post_info') or {}).get('images') or []
        return [im.get('url_list') or (im.get('display_image') or {}).get('url_list') or [] for im in photos]
    if d in ('weibo.cn','weibo.com'):
        data=weibo_post(url)
        info=data.get('pic_infos') or {}
        if not info:
            info={str(i):pic for i,pic in enumerate(data.get('pics') or [])}
        keys=[k for k in data.get('pic_ids') or [] if k in info] or list(info)
        return [[(info[k].get(size) or {}).get('url') for size in ('largest','original','large')]+[info[k].get('url')] for k in keys]
    if d in ('twitter.com','x.com'):
        post=x_post(url)
        return [[im['media_url_https']+':orig',im['media_url_https']] for im in post.get('mediaDetails',[]) if im.get('type')=='photo' and im.get('media_url_https')]
    return []

def transfer(url,ref,num,kind):
    if url.startswith('//'): url='https:'+url
    with get(url,ref) as f:
        store_response(f,num,kind)

def store_response(f,num,kind):
    mime=f.headers.get_content_type()
    head=f.read(32)
    if mime.startswith('image/') or mime in ('application/octet-stream','binary/octet-stream','text/plain'):
        for magic,label in [(b'\xff\xd8\xff','image/jpeg'),(b'\x89PNG','image/png'),(b'GIF8','image/gif')]:
            if head.startswith(magic): mime=label
        if head[8:12]==b'WEBP': mime='image/webp'
        if head[4:8]==b'ftyp':
            mime={b'avif':'image/avif',b'heic':'image/heic'}.get(head[8:12],'video/mp4')
    if kind=='video' and head[4:8]==b'ftyp' and head[8:12] not in (b'avif',b'heic',b'mif1') and mime!='video/quicktime': mime='video/mp4'
    if mime=='image/apng': mime='image/png'
    ext={'image/jpeg':'jpg','image/png':'png','image/gif':'gif','image/webp':'webp','image/avif':'avif','image/heic':'heic','image/bmp':'bmp','video/mp4':'mp4','video/webm':'webm','video/quicktime':'mov'}.get(mime)
    if not ext or not mime.startswith(kind+'/'): raise ValueError('文件类型不匹配')
    name='%03d.%s'%(num,ext)
    with open(name+'.part','wb') as out:
        out.write(head)
        shutil.copyfileobj(f,out,256*1024)
    n=os.path.getsize(name+'.part')
    if not n or n!=int(f.headers.get('Content-Length',n)): raise IOError('文件不完整')
    os.replace(name+'.part',name)
    if ext=='gif' or (ext=='webp' and head[12:16]==b'VP8X' and head[20:21] and head[20]&2):
        print('ANIMATED '+name,flush=True)
    elif ext=='png':
        with open(name,'rb') as saved:
            prefix=saved.read(65536).split(b'IDAT',1)[0]
        if b'acTL' in prefix: print('ANIMATED '+name,flush=True)

def album(url,groups=None):
    if groups is None: groups=pictures(url)
    if not groups: raise ValueError('未找到公开图片')
    errors=0
    ref='https://www.xiaohongshu.com/' if site(url)=='xiaohongshu.com' else url
    try: motions=list(motion_groups(url))
    except (ValueError,AttributeError,TypeError,KeyError): motions=[]
    for i,group in enumerate(groups,1):
        print('保存图片 %d / %d'%(i,len(groups)),flush=True)
        for u in dict.fromkeys(filter(None,group)):
            try:
                transfer(u,ref,i,'image')
                break
            except Exception: continue
        else: errors+=1
        if i<=len(motions) and motions[i-1]:
            print('保存动态片段 %d / %d'%(i,len(groups)),flush=True)
            for u in motions[i-1]:
                try:
                    transfer(u,ref,i,'video')
                    break
                except (OSError,ValueError): continue
            else: errors+=1
    if errors: raise ValueError('%d 项图片未能保存'%errors)

def video_options(lib):
    return {'format':'bv*+ba/b','noplaylist':True,'playlistend':30,'quiet':True,'noprogress':True,
          'socket_timeout':20,'retries':2,'fragment_retries':2,'skip_unavailable_fragments':False,
          'outtmpl':'clip-%(autonumber)03d.%(ext)s','ffmpeg_location':os.path.join(lib,'libffmpeg.so'),
          'js_runtimes':{'quickjs':{'path':os.path.join(lib,'libqjs.so')}},
          'progress_hooks':[progress],'match_filter':lambda info,**kw:'直播暂不支持' if info.get('is_live') else None}
def video(url,lib):
    opts=video_options(lib)
    try:
        with YoutubeDL(opts) as dl: dl.extract_info(url,download=True)
    except Exception:
        if site(url)=='xiaohongshu.com':
            note,meta=rednote(url)
            v=note.get('video') or {}
            streams=(v.get('media') or {}).get('stream') or {}
            choices=[item for group in streams.values() if isinstance(group,list) for item in group]
            choices.sort(key=lambda x:(x.get('height') or 0,x.get('avgBitrate') or 0),reverse=True)
            links=[]
            key=(v.get('consumer') or {}).get('originVideoKey')
            if key: links.append('https://sns-video-bd.xhscdn.com/'+key)
            for item in choices: links.extend([item.get('masterUrl'),*(item.get('backupUrls') or [])])
            for u in filter(None,links+meta.videos):
                try: return transfer(u,'https://www.xiaohongshu.com/',1,'video')
                except Exception: continue
        if site(url)=='douyin.com':
            v=douyin(url)['video']
            rates=sorted(v.get('bit_rate') or [],key=lambda x:x.get('bit_rate',0),reverse=True)
            for addr in [r.get('play_addr') for r in rates]+[v.get('play_addr')]:
                for u in (addr or {}).get('url_list',[]):
                    try: return transfer(u,'https://www.iesdouyin.com/',1,'video')
                    except Exception: continue
        if site(url) in ('x.com','twitter.com'):
            opts['extractor_args']={'twitter':{'api':['syndication']}}
            with YoutubeDL(opts) as dl: return dl.extract_info(url,download=True)
        raise

last=-1
def progress(info):
    global last
    total=info.get('total_bytes') or info.get('total_bytes_estimate')
    if total:
        pct=min(100,int(100*info.get('downloaded_bytes',0)/total))
        if pct!=last: print('下载中  %d%%'%pct,flush=True)
        last=pct

def auto(raw,lib):
    url=normalize(raw)
    d=site(url)
    path=urlsplit(url).path.lower()
    if (not d and not path.endswith(('.m3u8','.mpd'))) or re.search(r'[.](?:png|jpe?g|webp|avif|gif|bmp|heic)$',path):
        with get(url) as f:
            mime=f.headers.get_content_type()
            if mime.startswith('image/') or mime in ('application/octet-stream','binary/octet-stream','text/plain'):
                try:
                    store_response(f,1,'image')
                    return
                except ValueError: pass
            elif mime in ('video/mp4','video/webm','video/quicktime'):
                store_response(f,1,'video')
                return
    if d in ('douyin.com','xiaohongshu.com'):
        try:
            if d=='douyin.com':
                groups=pictures(url)
            else:
                note,meta=rednote(url)
                groups=pictures(url) if (note.get('type') in ('normal','image') or ((note.get('imageList') or meta.images) and not note.get('video') and not meta.videos and note.get('type')!='video')) else []
        except (OSError,ValueError,KeyError,AttributeError,TypeError):
            groups=[]
        if groups: return album(url,groups)
    social=d in ('x.com','twitter.com','weibo.com','weibo.cn')
    if social and '/photo/' in path:
        try: groups=pictures(url)
        except Exception: groups=[]
        if groups: return album(url,groups)
    try:
        video(url,lib)
        if not social or any(re.fullmatch(r'clip-[0-9]+[.][a-z0-9]+',f) and not f.endswith(('.part','.ytdl')) for f in glob.glob('clip-*.*')): return
    except Exception as exc:
        if not social: raise
        failure=exc
    else: failure=ValueError('没有媒体')
    try: groups=pictures(url)
    except Exception: groups=[]
    if groups: return album(url,groups)
    raise failure

def explain(exc):
    reason=str(exc).lower()
    if 'no space left' in reason: return '存储空间不足'
    if '小红书链接无效' in reason: return '小红书未返回笔记，请重新分享或打开原页确认'
    if '抖音分享页不可用' in reason: return '无法读取抖音分享页，请重新复制作品链接'
    if '图片未能保存' in reason: return '图片下载失败，请重新复制链接或检查网络'
    if any(x in reason for x in ('timed out','ssl','network is unreachable','name resolution','connection reset','remote end closed')): return '无法连接平台，请检查网络'
    if 'http error 404' in reason: return '链接已失效或作品不存在'
    if 'http error 403' in reason: return '平台拒绝访问，请重新复制分享链接'
    if 'sign in' in reason or 'login required' in reason or 'http error 401' in reason: return '平台要求登录后查看此内容'
    return '未识别到图片或视频，请复制完整的作品分享链接'

# The Android UI retains only this compact list in memory. No download during discovery.
def entry(kind, previews, links=(), ref='', **extra):
    def secure(u):
        if u.startswith('//'): return 'https:'+u
        return 'https://'+u[7:] if u.startswith('http://') else u
    return dict(kind=kind, previews=[secure(u) for u in candidates(previews)][:4],
                urls=[secure(u) for u in candidates(links)], ref=ref, **extra)

def gallery(url,groups,ref,images=()):
    try: motions=list(motion_groups(url))
    except (ValueError,TypeError,AttributeError): motions=[]
    rows=[]
    for i,group in enumerate(groups):
        links=candidates(group)
        im=images[i] if i<len(images) else {}
        thumbs=[im.get('urlPre'),im.get('thumbnail')]
        thumbs.extend(v.get('url') for v in im.get('infoList') or [] if isinstance(v,dict) and v.get('imageScene') in ('H5_PRV','WB_PRV'))
        thumbs.extend((im.get('download_url_list') or [])[:1])
        thumbs.extend(links)
        motion=motions[i] if i<len(motions) else []
        missing=bool((im.get('livePhoto') or im.get('live_photo') or im.get('live_photo_type')) and not motion)
        if links: rows.append(entry('image',thumbs,links,ref,sourceIndex=i+1,missingMotion=missing))
        if motion: rows.append(entry('motion',thumbs,motion,ref,sourceIndex=i+1))
    return rows

def inspect_video(url,lib):
    opts=video_options(lib)
    opts.update(skip_download=True,quiet=True)
    if site(url) in ('x.com','twitter.com'):
        url=re.sub(r'/(photo|video)/[0-9]+(?=[?#]|$)','',url)
    try:
        with YoutubeDL(opts) as dl: info=dl.extract_info(url,download=False)
    except Exception:
        if site(url) not in ('x.com','twitter.com'): raise
        opts['extractor_args']={'twitter':{'api':['syndication']}}
        with YoutubeDL(opts) as dl: info=dl.extract_info(url,download=False)
    rows=[]
    for i,v in enumerate(info.get('entries',[info]),1):
        if not v or v.get('is_live') or v.get('vcodec')=='none': continue
        thumbs=[v.get('thumbnail')]+[t.get('url') for t in reversed(v.get('thumbnails') or []) if not t.get('url','').endswith('.mhtml')]
        rows.append(entry('video',thumbs,ref='https://'+urlsplit(url).netloc+'/',page=url,
                          index=int(v.get('playlist_index') or i),identity=str(v.get('id') or ''),
                          syndication='extractor_args' in opts))
    return rows

def discover(raw,lib):
    url=normalize(raw)
    d=site(url)
    path=urlsplit(url).path.lower()
    rows=[]
    if not d or re.search(r'[.](gif|apng|png|webp|jpg|jpeg|avif|bmp|heic)$',path):
        if not path.endswith(('.mpd','.m3u8')):
            with get(url) as f:
                mime=f.headers.get_content_type()
                if mime.startswith('image/') or (mime in ('application/octet-stream','text/plain') and not path.endswith(('.mp4','.mov','.webm'))):
                    return [entry('image',[url],[url])]
                if mime in ('video/mp4','video/webm','video/quicktime'):
                    return [entry('video',[],[url])]
    if d=='xiaohongshu.com':
        note,meta=rednote(url)
        ref='https://www.xiaohongshu.com/'
        images=note.get('imageList') or []
        if note.get('type') in ('normal','image') or (note.get('type')!='video' and (len(images)>1 or any(motion_urls(im,True) for im in images) or (not note.get('video') and not meta.videos))):
            rows=gallery(url,pictures(url),ref,images)
            if rows: return rows
        thumbs=image_urls(note.get('cover') or {})+meta.images
        if images: thumbs+=image_urls(images[0])
        v=note.get('video') or {}
        links=stream_urls((v.get('media') or {}).get('stream') or {})
        key=(v.get('consumer') or {}).get('originVideoKey')
        if key: links.insert(0,'https://sns-video-bd.xhscdn.com/'+key)
        if links or meta.videos:
            return [entry('video',thumbs,links+meta.videos,ref,fallback=url)]
    if d=='douyin.com':
        try: item=douyin(url)
        except ValueError: item={}
        if item:
            rows=gallery(url,pictures(url),'https://www.iesdouyin.com/',item.get('images') or [])
            if rows: return rows
            v=item.get('video') or {}
            thumbs=[u for key in ('cover','origin_cover','dynamic_cover') for u in (v.get(key) or {}).get('url_list') or []]
            if thumbs: return [entry('video',thumbs,fallback=url)]
    if d in ('x.com','twitter.com'):
        try:
            post=x_post(url)
            for media in post.get('mediaDetails') or []:
                thumb=media.get('media_url_https')
                if media.get('type')=='photo' and thumb:
                    rows.append(entry('image',[thumb+':small',thumb],[thumb+':orig',thumb],'https://x.com/'))
                elif media.get('type') in ('video','animated_gif'):
                    variants=sorted((media.get('video_info') or {}).get('variants') or [],key=lambda x:x.get('bitrate') or 0,reverse=True)
                    links=[v['url'] for v in variants if v.get('content_type')=='video/mp4' and v.get('url')]
                    if links: rows.append(entry('video',[thumb],links,'https://x.com/'))
            if rows and len(rows)==len(post.get('mediaDetails') or []): return rows
        except Exception: pass
        rows=[r for r in rows if r['kind']=='image']
    if d in ('weibo.com','weibo.cn'):
        try:
            data=weibo_post(url)
            rows=gallery(url,pictures(url),'https://weibo.com/')
            if rows and not data.get('page_info') and not data.get('mix_media_info'): return rows
        except Exception: pass
    try: rows.extend(inspect_video(url,lib))
    except Exception:
        if not rows: raise
    if not rows: raise ValueError('没有媒体')
    return rows

def save_one(row,lib):
    num=row['number']
    kind='image' if row['kind']=='image' else 'video'
    error=ValueError('没有可用地址')
    for u in row['urls']:
        try: return transfer(u,row['ref'],num,kind)
        except Exception as exc: error=exc
    if row.get('fallback'):
        # Single-video notes only. Never fall back to downloading a whole playlist.
        return video(row['fallback'],lib)
    if not row.get('page'): raise error
    opts=video_options(lib)
    opts['playlist_items']=str(row['index'])
    opts['outtmpl']='clip-%03d.%%(ext)s'%num
    if row.get('syndication'): opts['extractor_args']={'twitter':{'api':['syndication']}}
    def same(info,**kwargs):
        if info.get('is_live') or (row.get('identity') and info.get('id') and str(info['id'])!=row['identity']):
            return '媒体已变化，请重新解析'
    opts['match_filter']=same
    with YoutubeDL(opts) as dl: dl.extract_info(row['page'],download=True)

def selected(rows,lib):
    failures=[]
    for pos,row in enumerate(rows,1):
        number=int(row['number'])
        print('ITEM %d %d %d'%(number,pos,len(rows)),flush=True)
        try:
            save_one(row,lib)
            if not any(re.fullmatch(r'(?:clip-)?%03d[.](jpg|png|webp|gif|bmp|avif|heic|mp4|mkv|webm|mov|flv|m4v|ts|3gp)'%number,f) and os.path.getsize(f)>0 for f in os.listdir()):
                raise ValueError('没有媒体')
        except Exception as exc: failures.append(exc)
    if failures: raise failures[0]

if __name__=='__main__':
    try:
        if sys.argv[1]=='inspect':
            rows=discover(sys.argv[3],sys.argv[2])
            for i,row in enumerate(rows,1): row['number']=i
            print('CATALOG '+json.dumps(rows,ensure_ascii=True,separators=(',',':')),flush=True)
        elif sys.argv[1]=='save':
            selected(json.load(sys.stdin),sys.argv[2])
        else: raise ValueError('未知操作')
    except Exception as exc:
        print('RESULT_ERROR '+explain(exc),flush=True)
        sys.exit(1)
