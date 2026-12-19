import {bidText} from './listing-extras.js';
import {groupSearches,searchURL,isMonitored,safeListing,groupKey} from './core.js';
import {areaFor,DEFAULT_AREA,getIndex} from './geo.js';
import {applyTheme} from './profile.js';
import {collectResultSets,prepareResults,filterPrepared} from './results-model.js';
const $=id=>document.getElementById(id),send=msg=>chrome.runtime.sendMessage(msg);
const el=(tag,cls,text)=>{const e=document.createElement(tag);if(cls)e.className=cls;if(text!==undefined)e.textContent=text;return e;};
const params=new URLSearchParams(location.search);
let group=params.get('group')||'',mode=params.get('mode')==='new'?'new':'all',page=0,state=null,area=areaFor(DEFAULT_AREA,null),areaSignature=null,renderTimer,refreshSeq=0;
const PAGE_SIZE=24;
let resultCache=null,filterTimer,lastDrawKey=null,filteredCache=null,dataKey=0,dataSignature=null;
function msg(text,error=false){$('message').textContent=text;$('message').className=error?'error':'';}
async function action(data,success){try{const r=await send(data);if(!r?.ok)throw Error(r?.error||"Extension unavailable");msg(success||'');await refresh();}catch(e){msg(e.message,true);}}
function photo(imgUrl,title){$('largePhoto').src=imgUrl;$('largePhoto').alt=title;$('photoTitle').textContent=title;$('photoDialog').showModal();}
$('closePhoto').onclick=()=>$('photoDialog').close();
$('photoDialog').addEventListener('close',()=>$('largePhoto').removeAttribute('src'));
function photoTile(url,title,label,missing){
  const slot=el('div','photo-slot');slot.append(el('div','photo-label',label));
  if(url){
    const b=el('button','photo'),im=el('img');im.alt=title+' — '+label;im.loading='lazy';im.decoding='async';im.referrerPolicy='no-referrer';im.src=url;
    b.setAttribute('aria-label','Enlarge '+label+': '+title);
    im.onerror=()=>b.replaceWith(el('div','no-photo',missing));b.onclick=()=>photo(url,title+' — '+label);b.append(im,el('span','zoom','Enlarge'));slot.append(b);
  }else slot.append(el('div','no-photo',missing));
  return slot;
}
function card(x){
  const c=el('article','listing'),pair=el('div','photo-pair');
  pair.append(photoTile(x.imageUrl,x.title,'Main photo','Photo unavailable'),photoTile(x.lastAlbumImageUrl,x.title,'Last album photo','Not shown in search'));c.append(pair);
  const body=el('div','listing-main'),chips=el('div','chips');chips.append(el('span','badge',x.site));if(x.isNew)chips.append(el('span','badge new','New'));body.append(chips,el('h3','',x.title));
  const info=el('div','info');
  const bid=el('div','bid-value',x.currentBidCents===null?'Price unavailable':'Current bid: '+bidText(x.currentBidCents));
  body.append(bid);if(x.bidCheckedAt!==null)body.append(el('div','bid-time','Price checked '+new Date(x.bidCheckedAt).toLocaleString()));
  for(const [label,value] of [['Auction house',x.house||'Not listed'],['Location',x.location||'Not listed'],...(area.origin?[['Distance',x.distance===null?'Unknown':Math.round(x.distance)+' mi (estimated)']]:[])]){
    const row=el('span');row.append(el('strong','',label+': '),document.createTextNode(value));info.append(row);
  }
  body.append(info);
  const listing=safeListing(x.url,x.url);if(listing){const a=el('a','','View listing');a.href=listing.url;a.target='_blank';a.rel='noopener noreferrer';body.append(a);}
  c.append(body);return c;
}
function draw(){
  if(!state)return;
  const groups=groupSearches(state.searches),g=groups.find(x=>x.id===group);
  $('heading').textContent=g?g.name:'Auction results';
  $('allMode').setAttribute('aria-pressed',String(mode==='all'));$('newMode').setAttribute('aria-pressed',String(mode==='new'));
  if(!resultCache||resultCache.key!==dataKey||resultCache.group!==group||resultCache.area!==areaSignature){
    const sets=collectResultSets(state.searches,group);
    resultCache={key:dataKey,group,area:areaSignature,latest:prepareResults(sets.latest,area),unread:prepareResults(sets.unread,area)};
  }
  const {latest,unread}=resultCache;
  $('allMode').textContent='All results ('+latest.nearby+')';
  $('newMode').textContent='New ('+unread.nearby+')';
  $('clear').disabled=!unread.indexed.length;
  const chosen=mode==='new'?unread:latest;
  const sort=$('sort').value,region=$('region').value;
  const filterKey=JSON.stringify([dataKey,group,areaSignature,mode,sort,region,$('filter').value]);
  if(!filteredCache||filteredCache.key!==filterKey)filteredCache={key:filterKey,value:filterPrepared(chosen,{region,sort,query:$('filter').value})};
  const {rows,outside,unknown}=filteredCache.value;
  const n=rows.length,max=Math.max(1,Math.ceil(n/PAGE_SIZE));page=Math.min(page,max-1);
  $('summary').textContent=n+' '+(n===1?'match':'matches')+' shown'+(area.enabled&&region==='near'?' · '+outside+' outside · '+unknown+' unknown':'')+(state.queue.length?' · Checking '+state.queue.length+' queued searches':'');
  $('pagination').hidden=max===1;$('prev').disabled=page===0;$('next').disabled=page>=max-1;$('pageText').textContent='Page '+(page+1)+' of '+max;
  const view=$('results'),drawKey=JSON.stringify([dataKey,group,areaSignature,mode,sort,region,$('filter').value,page]);if(drawKey===lastDrawKey)return;lastDrawKey=drawKey;view.replaceChildren();
  if(!n){view.append(el('div','empty',chosen.indexed.length?'No results match the selected filters.':mode==='new'?'No new matches.':'No saved results yet. Check an Equip-Bid search first.'));return;}
  const counts=new Map();for(const x of rows){const key=x.house.toLowerCase();counts.set(key,(counts.get(key)||0)+1);}
  let currentKey=Symbol(),grid;
  for(const x of rows.slice(page*PAGE_SIZE,(page+1)*PAGE_SIZE)){
    const key=sort==='house'?x.house.toLowerCase():'all';
    if(key!==currentKey){
      currentKey=key;const section=el('section','group');
      if(sort==='house'){const h=el('div','group-head');h.append(el('h2','',x.house||'Auction house not listed'),el('span','group-count',counts.get(key)+' '+(counts.get(key)===1?'item':'items')));section.append(h);}
      grid=el('div','cards');section.append(grid);view.append(section);
    }
    grid.append(card(x));
  }
}
async function refresh(){
  const seq=++refreshSeq;const r=await send({type:'status'});if(!r?.ok)throw Error(r?.error||'Extension unavailable');
  const a={...DEFAULT_AREA,...r.area},sig=JSON.stringify(a);
  const index=a.zip?await getIndex():null;if(seq!==refreshSeq)return;state=r;applyTheme(r.theme);
  if(sig!==areaSignature){area=areaFor(a,index);areaSignature=sig;$('areaEnabled').checked=a.enabled;$('zip').value=a.zip;$('miles').value=a.miles;$('region').value=a.enabled?'near':'all';}
  $('regionLabel').hidden=!area.enabled;
  $('areaText').textContent=area.enabled?'Within '+area.miles+' miles of '+area.zip+(area.origin?' · '+area.origin.label:'')+' · straight-line estimates':'All locations';
  const groups=groupSearches(state.searches);const groupSelect=$('group');groupSelect.replaceChildren(new Option('All saved searches',''));for(const g of groups)groupSelect.append(new Option(g.name,g.id));
  if(group&&!groups.some(g=>g.id===group))group='';groupSelect.value=group;
  const signature=JSON.stringify(state.searches.filter(s=>isMonitored(s.url)&&(!group||groupKey(s)===group)).map(s=>[s.id,groupKey(s),s.url,s.latest||[],s.unread||[]]));
  if(signature!==dataSignature){dataSignature=signature;dataKey++;}
  $('refresh').disabled=state.equipBlocked||!!state.queue.length||!state.searches.some(s=>isMonitored(s.url)&&(!group||groupSearches([s])[0].id===group));
  if(state.equipBlocked)msg('Equip-Bid reported restricted access. Automatic checks have stopped. Existing results remain.',true);
  draw();
}
$('group').onchange=()=>{group=$('group').value;page=0;refresh().catch(e=>msg(e.message,true));};
for(const id of ['sort','region','filter'])$(id).addEventListener(id==='filter'?'input':'change',()=>{page=0;clearTimeout(filterTimer);if(id==='filter')filterTimer=setTimeout(draw,160);else draw();if(id==='sort')chrome.storage.local.set({resultsSort:$('sort').value});});
$('allMode').onclick=()=>{mode='all';page=0;draw();};$('newMode').onclick=()=>{mode='new';page=0;draw();};
$('prev').onclick=()=>{page--;draw();window.scrollTo(0,0);};$('next').onclick=()=>{page++;draw();window.scrollTo(0,0);};
$('clear').onclick=()=>{if(confirm('Clear all new-match indicators for '+(group?'this search':'all searches')+'? Saved results remain.'))action(group?{type:'clear',groupId:group}:{type:'clearAll'},'New matches cleared.');};
$('refresh').onclick=()=>action({type:'check',groupId:group||undefined},'Equip-Bid checks queued.');
$('areaForm').onsubmit=e=>{e.preventDefault();action({type:'settings',area:{enabled:$('areaEnabled').checked,zip:$('zip').value,miles:Number($('miles').value)}},'Search area saved.');};
chrome.storage.onChanged.addListener((_,namespace)=>{if(namespace==='local'){clearTimeout(renderTimer);renderTimer=setTimeout(()=>refresh().catch(e=>msg(e.message,true)),400);}});
(async()=>{const {resultsSort}=await chrome.storage.local.get('resultsSort');if(['house','nearest','title'].includes(resultsSort))$('sort').value=resultsSort;await refresh();})().catch(e=>msg(e.message,true));

matchMedia("(prefers-color-scheme: dark)").addEventListener("change",()=>applyTheme(state?.theme));
