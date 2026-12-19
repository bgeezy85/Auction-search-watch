import {searchURL,keywordURLs,searchName,safeListing,siteName,ordinaryGoods,groupSearches,isMonitored} from "./core.js";
import {reviewCandidates} from "./monitoring-review.js";
import {applyTheme,themeValue} from "./profile.js";
import {DEFAULT_AREA,areaFor,getIndex} from "./geo.js";
const $=id=>document.getElementById(id);
const send=msg=>chrome.runtime.sendMessage(msg);
let activeScreen="searches",state=null,refreshTimer,tabURL=null, busy=false,lastRender="",areaSignature="",refreshSeq=0,area=areaFor(DEFAULT_AREA,null);
let reviewOnToggle=false,reviewItems=[],reviewBusy=false;
const el=(tag,cls,text)=>{const e=document.createElement(tag);if(cls)e.className=cls;if(text!==undefined)e.textContent=text;return e;};
function message(text,error=false){$("message").textContent=text;$("message").className=error?"error":"";}
async function action(msg,success){
  try{const r=await send(msg);if(!r?.ok)throw Error(r?.error||"Extension could not respond.");if(success)message(success);await refresh();return true;}
  catch(e){message(e.message,true);return false;}
}
const btn=(title,callback,cls="")=>{const b=el("button",cls,title);b.type="button";b.addEventListener("click",callback);return b;};
function combinedMatches(group,key){
  const perSite=group.entries.map(s=>(s[key]||[]).map(item=>({item,source:s.url}))).map(items=>items.filter(({item,source})=>ordinaryGoods(item.title)&&safeListing(item.url,source)));
  if(key==="unread")return perSite.flat().sort((a,b)=>(b.item.discoveredAt||0)-(a.item.discoveredAt||0));
  const rows=[];for(let i=0;i<Math.max(0,...perSite.map(es=>es.length));i++)for(const es of perSite)if(es[i])rows.push(es[i]);
  return rows;
}
async function openResults(groupId="",mode="all"){
  if(activeScreen==="searches"){
    const card=[...$("list").children].find(x=>x.dataset.group===groupId);
    const position={filter:$("filter").value,scrollY:window.scrollY,group:groupId,offset:card?.getBoundingClientRect().top??0,addOpen:$("addSearch").open};
    try{await chrome.storage.session.set({resultsReturnView:position});}catch(e){console.warn("Unable to save scroll position",e);}
  }
  const url=new URL(chrome.runtime.getURL("results.html"));if(groupId)url.searchParams.set("group",groupId);url.searchParams.set("mode",mode);await chrome.tabs.create({url:url.href});
}
function showMonitoringReview(){
  if(reviewBusy||$("monitoringReview").open||!state?.enabled||state.equipBlocked)return;
  const includePreviouslyPaused=reviewOnToggle;reviewOnToggle=false;
  const candidates=reviewCandidates(state.searches,{includePreviouslyPaused});
  if(!candidates.length)return;
  reviewItems=candidates;
  const container=$("reviewChoices");container.replaceChildren();
  for(const item of candidates){
    const label=el("label"),box=el("input");box.type="checkbox";box.value=item.id;box.checked=false;
    label.append(box,document.createTextNode(item.name+(item.syncReviewPending?" · New sync":" · Previously paused")));container.append(label);
  }
  $("enableSelected").disabled=true;
  $("monitoringReview").showModal();
}
$("reviewChoices").addEventListener("change",()=>{$("enableSelected").disabled=!$("reviewChoices").querySelector("input:checked");});
async function finishReview(selectedIds){
  if(reviewBusy)return;reviewBusy=true;
  const ok=await action({type:"reviewMonitoring",offeredIds:reviewItems.map(s=>s.id),selectedIds});
  reviewBusy=false;
  if(ok){$("monitoringReview").close();reviewItems=[];await refresh();}else $("enableSelected").disabled=!$("reviewChoices").querySelector("input:checked");
}
$("keepPaused").onclick=()=>finishReview([]);
$("enableSelected").onclick=()=>finishReview([...$("reviewChoices").querySelectorAll("input:checked")].map(x=>x.value));
$("monitoringReview").addEventListener("cancel",e=>{e.preventDefault();finishReview([]);});
async function refresh(){
  const seq=++refreshSeq;const r=await send({type:"status"});if(!r?.ok||seq!==refreshSeq)return;
  state=r;applyTheme(r.theme);$("theme").value=themeValue(r.theme);
  const areaValue={...DEFAULT_AREA,...r.area};
  const nextArea=JSON.stringify(areaValue);
  if(nextArea!==areaSignature){const index=areaValue.zip?await getIndex():null;if(seq!==refreshSeq)return;areaSignature=nextArea;$("radiusEnabled").checked=areaValue.enabled;$("radiusZip").value=areaValue.zip;$("radiusMiles").value=areaValue.miles;area=areaFor(areaValue,index);}
  $("areaStatus").textContent=area.enabled?"Within "+area.miles+" miles of "+area.zip+" · estimated straight-line distance":"All locations";
  showMonitoringReview();
  const signature=JSON.stringify([r,$("filter").value]);if(signature===lastRender)return;lastRender=signature;
  $("enabled").checked=r.enabled;$("notifications").checked=r.notifications;$("interval").value=String(r.interval);
  const enabledCount=r.searches.filter(s=>!s.paused&&isMonitored(s.url)).length;
  const cannotCheck=r.queue.length>0||r.running||r.equipBlocked||!enabledCount;
  $("checkAll").disabled=cannotCheck;$("checkAllHome").disabled=cannotCheck;
  const checkHint=r.equipBlocked?"Equip-Bid access restricted":r.queue.length||r.running?"A check is already in progress":!enabledCount?"No enabled searches. Review paused searches first.":"Check enabled searches";
  $("checkAll").title=checkHint;$("checkAllHome").title=checkHint;
  $("runStatus").textContent=r.equipBlocked?"Equip-Bid access restricted. Automatic checks stopped.":r.queue.length?("Checking queue · "+r.queue.length+" site checks remaining"+(r.running?"":" (next batch soon)")):!r.enabled?"Automatic monitoring off · individual settings kept":!enabledCount?"Automatic monitoring on · no enabled searches":"Automatic monitoring on.";
  const groups=groupSearches(r.searches);
  if(!groups.length) $("addSearch").open=true;
  $("total").textContent=groups.length+" / 100";$("overviewTotal").textContent=groups.length;
  $("overviewNew").textContent=groups.reduce((n,g)=>n+combinedMatches(g,"unread").filter(({item})=>area.includes(item)).length,0);
  $("headerStatus").textContent=r.equipBlocked?"Equip-Bid access restricted":r.queue.length?"Checking "+r.queue.length+" searches":!r.enabled?"Automatic monitoring off":!enabledCount?"Monitoring on · no enabled searches":"Equip-Bid active";
  $("clearAllNew").disabled=!r.searches.some(s=>s.unread?.length);
  if(activeScreen!=="searches")return;
  const list=$("list");
  list.replaceChildren();
  if(!groups.length){list.append(el("div","empty","No saved searches yet. Add a keyword or save your current filters."));return;}
  for(const g of groups.filter(x=>(x.name+" "+x.entries.map(s=>siteName(s.url)).join(" ")).toLowerCase().includes($("filter").value.toLowerCase()))){
    const card=el("article","search");card.dataset.group=g.id;const head=el("div","search-head"),title=el("h3","",g.name);
    const sourceLabel="Equip-Bid";
    head.append(title,el("span","site",sourceLabel));
    const newCount=combinedMatches(g,"unread").filter(({item})=>area.includes(item)).length;
    const allCount=combinedMatches(g,"latest").filter(({item})=>area.includes(item)).length;
    if(newCount)head.append(el("span","new",newCount+" new"));
    card.append(head);
    for(const s of g.entries){
      let meta=siteName(s.url)+" · ";
      if(!isMonitored(s.url))meta+="Unsupported search";
      else if(s.paused)meta+=s.syncReviewPending?"Paused (new sync)":"Paused individually";
      else if(s.progress)meta+="Checking page "+s.progress.page+" · "+s.progress.count+" matches so far";
      else if(s.error)meta+=s.error;
      else if(s.lastChecked)meta+=s.lastCount+" checked"+(s.pages?" · "+s.pages+" pages":s.partial?" · previous partial scan":"")+" · "+new Date(s.lastChecked).toLocaleString();
      else meta+="Waiting for first check";
      card.append(el("p","meta"+(s.error?" error":""),meta));
    }
    const actions=el("div","search-actions");
    for(const s of g.entries)actions.append(btn(g.entries.length>1?"Open "+siteName(s.url):"Open",()=>{const url=searchURL(s.url);if(url&&isMonitored(url))chrome.tabs.create({url});},"primary"));
    const check=btn("Check",()=>action({type:"check",groupId:g.id},"Check queued."));check.disabled=r.equipBlocked||!g.entries.some(s=>!s.paused&&isMonitored(s.url))||g.entries.some(s=>r.queue.some(x=>x.id===s.id));
    actions.append(check,btn(g.paused?"Resume":"Pause",()=>action({type:"pause",groupId:g.id})),btn("Rename",()=>{const n=prompt("Search name",g.name);if(n?.trim())action({type:"rename",groupId:g.id,name:n});}),btn("Delete",()=>{if(confirm("Delete "+g.name+"?"))action({type:"delete",groupId:g.id},"Search removed.");},"danger"));
    if(g.entries.some(s=>s.unread?.length))actions.append(btn("Clear new",()=>action({type:"clear",groupId:g.id},"New-match indicator cleared."),"clear-new"));
    card.append(actions);
    const links=el("div","result-actions");
    links.append(btn("Results ("+allCount+")",()=>openResults(g.id,"all"),"primary"),btn("New ("+newCount+")",()=>openResults(g.id,"new")));
    card.append(links);
    list.append(card);
  }
}
async function add(urls,name){
  if(busy)return false;busy=true;
  try{return await action({type:"add",urls,name},"Search saved. Equip-Bid check queued when available.");}finally{busy=false;}
}
$("openDashboard").addEventListener("click",()=>openResults());
$("areaForm").addEventListener("submit",e=>{e.preventDefault();action({type:"settings",area:{enabled:$("radiusEnabled").checked,zip:$("radiusZip").value,miles:Number($("radiusMiles").value)}},"Search area saved.");});
$("savePage").addEventListener("click",async()=>{if(tabURL)await add([tabURL],searchName(tabURL));});
$("keywordForm").addEventListener("submit",async e=>{
  e.preventDefault();const k=$("keyword").value.trim();if(!k)return;
  const urls=keywordURLs(k,"equip");
  if(!urls.length){message("Enter a supported ordinary-goods keyword.",true);return;}
  if(await add(urls,k))$("keyword").value="";
});
$("clearAllNew").addEventListener("click",()=>{if(confirm("Mark all new matches as read? Saved searches and monitoring history will be kept."))action({type:"clearAll"},"All new-match indicators cleared.");});
$("checkAll").addEventListener("click",()=>action({type:"check"},"Enabled searches queued."));
$("checkAllHome").addEventListener("click",()=>action({type:"check"},"Enabled searches queued."));
$("enabled").addEventListener("change",async()=>{reviewOnToggle=$("enabled").checked;if(!await action({type:"settings",enabled:$("enabled").checked})){reviewOnToggle=false;await refresh();}});
$("notifications").addEventListener("change",()=>action({type:"settings",notifications:$("notifications").checked}));
$("filter").addEventListener("input",()=>{clearTimeout(refreshTimer);refreshTimer=setTimeout(()=>refresh().catch(console.error),140);});
$("interval").addEventListener("change",()=>action({type:"settings",interval:Number($("interval").value)}));
(async()=>{
  const [tab]=await chrome.tabs.query({active:true,currentWindow:true});
  tabURL=searchURL(tab?.url);$("savePage").disabled=!tabURL;
  if(!tabURL)$("savePage").title="Open an Equip-Bid item search page first.";
  let position;
  try{({resultsReturnView:position}=await chrome.storage.session.get("resultsReturnView"));}catch(e){console.warn(e);}
  if(position){$("filter").value=position.filter||"";$("addSearch").open=!!position.addOpen;}
  await refresh();
  if(position){
    requestAnimationFrame(()=>{
      const card=[...$("list").children].find(x=>x.dataset.group===position.group);
      window.scrollTo(0,Math.max(0,card?window.scrollY+card.getBoundingClientRect().top-position.offset:position.scrollY||0));
    });
    chrome.storage.session.remove("resultsReturnView").catch(console.warn);
  }
  chrome.storage.onChanged.addListener(()=>{clearTimeout(refreshTimer);refreshTimer=setTimeout(()=>refresh().catch(console.error),180);});
})().catch(e=>message(e.message,true));

for(const button of document.querySelectorAll("[data-tab]"))button.onclick=()=>{
  activeScreen=button.dataset.tab;for(const b of document.querySelectorAll("[data-tab]"))b.setAttribute("aria-selected",String(b===button));
  for(const x of document.querySelectorAll(".screen"))x.hidden=x.id!=="tab-"+activeScreen;
  lastRender="";refresh().catch(e=>message(e.message,true));
};
$("theme").onchange=()=>action({type:"settings",theme:$("theme").value});
$("exportProfile").onclick=async()=>{try{const r=await send({type:"exportProfile"});if(!r?.ok)throw Error(r?.error||"Export unavailable.");const u=URL.createObjectURL(new Blob([JSON.stringify(r.profile,null,2)],{type:"application/json"}));const a=document.createElement("a");a.href=u;a.download="auction-watch-settings.json";a.click();setTimeout(()=>URL.revokeObjectURL(u),30000);message("Settings exported.");}catch(e){message(e.message,true);}};
$("importProfile").onclick=()=>$("profileFile").click();
$("profileFile").onchange=async()=>{const f=$("profileFile").files[0];if(!f)return;try{if(f.size>300000)throw Error("Settings file is too large.");if(!confirm("Merge saved keyword searches and apply theme and ZIP radius from this file? New searches will be paused."))return;const r=await send({type:"importProfile",profile:await f.text()});if(!r?.ok)throw Error(r?.error||"Import unavailable.");message(r.added+" groups imported; "+r.skipped+" already present or skipped.");await refresh();}catch(e){message(e.message,true);}finally{$("profileFile").value="";}};
matchMedia("(prefers-color-scheme: dark)").addEventListener("change",()=>applyTheme(state?.theme));

async function syncInfo(){const data=await send({type:"syncConfig"});if(!data?.ok)return;$("syncStatus").textContent=data.status;$("syncNow").disabled=!data.enabled;$("syncDisconnect").disabled=!data.enabled;if(!$("syncUrl").value)$("syncUrl").value=data.url;}
$("syncConnect").onclick=async()=>{try{const u=new URL($("syncUrl").value);if(u.protocol!=="https:")throw Error("An HTTPS server is required.");if($("syncToken").value.trim().length<32)throw Error("Enter the private access token.");const granted=await chrome.permissions.request({origins:[u.origin+"/*"]});if(!granted)throw Error("Sync permission was not granted.");await action({type:"configureSync",enabled:true,url:$("syncUrl").value,token:$("syncToken").value},"Automatic sync enabled.");$("syncToken").value="";await syncInfo();}catch(e){message(e.message,true);}};
$("syncDisconnect").onclick=async()=>{await action({type:"configureSync",enabled:false});await syncInfo();};
$("syncNow").onclick=async()=>{await action({type:"syncNow"});await syncInfo();};
chrome.storage.onChanged.addListener(changes=>{if(changes.syncStatus)syncInfo().catch(console.error);});
syncInfo().catch(console.error);
