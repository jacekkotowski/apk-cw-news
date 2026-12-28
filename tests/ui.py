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
band:()=>JSON.stringify({story:{on:true,khz:7010,title:'Hail Mary Net',ep:2,eps:3,epTitle:'THE BLIP',line:window.sline,total:600,call:'RKY',now:'Rocky, Eridian engineer',sending:true,waiting:false},wx:{on:true,khz:7017,call:'QWX',real:true,place:'Berlin',obs:'1945',sending:true},on:true,dial:window.dialV||7020,rit:window.ritV||0,passLo:-200,passHi:200,low:7000,high:7040,news:7020,contest:'CQ WW CW',events:window.evx||{skn:false,net:true,netKhz:7036,checkIn:true},sky:'Thunderstorms in the distance: crackling static.',act:[{k:7012.3,l:.8,on:true},{k:7031.1,l:.3,on:false}],elm:window.elmx||{on:true,call:'SP9ELM',demo:0,with:'',mean:'',awake:true},low:window.bLow||7000,high:window.bHigh||7040,hf:window.hfV==null?1:window.hfV,bands:[{id:0,name:'80 m',w:'local'},{id:1,name:'40 m',w:'open'},{id:2,name:'20 m',w:'DX'},{id:3,name:'15 m',w:'DX'},{id:4,name:'10 m',w:'closed'},{id:5,name:'6 m',w:'Es'},{id:6,name:'2 m',w:'local'}],plan:window.planV||{st:[{k:7020,c:'NEWS',t:'your news bulletin',on:true,me:false},{k:7017,c:'QWX',t:'the weather station',on:true,me:false},{k:7010,c:'STORY',t:'the story station',on:true,me:false},{k:7023,c:'OH2OLD',t:'the old-timer',on:false,me:false},{k:7036,c:'IK1NET',t:'the QRS net',on:true,me:false},{k:7028,c:'SP9ELM',t:'your Elmer',on:true,me:true}],slow:{lo:7026,hi:7031},seg:[{lo:7000,hi:7010,c:'DX',p:3,g:'dx'},{lo:7024,hi:7024,c:'WWFF',p:1,g:'park'},{lo:7030,hi:7030,c:'QRP',p:5,g:'qrp'},{lo:7032,hi:7032,c:'SOTA',p:2,g:'sota'}]}}),
panel:()=>JSON.stringify({s:0.3,n:1,t:[window.txK||7015,window.txD||0],w:[[7012.3,.8,1],[7031.1,.3,0]]}),wxFind:t=>{calls.push(['wxfind',t]);setTimeout(()=>{if(t==='Atlantis'){onWxFound({error:'No place called Atlantis was found.'});return;}st.wxplace='Berlin, Germany';st.wxstatus='Getting the weather for Berlin…';onWxFound({place:'Berlin, Germany',status:st.wxstatus});},50);},paddleOn:o=>calls.push(['padOn',o]),paddle:(l,d)=>calls.push(['pad',l,d]),paddleState:()=>JSON.stringify(window.pst),setRit:v=>{window.ritV=v;calls.push(['rit',v]);},tick:()=>calls.push(['tick']),bandCopy:()=>'DL1ABC: CQ CQ',setDial:v=>{window.dialV=v;calls.push(['dial',v]);},setHf:id=>{calls.push(['hf',id]);return window.dialV},setBw:v=>calls.push(['bw',v]),bookSearch:(src,q)=>{calls.push(['bookSearch',src,q]);setTimeout(()=>onBooks(q==='nothing'?{src,q,hits:[]}:{src,q,hits:[{src,id:src==='pg'?'2853':'quo-vadis',title:'Quo Vadis',author:'Henryk Sienkiewicz'},{src,id:'8816',title:'Quo Vadis, a Narrative',author:''}]}),30)},bookGet:(src,id,t,a)=>{calls.push(['bookGet',src,id,t,a]);setTimeout(()=>onStoryPicked({id:'file:Sienkiewicz - Quo Vadis.txt',title:'Quo Vadis'}),30)},emcommList:()=>JSON.stringify([{k:0,t:'Flood',about:'Central Europe, September.'},{k:1,t:'Earthquake',about:'Southern Turkey, February.'},{k:2,t:'Hurricane',about:'Dominica.'},{k:3,t:'War relief',about:'Polish side of the Ukrainian border.'}]),emcomm:k=>{calls.push(['emcomm',k]);window.live={on:true,emcomm:k,emPhase:1,emTitle:'Flood',emergency:false,call:'SP6HTO',stage:1,done:false,sending:false,khz:7033,tx:7033,hint:'Check in: send your call, your place GLUCHOLAZY and QTC 1.',suggest:'DE SP0CWN SP0CWN GLUCHOLAZY QTC 1 K',lines:['SP6HTO: QST QST QST DE SP6HTO <BT> EXERCISE EXERCISE EXERCISE']};return ''},newsHere:()=>calls.push(['newsHere']),nextSignal:d=>{calls.push(['next',d]);return 7012.3;},stories:()=>JSON.stringify(slist),chooseStory:i=>{calls.push(['chooseStory',i]);st.story=i;return '';},pickStory:()=>{calls.push(['pick']);st.story='file:mine.txt';setTimeout(()=>window.onStoryPicked({id:'file:mine.txt',title:'My Book'}),10);},removeStory:i=>{calls.push(['rmStory',i]);slist.pop();st.story='';return '';},storyFrom:l=>{calls.push(['storyFrom',l]);window.sline=l;},abbrevs:()=>JSON.stringify([{a:'ES',m:'and',l:1},{a:'CQ',m:'calling any station',l:0}])};
Object.assign(window.Android,{
lesson:k=>{calls.push(['lesson',k]);return '';},sked:n=>{calls.push(['sked',n]);return '';},learn:p=>{calls.push(['learn',p]);return '';},skedList:()=>JSON.stringify(window.SK||(window.SK=__SKEDS__)),skedGo:i=>{calls.push(['skedGo',i]);const d=window.SK||(window.SK=__SKEDS__);if(i>100){d.nextWords=i-100;}else{d.next=i;d.nextWords=0;}return '';},
skedDemo:n=>{calls.push(['demo',n]);window.elmx={on:true,call:'SP9ELM',demo:n,with:'DL4ABC',mean:'Name here is Stan',awake:true};window.dialV=7028;return '';},pileup:k=>{calls.push(['pileup',k]);window.live={on:true,pile:['park','summit','dx'][k],worked:0,waiting:3,call:'',stage:0,done:false,sending:true,khz:7026,tx:7026,hint:'3 stations are calling. Send one call and a report.',suggest:'DL1ABC 5NN',lines:['DL1ABC: DL1ABC','F5XY: F5XY F5XY'],partial:''};return '';},
callDx:()=>{calls.push(['calldx']);window.live={on:true,split:true,listenLo:7005.3,listenHi:7006.3,call:'FT5ZM',stage:0,done:false,sending:false,khz:7004.3,tx:7004.3,splitOn:false,hint:'FT5ZM works split, listening up 1 to 2 kHz.',suggest:'SP0CWN',lines:['FT5ZM: TU UP'],partial:''};return '';},
copyAnswer:(id,a)=>{calls.push(['copy',id,JSON.parse(a)]);return JSON.stringify({score:81,rows:[{st:0,f:'call',you:'SP9XYZ',sent:'SP9XYZ',mark:'right'},{st:0,f:'name',you:'JAM',sent:'JAN',mark:'wrong'},{st:1,f:'call',you:'DL1ABD',sent:'DL1ABC',mark:'close'},{st:1,f:'rst',you:'',sent:'5NN',mark:'missed'}],avg:74,n:3,total:3});},copySkip:id=>calls.push(['copyskip',id]),
hand:()=>JSON.stringify(window.handD||{n:0}),
txHere:()=>{calls.push(['txhere']);window.live.tx=7005.62;window.live.splitOn=true;},txOff:()=>{calls.push(['txoff']);window.live.tx=7020;window.live.splitOn=false;}});
"""
TITLE = ['Answer his CQ','A report','Saying goodbye','Your first QSO','Your name','Your QTH','Name and QTH','Ask him something','Rig and antenna','Weather','A longer QSO','A surprise question','A story','Call CQ','You lead','Copy in a crowd','Relay a message','A stranger']
UNITS = [('First QSO', 1, 5), ('About you', 5, 8), ('Small talk', 8, 12), ('Your turn', 12, 16), ('On the band', 16, 19)]
LINES = {1: ['SP9ELM DE SP0CWN K'], 4: ['SP9ELM DE SP0CWN K', 'UR RST 599 599 K', 'TNX FER QSO <BT> 73 <SK>'], 5: ['NAME HR JACEK JACEK K']}
# Lessons of words before some steps: (number, title, before step, lines of [what you send, what it means]).
WORDS = [(1, 'DE and K', 1, [['DE', 'from'], ['K', 'over to you'], ['SP9ELM DE SP0CWN K', 'your answer to a CQ']]),
    (2, 'UR, RST, 599', 2, [['UR', 'your'], ['RST', 'signal report'], ['599', 'the best report'], ['UR RST 599 599', 'your report, twice']]),
    (3, 'TNX, FER, QSO', 3, [['TNX', 'thanks'], ['FER', 'for'], ['QSO', 'a contact (Q code)'], ['TNX FER QSO', 'thanks for the contact']]),
    (4, '73 and SK', 3, [['73', 'best regards'], ['<SK>', 'end of contact (prosign)'], ['TNX FER QSO <BT> 73 <SK>', 'your goodbye']]),
    (5, 'HR and your name', 5, [['HR', 'here'], ['NAME HR JACEK JACEK', 'your name, twice']]),
    (6, 'QTH', 6, [['QTH', 'location (Q code)'], ['QTH KRAKOW KRAKOW', 'your QTH, twice']])]
SKEDS = {'elmer': 'SP9ELM', 'name': 'STAN', 'next': 4, 'nextWords': 0, 'units': [{'t': t, 'steps': [{'n': n, 't': TITLE[n - 1], 'a': 'About step %d.' % n, 'done': n <= 3, 'star': n == 1,
    'demo': n <= 15, 'lines': LINES.get(n, [] if n >= 17 else ['UR RST 599 599 K']),
    'words': [{'p': w[0], 't': w[1], 'done': w[0] <= 3, 'lines': w[3]} for w in WORDS if w[2] == n]} for n in range(a, z)]} for t, a, z in UNITS]}
FAKE = FAKE.replace('__SKEDS__', '(' + json.dumps(SKEDS) + ')')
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
    # Playing, next and previous take the receiver to the news first (newsHere); stop does not.
    assert [c[0] for c in calls()] == ['newsHere','toggle','newsHere','next','newsHere','prev','stop','replay','refresh'], calls()
    assert g.evaluate("document.getElementById('feedsfold').open") and 'None yet' in g.inner_text('#fsum'), 'with no feeds the Feeds fold is open'
    assert g.locator('.story b').count() == 0 and '<b>' in g.inner_text('.story')
    g.click('.story'); assert calls()[-1] == ['story','5']
    g.evaluate("fake.status='playing';fake.title='Hello';fake.source='HN';fake.word=1;fake.words=4;fake.news={state:'all_heard',failed:0}"); g.wait_for_timeout(700)
    assert g.inner_text('#head') == 'Hello' and 'All stories heard' in g.inner_text('#msg')
    g.evaluate("fake.sent=['DE','HN','<BT>','HELLO','WORLD','<AR>'];fake.word=3"); g.wait_for_timeout(700)
    assert g.inner_text('#read span.on') == 'HELLO' and g.locator('#read span.past').count() == 3, g.inner_html('#read')
    assert not g.is_visible('#fhead') and not g.is_visible('#url'), 'no feeds yet: the catalogue first, Add by address folded'
    g.screenshot(path='out_test/ui_listen.png')
    g.click('.hq[data-help=now]'); assert g.is_visible('#help') and 'News in Morse' in g.inner_text('#helpb'); g.click('#helpx'); assert not g.is_visible('#help')
    g.click('#addf > summary'); g.fill('#url','http://x'); g.click('#add'); assert 'https' in g.inner_text('#ferr')
    g.fill('#url','https://x.example/rss'); g.click('#add'); g.wait_for_timeout(100); assert 'HTTP 500' in g.inner_text('#flist')
    assert g.locator('#cat details').count() >= 6
    g.click('#cat summary >> nth=0'); g.click('#cat .ci .btn >> nth=0'); g.wait_for_timeout(700)
    g.click('text=Disable'); assert calls()[-1] == ['en','1',False]
    assert '1 feed' in g.inner_text('#fsum') or 'feeds' in g.inner_text('#fsum'), g.inner_text('#fsum')
    assert g.is_visible('#fhead')
    g.wait_for_timeout(100); g.click('text=Remove'); g.click('text=Tap again'); assert calls()[-1] == ['rm','1']
    g.click('nav button[data-t=band]'); g.evaluate("document.querySelectorAll('#band details').forEach(d=>d.open=true)"); g.wait_for_timeout(700)
    assert '7 020.00' in g.inner_text('#khz'), g.inner_text('#khz')
    assert g.evaluate("(()=>{const c=document.getElementById('wf'),d=c.getContext('2d').getImageData(Math.round(c.width*12.3/40),0,1,1).data;return d[0]+d[1]+d[2]})()") > 300, 'waterfall shows the station'
    assert g.inner_text('#sval').startswith('S')
    assert not g.is_visible('#wfplay') and g.inner_text('#bplay') != '\u25b6', 'playing: no Play over the waterfall'
    g.screenshot(path='out_test/ui_band_idle.png')
    g.evaluate("fake.status='stopped'"); g.wait_for_timeout(700)
    assert g.is_visible('#wfplay') and g.inner_text('#bplay') == '\u25b6', 'stopped: Play on the waterfall'
    g.click('#wfplay'); assert calls()[-1] == ['toggle'] and abs(g.evaluate('dialV') - 7020) < 0.01, 'the Play button does not tune'
    g.evaluate("fake.status='playing'"); g.wait_for_timeout(700)
    assert not g.is_visible('#sline'), 'no Story line away from 7010'
    g.evaluate("window.dialV=7010"); g.wait_for_timeout(700)
    assert g.is_visible('#sline') and g.inner_text('#sline') == 'Story: Hail Mary Net, EP 2 \u00b7 Rocky, Eridian engineer \u25b8', g.inner_text('#sline')
    assert not g.is_visible('#spos')
    assert g.is_visible('#stset') and g.inner_text('#stset') == 'Choose a story \u203a', 'the story station leads to its settings'
    g.click('#sline'); g.wait_for_timeout(100); assert g.is_visible('#spos')
    assert g.input_value('#sep') == '100' and 'over 251 of 600' in g.inner_text('#slab') and 'EP 2' in g.inner_text('#slab'), g.inner_text('#slab')
    g.select_option('#sep', '300'); assert calls()[-1] == ['storyFrom', 300], calls()[-1]
    g.evaluate("(()=>{const e=document.getElementById('sslide');e.value=420;e.dispatchEvent(new Event('input'));e.dispatchEvent(new Event('change'))})()"); assert calls()[-1] == ['storyFrom', 420], calls()[-1]
    g.wait_for_timeout(700); g.click('#sagain'); assert calls()[-1] == ['storyFrom', 419], calls()[-1]
    g.evaluate("window.dialV=7020"); g.wait_for_timeout(700)
    assert not g.is_visible('#sline') and not g.is_visible('#spos'), 'panel hides after tuning away'
    g.evaluate("window.dialV=7010"); g.wait_for_timeout(700); assert g.is_visible('#sline') and not g.is_visible('#spos'), 'panel stays closed when tuning back'
    g.evaluate("window.dialV=7017"); g.wait_for_timeout(700)
    assert g.inner_text('#tuned') == "Weather station QWX: today's weather for Berlin, observed 19:45 UTC. A bulletin, then a minute of silence.", g.inner_text('#tuned')
    assert g.inner_text('#stset') == 'Weather: Berlin \u203a', g.inner_text('#stset')
    g.screenshot(path='out_test/ui_wx.png')
    # The chip opens Settings with the weather station's section first and open; the rest keep their order.
    g.click('#stset'); g.wait_for_timeout(100)
    order = g.evaluate("[...document.querySelectorAll('#settings > .set-sec')].map(d=>d.id)")
    assert g.is_visible('#settings') and order[0] == 's-wx' and order[1:4] == ['s-station', 's-contacts', 's-morse'] and g.evaluate("document.getElementById('s-wx').open"), order
    g.click('nav button[data-t=band]'); g.wait_for_timeout(100)
    g.evaluate("window.dialV=7020"); g.wait_for_timeout(700)
    assert g.inner_text('#stset') == 'What the news sends \u203a', g.inner_text('#stset')
    g.click('#dnext'); assert calls()[-1] == ['next',1]
    assert g.is_visible('#cans') and not g.is_visible('#ccq'), 'one button: Answer when a CQ is in the filter'
    assert g.is_visible('#cnudge') and 'Demo call SP0CWN' in g.inner_text('#cnudge')
    fall_h = g.evaluate("document.getElementById('fall').offsetHeight")
    g.click('#cans'); g.wait_for_timeout(100); assert calls()[-1] == ['answer']
    g.wait_for_timeout(700); assert g.is_visible('#clive') and 'DL1ABC' in g.inner_text('#ccall')
    assert g.locator('#ctrans .th').count() == 1 and 'CQ CQ DE DL1ABC K' in g.inner_text('#ctrans .th') and g.inner_text('#ctrans .th small') == 'DL1ABC'
    assert g.inner_text('#ctrans .me') == 'DL1ABC DE SP0CWN K' and 'R GM' not in g.inner_text('#ctrans') and 'YOU:' not in g.inner_text('#ctrans')
    # In a contact the waterfall and the Filter row stay as they are; only the knob and the station line make way.
    assert 'incontact' in g.get_attribute('#band', 'class') and not g.is_visible('#knob') and not g.is_visible('#dprev') and not g.is_visible('#bstat'), 'the knob makes way in a contact'
    assert not g.is_visible('#bhf') and not g.is_visible('#hfrow'), 'no band change in a contact'
    assert g.evaluate("document.getElementById('fall').offsetHeight") == fall_h and g.is_visible('#plan') and g.is_visible('#scale'), 'the waterfall does not change in a contact'
    assert g.is_visible('#fq') and '7 020.00' in g.inner_text('#fq') and g.is_visible('#bwheel') and g.is_visible('#bplay'), 'the dial in the corner, the filter wheel in reach'
    g.click('#bwheel'); assert calls()[-1] == ['bw',2900]; g.click('#bwheel'); assert calls()[-1] == ['bw',250]; g.click('#bwheel'); assert calls()[-1] == ['bw',1600]
    assert not g.is_visible('#ctabs') and g.inner_text('#cmode').startswith('Buttons') and not g.is_visible('#thelp')
    g.click('#tagn'); assert calls()[-1] == ['send', 'AGN?']
    g.click('#tqrs'); assert calls()[-1] == ['send', 'QRS']
    g.screenshot(path='out_test/ui_contact.png')
    assert g.is_visible('#cnet')  # the partner is 120 Hz off, so Net is offered
    assert not g.is_visible('#pad') and not any(c[0] == 'padOn' and c[1] for c in calls()), 'no paddle when typing'
    assert g.locator('#ctabs button.on').inner_text() == 'Buttons' and g.is_visible('#cbuild') and g.is_visible('#clive .chips.tell'), 'the Buttons tab by default when typing'
    g.click('#cmode'); g.click('#ctabs button[data-m=t]'); g.wait_for_timeout(100)
    assert not g.is_visible('#ctabs'), 'choosing closes the modes'
    assert g.locator('#ctabs button.on').inner_text() == 'Typing' and not g.is_visible('#clive .chips.tell') and g.is_visible('#ctext'), 'Typing: the text line without the pieces'
    assert g.evaluate("document.activeElement.id") == 'ctext', 'Typing opens the keyboard'
    g.click('#cmode'); g.click('#ctabs button[data-m=p]'); g.wait_for_timeout(700)
    assert calls()[-1] == ['set','sendwith',2] or ['set','sendwith',2] in calls()[-4:], calls()[-4:]
    assert g.is_visible('#pad') and not g.is_visible('#cbuild') and g.locator('#ctabs button.on').inner_text() == 'Paddle'
    g.click('#cmode'); g.click('#ctabs button[data-m=k]'); g.wait_for_timeout(700); assert ['set','sendwith',1] in calls()[-4:] and g.is_visible('#keybox') and not g.is_visible('#pad')
    g.click('#cmode'); g.click('#ctabs button[data-m=t]'); g.wait_for_timeout(700); assert ['set','sendwith',0] in calls()[-4:] and g.locator('#ctabs button.on').inner_text() == 'Typing'
    g.click('#cmode'); g.click('#ctabs button[data-m=b]'); g.wait_for_timeout(700); assert g.is_visible('#clive .chips.tell') and not g.is_visible('#keybox')
    shown = [x.inner_text() for x in g.locator('#ctype .chips.say [data-f]').all() if x.is_visible()]
    assert shown == ['Call', 'R', '73'], shown  # AGN? and QRS are in the row above, sent at once
    assert 'UR RST 579 579' in g.inner_text('#csugt'); g.click('#cuse'); assert 'UR RST 579 579' in g.input_value('#ctext')
    g.click('#clive [data-f=call]'); assert g.input_value('#ctext') == 'DL1ABC DE SP0CWN SP0CWN K'
    for f in ['rst','name','qth']: g.click('#clive [data-f=%s]' % f)
    g.select_option('#cwx','RAIN'); g.click('#clive [data-f=rig]'); g.click('#clive [data-f=ant]')
    v = g.input_value('#ctext'); assert v == 'UR RST 579 579 <BT> NAME JACEK JACEK <BT> QTH KRAKOW KRAKOW <BT> WX HR RAIN <BT> RIG FT891 PWR 10 W <BT> ANT DIPOLE', v
    g.click('#csend'); assert calls()[-1][0] == 'send' and calls()[-1][1] == 'DL1ABC DE SP0CWN <BT> ' + v + ' <BT> DL1ABC DE SP0CWN <KN>', calls()[-1]
    g.evaluate('document.querySelector(".seg[data-k=showtext] button[data-v=\'2\']").click()'); assert calls()[-1] == ['set','showtext',2]; g.wait_for_timeout(700)
    assert 'R GM' in g.inner_text('#ctrans')
    g.evaluate('document.querySelector(".seg[data-k=showtext] button[data-v=\'1\']").click()'); g.wait_for_timeout(700); assert g.locator('#ctrans .th').count() == 0 and g.locator('#ctrans .me').count() == 1
    g.click('#cclear'); g.click('#clive [data-f=ask_name]'); g.click('#clive [data-f=ask_wx]'); assert g.input_value('#ctext') == 'UR NAME? <BT> UR WX?'
    g.click('#cclear'); g.select_option('#cwx','RAIN'); g.select_option('#ctemp','12'); assert g.input_value('#ctext') == 'WX HR RAIN TEMP 12 C'
    g.click('#cclear'); g.select_option('#ctemp','-3'); assert g.input_value('#ctext') == 'WX HR TEMP -3 C'; g.click('#cclear')
    g.click('#cnet'); assert calls()[-1] == ['net']
    g.click('#cend'); g.wait_for_timeout(100); assert g.inner_text('#cend') == 'Tap again' and calls()[-1] != ['end'] and g.is_visible('#clive'), 'one tap does not end it'
    g.click('#cend'); g.wait_for_timeout(700); assert calls()[-1] == ['end'] and not g.is_visible('#clive') and 'Thank you' in g.inner_text('#csum') and not g.is_visible('#csumrow')
    assert 'incontact' not in g.get_attribute('#band', 'class') and g.is_visible('#knob')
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
    assert not g.is_visible('#wfplay'), 'playing: no Play over the waterfall'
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
    g.click('#scale'); assert calls()[-1] == ['set','zoom',40]; g.click('#scale'); assert calls()[-1] == ['set','zoom',10000]
    # Pinch the waterfall: two fingers apart zoom in, the scale shows the narrower window; together zoom out.
    def ptr(t, i, x, y=60): g.dispatch_event('#fall', 'pointer' + t, {'pointerId': i, 'clientX': x, 'clientY': y, 'isPrimary': i == 1})
    fb = g.locator('#fall').bounding_box(); x0 = fb['x']; cxm = x0 + fb['width'] / 2
    g.evaluate("A.setDial(7020);dialV=7020;paintDial()")
    ptr('down', 1, cxm - 20); ptr('down', 2, cxm + 20); ptr('move', 1, cxm - 100); ptr('move', 2, cxm + 100)
    assert abs(g.evaluate('spanK()') - 8) < 0.5, g.evaluate('spanK()')
    ptr('up', 1, cxm - 100); ptr('up', 2, cxm + 100)
    assert calls()[-1] == ['set','zoom',80], calls()[-1]
    sc = g.locator('#scale span').all_inner_texts(); assert sc[0] == '7 016.0' and sc[4] == '7 024.0 kHz', sc
    # One finger dragging the zoomed waterfall moves the band under it: dragging right tunes down.
    n0 = len(calls()); ptr('down', 3, cxm); ptr('move', 3, cxm + fb['width'] / 4); ptr('up', 3, cxm + fb['width'] / 4)
    assert abs(g.evaluate('dialV') - 7018) < 0.02, g.evaluate('dialV')
    # A tap tunes to the point under the finger.
    ptr('down', 4, x0 + fb['width'] * 0.75); ptr('up', 4, x0 + fb['width'] * 0.75)
    assert abs(g.evaluate('dialV') - 7020) < 0.02, g.evaluate('dialV')
    # Pinching together goes back to the whole band, and then a drag moves the dial with the finger.
    ptr('down', 1, cxm - 150); ptr('down', 2, cxm + 150); ptr('move', 1, cxm - 10); ptr('move', 2, cxm + 10); ptr('up', 1, cxm - 10); ptr('up', 2, cxm + 10)
    assert calls()[-1] == ['set','zoom',10000] and g.evaluate('spanK()') == 40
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
    # The filter wheel: Filter 1.6 kHz; sliding a finger to the right widens it, to the left narrows it; the waterfall's passband follows.
    assert g.inner_text('#bwv') == 'Filter 1.6 kHz', g.inner_text('#bwv')
    w = g.locator('#bwheel').bounding_box(); y = w['y'] + w['height'] / 2
    g.mouse.move(w['x'] + 30, y); g.mouse.down(); g.mouse.move(w['x'] + 90, y, steps=8); g.mouse.up()
    wide = calls()[-1]; assert wide[0] == 'bw' and wide[1] > 2200 and g.inner_text('#bwv').endswith('kHz'), (wide, g.inner_text('#bwv'))
    g.mouse.move(w['x'] + 120, y); g.mouse.down(); g.mouse.move(w['x'] - 200, y, steps=12); g.mouse.up()
    narrow = calls()[-1]; assert narrow[0] == 'bw' and narrow[1] < 500 and g.inner_text('#bwv').endswith(' Hz'), (narrow, g.inner_text('#bwv'))
    pw = g.evaluate("parseFloat(getComputedStyle($('pass')).width)"); g.evaluate("bwSet(1600,true)"); assert g.evaluate("parseFloat(getComputedStyle($('pass')).width)") > pw
    g.focus('#bwheel'); g.keyboard.press('ArrowRight'); assert calls()[-1][0] == 'bw' and calls()[-1][1] > 1600
    g.evaluate("bwSet(1600,true)")
    # Follow: a small target button; on, it says so under the row, and its delay comes back from Settings.
    assert 'on' not in (g.get_attribute('#bfol', 'class') or '')
    g.click('#bfol'); assert calls()[-1] == ['set','follow',2] and 'Follow on' in g.inner_text('#bnote'), calls()[-3:]
    g.evaluate("S.follow=2;paint()"); g.click('#bfol'); assert ['set','followWas',2] in calls()[-3:] and calls()[-1] == ['set','follow',0] and 'Follow off' in g.inner_text('#bnote')
    g.evaluate("S.follow=0;paint()")
    # No binaural switch any more: always binaural.
    assert g.locator('#bbin').count() == 0 and g.locator('.seg[data-k=binaural]').count() == 0
    g.evaluate('document.querySelector(".seg[data-k=showtext] button[data-v=\'0\']").click()'); g.wait_for_timeout(700); assert 'CQ CQ' in g.inner_text('#ctrans')  # one window: the tuned station's text when no contact is running
    assert 'CQ WW CW weekend \u00b7 QRS net on 7036' in g.inner_text('#contest'), g.inner_text('#contest')
    # The QRS net: while it takes check-ins, the answer button checks in.
    g.evaluate("window.live={on:false,canAnswer:false,canCheckIn:true,canCall:true,tx:7036,summary:''}"); g.wait_for_timeout(700)
    assert g.inner_text('#cans') == 'Check in to the net' and g.is_visible('#cans') and not g.is_visible('#ccq'), (g.inner_text('#cans'), g.is_visible('#cans'), g.is_visible('#ccq'), g.evaluate('JSON.stringify(live)'))
    g.click('#cans'); g.wait_for_timeout(100); assert calls()[-1] == ['checkin'] and 'In the QRS net, net control IK1NET' in g.inner_text('#ccall'), g.inner_text('#ccall')
    g.evaluate("window.live={on:false,canAnswer:true,canCall:true,tx:7015,summary:''}"); g.wait_for_timeout(700); assert g.inner_text('#cans') == 'Answer the CQ'
    # Skeds: five units of short steps; the unit with the next step is open; done ones ticked, a star without help.
    g.evaluate("window.live={on:false,canAnswer:false,canCall:true,tx:7026,summary:''};st.lessons=3"); g.evaluate('load()'); g.wait_for_timeout(700)
    assert g.is_visible('#clesson') and not g.is_visible('#clessons') and g.inner_text('#clesson') == 'Skeds', g.inner_text('#clesson')
    g.click('#clesson'); assert g.is_visible('#clessons') and g.locator('#cunits details.unit').count() == 5 and g.locator('#cunits .lsn:not(.learn)').count() == 18 and g.locator('#cdrills .lsn').count() == 3
    assert 'SP9ELM (STAN) on 7028' in g.inner_text('#cskedabout')
    assert g.evaluate("[...document.querySelectorAll('#cunits details.unit')].map(d=>d.open)") == [True, False, False, False, False]
    marks = g.locator('#cunits .lsn:not(.learn) b').all_inner_texts(); assert marks[:4] == ['\u2605', '\u2713', '\u2713', '4'], marks
    assert g.locator('#cunits .lsn:not(.learn)').nth(3).locator('i').inner_text() == 'Next' and g.locator('#cunits i').count() == 1 + 18, 'one Next (and the dots)'
    assert g.locator('#cunits details.unit').nth(0).locator('summary .dots i.on').count() == 3
    # Before a step with new words, its lessons of words: Learn and the words, what they mean underneath; done ones ticked.
    lw = g.locator('#cunits details.unit').nth(0).locator('.lsn.learn')
    assert lw.count() == 4 and lw.nth(0).locator('span').inner_text().split('\n')[0] == 'Learn DE and K' and lw.locator('b').all_inner_texts() == ['\u2713', '\u2713', '\u2713', '\u00b7\u2013']
    assert lw.nth(2).locator('small').inner_text() == 'thanks \u00b7 for \u00b7 a contact', lw.nth(2).locator('small').inner_text()
    order = g.evaluate("[...document.querySelectorAll('#cunits details.unit')[0].querySelectorAll('.lsn')].map(b=>b.classList.contains('learn')?'w':'s')")
    assert order == ['w', 's', 'w', 's', 'w', 'w', 's', 's'], order
    g.screenshot(path='out_test/ui_sheet.png')
    # A lesson's card: the words with their meanings and Start; nothing to hear first.
    lw.nth(3).click(); g.wait_for_timeout(100)
    assert g.is_visible('#cstep') and g.inner_text('#csteptitle') == 'Learn \u00b7 73 and SK' and not g.is_visible('#cstepdemo') and g.text_content('#cstepcap') == 'Words'
    assert g.locator('#csteplines div').all_inner_texts() == ['73 \u2014 best regards', '<SK> \u2014 end of contact (prosign)', 'TNX FER QSO <BT> 73 <SK> \u2014 your goodbye'], g.locator('#csteplines div').all_inner_texts()
    g.screenshot(path='out_test/ui_words_card.png')
    g.click('#cstepgo'); g.wait_for_timeout(100); assert calls()[-1] == ['learn', 4] and not g.is_visible('#clessons')
    g.click('#clesson')
    # A step's card: what you will send, Start, Hear it first.
    g.locator('#cunits .lsn:not(.learn)').nth(3).click(); g.wait_for_timeout(100)
    assert g.is_visible('#cstep') and not g.is_visible('#cunits') and g.inner_text('#csteptitle') == 'Step 4 \u00b7 Your first QSO'
    assert g.locator('#csteplines div').all_inner_texts() == ['SP9ELM DE SP0CWN K', 'UR RST 599 599 K', 'TNX FER QSO <BT> 73 <SK>'] and g.is_visible('#cstepdemo') and g.text_content('#cstepcap') == 'You will send'
    g.screenshot(path='out_test/ui_step.png')
    g.click('#cstepgo'); g.wait_for_timeout(100); assert calls()[-1] == ['sked', 4] and not g.is_visible('#clessons')
    # Hear it first: he works a visitor in that step's way at 7028; the main button waits, then it is your turn.
    g.click('#clesson'); g.locator('#cunits details.unit').nth(1).locator('summary').click(); g.locator('#cunits .lsn:not(.learn)').nth(4).click(); g.click('#cstepdemo'); g.wait_for_timeout(800)
    assert calls()[-1] == ['demo', 5] and not g.is_visible('#clessons')
    assert g.inner_text('#tuned').startswith('Listen: SP9ELM shows step 5, Your name, with DL4ABC.') and not g.is_visible('#cans') and not g.is_visible('#ccq') and not g.is_visible('#cnext'), g.inner_text('#tuned')
    assert g.is_visible('#dmean') and g.inner_text('#tmean') == ''
    g.click('#dmean'); g.wait_for_timeout(700); assert calls()[-1] == ['set', 'meaning', 1] and g.inner_text('#tmean') == 'Name here is Stan'
    g.click('#dmean'); g.wait_for_timeout(100)
    g.evaluate("window.elmx.demo=0"); g.wait_for_timeout(700)
    assert g.is_visible('#cnext') and g.inner_text('#cnext') == 'Your turn: Your name' and not g.is_visible('#ccq'), g.inner_text('#cnext')
    assert 'Your Elmer, SP9ELM (STAN), lives here' in g.inner_text('#tuned'), g.inner_text('#tuned')
    g.click('#cnext'); g.wait_for_timeout(100); assert calls()[-1] == ['sked', 5]
    g.wait_for_timeout(700); assert g.inner_text('#cnext') == 'Next step: Your first QSO', 'at 7028 the main button is the next step'
    g.click('#cnext'); g.wait_for_timeout(100); assert g.is_visible('#cstep') and g.inner_text('#csteptitle') == 'Step 4 \u00b7 Your first QSO'
    g.click('#cstepback'); assert g.is_visible('#cunits') and not g.is_visible('#cstep'); g.click('#clesson')
    # At 7028: no pile-up on top of him, and Settings start with his section (Meaning, the slow corner).
    g.evaluate("window.live={on:false,canAnswer:false,canCall:true,tx:7028,summary:''}"); g.wait_for_timeout(700)
    assert not g.is_visible('#cpile') and not g.is_visible('#stset') and g.is_visible('#dmean'), 'at the Elmer: Meaning, no pile-up'
    g.click('nav button[data-t=settings]'); g.wait_for_timeout(100)
    assert g.evaluate("document.querySelector('#settings > .set-sec').id") == 's-elmer' and g.evaluate("document.getElementById('s-station').open"), 'first, but the open section stays'
    g.evaluate("document.querySelectorAll('details.set-sec').forEach(d=>d.open=false)"); g.click('nav button[data-t=band]'); g.click('nav button[data-t=settings]'); g.wait_for_timeout(100)
    assert g.evaluate("document.getElementById('s-elmer').open"), 'with none open, his section opens'
    g.evaluate("document.querySelectorAll('details.set-sec').forEach(d=>d.open=d.id==='s-station')"); g.wait_for_timeout(100)
    assert g.locator('#s-elmer .seg[data-k=meaning]').count() == 1 and g.locator('#s-elmer .seg[data-k=slowCorner]').count() == 1 and g.locator('#s-band .seg[data-k=slowCorner]').count() == 0
    g.locator('#s-elmer').screenshot(path='out_test/ui_set_elmer.png')
    g.click('nav button[data-t=band]'); g.wait_for_timeout(100)
    g.evaluate("window.dialV=7020"); g.wait_for_timeout(700)
    # During a step: Morse only. No hint, no suggestion; the header names the step, the dots how far it is.
    g.evaluate("window.live={on:true,sked:7,skedTitle:'Name and QTH',skedNow:'your QTH',skedGot:2,skedAll:3,meaning:'Thanks for the call · your report 579',call:'SP9ELM',stage:2,done:false,sending:false,khz:7028,tx:7028,hint:'Should not show',suggest:'SP9ELM DE SP0CWN',lines:['SP9ELM: SP0CWN DE SP9ELM TNX FER CALL'],partial:'',canAnswer:false,canCall:false}"); g.wait_for_timeout(700)
    assert g.inner_text('#ccall') == 'Step 7 \u00b7 Name and QTH', g.inner_text('#ccall')
    assert g.evaluate("(()=>{const t=document.getElementById('ctools');return t.scrollWidth<=t.clientWidth&&[...t.children].every(b=>b.scrollWidth<=b.clientWidth)})()"), 'the five tools fit'
    assert g.locator('#cdots i').count() == 3 and g.locator('#cdots i.on').count() == 2
    assert not g.is_visible('#chint') and not g.is_visible('#csug') and g.is_visible('#cmean') and g.locator('#ctrans .mean').count() == 0
    assert g.is_visible('#thelp'); g.click('#thelp'); assert calls()[-1] == ['send', '?']
    g.click('#cmean'); g.wait_for_timeout(700); assert calls()[-1] == ['set', 'meaning', 1] and 'your report 579' in g.inner_text('#ctrans .mean'), calls()[-3:]
    g.screenshot(path='out_test/ui_sked_contact.png')
    g.click('#cmean'); g.wait_for_timeout(700); assert g.locator('#ctrans .mean').count() == 0
    g.locator('#cbox').screenshot(path='out_test/ui_sked.png')
    # A lesson of words: Morse only like a step; the header names it, the dots count its words; what you type goes as it is.
    g.evaluate("window.live={on:true,words:6,wordsTitle:'QTH',skedGot:1,skedAll:2,meaning:'Q CODE QTH MEANS MY location',call:'SP9ELM',stage:2,done:false,sending:false,khz:7028,tx:7028,hint:'',suggest:'',lines:['SP9ELM: Q CODE QTH MEANS MY LOCATION <BT> PSE SEND QTH K'],partial:'',canAnswer:false,canCall:false}"); g.wait_for_timeout(700)
    assert g.inner_text('#ccall') == 'Learn \u00b7 QTH' and g.locator('#cdots i').count() == 2 and g.locator('#cdots i.on').count() == 1, g.inner_text('#ccall')
    assert not g.is_visible('#chint') and not g.is_visible('#csug') and g.is_visible('#thelp')
    g.evaluate("document.querySelector('#ctabs button[data-m=b]').click()"); g.wait_for_timeout(700)
    # AGN?, QRS and ? Help are in the row above, so a lesson of words has no pieces to tap: you type the word.
    assert not g.is_visible('#ctype .chips.tell') and not g.is_visible('#ctype .chips.ask') and not g.is_visible('#ctype .chips.say')
    assert g.get_attribute('#ctext', 'placeholder') == 'Type what to send' and g.is_visible('#tagn') and g.is_visible('#tqrs') and g.is_visible('#thelp')
    g.evaluate("document.querySelector('#ctabs button[data-m=t]').click()"); g.wait_for_timeout(100)
    g.fill('#ctext', 'QTH'); g.click('#csend'); assert calls()[-1] == ['send', 'QTH'], calls()[-1]
    g.screenshot(path='out_test/ui_words_contact.png')
    g.evaluate("window.dialV=7028;window.live={on:false,canAnswer:false,canCall:false,tx:7028,summary:'Learn QTH with SP9ELM: done, every word right the first time. Next: Your QTH.',skedAfter:0,wordsAfter:6,skedNext:6,skedNextWords:0,skedNextTitle:'Your QTH'}"); g.wait_for_timeout(700)
    assert g.is_visible('#cagain') and 'Learn QTH' in g.inner_text('#csumt') and g.inner_text('#cnext') == 'Next step: Your QTH', g.inner_text('#cnext')
    g.click('#cagain'); assert calls()[-1] == ['learn', 6], calls()[-1]
    g.evaluate("window.live={on:false,canAnswer:false,canCall:false,tx:7028,summary:'Your first QSO with SP9ELM: done. Next: Your name.',skedAfter:4,wordsAfter:0,skedNext:5,skedNextWords:5,skedNextTitle:'Your name',skedNextWordsTitle:'HR and your name'}"); g.wait_for_timeout(700)
    assert g.inner_text('#cnext') == 'Next: learn HR and your name', g.inner_text('#cnext')
    g.click('#cnext'); g.wait_for_timeout(100); assert g.is_visible('#cstep') and g.inner_text('#csteptitle') == 'Learn \u00b7 HR and your name'
    g.click('#cstepback'); g.click('#clesson')
    # Your place: a card that is not your next offers Continue from here; then it says you continue from it.
    g.click('#clesson'); g.wait_for_timeout(100); g.locator('#cunits .lsn:not(.learn)').nth(1).click(); g.wait_for_timeout(100)
    assert g.inner_text('#csteptitle').startswith('Step 2') and g.is_visible('#cstepnext') and not g.is_visible('#cstepnow'), g.inner_text('#csteptitle')
    g.click('#cstepnext'); g.wait_for_timeout(100)
    assert calls()[-1] == ['skedGo', 2] and not g.is_visible('#cstepnext') and g.inner_text('#cstepnow') == 'Your place: you continue from here.', calls()[-1]
    g.locator('#cstep').screenshot(path='out_test/ui_place.png')
    g.click('#cstepback'); assert g.locator('#cunits .lsn:not(.learn)').nth(1).locator('.badge').count() == 1 or 'Next' in g.locator('#cunits .lsn:not(.learn)').nth(1).inner_text()
    g.locator('#cunits .lsn.learn').nth(2).click(); g.wait_for_timeout(100); g.click('#cstepnext'); assert calls()[-1] == ['skedGo', 103], calls()[-1]
    g.evaluate("SK.next=4;SK.nextWords=0;skedData=null"); g.click('#cstepback'); g.click('#clesson')
    # His CQ in the filter: the answer button answers him for the next sked.
    g.evaluate("window.live={on:false,canAnswer:true,elmerCq:true,canCall:false,tx:7028,summary:'Saying goodbye with SP9ELM: done, all without help. Next: Your first QSO.',skedAfter:3,skedNext:4,skedNextTitle:'Your first QSO'}"); g.wait_for_timeout(700)
    assert g.inner_text('#cans') == 'Answer SP9ELM \u00b7 sked' and 'Saying goodbye with SP9ELM: done' in g.inner_text('#csum')
    assert g.is_visible('#cagain') and g.locator('#csum').bounding_box()['y'] < g.locator('#cans').bounding_box()['y'], 'the result above the main button'
    g.screenshot(path='out_test/ui_after.png')
    g.click('#cagain'); assert calls()[-1] == ['sked', 3]
    g.evaluate("window.live={on:false,canAnswer:false,canCall:false,tx:7028,summary:'Your name with SP9ELM ended early. That is fine: he is on 7028 any time.',skedAfter:5,skedNext:5,skedNextTitle:'Your name'}"); g.wait_for_timeout(700)
    assert g.is_visible('#cagain') and 'ended early' in g.inner_text('#csumt')
    g.evaluate("window.live={on:false,canAnswer:true,elmerCq:true,canCall:false,tx:7028,summary:''}"); g.wait_for_timeout(700)
    g.click('#cans'); g.wait_for_timeout(100); assert calls()[-1] == ['answer'], calls()[-1]
    # A drill still starts on the dial.
    g.evaluate("window.live={on:false,canAnswer:false,canCall:true,tx:7026,summary:''}"); g.wait_for_timeout(700)
    g.click('#clesson'); g.evaluate("document.getElementById('cdrillsf').open=true"); g.locator('#cdrills .lsn').nth(2).click(); g.wait_for_timeout(100); assert calls()[-1] == ['lesson', 2]
    g.evaluate("window.live={on:true,lesson:2,item:2,items:8,call:'K1ABC',stage:2,done:false,sending:false,khz:7026,tx:7026,hint:'Send back what you hear, then wait.',suggest:'',lines:['K1ABC: TNX FER CALL'],partial:'',canAnswer:false,canCall:false}"); g.wait_for_timeout(700)
    assert g.inner_text('#ccall') == 'Drill \u00b7 Expressions \u00b7 3 of 8', g.inner_text('#ccall')
    assert g.is_visible('#chint') and 'Send back' in g.inner_text('#chint') and not g.is_visible('#csug') and g.is_visible('#thelp')
    g.evaluate("window.live={on:false,canAnswer:false,canCall:true,tx:7026,summary:''}"); g.wait_for_timeout(700)
    # The band plan on the waterfall: the fixed stations' calls, the Elmer in gold, the slow corner as a bar.
    assert g.locator('#plan span').count() == 6 and g.locator('#plan span.me').inner_text() == 'SP9ELM' and g.locator('#plan s').count() == 2 and g.locator('#plan u').count() == 3
    # The band plan's names only where there is room: QRP (the plan's own) always, and no two shown names touch.
    def plan_names():
        return g.evaluate("[...document.querySelectorAll('#plan s small,#plan u small')].filter(e=>e.offsetParent&&getComputedStyle(e).display!=='none').map(e=>{const r=e.getBoundingClientRect();return [e.textContent,r.left,r.right,e.parentElement.tagName]})")
    def apart(boxes):
        return all(a[3] != b[3] or a[1] >= b[2] or b[1] >= a[2] for i, a in enumerate(boxes) for b in boxes[:i])
    shown = plan_names(); assert 'QRP' in [x[0] for x in shown] and 'SLOW CW' in [x[0] for x in shown] and apart(shown), shown
    g.locator('#fall').screenshot(path='out_test/ui_plan.png')
    # The bands: the chip opens a row of seven with their words; a band moves the receiver, and the dial, scale and plan follow it.
    assert g.inner_text('#bhf') == '40 m' and not g.is_visible('#hfrow')
    g.click('#bhf'); assert g.is_visible('#hfrow') and g.locator('#hfrow button').count() == 7 and g.locator('#hfrow button.on').inner_text().startswith('40 m')
    assert g.locator('#hfrow small.hot').count() == 3, g.locator('#hfrow small.hot').count()
    g.locator('#hfrow button').nth(2).click(); assert calls()[-1] == ['hf', 2] and not g.is_visible('#hfrow')
    g.evaluate("window.hfV=2;window.bLow=14000;window.bHigh=14101;window.dialV=14100;window.planV={st:[],slow:null,seg:[{lo:14000,hi:14025,c:'DX',p:3,g:'dx'},{lo:14030,hi:14052,c:'RAGCHEW',p:2,g:'chat'},{lo:14055,hi:14055,c:'QRS',p:4,g:'slow'},{lo:14060,hi:14060,c:'QRP',p:5,g:'qrp'},{lo:14070,hi:14099,c:'DIGITAL',p:1,g:'digi'},{lo:14100,hi:14100,c:'BEACONS',p:4,g:'beacon'}]};S.zoom=0;S.span=0"); g.wait_for_timeout(700)
    assert g.inner_text('#bhf') == '20 m' and g.inner_text('#khz') == '14 100.00', g.inner_text('#khz')
    assert g.inner_text('#scale').replace('\n', ' ').startswith('14 000'), g.inner_text('#scale')
    assert 'NCDXF' in g.inner_text('#tuned') and g.locator('#plan span').count() == 0 and g.locator('#plan s').count() == 3, g.inner_text('#tuned')
    g.locator('#fall').screenshot(path='out_test/ui_plan20.png')
    # A long press on the knob opens the bands too, without tuning; in a contact the band chip is hidden.
    k = g.locator('#knob').bounding_box(); g.mouse.move(k['x'] + k['width'] / 2, k['y'] + 20); g.mouse.down(); g.wait_for_timeout(750); g.mouse.up()
    assert g.is_visible('#hfrow') and calls()[-1] == ['tick'], calls()[-3:]
    g.screenshot(path='out_test/ui_bands.png')
    g.click('#bhf'); assert not g.is_visible('#hfrow')
    # 2 m: six digits still fit the knob.
    g.evaluate("window.hfV=6;window.bLow=144000;window.bHigh=144150;window.dialV=144050;window.planV={st:[],slow:null,seg:[{lo:144000,hi:144025,c:'SAT',p:1,g:'digi'},{lo:144050,hi:144050,c:'CALL',p:5,g:'call'},{lo:144100,hi:144100,c:'MS',p:4,g:'ms'},{lo:144110,hi:144150,c:'EME',p:2,g:'digi'}]}"); g.wait_for_timeout(700)
    assert g.inner_text('#khz') == '144 050.00' and g.evaluate("(()=>{const r=document.createRange();r.selectNodeContents($('khz'));return r.getBoundingClientRect().width<=$('knob').clientWidth-24})()") and 'calling frequency' in g.inner_text('#tuned'), g.inner_text('#tuned')
    g.locator('#band .panel').screenshot(path='out_test/ui_knob2m.png')
    g.evaluate("window.hfV=1;window.bLow=7000;window.bHigh=7040;window.dialV=7020;window.planV=null"); g.wait_for_timeout(700)
    assert g.inner_text('#bhf') == '40 m' and g.inner_text('#khz') == '7 020.00'
    # Call CQ: the contact opens and waits for your own CQ; the buttons offer only CQ, which fills in his suggestion.
    g.evaluate("window.dialV=7015;window.live={on:true,cqWait:true,call:'',stage:0,done:false,sending:false,khz:7015,tx:7015,hint:'Send your CQ when you are ready.',suggest:'CQ CQ CQ DE SP0CWN SP0CWN K',lines:[],partial:''}"); g.wait_for_timeout(700)
    assert g.inner_text('#ccall') == 'Calling CQ \u00b7 send it when ready', g.inner_text('#ccall')
    assert not g.is_visible('#tagn') and not g.is_visible('#tqrs') and not g.is_visible('#cmean') and g.inner_text('#csugt') == 'CQ CQ CQ DE SP0CWN SP0CWN K'
    prev = g.evaluate("tabOn()"); g.evaluate("document.querySelector('#ctabs button[data-m=b]').click()"); g.wait_for_timeout(700)
    shown = [x.inner_text() for x in g.locator('#ctype .chips.say [data-f]').all() if x.is_visible()]
    assert not g.is_visible('#ctype .chips.tell') and not g.is_visible('#ctype .chips.ask') and shown == ['CQ'], shown
    g.click('#ctype [data-f=call]'); assert g.input_value('#ctext') == 'CQ CQ CQ DE SP0CWN SP0CWN K', g.input_value('#ctext')
    g.click('#csend'); assert calls()[-1] == ['send', 'CQ CQ CQ DE SP0CWN SP0CWN K'], calls()[-1]
    g.locator('#cbox').screenshot(path='out_test/ui_cqwait.png')
    g.evaluate("document.querySelector('#ctabs button[data-m=%s]').click()" % prev)
    # Pile-up: on a clear spot the Pile-up button offers three kinds; the card counts the contacts and shows the hint.
    g.evaluate("window.live={on:false,canAnswer:false,canCall:true,tx:7026,summary:''}"); g.wait_for_timeout(700)
    assert g.is_visible('#cpile') and not g.is_visible('#cpiles') and g.is_visible('#ccq')
    g.click('#cpile'); assert g.is_visible('#cpiles') and g.inner_text('#cpiles').split() == ['Park','Summit','Rare','DX']
    g.click('#cpiles button[data-k="0"]'); g.wait_for_timeout(100)
    assert calls()[-1] == ['pileup',0] and 'Pile-up as a park activator \u00b7 0 worked' in g.inner_text('#ccall'), g.inner_text('#ccall')
    assert g.is_visible('#chint') and '3 stations are calling' in g.inner_text('#chint') and not g.is_visible('#cnet') and not g.is_visible('#csplit')
    assert 'F5XY F5XY' in g.inner_text('#ctrans .th >> nth=1') and g.inner_text('#csugt') == 'DL1ABC 5NN'
    g.locator('#cbox').screenshot(path='out_test/ui_pile.png')
    g.click('#cend'); g.click('#cend'); g.wait_for_timeout(100)
    # Emergency: a third quiet chip; it lists four scenarios, closes the pile-up kinds, and a Start opens the net with its own header.
    g.evaluate("window.live={on:false,canAnswer:false,canCall:true,tx:7026,summary:''}"); g.wait_for_timeout(700)
    g.click('#cpile'); assert g.is_visible('#cpiles'); g.click('#cem'); assert g.is_visible('#cems') and not g.is_visible('#cpiles')
    assert g.locator('#cemlist .ci').count() == 4 and 'War relief' in g.inner_text('#cemlist') and 'EXERCISE' in g.inner_text('#cems')
    g.locator('#cbox').screenshot(path='out_test/ui_emcomm_list.png')
    g.click('#cemlist .ci >> nth=0 >> button'); g.wait_for_timeout(800)
    assert calls()[-1] == ['emcomm',0] and not g.is_visible('#cems') and g.inner_text('#ccall') == 'Emergency net \u00b7 Flood \u00b7 check-ins', g.inner_text('#ccall')
    assert g.inner_text('#csugt') == 'DE SP0CWN SP0CWN GLUCHOLAZY QTC 1 K' and 'GLUCHOLAZY' in g.inner_text('#chint')
    g.evaluate("live.emergency=true;window.live=live"); g.wait_for_timeout(700); assert g.inner_text('#ccall').endswith('EMERGENCY TRAFFIC')
    g.locator('#cbox').screenshot(path='out_test/ui_emcomm.png')
    g.click('#cend'); g.click('#cend'); g.wait_for_timeout(100)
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
    g.click('#cend'); g.click('#cend'); g.wait_for_timeout(100)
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
    g.click('.hq[data-help=band]'); assert 'Your Elmer and the skeds' in g.inner_text('#helpb') and 'Hear it first' in g.inner_text('#helpb')
    g.screenshot(path='out_test/ui_help.png'); g.click('#helpx')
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
    # Free books: Gutenberg by default; Find lists them with their authors; Get downloads it and it becomes the story.
    assert 'Gutenberg' in g.inner_text('#bsrc button.on') and g.inner_text('#sadd') == 'Add a file (.txt, .epub)'
    g.fill('#bq', 'quo vadis'); g.click('#bfind'); assert calls()[-1] == ['bookSearch','pg','quo vadis']; g.wait_for_timeout(150)
    assert g.locator('#bres .ci').count() == 2 and 'Henryk Sienkiewicz' in g.inner_text('#bres')
    g.locator('#s-story').screenshot(path='out_test/ui_books.png')
    g.click('#bres .ci >> nth=0 >> button'); assert calls()[-1] == ['bookGet','pg','2853','Quo Vadis','Henryk Sienkiewicz'] and 'Downloading Quo Vadis' in g.inner_text('#bres')
    g.wait_for_timeout(150); assert g.inner_text('#bres') == '' and g.inner_text('#sterr') == ''
    g.click('#bsrc button[data-s=wl]'); g.fill('#bq', 'nothing'); g.press('#bq', 'Enter'); assert calls()[-1] == ['bookSearch','wl','nothing']
    g.wait_for_timeout(150); assert g.inner_text('#bres') == 'No books found.'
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
