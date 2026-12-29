import sys, concurrent.futures
sys.path.insert(0,'src/main/assets')
import save
def check(u):
    try:
        with save.YoutubeDL({'quiet':True,'socket_timeout':9,'retries':0,'extractor_retries':0,'noplaylist':True}) as d:
            data=d.extract_info(u,download=False)
            print(u,len(data.get('formats',[])),flush=True)
    except Exception as e: print(u,str(e)[:170],flush=True)
with concurrent.futures.ThreadPoolExecutor(5) as pool:
    list(pool.map(check,['https://www.youtube.com/watch?v=jNQXAC9IVRw','https://x.com/SpaceX/status/2077785645645209727','https://weibo.com/7827771738/N4xlMvjhI','https://www.douyin.com/video/6961737553342991651','https://www.xiaohongshu.com/discovery/item/674051740000000007027a15']))
