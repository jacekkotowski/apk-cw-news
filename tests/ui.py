import re
# Drives the page in Chromium with a fake Android bridge. Run: python3 tests/ui.py
import json, pathlib
from playwright.sync_api import sync_playwright
FAKE = """
window.calls=[];window.mst={running:true,perm:true,calibrated:false,fist:false,key:true,heard:'CQ DE',sent:'',have0:false,have1:false,have2:false,warming:false,warm:'',pitch:812};window.fake={status:'stopped',title:'',source:'',word:0,words:0,error:'',id:'-1',refreshing:false,news:{state:'no_feeds',failed:0}};
window.slist=[{id:'asset:a.txt',title:'Hail Mary Net',added:false,total:600,episodes:[{t:'WAKING UP',first:0},{t:'THE BLIP',first:100},{t:'ROCKY',first:300}]},{id:'file:mine.txt',title:'My Book',added:true,total:50,episodes:[{t:'',first:0}]}];window.sline=250;window.sCalls=[];window.fs=[];window.st={relay:0,manmade:1,binaural:0,lessons:0,skeds:0,skedNext:1,elmer:'SP9ELM',elmerName:'STAN',meaning:0,slowCorner:1,wpm:20,eff:12,pitch:600,volume:80,mode:0,abbr:1,band:1,activity:1,bed:1,bedDb:-24,width:1,agc:1,span:40,region:0,auto:1,announce:1,age:0,refresh:30,filter:0,follow:0,sleep:0,mycall:'SP0CWN',myname:'JACEK',myqth:'KRAKOW',myrig:'FT891',myant:'DIPOLE',power:10,sendwpm:15,manners:0,sendwith:0,hint:1,showtext:0,ckind:1,side:0,shift:0,apf:0,nb:0,weather:0,realwx:0,kmode:0,kswap:0,kvib:1,wxreal:0,wxplace:'',wxstatus:'Made-up weather, new each hour.'};window.pst={running:true,heard:'',sent:'',key:false,ms:8};
window.Android={stopSeen:()=>calls.push(['stopSeen']),batteryAsk:()=>calls.push(['battery']),state:()=>JSON.stringify(fake),settings:()=>JSON.stringify(st),feeds:()=>JSON.stringify(fs),
recent:()=>JSON.stringify([{id:'5',title:'<b>Not markup</b>',source:'HN',heard:false}]),
set:(k,v)=>{calls.push(['set',k,v]);st[k]=v;if(k==='wpm'&&st.eff>v)st.eff=v;},command:c=>calls.push([c]),playStory:i=>calls.push(['story',i]),
addFeed:(u,n)=>{if(!u.startsWith('https://'))return 'The address must start with https://';fs.push({id:'1',url:u,name:'',custom:false,enabled:true,lastOk:0,error:'HTTP 500',count:0});return '';},
editFeed:()=>'',setFeedEnabled:(i,o)=>{calls.push(['en',i,o]);fs[0].enabled=o;},removeFeed:i=>{calls.push(['rm',i]);fs.length=0;},refresh:()=>calls.push(['refresh']),regions:()=>JSON.stringify(['Europe','North America, east']),
micPermission:()=>{calls.push(['perm']);return true;},micOn:o=>calls.push(['mic',o]),micRecord:(k,sec)=>{calls.push(['rec',k]);window.mst['have'+({held:0,quiet:1,band:2}[k])]=true;return '';},
micCalibrate:()=>JSON.stringify({ok:true,pitch:812,snr:34,leakOk:false}),fistStart:()=>calls.push(['fist']),fistDone:t=>{calls.push(['fistdone',t]);return 'Your dashes are about 2.4 dots; I will read them that way.';},warmUp:o=>calls.push(['warm',o]),
micState:()=>JSON.stringify(window.mst),notWhatISent:t=>calls.push(['wrong',t]),exportSaved:()=>calls.push(['export']),
liveState:()=>JSON.stringify(window.live||{on:false,canAnswer:true,canCall:true,tx:7015,summary:''}),answer:()=>{calls.push(['answer']);window.live={on:true,call:'DL1ABC',stage:1,done:false,sending:false,khz:7015.12,tx:7015,hint:'Give DL1ABC a report.',suggest:'DL1ABC DE SP0CWN <BT> R <BT> UR RST 579 579 <BT> DL1ABC DE SP0CWN <KN>',lines:['DL1ABC: CQ CQ DE DL1ABC K','YOU: DL1ABC DE SP0CWN K'],partial:'R GM',canAnswer:false,canCall:false};return '';},
callCq:()=>{calls.push(['cq']);return 'Another station is on this frequency. Tune to a clear one.';},sendText:t=>{calls.push(['send',t]);return '';},net:()=>calls.push(['net']),endContact:()=>{calls.push(['end']);window.live={on:false,canAnswer:true,canCall:true,tx:7015,summary:'Contact with DL1ABC. Thank you for the contact.'};},setText:(k,v)=>{calls.push(['text',k,v]);if(k==='mycall'&&!/^[A-Z0-9]{1,3}[0-9][A-Z0-9]{0,3}[A-Z]$/.test(v.toUpperCase()))return 'That is not a callsign. A call looks like SP9ABC.';st[k]=v.toUpperCase();return '';},
log:()=>JSON.stringify([{id:'4',at:Date.now()-3600000,call:'SP9ZZZ',name:'OLA',qth:'ZAKOPANE',sent:'559',rcvd:'579',khz:7030.1,complete:true,overs:5,power:5,site:'',ref:'',qsl:{via:'via bureau',arrives:Date.now()+5*86400000,design:2}},{id:'3',at:1700000500000,call:'OK1ABC/P',name:'PETR',qth:'SNEZKA',sent:'599',rcvd:'559',khz:7032.5,complete:true,overs:4,power:5,site:'SOTA',ref:'OK/KR-001',qsl:{via:'via bureau',arrives:1700400000000,design:0}},{id:'2',at:1700000000000,call:'DL1XYZ',name:'HANS',qth:'BERLIN',sent:'579',rcvd:'599',khz:7012.3,complete:true,overs:6,power:100,site:'',ref:'',qsl:{via:'direct',arrives:1700000600000,design:1}},{id:'1',at:1699990000000,call:'OH2BH',name:'',qth:'',sent:'',rcvd:'',khz:7031,complete:false,overs:2,qsl:{via:'',arrives:0,design:3}}]),awards:()=>JSON.stringify([{id:'countries',title:'Countries',what:'Different countries worked, by call prefix.',n:5,goal:10,step:1,steps:4,done:false},{id:'regulars',title:'Worked all regulars',what:'Each of the 20 regulars worked at least once.',n:20,goal:20,step:3,steps:3,done:true}]),regulars:()=>JSON.stringify([{call:'G3OLD',name:'TOM',qth:'YORK',khz:7023.0,when:'evenings, 6 days a week',role:'the old-timer',worked:2},{call:'IK1NET',name:'LUCA',qth:'NAPLES',khz:7036.0,when:'evenings, 5 days a week',role:'QRS net control',worked:0}]),exportAdif:()=>{calls.push(['adif']);return '';},checkIn:()=>{calls.push(['checkin']);window.live={on:true,net:true,call:'IK1NET',stage:1,done:false,sending:true,khz:7036,tx:7036,hint:'You are checked in.',suggest:'',lines:['IK1NET: QST QST QST DE IK1NET'],partial:'SP0CWN R GE'};return '';},logSummary:()=>JSON.stringify({contacts:2,countries:2}),
band:()=>JSON.stringify({story:{on:true,khz:7010,title:'Hail Mary Net',ep:2,eps:3,epTitle:'THE BLIP',line:window.sline,total:600,call:'RKY',now:'Rocky, Eridian engineer',sending:true,waiting:false},wx:{on:true,khz:7000,call:'QWX',real:true,place:'Berlin',obs:'1945',sending:true},on:true,dial:window.dialV||7020,rit:window.ritV||0,passLo:-200,passHi:200,low:7000,high:7040,news:7020,contest:'CQ WW CW',events:window.evx||{skn:false,net:true,netKhz:7036,checkIn:true},sky:'Thunderstorms in the distance: crackling static.',act:[{k:7012.3,l:.8,on:true},{k:7031.1,l:.3,on:false}],plan:{st:[{k:7020,c:'NEWS',t:'your news bulletin',on:true,me:false},{k:7000,c:'QWX',t:'the weather station',on:true,me:false},{k:7010,c:'STORY',t:'the story station',on:true,me:false},{k:7023,c:'OH2OLD',t:'the old-timer',on:false,me:false},{k:7036,c:'IK1NET',t:'the QRS net',on:true,me:false},{k:7028,c:'SP9ELM',t:'your Elmer',on:true,me:true}],slow:{lo:7026,hi:7031}}}),
panel:()=>JSON.stringify({s:0.3,n:1,t:[window.txK||7015,window.txD||0],w:[[7012.3,.8,1],[7031.1,.3,0]]}),wxFind:t=>{calls.push(['wxfind',t]);setTimeout(()=>{if(t==='Atlantis'){onWxFound({error:'No place called Atlantis was found.'});return;}st.wxplace='Berlin, Germany';st.wxstatus='Getting the weather for Berlin…';onWxFound({place:'Berlin, Germany',status:st.wxstatus});},50);},paddleOn:o=>calls.push(['padOn',o]),paddle:(l,d)=>calls.push(['pad',l,d]),paddleState:()=>JSON.stringify(window.pst),setRit:v=>{window.ritV=v;calls.push(['rit',v]);},tick:()=>calls.push(['tick']),bandCopy:()=>'DL1ABC: CQ CQ',setDial:v=>{window.dialV=v;calls.push(['dial',v]);},nextSignal:d=>{calls.push(['next',d]);return 7012.3;},stories:()=>JSON.stringify(slist),chooseStory:i=>{calls.push(['chooseStory',i]);st.story=i;return '';},pickStory:()=>{calls.push(['pick']);st.story='file:mine.txt';setTimeout(()=>window.onStoryPicked({id:'file:mine.txt',title:'My Book'}),10);},removeStory:i=>{calls.push(['rmStory',i]);slist.pop();st.story='';return '';},storyFrom:l=>{calls.push(['storyFrom',l]);window.sline=l;},abbrevs:()=>JSON.stringify([{a:'ES',m:'and',l:1},{a:'CQ',m:'calling any station',l:0}])};
Object.assign(window.Android,{
lesson:k=>{calls.push(['lesson',k]);return '';},sked:n=>{calls.push(['sked',n]);return '';},pileup:k=>{calls.push(['pileup',k]);window.live={on:true,pile:['park','summit','dx'][k],worked:0,waiting:3,call:'',stage:0,done:false,sending:true,khz:7026,tx:7026,hint:'3 stations are calling. Send one call and a report.',suggest:'DL1ABC 5NN',lines:['DL1ABC: DL1ABC','F5XY: F5XY F5XY'],partial:''};return '';},
callDx:()=>{calls.push(['calldx']);window.live={on:true,split:true,listenLo:7005.3,listenHi:7006.3,call:'FT5ZM',stage:0,done:false,sending:false,khz:7004.3,tx:7004.3,splitOn:false,hint:'FT5ZM works split, listening up 1 to 2 kHz.',suggest:'SP0CWN',lines:['FT5ZM: TU UP'],partial:''};return '';},
copyAnswer:(id,a)=>{calls.push(['copy',id,JSON.parse(a)]);return JSON.stringify({score:81,rows:[{st:0,f:'call',you:'SP9XYZ',sent:'SP9XYZ',mark:'right'},{st:0,f:'name',you:'JAM',sent:'JAN',mark:'wrong'},{st:1,f:'call',you:'DL1ABD',sent:'DL1ABC',mark:'close'},{st:1,f:'rst',you:'',sent:'5NN',mark:'missed'}],avg:74,n:3,total:3});},copySkip:id=>calls.push(['copyskip',id]),
hand:()=>JSON.stringify(window.handD||{n:0}),
txHere:()=>{calls.push(['txhere']);window.live.tx=7005.62;window.live.splitOn=true;},txOff:()=>{calls.push(['txoff']);window.live.tx=7020;window.live.splitOn=false;}});
"""
page_url = pathlib.Path('app/assets/index.html').resolve().as_uri()
with sync_playwright() as p:
    b = p.chromium.launch(); g = b.new_page(viewport={'width': 360, 'height': 740}); errs = []
    g.on('pageerror', lambda e: errs.append(str(e))); g.add_init_script(FAKE); g.goto(page_url); g.wait_for_timeout(200)
    calls = lambda: g.evaluate('calls')
    assert 'No feeds yet' in g.inner_text('#msg'), (errs, g.inner_text('#msg'))
    assert g.locator('nav button').count() == 4 and re.sub(r'\d', '', g.inner_text('nav')).split() == ['Listen','Band','Log','Settings'], g.inner_text('nav')
    assert g.inner_text('#lbadge') == '2', 'two QSL cards arrived and not yet seen: ' + g.inner_text('#lbadge')
    assert not g.is_visible('#refresh') and not g.is_visible('#replay'), 'Refresh and Replay sit in the ... menu'
    for s in ['#toggle','#next','#prev','#stop']: g.click(s)
    g.click('#lmore'); assert g.is_visible('#replay'); g.click('#replay'); assert not g.is_visible('#replay'), 'a choice closes the menu'
    g.click('#lmore'); g.click('#refresh')
    assert [c[0] for c in calls()] == ['toggle','next','prev','stop','replay','refresh'], calls()
    assert g.evaluate("document.getElementById('feedsfold').open") and 'None yet' in g.inner_text('#fsum'), 'with no feeds the Feeds fold is open'
    assert g.locator('.story b').count() == 0 and '<b>' in g.inner_text('.story')
    g.click('.story'); assert calls()[-1] == ['story','5']
    g.evaluate("fake.status='playing';fake.title='Hello';fake.source='HN';fake.word=1;fake.words=4;fake.news={state:'all_heard',failed:0}"); g.wait_for_timeout(700)
    assert g.inner_text('#head') == 'Hello' and 'All stories heard' in g.inner_text('#msg')
    g.screenshot(path='out_test/ui_listen.png')
    g.fill('#url','http://x'); g.click('#add'); assert 'https' in g.inner_text('#ferr')
    g.fill('#url','https://x.example/rss'); g.click('#add'); g.wait_for_timeout(100); assert 'HTTP 500' in g.inner_text('#flist')
    assert g.locator('#cat details').count() >= 6
    g.click('#cat summary >> nth=0'); g.click('#cat .ci .btn >> nth=0'); g.wait_for_timeout(700)
    g.click('text=Disable'); assert calls()[-1] == ['en','1',False]
    assert '1 feed' in g.inner_text('#fsum') or 'feeds' in g.inner_text('#fsum'), g.inner_text('#fsum')
    g.wait_for_timeout(100); g.click('text=Remove'); g.click('text=Tap again'); assert calls()[-1] == ['rm','1']
    g.click('nav button[data-t=band]'); g.evaluate("document.querySelectorAll('#band details').forEach(d=>d.open=true)"); g.wait_for_timeout(700)
    assert '7 020.00' in g.inner_text('#khz'), g.inner_text('#khz')
    assert g.evaluate("(()=>{const c=document.getElementById('wf'),d=c.getContext('2d').getImageData(Math.round(c.width*12.3/40),0,1,1).data;return d[0]+d[1]+d[2]})()") > 300, 'waterfall shows the station'
    assert g.inner_text('#sval').startswith('S')
    assert not g.is_visible('#sline'), 'no Story line away from 7010'
    g.evaluate("window.dialV=7010"); g.wait_for_timeout(700)
    assert g.is_visible('#sline') and g.inner_text('#sline') == 'Story: Hail Mary Net, EP 2 \u00b7 Rocky, Eridian engineer \u25b8', g.inner_text('#sline')
    assert not g.is_visible('#spos')
    g.click('#sline'); g.wait_for_timeout(100); assert g.is_visible('#spos')
    assert g.input_value('#sep') == '100' and 'over 251 of 600' in g.inner_text('#slab') and 'EP 2' in g.inner_text('#slab'), g.inner_text('#slab')
    g.select_option('#sep', '300'); assert calls()[-1] == ['storyFrom', 300], calls()[-1]
    g.evaluate("(()=>{const e=document.getElementById('sslide');e.value=420;e.dispatchEvent(new Event('input'));e.dispatchEvent(new Event('change'))})()"); assert calls()[-1] == ['storyFrom', 420], calls()[-1]
    g.wait_for_timeout(700); g.click('#sagain'); assert calls()[-1] == ['storyFrom', 419], calls()[-1]
    g.evaluate("window.dialV=7020"); g.wait_for_timeout(700)
    assert not g.is_visible('#sline') and not g.is_visible('#spos'), 'panel hides after tuning away'
    g.evaluate("window.dialV=7010"); g.wait_for_timeout(700); assert g.is_visible('#sline') and not g.is_visible('#spos'), 'panel stays closed when tuning back'
    g.evaluate("window.dialV=7000"); g.wait_for_timeout(700)
    assert g.inner_text('#tuned') == "Weather station QWX: today's weather for Berlin, observed 19:45 UTC. A bulletin, then a minute of silence.", g.inner_text('#tuned')
    g.screenshot(path='out_test/ui_wx.png')
    g.evaluate("window.dialV=7020"); g.wait_for_timeout(700)
    g.click('#dnext'); assert calls()[-1] == ['next',1]
    assert g.is_visible('#cans') and not g.is_visible('#ccq'), 'one button: Answer when a CQ is in the filter'
    assert g.is_visible('#cnudge') and 'Demo call SP0CWN' in g.inner_text('#cnudge')
    g.click('#cans'); g.wait_for_timeout(100); assert calls()[-1] == ['answer']
    g.wait_for_timeout(700); assert g.is_visible('#clive') and 'DL1ABC' in g.inner_text('#ccall')
    assert 'DL1ABC: CQ CQ' in g.inner_text('#ctrans') and 'R GM' not in g.inner_text('#ctrans')
    assert g.is_visible('#cnet')  # the partner is 120 Hz off, so Net is offered
    assert not g.is_visible('#pad') and not any(c[0] == 'padOn' and c[1] for c in calls()), 'no paddle when typing'
    assert g.locator('#ctabs button.on').inner_text() == 'Buttons' and g.is_visible('#cbuild') and g.is_visible('#clive .chips.tell'), 'the Buttons tab by default when typing'
    g.click('#ctabs button[data-m=t]'); g.wait_for_timeout(100)
    assert g.locator('#ctabs button.on').inner_text() == 'Typing' and not g.is_visible('#clive .chips.tell') and g.is_visible('#ctext'), 'Typing: the text line without the pieces'
    assert g.evaluate("document.activeElement.id") == 'ctext', 'Typing opens the keyboard'
    g.click('#ctabs button[data-m=p]'); g.wait_for_timeout(700)
    assert calls()[-1] == ['set','sendwith',2] or ['set','sendwith',2] in calls()[-4:], calls()[-4:]
    assert g.is_visible('#pad') and not g.is_visible('#cbuild') and g.locator('#ctabs button.on').inner_text() == 'Paddle'
    g.click('#ctabs button[data-m=k]'); g.wait_for_timeout(700); assert ['set','sendwith',1] in calls()[-4:] and g.is_visible('#keybox') and not g.is_visible('#pad')
    g.click('#ctabs button[data-m=t]'); g.wait_for_timeout(700); assert ['set','sendwith',0] in calls()[-4:] and g.locator('#ctabs button.on').inner_text() == 'Typing'
    g.click('#ctabs button[data-m=b]'); g.wait_for_timeout(700); assert g.is_visible('#clive .chips.tell') and not g.is_visible('#keybox')
    assert 'UR RST 579 579' in g.inner_text('#csugt'); g.click('#cuse'); assert 'UR RST 579 579' in g.input_value('#ctext')
    g.click('#clive [data-f=call]'); assert g.input_value('#ctext') == 'DL1ABC DE SP0CWN SP0CWN K'
    for f in ['rst','name','qth']: g.click('#clive [data-f=%s]' % f)
    g.select_option('#cwx','RAIN'); g.click('#clive [data-f=rig]'); g.click('#clive [data-f=ant]')
    v = g.input_value('#ctext'); assert v == 'UR RST 579 579 <BT> NAME JACEK JACEK <BT> QTH KRAKOW KRAKOW <BT> WX HR RAIN <BT> RIG FT891 PWR 10 W <BT> ANT DIPOLE', v
    g.click('#csend'); assert calls()[-1][0] == 'send' and calls()[-1][1] == 'DL1ABC DE SP0CWN <BT> ' + v + ' <BT> DL1ABC DE SP0CWN <KN>', calls()[-1]
    g.evaluate('document.querySelector(".seg[data-k=showtext] button[data-v=\'2\']").click()'); assert calls()[-1] == ['set','showtext',2]; g.wait_for_timeout(700)
    assert 'R GM' in g.inner_text('#ctrans')
    g.evaluate('document.querySelector(".seg[data-k=showtext] button[data-v=\'1\']").click()'); g.wait_for_timeout(700); assert 'DL1ABC: CQ CQ' not in g.inner_text('#ctrans') and 'YOU:' in g.inner_text('#ctrans')
    g.click('#cclear'); g.click('#clive [data-f=ask_name]'); g.click('#clive [data-f=ask_wx]'); assert g.input_value('#ctext') == 'UR NAME? <BT> UR WX?'
    g.click('#cclear'); g.select_option('#cwx','RAIN'); g.select_option('#ctemp','12'); assert g.input_value('#ctext') == 'WX HR RAIN TEMP 12 C'
    g.click('#cclear'); g.select_option('#ctemp','-3'); assert g.input_value('#ctext') == 'WX HR TEMP -3 C'; g.click('#cclear')
    g.click('#cnet'); assert calls()[-1] == ['net']
    g.click('#cend'); g.wait_for_timeout(700); assert not g.is_visible('#clive') and 'Thank you' in g.inner_text('#csum')
    g.evaluate("window.live={on:false,canAnswer:false,canCall:false,tx:7015,summary:''}"); g.wait_for_timeout(700); assert g.is_disabled('#cans') and g.is_disabled('#ccq')
    g.evaluate("window.live={on:false,canAnswer:false,canCall:true,tx:7015,summary:''}"); g.wait_for_timeout(700)
    assert g.is_visible('#ccq') and not g.is_visible('#cans')
    g.click('#ccq'); assert calls()[-1] == ['cq'] and 'clear one' in g.inner_text('#cerr')
    # The paddle: in a contact with Send with Paddle, the pads appear, the keyer is switched on, the builder folds away.
    g.click('#cans') if g.is_visible('#cans') else None
    g.evaluate("S.sendwith=2;window.live={on:true,call:'DL1ABC',stage:1,done:false,sending:false,khz:7015,tx:7015,hint:'',suggest:'DL1ABC DE SP0CWN K',lines:['DL1ABC: CQ CQ DE DL1ABC K'],partial:'',canAnswer:false,canCall:false}"); g.wait_for_timeout(700)
    assert g.is_visible('#pad') and ['padOn', True] in calls(), calls()[-5:]
    assert not g.is_visible('#cbuild') and g.locator('#ctabs button.on').inner_text() == 'Paddle', 'no typing tools with the paddle'
    assert not g.is_visible('#cnet'), 'on frequency: no Net'
    box = g.locator('#pdl').bounding_box(); boxr = g.locator('#pdr').bounding_box()
    assert box['height'] >= 100 and boxr['x'] > box['x'] + box['width'] - 1, (box, boxr)
    g.dispatch_event('#pdl', 'pointerdown', {'pointerId': 1}); assert calls()[-1] == ['pad', True, True] and 'on' in g.get_attribute('#pdl', 'class')
    g.dispatch_event('#pdr', 'pointerdown', {'pointerId': 2}); assert calls()[-1] == ['pad', False, True]
    g.dispatch_event('#pdl', 'pointerup', {'pointerId': 1}); assert calls()[-1] == ['pad', True, False] and 'on' not in g.get_attribute('#pdl', 'class')
    g.dispatch_event('#pdr', 'pointerup', {'pointerId': 2}); assert calls()[-1] == ['pad', False, False]
    g.dispatch_event('#pdr', 'pointerup', {'pointerId': 2}); assert calls()[-1] == ['pad', False, False] and sum(1 for c in calls() if c[0] == 'pad') == 4, 'a second up is ignored'
    g.evaluate("pst.heard='CQ DE SP'"); g.wait_for_timeout(700); assert 'You sent: CQ DE SP' in g.inner_text('#psent')
    g.evaluate("pst.running=false"); g.wait_for_timeout(700); assert 'could not start' in g.inner_text('#psent'); g.evaluate("pst.running=true")
    # Your own signal on the waterfall: a green trace at the transmit frequency.
    g.evaluate("fake.status='playing';window.txK=7015;window.txD=1"); g.wait_for_timeout(400)
    px = g.evaluate("(()=>{const c=document.getElementById('wf'),d=c.getContext('2d').getImageData(Math.round(c.width*15/40),0,1,1).data;return [d[0],d[1],d[2]]})()")
    assert px[1] > 180 and px[1] > px[0] + 40 and px[1] > px[2] + 20, px
    g.evaluate("window.txD=0;fake.status='stopped'")
    g.evaluate("S.kswap=1;padLabels()"); assert g.inner_text('#pdl small').lower() == 'dah'; g.evaluate("S.kswap=0;padLabels()")
    g.click('nav button[data-t=log]'); g.wait_for_timeout(700); assert ['padOn', False] in calls(), 'leaving the Band tab switches the paddle off'
    g.click('nav button[data-t=band]'); g.wait_for_timeout(700)
    g.evaluate("window.live={on:false,canAnswer:false,canCall:true,tx:7015,summary:''};S.sendwith=0"); g.wait_for_timeout(700)
    g.evaluate("S.sendwith=1"); g.wait_for_timeout(700)
    assert g.is_visible('#keybox') and 'You sent: CQ DE' in g.inner_text('#ksent') and g.locator('.klight.on').count() == 1
    g.evaluate("fake.status='playing'"); g.click('#ksetup'); assert 'Hold your key' in g.inner_text('#kstep')
    g.wait_for_timeout(2600)
    assert '812 Hz' in g.inner_text('#kres') and 'headphones' in g.inner_text('#kres')
    assert g.is_visible('#kfist'), 'More is open'
    g.click('#kfist'); g.click('#kgo'); g.click('#kgo'); assert '2.4 dots' in g.inner_text('#kres')
    g.click('#kwarm'); g.evaluate("mst.warming=true;mst.warm='CQ CQ DE SP0CWN SP0CWN K'"); g.wait_for_timeout(700); assert '100%' in g.inner_text('#kres')
    g.click('#kgo'); g.fill('#kmeant','cq de sp0cwn'); g.click('#kwrong'); assert calls()[-1][0] == 'wrong'
    g.evaluate("S.sendwith=0"); g.wait_for_timeout(700)
    # Stopped by itself: the note says why and when, offers background play when Android may stop it, and goes away with OK.
    assert not g.is_visible('#stopnote')
    g.evaluate("fake.stopWhy='Android closed the app to free memory.';fake.stopAt=new Date(2026,11,23,14,32).getTime();fake.stopKill=true;fake.battery=false"); g.wait_for_timeout(700)
    assert g.is_visible('#stopnote') and 'Stopped at 14:32: Android closed the app to free memory.' in g.inner_text('#stopt') and g.is_visible('#stopbat'), g.inner_text('#stopt')
    g.click('#stopbat'); assert calls()[-1] == ['battery']
    g.evaluate("fake.stopWhy='Paused: another app started playing sound.';fake.stopKill=false"); g.wait_for_timeout(700)
    assert g.inner_text('#stopt') == 'Paused at 14:32: another app started playing sound.' and not g.is_visible('#stopbat'), g.inner_text('#stopt')
    g.click('#stopok'); assert calls()[-1] == ['stopSeen'] and not g.is_visible('#stopnote'), calls()[-4:]; g.evaluate("fake.stopWhy='';fake.battery=true")
    g.click('#scale'); assert calls()[-1] == ['set','zoom',40]; g.click('#scale'); assert calls()[-1] == ['set','zoom',400]
    # Pinch the waterfall: two fingers apart zoom in, the scale shows the narrower window; together zoom out.
    def ptr(t, i, x, y=60): g.dispatch_event('#fall', 'pointer' + t, {'pointerId': i, 'clientX': x, 'clientY': y, 'isPrimary': i == 1})
    fb = g.locator('#fall').bounding_box(); x0 = fb['x']; cxm = x0 + fb['width'] / 2
    g.evaluate("A.setDial(7020);dialV=7020;paintDial()")
    ptr('down', 1, cxm - 20); ptr('down', 2, cxm + 20); ptr('move', 1, cxm - 100); ptr('move', 2, cxm + 100)
    assert abs(g.evaluate('spanK()') - 8) < 0.5, g.evaluate('spanK()')
    ptr('up', 1, cxm - 100); ptr('up', 2, cxm + 100)
    assert calls()[-1] == ['set','zoom',80], calls()[-1]
    sc = g.locator('#scale span').all_inner_texts(); assert sc[0] == '7016.0' and sc[4] == '7024.0 kHz', sc
    # One finger dragging the zoomed waterfall moves the band under it: dragging right tunes down.
    n0 = len(calls()); ptr('down', 3, cxm); ptr('move', 3, cxm + fb['width'] / 4); ptr('up', 3, cxm + fb['width'] / 4)
    assert abs(g.evaluate('dialV') - 7018) < 0.02, g.evaluate('dialV')
    # A tap tunes to the point under the finger.
    ptr('down', 4, x0 + fb['width'] * 0.75); ptr('up', 4, x0 + fb['width'] * 0.75)
    assert abs(g.evaluate('dialV') - 7020) < 0.02, g.evaluate('dialV')
    # Pinching together goes back to the whole band, and then a drag moves the dial with the finger.
    ptr('down', 1, cxm - 150); ptr('down', 2, cxm + 150); ptr('move', 1, cxm - 10); ptr('move', 2, cxm + 10); ptr('up', 1, cxm - 10); ptr('up', 2, cxm + 10)
    assert calls()[-1] == ['set','zoom',400] and g.evaluate('spanK()') == 40
    ptr('down', 5, x0 + fb['width'] / 4); ptr('move', 5, x0 + fb['width'] / 4 + 20); ptr('move', 5, x0 + fb['width'] / 4); ptr('up', 5, x0 + fb['width'] / 4)
    assert abs(g.evaluate('dialV') - 7010) < 0.05, g.evaluate('dialV')
    # Relay clicks: one switch in Settings, Sound; the summary says so.
    g.click('nav button[data-t=settings]'); g.wait_for_timeout(100); g.evaluate("openSec('sound')"); g.wait_for_timeout(100)
    assert g.locator('.seg[data-k=relay] button.on').inner_text() == 'Off' and g.locator('.seg[data-k=relay] button').count() == 2
    assert 'relay' not in g.inner_text('#sum-sound') and '600 Hz' in g.inner_text('#sum-sound')
    g.click('.seg[data-k=relay] button[data-v="1"]'); assert calls()[-1] == ['set','relay',1]
    g.wait_for_timeout(100); assert '600 Hz \u00b7 relay clicks' in g.inner_text('#sum-sound'), g.inner_text('#sum-sound')
    g.click('button[data-h=h-relay]'); assert g.is_visible('#h-relay') and 'under the tone' in g.inner_text('#h-relay')
    g.locator('#s-sound').screenshot(path='out_test/ui_sound.png')
    g.click('.seg[data-k=relay] button[data-v="0"]')
    g.click('button[data-h=h-relay]'); g.evaluate("openSec('station')"); g.wait_for_timeout(100)
    g.click('nav button[data-t=band]'); g.wait_for_timeout(100)
    # The filter button goes round: Wide, Very wide, Narrow, Wide.
    assert g.inner_text('#bfilt') == 'Filter: Wide'
    g.click('#bfilt'); assert calls()[-1] == ['set','filter',3] and g.inner_text('#bfilt') == 'Filter: Very wide'
    g.click('#bfilt'); assert calls()[-1] == ['set','filter',2] and g.inner_text('#bfilt') == 'Filter: Narrow'
    g.click('#bfilt'); assert calls()[-1] == ['set','filter',0] and g.inner_text('#bfilt') == 'Filter: Wide'
    g.click('#bfilt'); g.click('#bfilt')
    # Binaural: a switch in Settings > Sound, in the summary when on.
    g.click('nav button[data-t=settings]'); g.wait_for_timeout(100); g.evaluate("openSec('sound')"); g.wait_for_timeout(100)
    assert g.locator('.seg[data-k=binaural] button.on').inner_text() == 'Off'
    g.click('.seg[data-k=binaural] button[data-v="1"]'); assert calls()[-1] == ['set','binaural',1]; g.wait_for_timeout(100)
    assert 'binaural' in g.inner_text('#sum-sound'), g.inner_text('#sum-sound')
    g.click('.seg[data-k=binaural] button[data-v="0"]'); g.evaluate("openSec('station')"); g.click('nav button[data-t=band]'); g.wait_for_timeout(100)
    g.evaluate('document.querySelector(".seg[data-k=showtext] button[data-v=\'0\']").click()'); g.wait_for_timeout(700); assert 'CQ CQ' in g.inner_text('#ctrans')  # one window: the tuned station's text when no contact is running
    assert 'CQ WW CW weekend \u00b7 QRS net on 7036' in g.inner_text('#contest'), g.inner_text('#contest')
    # The QRS net: while it takes check-ins, the answer button checks in.
    g.evaluate("window.live={on:false,canAnswer:false,canCheckIn:true,canCall:true,tx:7036,summary:''}"); g.wait_for_timeout(700)
    assert g.inner_text('#cans') == 'Check in to the net' and g.is_visible('#cans') and not g.is_visible('#ccq'), (g.inner_text('#cans'), g.is_visible('#cans'), g.is_visible('#ccq'), g.evaluate('JSON.stringify(live)'))
    g.click('#cans'); g.wait_for_timeout(100); assert calls()[-1] == ['checkin'] and 'In the QRS net, net control IK1NET' in g.inner_text('#ccall'), g.inner_text('#ccall')
    g.evaluate("window.live={on:false,canAnswer:true,canCall:true,tx:7015,summary:''}"); g.wait_for_timeout(700); assert g.inner_text('#cans') == 'Answer the CQ'
    # Skeds: the button names the Elmer and lists twelve skeds (done ones ticked, the next marked) and three drills.
    g.evaluate("window.live={on:false,canAnswer:false,canCall:true,tx:7026,summary:''};st.lessons=3;st.skeds=3"); g.evaluate('load()'); g.wait_for_timeout(700)
    assert g.is_visible('#clesson') and not g.is_visible('#clessons') and g.inner_text('#clesson') == 'Skeds with SP9ELM', g.inner_text('#clesson')
    g.click('#clesson'); assert g.is_visible('#clessons') and g.locator('#clist .lsn').count() == 12 and g.locator('#cdrills .lsn').count() == 3
    assert 'SP9ELM (STAN) on 7028' in g.inner_text('#cskedabout')
    marks = g.locator('#clist .lsn b').all_inner_texts(); assert marks[:3] == ['\u2713', '\u2713', '3'], marks
    assert g.locator('#clist .lsn').nth(2).locator('i').inner_text() == 'Next' and g.locator('#clist i').count() == 1
    assert g.locator('#cdrills .lsn b').all_inner_texts() == ['\u2713', '\u2713', '\u00b7']
    g.locator('#clist .lsn').nth(2).click(); g.wait_for_timeout(100)
    assert calls()[-1] == ['sked', 3] and not g.is_visible('#clessons')
    # During a sked: Morse only. No hint, no suggestion; the header names the sked; Meaning is off until tapped.
    g.evaluate("window.live={on:true,sked:3,skedNow:'your QTH',meaning:'Thanks for the call · your report 579',call:'SP9ELM',stage:2,done:false,sending:false,khz:7028,tx:7028,hint:'Should not show',suggest:'SP9ELM DE SP0CWN',lines:['SP9ELM: SP0CWN DE SP9ELM TNX FER CALL'],partial:'',canAnswer:false,canCall:false}"); g.wait_for_timeout(700)
    assert g.inner_text('#ccall') == 'Sked 3 with SP9ELM \u00b7 your QTH', g.inner_text('#ccall')
    assert not g.is_visible('#chint') and not g.is_visible('#csug') and g.is_visible('#cmean') and not g.is_visible('#cmeant') and not g.is_visible('#cbin')
    g.click('#cmean'); g.wait_for_timeout(700); assert calls()[-1] == ['set', 'meaning', 1] and g.is_visible('#cmeant') and 'your report 579' in g.inner_text('#cmeant'), calls()[-3:]
    g.click('#cmean'); g.wait_for_timeout(700); assert not g.is_visible('#cmeant')
    # Skeds 10 and 11 suggest headphones while binaural is off; a tap turns it on, and the line goes.
    g.evaluate("live.sked=10;window.live=live"); g.wait_for_timeout(700); assert g.is_visible('#cbin')
    g.locator('#cbox').screenshot(path='out_test/ui_sked.png')
    g.click('#cbin'); g.wait_for_timeout(700); assert ['set', 'binaural', 1] in calls() and not g.is_visible('#cbin') and g.inner_text('#bbin') == 'Binaural: On'
    g.click('#bbin'); g.wait_for_timeout(200); assert calls()[-1] == ['set', 'binaural', 0] and g.inner_text('#bbin') == 'Binaural: Off'
    # His CQ in the filter: the answer button answers him for the next sked.
    g.evaluate("window.live={on:false,canAnswer:true,elmerCq:true,canCall:false,tx:7028,summary:'Sked 3 with SP9ELM done, all without help. Next: Asking back.'}"); g.wait_for_timeout(700)
    assert g.inner_text('#cans') == 'Answer SP9ELM \u00b7 sked' and 'Sked 3 with SP9ELM done' in g.inner_text('#csum')
    g.click('#cans'); g.wait_for_timeout(100); assert calls()[-1] == ['answer'], calls()[-1]
    # A drill still starts on the dial.
    g.evaluate("window.live={on:false,canAnswer:false,canCall:true,tx:7026,summary:''}"); g.wait_for_timeout(700)
    g.click('#clesson'); g.locator('#cdrills .lsn').nth(2).click(); g.wait_for_timeout(100); assert calls()[-1] == ['lesson', 2]
    g.evaluate("window.live={on:true,lesson:2,item:2,items:8,call:'K1ABC',stage:2,done:false,sending:false,khz:7026,tx:7026,hint:'Send back what you hear, then wait.',suggest:'',lines:['K1ABC: TNX FER CALL'],partial:'',canAnswer:false,canCall:false}"); g.wait_for_timeout(700)
    assert g.inner_text('#ccall') == 'Lesson 3 \u00b7 Expressions \u00b7 3 of 8', g.inner_text('#ccall')
    assert g.is_visible('#chint') and 'Send back' in g.inner_text('#chint') and not g.is_visible('#csug') and not g.is_visible('#csked')
    g.evaluate("window.live={on:false,canAnswer:false,canCall:true,tx:7026,summary:''}"); g.wait_for_timeout(700)
    # The band plan on the waterfall: the fixed stations' calls, the Elmer in gold, the slow corner as a bar.
    assert g.locator('#plan span').count() == 6 and g.locator('#plan span.me').inner_text() == 'SP9ELM' and g.locator('#plan s').count() == 1
    g.locator('#fall').screenshot(path='out_test/ui_plan.png')
    # Pile-up: on a clear spot the Pile-up button offers three kinds; the card counts the contacts and shows the hint.
    g.evaluate("window.live={on:false,canAnswer:false,canCall:true,tx:7026,summary:''}"); g.wait_for_timeout(700)
    assert g.is_visible('#cpile') and not g.is_visible('#cpiles') and g.is_visible('#ccq')
    g.click('#cpile'); assert g.is_visible('#cpiles') and g.inner_text('#cpiles').split() == ['Park','Summit','Rare','DX']
    g.click('#cpiles button[data-k="0"]'); g.wait_for_timeout(100)
    assert calls()[-1] == ['pileup',0] and 'Pile-up as a park activator \u00b7 0 worked' in g.inner_text('#ccall'), g.inner_text('#ccall')
    assert g.is_visible('#chint') and '3 stations are calling' in g.inner_text('#chint') and not g.is_visible('#cnet') and not g.is_visible('#csplit')
    assert 'F5XY: F5XY F5XY' in g.inner_text('#ctrans') and g.inner_text('#csugt') == 'DL1ABC 5NN'
    g.locator('#cbox').screenshot(path='out_test/ui_pile.png')
    g.click('#cend'); g.wait_for_timeout(100)
    # Split: near the DX the one button calls it; the card says where you transmit, TX here moves it there.
    g.evaluate("window.live={on:false,canAnswer:false,canCallDx:true,canCall:false,tx:7020,summary:''}"); g.wait_for_timeout(700)
    assert g.inner_text('#cans') == 'Call the DX' and not g.is_visible('#cpile')
    g.click('#cans'); g.wait_for_timeout(100)
    assert calls()[-1] == ['calldx'] and 'Calling FT5ZM, split' in g.inner_text('#ccall'), g.inner_text('#ccall')
    assert 'TX 7004.30 \u00b7 on the DX' in g.inner_text('#csplitt') and not g.is_visible('#ctxoff') and 'works split' in g.inner_text('#chint'), g.inner_text('#csplitt')
    assert g.inner_text('#cnet') == 'To the DX' and g.is_visible('#cnet')
    g.click('#ctxhere'); g.wait_for_timeout(100); assert calls()[-1] == ['txhere'] and 'TX 7005.62 \u00b7 UP 1.32' in g.inner_text('#csplitt') and g.is_visible('#ctxoff'), g.inner_text('#csplitt')
    g.locator('#cbox').screenshot(path='out_test/ui_split.png')
    g.click('#ctxoff'); assert calls()[-1] == ['txoff']
    g.click('#cnet'); assert calls()[-1] == ['net']
    g.click('#cend'); g.wait_for_timeout(100)
    # Copy practice: offered between contacts only, with just the fields that were sent; checked, then the result.
    g.evaluate("window.live={on:false,canAnswer:true,canCall:true,tx:7015,summary:'',copy:{id:5,khz:7012.3,overs:6,ask:[['call','name'],['call','rst']]}}"); g.wait_for_timeout(700)
    assert g.is_visible('#copybox') and 'a contact on 7012.3 kHz (6 overs)' in g.inner_text('#copyq') and g.inner_text('#copygo') == 'Check my copy', g.inner_text('#copybox')
    g.click('#copygo'); assert g.locator('#copyform input').count() == 4 and g.inner_text('#copygo') == 'Check'
    assert g.inner_text('#copyform').split('\n') == ['The station that sent first', 'The other station'], g.inner_text('#copyform')
    g.fill('#cp0call', 'sp9xyz'); g.fill('#cp0name', 'jam'); g.fill('#cp1call', 'DL1ABD'); g.wait_for_timeout(800)
    assert g.input_value('#cp0call') == 'sp9xyz', 'typing survives the page ticks'
    g.click('#copygo'); g.wait_for_timeout(100)
    assert calls()[-1] == ['copy', 5, [['sp9xyz','jam','',''],['DL1ABD','','','']]], calls()[-1]
    cr = g.inner_text('#copyres')
    assert 'You copied 81 %.' in cr and 'you wrote JAM, sent JAN' in cr and '(one letter off)' in cr and 'nothing written, sent 5NN' in cr and 'Average of your last 3 copy checks: 74 %.' in cr, cr
    g.locator('#copybox').screenshot(path='out_test/ui_copy.png')
    g.evaluate("window.live={on:false,canAnswer:true,canCall:true,tx:7015,summary:'',copy:null}"); g.wait_for_timeout(700)
    assert g.is_visible('#copyres'), 'the result stays until closed'
    g.click('#copygo'); assert not g.is_visible('#copybox')
    g.evaluate("window.live={on:false,canAnswer:true,canCall:true,tx:7015,summary:'',copy:{id:6,khz:7030.1,overs:4,ask:[['call','qth'],[]]}}"); g.wait_for_timeout(700)
    assert g.is_visible('#copybox') and '7030.1' in g.inner_text('#copyq')
    g.evaluate("window.live={on:true,call:'DL1ABC',stage:1,done:false,sending:false,khz:7015.12,tx:7015,suggest:'',lines:[],copy:{id:6,khz:7030.1,overs:4,ask:[['call','qth'],[]]}}"); g.wait_for_timeout(700)
    assert not g.is_visible('#copybox'), 'never during a contact'
    g.evaluate("window.live={on:false,canAnswer:true,canCall:true,tx:7015,summary:'',copy:{id:6,khz:7030.1,overs:4,ask:[['call','qth'],[]]}}"); g.wait_for_timeout(700)
    g.click('#copyno'); assert calls()[-1] == ['copyskip', 6] and not g.is_visible('#copybox')
    g.evaluate("window.live={on:false,canAnswer:true,canCall:true,tx:7015,summary:''}"); g.wait_for_timeout(700)
    # The DX on the waterfall tag, and the tuned line at its frequency and among its callers.
    g.evaluate("window.evx={skn:false,net:false,netKhz:7036,checkIn:false,dx:{call:'FT5ZM',khz:7004.3,lo:7005.3,hi:7006.3},pile:false};window.live={on:false,canAnswer:false,canCallDx:true,canCall:false,tx:7004.3,summary:''};window.dialV=7004.3"); g.wait_for_timeout(1300)
    assert 'DX FT5ZM 7004.3 UP' in g.inner_text('#contest') and 'works split' in g.inner_text('#tuned'), (g.inner_text('#contest'), g.inner_text('#tuned'))
    g.evaluate("window.dialV=7005.6"); g.wait_for_timeout(1300); assert 'The callers of FT5ZM' in g.inner_text('#tuned'), g.inner_text('#tuned')
    g.evaluate("window.evx=null;window.dialV=7020;window.live={on:false,canAnswer:true,canCall:true,tx:7015,summary:''}"); g.wait_for_timeout(1300)
    assert g.evaluate("JSON.parse(localStorage.getItem('qslseen')).length") == 2, 'the first visit to the Log tab saw the cards'
    g.evaluate("localStorage.removeItem('qslseen');lastBadge=0"); g.wait_for_timeout(700); assert g.inner_text('#lbadge') == '2'
    g.click('nav button[data-t=log]'); g.wait_for_timeout(700)
    assert '2 contacts, 2 countries' in g.inner_text('#lsum'), g.inner_text('#lsum')
    ll = g.inner_text('#llist')
    assert 'DL1XYZ' in ll and 'Not finished' in ll and ll.count('NEW QSL') == 2, ll
    assert 'QSL card received direct' in ll and 'QSL card received via bureau' in ll and 'QSL card on its way via the bureau' in ll and 'SOTA OK/KR-001' in ll, ll
    assert g.inner_text('#lbadge') == '' and sorted(g.evaluate("JSON.parse(localStorage.getItem('qslseen'))")) == ['2', '3']
    assert g.locator('#llist .bad').count() == 0
    g.click('#llist .lg:nth-child(3)'); g.wait_for_timeout(100); assert g.locator('#llist canvas.qsl').count() == 1, 'a tap shows the card'
    assert '2 received \u00b7 1 on the way' in g.inner_text('#lcsum'), g.inner_text('#lcsum')
    g.click('#lcards > summary'); g.wait_for_timeout(150); assert g.locator('#lclist canvas.qsl').count() == 2
    g.click('#lhand > summary'); g.wait_for_timeout(100)
    assert 'nothing yet' in g.inner_text('#lhsum') and 'Typed overs have no timing' in g.inner_text('#lhlist')
    g.evaluate("window.handD={n:4,last:{at:1,with:2,wpm:18.2,dash:3,inner:1,letter:1.9,word:6.8,alike:false},avg:{at:1,with:2,wpm:18,dash:3,inner:1,letter:2.4,word:null,alike:false},advice:'Your letters run together: 2.4 dots between them.',lastAdvice:'Your letters run together: 1.9 dots between them.'};logSig=''"); g.wait_for_timeout(1300)
    hl = g.inner_text('#lhlist')
    assert '4 overs measured' in g.inner_text('#lhsum') and hl.startswith('Your letters run together: 2.4') and 'Gap between letters' in hl and '1.9 (book 3)' in hl and 'the keyer' in hl and 'about 18 WPM with the paddle' in hl, hl
    assert g.locator('#lhlist .hb').count() == 4 and g.locator('#lhlist .ht i').count() == 7, g.locator('#lhlist .ht i').count()
    g.locator('#lhand').screenshot(path='out_test/ui_hand.png')
    g.click('#lhand > summary')
    g.click('#lawards > summary'); g.wait_for_timeout(100); aw = g.inner_text('#lalist')
    assert '\u2713 Worked all regulars' in aw and '5 / 10' in aw and 'Step 1 of 4 reached' in aw and '1 of 2 earned' in g.inner_text('#lasum'), aw
    g.click('#lregs > summary'); g.wait_for_timeout(100); rg = g.inner_text('#lrlist')
    assert 'QRS net' in rg and 'Wednesdays at about 19:00' in rg and 'G3OLD TOM, YORK' in rg and 'the old-timer' in rg and 'worked 2 times' in rg and 'worked 1 of 2' in g.inner_text('#lrsum'), rg
    g.click('#ladif'); assert calls()[-1] == ['adif'] and g.inner_text('#lerr') == ''
    assert g.evaluate('document.documentElement.scrollWidth') <= 360
    g.screenshot(path='out_test/ui_log.png', full_page=True)
    g.click('nav button[data-t=settings]')
    # An accordion: Your station is open while the demo call is set, the others are closed and say what is inside.
    opened = lambda: g.evaluate("[...document.querySelectorAll('details.set-sec')].filter(d=>d.open).map(d=>d.id)")
    assert opened() == ['s-station'], opened()
    sm = lambda k: g.inner_text('#sum-' + k)
    assert sm('station') == 'SP0CWN \u00b7 Typing \u00b7 15 WPM', sm('station')
    assert sm('contacts') == 'Patient partners \u00b7 text after each over', sm('contacts')
    assert sm('morse') == '20/12 WPM (Farnsworth)' and sm('sound') == '600 Hz \u00b7 80 % \u00b7 Ionosphere background', (sm('morse'), sm('sound'))
    assert sm('band') == 'Europe \u00b7 Summer static' and sm('wx') == 'Made-up weather', (sm('band'), sm('wx'))
    assert sm('news') == 'Headline \u00b7 light abbreviations', sm('news')
    assert sm('story') == 'Off', sm('story')
    sec = lambda k: (g.click('#s-' + k + ' > summary'), g.wait_for_timeout(60))  # the toggle event comes a moment later
    sec('story'); assert opened() == ['s-story'], 'one fold at a time'
    assert g.locator('#story option').count() == 3, g.locator('#story option').count()
    assert g.is_visible('#sadd') and not g.is_visible('#srm') and not g.is_visible('#h-story')
    g.click('#s-story .q'); g.wait_for_timeout(60); assert g.is_visible('#h-story') and 'Tune to 7010 kHz' in g.inner_text('#h-story') and opened() == ['s-story']
    g.click('#s-story .q'); assert not g.is_visible('#h-story') and opened() == ['s-story'], 'the ? does not close the fold'
    g.select_option('#story', 'asset:a.txt'); assert calls()[-1] == ['chooseStory', 'asset:a.txt'] and not g.is_visible('#srm') and sm('story') == 'Hail Mary Net', sm('story')
    g.click('#sadd'); g.wait_for_timeout(200); assert ['pick'] in calls() and calls()[-1] == ['pick'] and g.is_visible('#srm') and g.input_value('#story') == 'file:mine.txt'
    g.click('#srm'); assert 'Tap again' in g.inner_text('#srm'); g.click('#srm'); assert calls()[-1] == ['rmStory', 'file:mine.txt'] and not g.is_visible('#srm') and g.locator('#story option').count() == 2
    g.click('#s-band .q'); g.wait_for_timeout(60); assert opened() == ['s-band'] and g.is_visible('#h-band'), 'a ? on a closed fold opens it with its help'
    sec('station')
    g.fill('#mycall','hello'); g.dispatch_event('#mycall','change'); assert calls()[-1] == ['text','mycall','hello'] and 'not a callsign' in g.inner_text('#serr')
    g.fill('#mycall','sp9abc'); g.dispatch_event('#mycall','change'); assert calls()[-1] == ['text','mycall','sp9abc'] and g.inner_text('#serr') == ''
    g.fill('#myname','Jan'); g.dispatch_event('#myname','change'); assert calls()[-1] == ['text','myname','Jan']
    g.click('.seg[data-k=power] button[data-v="50"]'); assert calls()[-1] == ['set','power',50]
    g.click('.seg[data-k=sendwith] button[data-v="1"]'); assert calls()[-1] == ['set','sendwith',1]
    assert not g.is_visible('#kpset')
    g.click('.seg[data-k=sendwith] button[data-v="2"]'); assert calls()[-1] == ['set','sendwith',2] and g.is_visible('#kpset') and 'Paddle' in sm('station')
    g.click('.seg[data-k=kmode] button[data-v="1"]'); assert calls()[-1] == ['set','kmode',1]
    g.click('.seg[data-k=kswap] button[data-v="1"]'); assert calls()[-1] == ['set','kswap',1]
    g.click('.seg[data-k=kvib] button[data-v="0"]'); assert calls()[-1] == ['set','kvib',0]
    g.evaluate("(()=>{const e=document.getElementById('sendwpm');e.value=22;e.dispatchEvent(new Event('input'));e.dispatchEvent(new Event('change'))})()"); assert calls()[-1] == ['set','sendwpm',22]
    sec('contacts'); g.click('.seg[data-k=manners] button[data-v="2"]'); assert calls()[-1] == ['set','manners',2] and sm('contacts').startswith('Realistic partners')
    sec('sound'); g.click('.seg[data-k=bed] button[data-v="2"]'); assert calls()[-1] == ['set','bed',2]
    g.click('.seg[data-k=sleep] button[data-v="30"]'); assert calls()[-1] == ['set','sleep',30] and sm('sound') == '600 Hz \u00b7 80 % \u00b7 Cosmic background \u00b7 stops after 30 min', sm('sound')
    sec('band'); g.select_option('#region', '1'); assert calls()[-1] == ['set','region',1] and sm('band').startswith('North America, east'), sm('band')
    sec('morse'); g.evaluate("(()=>{const e=document.getElementById('wpm');e.value=10;e.dispatchEvent(new Event('input'));e.dispatchEvent(new Event('change'))})()")
    assert g.inner_text('#v-eff') == '10 WPM' and sm('morse') == '10/10 WPM', (g.inner_text('#v-eff'), sm('morse'))
    sec('news'); g.click('.seg[data-k=abbr] button[data-v="2"]'); assert calls()[-1] == ['set','abbr',2] and sm('news') == 'Headline \u00b7 full abbreviations', sm('news')
    # The weather station: made up by default; real weather shows the place box, and Find answers through onWxFound.
    sec('wx'); assert not g.is_visible('#wxset') and 'Made-up weather' in g.inner_text('#wxst')
    assert 'Open-Meteo.com (CC BY 4.0)' in g.inner_text('#s-wx')
    g.click('#s-wx .q'); assert 'no real station has a Q call' in g.inner_text('#h-wx')
    g.click('.seg[data-k=wxreal] button[data-v="1"]'); assert calls()[-1] == ['set','wxreal',1] and g.is_visible('#wxset') and sm('wx') == 'Real weather \u00b7 choose a place'
    g.fill('#wxq', 'Atlantis'); g.click('#wxfind'); g.wait_for_timeout(150)
    assert calls()[-1] == ['wxfind','Atlantis'] and 'No place called Atlantis' in g.inner_text('#wxerr'), g.inner_text('#wxerr')
    g.fill('#wxq', 'Berlin'); g.press('#wxq', 'Enter'); g.wait_for_timeout(150)
    assert calls()[-1] == ['wxfind','Berlin'] and g.inner_text('#wxerr') == '' and g.input_value('#wxq') == 'Berlin, Germany' and 'Getting the weather for Berlin' in g.inner_text('#wxst')
    assert sm('wx') == 'Real weather \u00b7 Berlin, Germany', sm('wx')
    sec('news')
    g.click('#abl summary'); g.wait_for_timeout(100); assert 'calling any station' in g.inner_text('#abt')
    assert g.evaluate('document.documentElement.scrollWidth') <= 360
    g.screenshot(path='out_test/ui_settings.png', full_page=True)
    assert not errs, errs; print('UI test passed'); b.close()
