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
 print(adb('install','-r',next(pathlib.Path('baseline').rglob('*.apk'))))
 print(adb('install','-r',next(pathlib.Path('install').rglob('*.apk'))))
 adb('logcat','-c')
 launch()
 fields=capture('startup')
 assert any('BUILD 53' in x for x,b in fields)
 sh('dumpsys','gfxinfo',pkg,'reset')
 for i,name in enumerate(['Signals','Live Chart','Tools','Stats','News','Outlook']):
  tap(name,i%2==0)
  fields=capture(name)
  expected={'Signals':'CURRENT SIGNAL','Live Chart':'PRICE CHART','Tools':'Gold AI Toolkit','Stats':'Analysis Journal','News':'Market News','Outlook':'XAUUSD (GOLD)'}
  assert any(expected[name] in x for x,b in fields),name
  if name=='Outlook':
   assert any('MARKET INTELLIGENCE' in x for x,b in fields)
   for scroll_step in range(4):
    if any('PRIMARY REASON' in x for x,b in fields): break
    swipe()
    fields=capture('outlook-intelligence-'+str(scroll_step))
   assert any('PRIMARY REASON' in x for x,b in fields)
   for metric in ('SESSION','SPOT','M5 OHLC','MTF','REGIME','DECISION'):
    assert any(x==metric for x,b in fields),metric
  if name=='Signals':
   assert any('7 evidence groups' in x for x,b in fields)
   assert any(re.fullmatch(r'(100|[0-9]{1,2})/100',x) for x,b in fields)
   assert any(x in ('BUY','SELL','WAIT') for x,b in fields)
  if name=='Live Chart':
   for attempt in range(3):
    if any(x=='Full' for x,b in fields): break
    fields=capture('chartLoad'+str(attempt))
   if any(x=='Full' for x,b in fields):
    tap('Full')
    fields=capture('full')
    assert any(x=='Exit' for x,b in fields)
    tap('Line')
    fields=capture('line')
    assert any(x.startswith('Line') and ' bars ' in x for x,b in fields)
    initial=int(next(re.search(r'(\d+) bars',x).group(1) for x,b in fields if ' bars ' in x and x.startswith('Line')))
    tap('+')
    fields=capture('zoom')
    expected_zoom=min(initial,max(12,int(initial/1.5+0.5)))
    assert any((' '+str(expected_zoom)+' bars ') in x for x,b in fields)
    tap('Price plot')
    fields=capture('cursor')
    assert any('Open UTC' in x and ' H ' in x and ' C ' in x for x,b in fields)
    x,y,r,t=next(b for label,b in fields if label=='Price plot')
    sh('input','swipe',x+(r-x)//4,(y+t)//2,x+3*(r-x)//4,(y+t)//2,470)
    fields=capture('pan')
    if initial>expected_zoom:
     assert any('History' in x for x,b in fields)
    tap('Reset')
    fields=capture('reset')
    assert any('Latest' in x for x,b in fields)
    assert not any('Open UTC' in x for x,b in fields)
    tap('Candles')
    fields=capture('candles')
    assert any(x.startswith('Candles') and ' bars ' in x for x,b in fields)
    tap('Exit')
    fields=capture('inline')
    assert any(x=='Full' for x,b in fields)
   else:
    (d/'chart-unverified.txt').write_text('No OHLC feed during interaction window.')
  if name=='Live Chart' and any(x=='M15' for x,b in fields):
   tap('M15')
   fields=capture('M15')
   assert any('M15' in x and 'PRICE CHART' in x for x,b in fields)
  if name=='Live Chart':
   for step in range(5):
    if any('M5 close UTC' in x for x,b in fields): break
    sh('input','swipe',540,1570,540,880,550)
    fields=capture('comparison'+str(step))
   assert any('M5 close UTC' in x for x,b in fields)
   assert any('Spot UTC' in x for x,b in fields)
 swipe()
 fields=capture('scrolled')
 tap('Stats')
 fields=capture('afterScroll')
 assert any('Analysis Journal' in x for x,b in fields)
 (d/'navigation.txt').write_text(sh('dumpsys','gfxinfo',pkg))
 sh('input','keyevent','3')
 time.sleep(4)
 launch()
 fields=capture('resume')
 for i in range(3):
  sh('input','keyevent','3')
  time.sleep(1)
  launch()
  assert sh('pidof',pkg).strip()
 sh('am','force-stop',pkg)
 launch()
 fields=capture('restart')
 assert any('XAUUSD (GOLD)' in x for x,b in fields)
 sh('wm','density','540')
 sh('settings','put','system','font_scale','1.3')
 time.sleep(2)
 fields=capture('compact')
 for name in ['Signals','Live Chart','Tools','Stats','News','Outlook']:
  assert sum(x==name for x,b in fields)==1, name
  tap(name)
  fields=capture('compact-'+name)
  assert any(expected[name] in x for x,b in fields),name
 assert 'FATAL EXCEPTION' not in adb('logcat','-b','crash','-d')
 assert sh('pidof',pkg).strip()
finally:
 (d/'frames.txt').write_text(sh('dumpsys','gfxinfo',pkg))
 (d/'crash.txt').write_text(adb('logcat','-b','crash','-d'))
