import {groupSearches,searchURL,isMonitored,safeListing,siteFor,groupKey} from './core.js';
import {areaFor,DEFAULT_AREA,getIndex} from './geo.js';
import {applyTheme} from './profile.js';
import {collectResultSets,prepareResults,filterPrepared} from './results-model.js';
const $=id=>document.getElementById(id),send=msg=>chrome.runtime.sendMessage(msg);
const el=(tag,cls,text)=>{const e=document.createElement(tag);if(cls)e.className=cls;if(text!==undefined)e.textContent=text;return e;};
const params=new URLSearchParams(location.search);
let group=params.get('group')||'',mode=params.get('mode')==='new'?'new':'all',page=0,state=null,area=areaFor(DEFAULT_AREA,null),areaSignature=null,renderTimer,refreshSeq=0,selectedHiBid=[],initialFocus=params.get("focus")==="hibid";
const PAGE_SIZE=24;
let resultCache=null,filterTimer,lastDrawKey=null,filteredCache=null,dataKey=0,dataSignature=null;
function msg(text,error=false){$('message').textContent=text;$('message').className=error?'error':'';}
async function action(data,success){try{const r=await send(data);if(!r?.ok)throw Error(r?.error||"Extension unavailable");msg(success||'');await refresh();}catch(e){msg(e.message,true);}}
function photo(imgUrl,title){$('largePhoto').src=imgUrl;$('largePhoto').alt=title;$('photoTitle').textContent=title;$('photoDialog').showModal();}
$('closePhoto').onclick=()=>$('photoDialog').close();
$('photoDialog').addEventListener('close',()=>$('largePhoto').removeAttribute('src'));
function card(x){
  const c=el('article','listing');
  if(x.imageUrl){
    const b=el('button','photo'),im=el('img');im.alt=x.title;im.loading='lazy';im.decoding='async';im.referrerPolicy='no-referrer';im.src=x.imageUrl;b.setAttribute('aria-label','Enlarge photo: '+x.title);
    im.onerror=()=>b.replaceWith(el('div','no-photo','Photo unavailable'));b.onclick=()=>photo(x.imageUrl,x.title);b.append(im,el('span','zoom','Enlarge'));c.append(b);
  }else c.append(el('div','no-photo','Photo unavailable'));
  const body=el('div','listing-main'),chips=el('div','chips');chips.append(el('span','badge',x.site));if(x.isNew)chips.append(el('span','badge new','New'));body.append(chips,el('h3','',x.title));
  const info=el('div','info');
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
  const filterKey=JSON.stringify([dataKey,group,areaSignature,mode,sort,region,$('site').value,$('filter').value]);
  if(!filteredCache||filteredCache.key!==filterKey)filteredCache={key:filterKey,value:filterPrepared(chosen,{region,sort,site:$('site').value,query:$('filter').value})};
  const {rows,outside,unknown}=filteredCache.value;
  const n=rows.length,max=Math.max(1,Math.ceil(n/PAGE_SIZE));page=Math.min(page,max-1);
  $('summary').textContent=n+' '+(n===1?'match':'matches')+' shown'+(area.enabled&&region==='near'?' · '+outside+' outside · '+unknown+' unknown':'')+(state.queue.length?' · Checking '+state.queue.length+' queued searches':'');
  $('pagination').hidden=max===1;$('prev').disabled=page===0;$('next').disabled=page>=max-1;$('pageText').textContent='Page '+(page+1)+' of '+max;
  const view=$('results'),drawKey=JSON.stringify([dataKey,group,areaSignature,mode,sort,region,$('site').value,$('filter').value,page]);if(drawKey===lastDrawKey)return;lastDrawKey=drawKey;view.replaceChildren();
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
  selectedHiBid=state.searches.filter(s=>siteFor(s.url)==="hibid"&&searchURL(s.url)&&(!group||groupSearches([s])[0].id===group));
  const reviewed=selectedHiBid.filter(s=>s.hiBidReviewedAt).length;
  $('hibidPanel').hidden=!selectedHiBid.length&&!initialFocus;
  $('reviewProgress').textContent=selectedHiBid.length?reviewed+' of '+selectedHiBid.length+' marked reviewed':'No HiBid searches saved. Add a search from the extension.';
  $('resetReviews').disabled=!reviewed;$('nextReview').disabled=!selectedHiBid.some(s=>!s.hiBidReviewedAt);
  $('hibidLinks').replaceChildren();
  for(const s of selectedHiBid){
    const row=el('div','review-row'),label=el('div','review-label');label.append(el('strong','',s.name),el('span','',s.hiBidReviewedAt?'Reviewed '+new Date(s.hiBidReviewedAt).toLocaleDateString():'Not reviewed'));
    const open=el('button','review-open','Open search');open.onclick=()=>action({type:'openHiBid',id:s.id});
    const toggle=el('button','review-toggle',s.hiBidReviewedAt?'Undo reviewed':'Mark reviewed');toggle.onclick=()=>action({type:'reviewHiBid',id:s.id,reviewed:!s.hiBidReviewedAt});
    row.append(label,open,toggle);$('hibidLinks').append(row);
  }
  $('refresh').disabled=state.equipBlocked||!!state.queue.length||!state.searches.some(s=>isMonitored(s.url)&&(!group||groupSearches([s])[0].id===group));
  if(state.equipBlocked)msg('Equip-Bid reported restricted access. Automatic checks have stopped. Existing results remain.',true);
  draw();
  if(initialFocus){initialFocus=false;$('hibidPanel').scrollIntoView({block:"start",behavior:"smooth"});}
}
$('group').onchange=()=>{group=$('group').value;page=0;refresh().catch(e=>msg(e.message,true));};
for(const id of ['site','sort','region','filter'])$(id).addEventListener(id==='filter'?'input':'change',()=>{page=0;clearTimeout(filterTimer);if(id==='filter')filterTimer=setTimeout(draw,160);else draw();if(id==='sort')chrome.storage.local.set({resultsSort:$('sort').value});});
$('allMode').onclick=()=>{mode='all';page=0;draw();};$('newMode').onclick=()=>{mode='new';page=0;draw();};
$('prev').onclick=()=>{page--;draw();window.scrollTo(0,0);};$('next').onclick=()=>{page++;draw();window.scrollTo(0,0);};
$('clear').onclick=()=>{if(confirm('Clear all new-match indicators for '+(group?'this search':'all searches')+'? Saved results remain.'))action(group?{type:'clear',groupId:group}:{type:'clearAll'},'New matches cleared.');};
$('nextReview').onclick=()=>{const next=selectedHiBid.find(s=>!s.hiBidReviewedAt);if(next)action({type:'openHiBid',id:next.id});};
$('resetReviews').onclick=()=>{if(confirm('Clear review marks for these HiBid searches? Saved searches remain.'))action({type:'resetHiBidReviews',groupId:group||undefined},'Review marks cleared.');};
$('refresh').onclick=()=>action({type:'check',groupId:group||undefined},'Equip-Bid checks queued.');
$('areaForm').onsubmit=e=>{e.preventDefault();action({type:'settings',area:{enabled:$('areaEnabled').checked,zip:$('zip').value,miles:Number($('miles').value)}},'Search area saved.');};
chrome.storage.onChanged.addListener((_,namespace)=>{if(namespace==='local'){clearTimeout(renderTimer);renderTimer=setTimeout(()=>refresh().catch(e=>msg(e.message,true)),400);}});
(async()=>{const {resultsSort}=await chrome.storage.local.get('resultsSort');if(['house','nearest','title'].includes(resultsSort))$('sort').value=resultsSort;await refresh();})().catch(e=>msg(e.message,true));

matchMedia("(prefers-color-scheme: dark)").addEventListener("change",()=>applyTheme(state?.theme));
