'use strict';
const $=id=>document.getElementById(id);
const text=(id,msg)=>{$(id).textContent=msg};
const show=(id,v)=>{$(id).hidden=!v};
const el=(tag,msg,cls)=>{
  const item=document.createElement(tag);
  if(msg!=null)item.textContent=msg;
  if(cls)item.className=cls;
  return item;
};

const value=id=>$(id).value;
const displayTime=ms=>new Date(ms).toISOString().slice(0,19).replace('T',' ');
const storageKey='dispatch.pending.v1';
let dark=false,pending=null;
try{
  dark=localStorage.dark==='true';
  pending=JSON.parse(sessionStorage.getItem(storageKey));
}catch{}
function theme(d){
  document.body.classList.toggle('dark',d);
  text('theme',d?'Light mode':'Dark mode');
}
theme(location.hash==='#dark'||(!location.hash&&dark));
$('theme').onclick=()=>{
  const d=!document.body.classList.contains('dark');
  theme(d);
  try{localStorage.dark=String(d)}catch{}
};
let feed=null,paused=false,submitting=false,offline=false,dirty=false;
let offset=0,rows=[],selected=null,revision=0,refreshing=false,last='',inboxFingerprint='';
function message(msg=''){
  text('error',msg);
  show('error',!!msg);
}
async function request(path,body){
  const options=body?{method:'POST',headers:{'X-Lab':'local','Content-Type':'application/json'},body:JSON.stringify(body)}:{};
  const r=await fetch('/api/'+path,{...options,cache:'no-store',signal:AbortSignal.timeout(15000)});
  if(!r.ok){
    const e=Error(r.status===409?'Conflict. Check that delivery is DEAD and the channel is enabled. For a new message use a unique event ID.':'Check the item, delivery settings and UTC hours.');
    e.status=r.status;
    throw e;
  }
  return r.json();
}
function controls(){
  const locked=offline||submitting||!feed||!!pending;
  $('submit').disabled=locked;
  $('save').disabled=locked;
  $('retry').disabled=submitting;
  for(const b of document.querySelectorAll('.redrive'))b.disabled=locked||!feed.preferences[b.dataset.channel.toLowerCase()];
  for(const id of ['status','refresh','clear','pause'])$(id).disabled=submitting;
  $('previous').disabled=submitting||offset===0;
  $('next').disabled=submitting||!feed||offset+100>=feed.matching;
  show('retry',!!pending);
  show('uncertain',!!pending);
  if(pending)text('uncertain','Outcome unknown. Retry the original '+pending.path+' request to recover its receipt safely.');
}
function remember(command){
  pending=command;
  try{
    if(command)sessionStorage.setItem(storageKey,JSON.stringify(command));
    else sessionStorage.removeItem(storageKey);
  }catch{}
}
async function submit(path,body){
  if(submitting)return;
  submitting=true;
  revision++;
  message();
  text('notice','Sending…');
  controls();
  const write=path!=='preferences';
  if(write)remember({path,body});
  try{
    const response=await request(path,body);
    if(write)remember(null);
    if(path==='preferences')dirty=false;
    text('notice',response.applied===false?'Already recorded. No duplicate.':{
      preferences:'Preferences saved.',events:'Event queued.',redrive:'Channel requeued.'
    }[path]);
    if(path==='events'){offset=0;$('status').value='';$('search').value='';$('channel').value=''}
  }catch(e){
    text('notice','');
    if([400,409,422].includes(e.status)){
      if(write)remember(null);
      message(e.message);
    }else if(!write)message('Could not confirm preferences. Review your settings and save again.');
  }finally{
    submitting=false;
    await refresh();
  }
}
function stamp(){
  text('stamp',(paused?'Updates paused':'Refresh every 1.5 seconds')+' · Last snapshot '+last+' UTC');
  text('pause',paused?'Resume updates':'Pause updates');
}
async function refresh(){
  if(submitting)return;
  const id=++revision;
  refreshing=true;
  try{
    const params=new URLSearchParams({offset});
    if(value('status'))params.set('status',value('status'));
    const state=await request('state?'+params);
    if(id!==revision)return;
    const d=state.delivery;
    if(offset && offset>=d.matching){offset=0;return refresh()}
    feed=d;
    offline=false;
    show('offline',false);
    text('health',(state.online?'Kafka online':'Kafka retrying')+' · '+d.pending+' queued');
    if(!dirty){
      for(const channel of ['email','sms'])$(channel).checked=d.preferences[channel];
      for(const hour of ['start','stop'])$(hour).value=d.preferences[hour];
      range();
    }
    last=new Date().toISOString().slice(11,19);
    stamp();stats();outcomes();historyRows();
  }catch{
    if(id!==revision)return;
    offline=true;
    show('offline',true);
    text('health','Disconnected');
  }finally{
    if(id===revision){refreshing=false;controls()}
  }
}
function stats(){
  const s=feed.stats;
  text('quiet',s.quiet?'Quiet now':'Outside quiet time');
  const labels={delivered:'Delivered',pending:'Pending',dead:'Dead',disabled:'Disabled'};
  $('stats').replaceChildren();
  $('distribution').replaceChildren();
  for(const [key,name] of Object.entries(labels)){
    const tile=el('div'),bar=el('span',null,key.toUpperCase());
    tile.append(el('dt',name),el('dd',s[key]));
    $('stats').append(tile);
    bar.style.width=(s.total?s[key]*100/s.total:0)+'%';
    $('distribution').append(bar);
  }
  const note=s.total+' channel outcomes · '+feed.pending+' unrouted events · '+s.attempts+' attempts · '+s.redrives+' redrives';
  if($('overview').textContent!==note)text('overview',note);
}
function row(id,values){
  const r=$(id).insertRow();
  for(const value of values){
    const c=r.insertCell();
    if(value instanceof Node)c.append(value);
    else c.textContent=value;
  }
}
function outcomes(){
  if(!feed)return;
  const channel=value('channel'),q=value('search').trim().toLowerCase();
  rows=feed.entries.filter(e=>(!channel||channel===e.channel)&&[e.id,e.reason,e.body].join(' ').toLowerCase().includes(q));
  const key=JSON.stringify(rows);
  if(key!==inboxFingerprint){
    inboxFingerprint=key;
    const focus=document.activeElement?.dataset.token;
    $('inbox').replaceChildren();
    for(const e of rows){
      const event=el('div',e.body),state=el('div'),actions=el('div',null,'group');
      event.append(el('small',e.id.slice(0,8)+(e.redriven?' · Redriven':'')));
      state.append(el('strong',e.status,e.status));
      if(e.status==='PENDING'){
        state.append(el('small',e.reason.replaceAll('_',' ')));
        if(e.readyAt!=null)state.append(el('small',displayTime(e.readyAt)));
      }else if(e.delivered!=null)state.append(el('small',displayTime(e.delivered)));
      const details=el('button','Details','details');
      details.dataset.token='details-'+e.id+'-'+e.channel;
      details.setAttribute('aria-label','Details for '+e.channel+' '+e.id.slice(0,8));
      details.onclick=()=>{selected=e;historyRows();$('attempt-title').focus()};
      actions.append(details);
      if(e.status==='DEAD'){
        const b=el('button','Redrive','redrive');
        b.dataset.channel=e.channel;
        b.dataset.token='retry-'+e.id+'-'+e.channel;
        b.setAttribute('aria-label','Redrive '+e.channel+' '+e.id.slice(0,8));
        b.onclick=()=>submit('redrive',{requestId:crypto.randomUUID(),id:e.id,channel:e.channel});
        actions.append(b);
        if(!feed.preferences[e.channel.toLowerCase()])actions.append(el('small','Enable this channel first.'));
      }
      row('inbox',[e.channel,event,state,e.attempts,actions]);
    }
    if(focus)Array.from($('inbox').querySelectorAll('button')).find(b=>b.dataset.token===focus)?.focus({preventScroll:true});
  }
  text('empty',rows.length?rows.length+' channel outcomes shown':feed.stats.total?'No matches. Try another filter or page.':'Queue an event to inspect local receipts.');
  text('page',(offset+1)+'–'+(offset+feed.entries.length)+' of '+feed.matching);
  show('pagination',feed.matching>100);
  $('export').disabled=!rows.length;
  controls();
}
function historyRows(){
  if(!feed)return;
  show('all',!!selected);
  const filter=a=>!selected||(selected.id===a.id&&selected.channel===a.channel);
  text('scope',(selected?selected.channel+' · '+selected.id+' · ':'')+'Each log shows matches from its 50 most recent records.');
  $('log').replaceChildren();
  $('redrives').replaceChildren();
  for(const a of feed.attempts.filter(filter))row('log',[displayTime(a.at_ms),a.id.slice(0,8),a.channel,a.result]);
  for(const a of feed.redrives.filter(filter))row('redrives',[displayTime(a.at_ms),a.id.slice(0,8),a.channel,a.attempts]);
  text('log-empty',$('log').rows.length?'':'No matching attempts in this window.');
  text('redrive-empty',$('redrives').rows.length?'':'No matching redrives in this window.');
}
function range(){
  const a=value('start'),b=value('stop');
  text('range',a===b?'Quiet time disabled. Equal hours turn it off.':
    Number(a)>Number(b)?'Quiet period crosses midnight. End hour is excluded.':'End hour is excluded. Equal hours disable quiet time.');
}
$('prefs').oninput=()=>{dirty=true;range()};
$('prefs').onsubmit=e=>{
  e.preventDefault();
  submit('preferences',{email:$('email').checked,sms:$('sms').checked,start:Number(value('start')),stop:Number(value('stop'))});
};
$('create').onsubmit=e=>{
  e.preventDefault();
  if(!value('item').trim())return message('Enter an item containing letters or numbers.');
  submit('events',{item:value('item').trim(),template:value('template'),fault:value('fault'),id:crypto.randomUUID()});
};
$('fault').onchange=()=>text('description',{
  NONE:'Normal delivery to each enabled channel.',
  ONCE:'The first attempt fails. A retry follows after two seconds.',
  ALWAYS:'Three failed attempts produce a DEAD record. Retries wait two and four seconds.'
}[value('fault')]);
$('fault').onchange();
$('retry').onclick=()=>submit(pending.path,pending.body);
$('refresh').onclick=refresh;
$('pause').onclick=()=>{
  paused=!paused;
  stamp();
  if(!paused)refresh();
};
$('status').onchange=()=>{offset=0;refresh()};
$('channel').onchange=$('search').oninput=outcomes;
$('clear').onclick=()=>{offset=0;$('search').value=$('channel').value=$('status').value='';refresh()};
$('previous').onclick=()=>{offset=Math.max(0,offset-100);refresh()};
$('next').onclick=()=>{offset+=100;refresh()};
$('all').onclick=()=>{selected=null;historyRows()};
$('export').onclick=()=>{
  const records=rows.map(e=>[e.id,e.channel,e.status,e.reason,e.attempts,e.readyAt??'',e.delivered??'',e.redriven].join(','));
  const csv=['event,channel,status,reason,attempts,ready_at_ms,delivered_ms,redriven',...records].join('\r\n')+'\r\n';
  const a=el('a');
  a.href=URL.createObjectURL(new Blob([csv],{type:'text/csv;charset=utf-8'}));
  a.download='dispatch-page-'+(offset/100+1)+'.csv';
  a.click();
  setTimeout(()=>URL.revokeObjectURL(a.href),30000);
};
controls();refresh();
setInterval(()=>{if(!paused&&!submitting&&!refreshing)refresh()},1500);

