import subprocess as sp, pathlib, time, re, xml.etree.ElementTree as ET
d=pathlib.Path("results")
d.mkdir(exist_ok=True)
def adb(*args):
 return sp.check_output(['adb',*map(str,args)],timeout=40).decode(errors='replace')
def sh(*args):return adb('shell',*args)
pkg='com.goldai.mobile'
def launch():
 print(sh('am','start','-W','-n',pkg+'/.MainActivity'),flush=True)
 time.sleep(3)
def capture(tag):
 time.sleep(1.1)
 (d/(tag+'.png')).write_bytes(sp.check_output(['adb','exec-out','screencap','-p']))
 for i in range(3):
  try:
   sh('uiautomator','dump','/sdcard/view.xml')
   data=sh('cat','/sdcard/view.xml')
   root=ET.fromstring(data)
   break
  except Exception:
   time.sleep(1)
 else: raise RuntimeError('UI tree unavailable')
 (d/(tag+'.xml')).write_text(data)
 fields=[(n.get('text') or n.get('content-desc'),list(map(int,re.findall(r'\d+',n.get('bounds'))))) for n in root.iter('node')]
 print(tag,[x for x,b in fields if x][:34],flush=True)
 return fields
def tap(name,last=False):
 rows=[b for x,b in fields if x==name]
 x,y,r,s=rows[-1 if last else 0]
 sh('input','tap',(x+r)//2,(y+s)//2)
def swipe():
 sh('input','swipe',550,1550,550,600,470)
try:
 sh('wm','size','1080x2340')
 sh('wm','density','440')
 sh('input','keyevent','82')
 print(adb('install','-r',next(pathlib.Path('install').rglob('*.apk'))))
 adb('logcat','-c')
 launch()
 fields=capture('startup')
 for i,name in enumerate(['Signals','Live Chart','Tools','Stats','News','Outlook']):
  tap(name,i%2==0)
  fields=capture(name)
  if name=='Live Chart' and any(x=='M15' for x,b in fields):
   tap('M15')
   fields=capture('M15')
 swipe()
 fields=capture('scrolled')
 tap('Stats')
 fields=capture('afterScroll')
 sh('input','keyevent','3')
 time.sleep(4)
 launch()
 fields=capture('resume')
 sh('am','force-stop',pkg)
 launch()
 fields=capture('restart')
 assert sh('pidof',pkg).strip()
finally:
 (d/'frames.txt').write_text(sh('dumpsys','gfxinfo',pkg))
 (d/'crash.txt').write_text(adb('logcat','-b','crash','-d'))
