import sys
suite = sys.argv[1] if len(sys.argv)>1 else "all"
import subprocess as sp, pathlib, time, re, xml.etree.ElementTree as ET
from datetime import datetime
from chart_status import require_blocked_comparison
d=pathlib.Path("results")
d.mkdir(exist_ok=True)
def adb(*args):
 return sp.check_output(['adb',*map(str,args)],timeout=40).decode(errors='replace')
def sh(*args):return adb('shell',*args)
pkg='com.goldai.mobile'
def ensure_device():
 for attempt in range(8):
  try:
   state=sp.run(['adb','get-state'],capture_output=True,text=True,timeout=10)
   if state.returncode==0 and state.stdout.strip()=='device':
    return
  except Exception:
   pass
  for mode in ('offline','device'):
   try:
    sp.run(['adb','reconnect',mode],capture_output=True,text=True,timeout=10)
   except Exception:
    pass
  time.sleep(2)
 raise RuntimeError('Android emulator did not return after the offline-network probe')
def launch():
 ensure_device()
 print(sh('am','start','-W','-n',pkg+'/.MainActivity'),flush=True)
 time.sleep(3)
def capture(tag):
 ensure_device()
 time.sleep(1.1)
 if suite != 'monitor':
  screenshot_saved=False
  for attempt in range(2):
   try:
    ensure_device()
    result=sp.run(['adb','exec-out','screencap','-p'],capture_output=True,timeout=15)
    if result.returncode!=0: raise RuntimeError(result.stderr.decode(errors='replace') or 'ADB screencap returned a non-zero exit code')
    if not result.stdout.startswith(b'\x89PNG\r\n\x1a\n'): raise RuntimeError('ADB screencap did not return a valid PNG')
    (d/(tag+'.png')).write_bytes(result.stdout)
    screenshot_saved=True
    break
   except Exception as error:
    print('Screenshot capture retry',attempt+1,repr(error),flush=True)
    if attempt==0:
     try: ensure_device()
     except Exception as recovery_error: print('Screenshot device recovery',repr(recovery_error),flush=True)
     time.sleep(2)
  if not screenshot_saved:
   print('Screenshot skipped after ADB instability; UI-tree assertions will continue.',flush=True)
 for i in range(4):
  try:
   ensure_device()
   sh('uiautomator','dump','/sdcard/view.xml')
   data=sh('cat','/sdcard/view.xml')
   root=ET.fromstring(data)
   break
  except Exception as error:
   print('UI-tree capture retry',i+1,repr(error),flush=True)
   time.sleep(2)
 else: raise RuntimeError('UI tree unavailable after ADB recovery attempts')
 (d/(tag+'.xml')).write_text(data)
 fields=[(n.get('text') or n.get('content-desc'),list(map(int,re.findall(r'\d+',n.get('bounds'))))) for n in root.iter('node')]
 print(tag,[x for x,b in fields if x][:34],flush=True)
 return fields

def tap(name,last=False):
 ensure_device()
 rows=[b for x,b in fields if x==name]
 x,y,r,s=rows[-1 if last else 0]
 sh('input','tap',(x+r)//2,(y+s)//2)
def swipe_down():
 last_error=None
 for attempt in range(3):
  try:
   ensure_device()
   sh('input','swipe',360,700,360,1300,650)
   return
  except Exception as error:
   last_error=error
   print('Swipe-down retry',attempt+1,repr(error),flush=True)
   time.sleep(2)
 raise last_error
def swipe():
 last_error=None
 for attempt in range(3):
  try:
   ensure_device()
   sh('input','swipe',360,1300,360,700,470)
   return
  except Exception as error:
   last_error=error
   print('Swipe retry',attempt+1,repr(error),flush=True)
   time.sleep(2)
 raise last_error
try:
 sh('wm','size','720x1600' if suite=='monitor' else '1080x2340')
 sh('wm','density','290' if suite=='monitor' else '440')
 sh('input','keyevent','82')
 print(adb('install','-r',next(pathlib.Path('baseline').rglob('*.apk'))))
 print(adb('install','-r',next(pathlib.Path('install').rglob('*.apk'))))
 adb('logcat','-c')
 launch()
 fields=capture('startup')
 assert any('BUILD 55' in x for x,b in fields)
 sh('dumpsys','gfxinfo',pkg,'reset')
 expected={'Signals':'CURRENT SIGNAL','Live Chart':'PRICE CHART','Tools':'Gold AI Toolkit','Stats':'Analysis Journal','News':'Market News','Outlook':'XAUUSD (GOLD)'}
 if suite in ('all','chart'):
  for i,name in enumerate(['Signals','Live Chart','Tools','Stats','News','Outlook']):
   tap(name,i%2==0)
   fields=capture(name)
   expected={'Signals':'CURRENT SIGNAL','Live Chart':'PRICE CHART','Tools':'Gold AI Toolkit','Stats':'Analysis Journal','News':'Market News','Outlook':'XAUUSD (GOLD)'}
   assert any(expected[name] in x for x,b in fields),name
   if name=='Signals':
    assert any('7 evidence groups' in x for x,b in fields)
    assert any(re.fullmatch(r'(100|[0-9]{1,2})/100',x) for x,b in fields)
    assert any(x in ('BUY','SELL','WAIT') for x,b in fields)
    for attempt in range(18):
     if any('SIGNAL OUTCOME TRACKER' in x for x,b in fields): break
     sh('input','swipe',550,1450,550,1050,470)
     fields=capture('signalsTracker'+str(attempt))
    assert any('SIGNAL OUTCOME TRACKER' in x for x,b in fields), "Signal Outcome Tracker not visible after 18 scrolls; visible text: " + " | ".join(x for x,b in fields if x)
    for attempt in range(18):
     if any('CURRENT SIGNAL' in x for x,b in fields): break
     sh('input','swipe',550,1050,550,1450,470)
     fields=capture('signalsTop'+str(attempt))
   if name=='Stats':
    assert any('AUTO SIGNAL TRACKING' in x for x,b in fields)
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
    close_text=next(x.split('M5 close UTC',1)[1].strip() for x,b in fields if 'M5 close UTC' in x)
    close_epoch=int(datetime.fromisoformat(close_text.replace('Z','+00:00')).timestamp())
    if close_epoch % 300 != 0:
     status=require_blocked_comparison([x for x,b in fields if x])
     print('Off-grid M5 comparison blocked:',status,flush=True)
 if suite in ('all','navigation'):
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
 if suite in ('all','monitor'):
  # Exercise opt-in and recovery on this disposable emulator only.
  tap('Tools')
  fields=capture('monitorOff')
  assert any(x=='Enable monitoring' for x,b in fields)
  # Scroll through the read-only feed diagnostics so provider-freshness failures
  # are visible in CI logs instead of being mistaken for a generic NO DATA state.
  diagnostics_seen=False
  diagnostic_issues=[]
  diagnostic_summary=[]
  for attempt in range(8):
   diagnostics_seen=diagnostics_seen or any('LIVE FEED DIAGNOSTICS' in x for x,b in fields)
   diagnostic_issues.extend([x for x,b in fields if 'Last provider issue:' in x or 'Last issue (recovered):' in x])
   diagnostic_summary.extend([x for x,b in fields if 'LIVE FEED DIAGNOSTICS' in x or 'RECOVERY HISTORY' in x or 'PROVIDER FAILURES' in x or 'M5' in x])
   summary_text=' '.join(dict.fromkeys(diagnostic_summary))
   if ('LIVE FEED DIAGNOSTICS' in summary_text and 'RECOVERY HISTORY' in summary_text and
       'PROVIDER FAILURES' in summary_text and 'M5' in summary_text):
    break
   swipe()
   fields=capture('feedDiagnostics'+str(attempt))
  diagnostics_seen=diagnostics_seen or any('LIVE FEED DIAGNOSTICS' in x for x,b in fields)
  diagnostic_issues.extend([x for x,b in fields if 'Last provider issue:' in x or 'Last issue (recovered):' in x])
  diagnostic_summary.extend([x for x,b in fields if 'LIVE FEED DIAGNOSTICS' in x or 'RECOVERY HISTORY' in x or 'PROVIDER FAILURES' in x or 'M5' in x])
  print('Feed diagnostic issue details',list(dict.fromkeys(diagnostic_issues)),flush=True)
  print('Feed diagnostic summary',list(dict.fromkeys(diagnostic_summary)),flush=True)
  assert diagnostics_seen, 'Feed diagnostics dashboard was not reachable by scrolling the Tools screen.'
  for attempt in range(10):
   if (any(x=='BACKGROUND MONITOR' for x,b in fields) and
       any(x=='Enable monitoring' for x,b in fields) and
       any(x=='30 min • Saver' for x,b in fields)): break
   swipe_down()
   fields=capture('feedDiagnosticsTop'+str(attempt))
  assert (any(x=='BACKGROUND MONITOR' for x,b in fields) and
          any(x=='Enable monitoring' for x,b in fields) and
          any(x=='30 min • Saver' for x,b in fields)), 'Could not return to the complete background-monitor card header and controls after feed diagnostics.'
  time.sleep(3)
  tap('30 min • Saver')
  fields=capture('saver')
  tap('Enable monitoring')
  fields=capture('monitorOn')
  assert any(x=='Stop monitoring' for x,b in fields)
  assert any('ON • 30 MIN' in x for x,b in fields)
  assert any('History only' in x for x,b in fields)
  sh('am','force-stop',pkg)
  launch()
  fields=capture('monitorRestart')
  tap('Tools')
  fields=capture('monitorRecovered')
  assert any('ON • 30 MIN' in x for x,b in fields)
  tap('15 min')
  fields=capture('monitor15')
  assert any('ON • 15 MIN' in x for x,b in fields)
  sh('pm','grant',pkg,'android.permission.POST_NOTIFICATIONS')
  sh('input','keyevent','3')
  time.sleep(2)
  job='42853'
  def jobstate():
   return sp.run(['adb','shell','cmd','jobscheduler','get-job-state',pkg,job],capture_output=True,text=True)
  assert jobstate().returncode==0
  try:
   sh('cmd','connectivity','airplane-mode','enable')
   time.sleep(5)
   for i in range(2):
    result=sh('cmd','jobscheduler','run','-f',pkg,job)
    print('Job probe',i,result,flush=True)
    time.sleep(5)
   (d/'monitor-job.txt').write_text(jobstate().stdout)
   logs=sh('dumpsys','notification','--noredact')
   assert 'No validated internet connection' in logs
   (d/'monitor-notifications.txt').write_text('\n'.join(l for l in logs.splitlines() if pkg in l or 'No validated internet' in l))
  finally:
   try:
    sh('cmd','connectivity','airplane-mode','disable')
   except Exception as error:
    print('Airplane-mode restore command needs ADB recovery:',repr(error),flush=True)
  time.sleep(7)
  ensure_device()
  launch()
  fields=capture('monitorReturn')
  if not any(x=='Stop monitoring' for x,b in fields):
   tap('Tools')
   fields=capture('monitorTools')
  assert any(x=='Stop monitoring' for x,b in fields)
  assert any('Notifications allowed' in x for x,b in fields)
  assert any('Last scheduled check' in x and 'None yet' not in x for x,b in fields)
  if not any(x=='Show history' for x,b in fields):
   sh('input','swipe',340,1060,340,670,650)
   fields=capture('monitorHistoryButton')
  if any(x=='Show history' for x,b in fields):
   tap('Show history')
   fields=capture('monitorHistory')
   if not any('No validated internet' in x for x,b in fields):
    sh('input','swipe',340,1020,340,670,550)
    fields=capture('monitorRecords')
   assert sum('No validated internet' in x for x,b in fields)==1
   assert sum('Internet restored' in x for x,b in fields)==1
   if not any(x=='Stop monitoring' for x,b in fields):
    sh('input','swipe',340,520,340,1100,550)
    fields=capture('monitorBack')
  else: raise AssertionError('Expected offline alert history')
  tap('Stop monitoring')
  fields=capture('monitorStopped')
  assert any(x=='Enable monitoring' for x,b in fields)
  assert jobstate().returncode!=0 or 'unknown' in jobstate().stdout.lower()
  sh('am','force-stop',pkg)
  launch()
  fields=capture('monitorDisabledRestart')
  tap('Tools')
  fields=capture('offAfterRestart')
  assert any(x=='Enable monitoring' for x,b in fields)
 if suite in ('all','navigation'):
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
 try:
  ensure_device()
  (d/'frames.txt').write_text(sh('dumpsys','gfxinfo',pkg))
 except Exception as error:
  (d/'frames.txt').write_text('Emulator unavailable while collecting gfxinfo: '+repr(error))
 try:
  (d/'crash.txt').write_text(adb('logcat','-b','crash','-d'))
 except Exception as error:
  (d/'crash.txt').write_text('Emulator unavailable while collecting crash log: '+repr(error))
