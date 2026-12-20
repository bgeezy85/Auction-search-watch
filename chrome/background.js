import {exchange,endpoint,SYNC_ALARM} from "./auto-sync.js";
import { searchURL, safeListing, compare, INTERVALS, isMonitored, safeImage, ordinaryGoods, siteName, siteFor, enqueue, groupKey, planSave, equipOnlySearches, isThermalSearch, thermalHouseholdListing, THERMAL_HOUSEHOLD_POLICY } from "./core.js";
import {DEFAULT_AREA,getIndex,areaFor,validateArea} from "./geo.js";
import {makeProfile,readProfile,mergeProfile,themeValue} from "./profile.js";
import {safeListingExtras} from "./listing-extras.js";
import {applyMonitoringReview} from "./monitoring-review.js";
import {readResults, advancePage} from "./scanner.js";
const ALARM="equipbid-check", CONTINUE="auction-queue";
let running=false, mutation=Promise.resolve();
const read=async()=>{
  const state={searches:[],interval:30,enabled:true,notifications:true,queue:[],area:DEFAULT_AREA,theme:"dark",equipBlocked:false,...await chrome.storage.local.get(["searches","interval","enabled","notifications","queue","area","equipBlocked","theme"])};
  state.searches=equipOnlySearches(state.searches);
  const ids=new Set(state.searches.map(s=>s.id));state.queue=state.queue.filter(q=>ids.has(q.id));
  return state;
};
function update(fn){
  const task=mutation.catch(()=>{}).then(async()=>{const s=await read(); const result=await fn(s); await chrome.storage.local.set(s); return result;});
  mutation=task; return task;
}
let syncTask=null;
async function syncSettings(){
  if(syncTask)return syncTask;
  syncTask=(async()=>{
    const {syncConfig,syncSettingsSignature}=await chrome.storage.local.get(["syncConfig","syncSettingsSignature"]);
    if(!syncConfig?.enabled)return;
    const state=await read(),profile=makeProfile(state.searches,state.theme,state.area),signature=JSON.stringify(profile.settings);
    try{
      const remote=await exchange(syncConfig,profile,typeof syncSettingsSignature==="string"&&signature!==syncSettingsSignature);
      const {syncConfig:current}=await chrome.storage.local.get("syncConfig");
      if(!current?.enabled||current.url!==syncConfig.url||current.token!==syncConfig.token)return;
      const newArea=remote.area?await validateArea(remote.area):null;
      await update(s=>{
        const currentProfile=makeProfile(s.searches,s.theme,s.area);
        if(JSON.stringify(currentProfile.settings)!==signature)throw Error("Settings changed during sync; retrying later.");
        s.searches=mergeProfile(s.searches,remote).searches;if(remote.theme!==null)s.theme=remote.theme;if(newArea)s.area=newArea;
        return chrome.storage.local.set({syncSettingsSignature:JSON.stringify(makeProfile(s.searches,s.theme,s.area).settings),syncStatus:"Synced "+new Date().toLocaleString()});
      });
    }catch(error){await chrome.storage.local.set({syncStatus:"Sync pending: "+String(error.message||"Server unavailable")});}
  })().finally(()=>{syncTask=null;});
  return syncTask;
}
async function scheduleSync(){const {syncConfig}=await chrome.storage.local.get("syncConfig");await chrome.alarms.clear(SYNC_ALARM);if(syncConfig?.enabled){await chrome.alarms.create(SYNC_ALARM,{periodInMinutes:2});await syncSettings();}}

async function badge(){
  const state=await read(),{searches}=state;const area=areaFor(state.area,state.area.enabled?await getIndex():null);
  const n=searches.filter(s=>isMonitored(s.url)).reduce((sum,s)=>sum+(s.unread||[]).filter(item=>ordinaryGoods(item.title)&&safeListing(item.url,item.url)&&area.includes(item)).length,0);
  await chrome.action.setBadgeBackgroundColor({color:"#087d71"});
  await chrome.action.setBadgeText({text:n?String(Math.min(99,n)):""});
}
async function schedule(){
  const s=await read();
  await chrome.alarms.clear(ALARM);
  if(s.enabled&&!s.equipBlocked) await chrome.alarms.create(ALARM,{delayInMinutes:s.interval,periodInMinutes:s.interval});
}
async function waitTab(id) {
  const until=Date.now()+19000;
  while(Date.now()<until){
    const t=await chrome.tabs.get(id);
    if(t.status==="complete")return;
    await new Promise(r=>setTimeout(r,350));
  }
  throw Error("The page took too long to load.");
}
async function scan(search, tabId) {
  const target=searchURL(search.url);
  if(!isMonitored(target))throw Error("Automatic checks are only available for permitted Equip-Bid searches.");
  await chrome.tabs.update(tabId,{url:target,active:false});
  await waitTab(tabId);
  const thermal=isThermalSearch(target),thermalPolicy=thermal?{...THERMAL_HOUSEHOLD_POLICY,salt:crypto.randomUUID()}:null;
  let all=[], previous=[], rawIds=new Set(), signatures=new Set(), expected=null, page=0;
  for(;;){
    const current=await chrome.tabs.get(tabId);
    if(current.active)throw Error("Search tab is now in use. Check again later.");
    if(!isMonitored(current.url)){const e=Error("Unexpected redirect. Automatic checks stopped.");e.blocked=true;throw e;}
    const [{result}]=await chrome.scripting.executeScript({target:{tabId},func:readResults,args:[previous,18000,thermalPolicy]});
    if(!result || result.error){
      const error=Error(result?.error||"Couldn't read the results.");
      error.blocked=!!result?.blocked;throw error;
    }
    page++;
    if(thermal&&!Array.isArray(result.pageKeys))throw Error("Household result validation unavailable. Previous results retained.");
    previous=thermal?result.pageKeys:result.items.map(x=>x.id);
    if(thermal)for(const key of previous){if(typeof key!=="string"||! /^[0-9a-f]{64}$/.test(key))throw Error("Household result validation unavailable. Previous results retained.");rawIds.add(key);}
    const signature=previous.join(",");
    if(signatures.has(signature))throw Error("Pagination repeated. Previous results retained.");
    signatures.add(signature);
    if(expected===null)expected=result.count;
    if(result.count!==null&&result.count!==expected)throw Error("Result count changed during the search. Previous results retained.");
    for(const item of result.items){
      if(!thermal)rawIds.add(item.id);
      if(thermal&&!thermalHouseholdListing(item))continue;
      const listing=safeListing(item.url,current.url);
      if(listing && listing.id===item.id && ordinaryGoods(item.title) && siteFor(listing.url)==="equip")all.push({...listing,title:item.title,location:String(item.location||"").slice(0,90),house:String(item.house||"").slice(0,160),imageUrl:safeImage(item.imageUrl),...safeListingExtras({...item,url:listing.url})});
    }
    await update(s=>{
      const item=s.searches.find(x=>x.id===search.id);
      if(item)item.progress={page,count:all.length,total:expected};
    });
    if(!result.hasNext){
      if(expected!==null&&rawIds.size<expected)throw Error("Not all reported results could be read. Previous results retained.");
      break;
    }
    await new Promise(r=>setTimeout(r,3000));
    const state=await read();
    if(!state.queue.some(x=>x.id===search.id)||state.equipBlocked)throw Error("Search stopped.");
    const t=await chrome.tabs.get(tabId);if(t.active)throw Error("Search tab is now in use.");
    const [{result:advanced}]=await chrome.scripting.executeScript({target:{tabId},func:advancePage,args:[thermal]});
    if(!advanced)throw Error("Next page could not be opened. Previous results retained.");
    await waitTab(tabId);
  }
  return {all,pages:page};
}
async function notify(search,fresh){
  const id="watch:"+search.id;
  await chrome.notifications.create(id,{type:"basic",iconUrl:"icons/128.png",title:fresh.length===1?"New "+siteName(search.url)+" match":fresh.length+" new "+siteName(search.url)+" matches",
    message:search.name+": "+fresh[0].title+(fresh[0].house?" · "+fresh[0].house:"")+(fresh[0].location?" · "+fresh[0].location:"")+(fresh.length>1?" (+"+(fresh.length-1)+" more)":""),priority:1});
}
async function ensureContinuation(){
  const s=await read();
  if(s.queue.length){if(!await chrome.alarms.get(CONTINUE))await chrome.alarms.create(CONTINUE,{delayInMinutes:1,periodInMinutes:1});}
  else await chrome.alarms.clear(CONTINUE);
}
async function queueChecks(ids=null,manual=false){
  await update(s=>{
    if(s.equipBlocked||(!manual&&(!s.enabled||s.queue.length)))return;
    const selected=s.searches.filter(x=>isMonitored(x.url)&&!x.paused&&(!ids||ids.includes(x.id))).map(x=>x.id);
    s.queue=enqueue(s.queue,selected,manual);
  });
  await ensureContinuation();
  processQueue().catch(console.error);
}
async function processQueue(){
  if(running)return;
  running=true;
  let tabId;const started=Date.now();
  try{
    const initial=await read();
    if(!initial.queue.length)return;
    const stale=(await chrome.storage.session.get("scanTab")).scanTab;
    if(stale!==undefined)try{
      const t=await chrome.tabs.get(stale);
      if(!t.active&&(t.url==="about:blank"||isMonitored(t.url)))tabId=t.id;
    }catch{}
    if(tabId===undefined){const tab=await chrome.tabs.create({url:"about:blank",active:false});tabId=tab.id;}
    await chrome.storage.session.set({scanTab:tabId});
    for(let i=0;i<10 && (i===0||Date.now()-started<90000);i++){
      const scanTab=await chrome.tabs.get(tabId);if(scanTab.active)break;
      const state=await read(),entry=state.queue[0];
      if(!entry)break;
      const target=state.searches.find(x=>x.id===entry.id);
      if(!target||!isMonitored(target.url)||state.equipBlocked||target.paused||(!entry.manual&&!state.enabled)){
        await update(s=>{s.queue=s.queue.filter(x=>x.id!==entry.id);});continue;
      }
      try{
        const {all,pages}=await scan(target,tabId);
        const now=Date.now();
        const change=await update(s=>{
          const item=s.searches.find(x=>x.id===entry.id&&x.url===target.url);
          s.queue=s.queue.filter(x=>x.id!==entry.id);
          if(!item)return null;
          const {fresh,...rest}=compare(item.partial&&!item.pages?{...item,initialized:false}:item,all,now);
          Object.assign(item,rest,{lastChecked:now,lastCount:all.length,pages,partial:false,error:null,progress:null});
          return {fresh,item:{...item}};
        });
        if(change?.fresh.length){
          const conf=await read();const area=areaFor(conf.area,conf.area.enabled?await getIndex():null);
          const nearby=change.fresh.filter(x=>area.includes(x));
          if(conf.notifications&&nearby.length)try{await notify(change.item,nearby);}catch(e){console.warn("Desktop alert unavailable",e);}
        }
      }catch(e){
        await update(s=>{
          s.queue=s.queue.filter(x=>x.id!==entry.id);
          const item=s.searches.find(x=>x.id===entry.id&&x.url===target.url);
          if(item){item.error=String(e.message||e);item.lastAttempt=Date.now();item.progress=null;}
          if(e.blocked){s.equipBlocked=true;s.queue=[];}
        });
      }
      await badge();
      if((await read()).equipBlocked){await schedule();break;}
      if((await read()).queue.length)await new Promise(r=>setTimeout(r,1800));
    }
  }finally{
    if(tabId!==undefined)try{const t=await chrome.tabs.get(tabId);if(!t.active)await chrome.tabs.remove(tabId);}catch{}
    await chrome.storage.session.remove("scanTab");
    running=false;
    await ensureContinuation();
  }
}
async function initialize(){await update(s=>{s.queue=s.queue.filter(q=>s.searches.some(x=>x.id===q.id&&isMonitored(x.url)));for(const item of s.searches)item.progress=null;});await schedule();await badge();await ensureContinuation();processQueue().catch(console.error);}
chrome.runtime.onInstalled.addListener(()=>{initialize().catch(console.error);scheduleSync().catch(console.error);});
chrome.runtime.onStartup.addListener(()=>{initialize().catch(console.error);scheduleSync().catch(console.error);});
chrome.alarms.onAlarm.addListener(a=>{
  if(a.name===SYNC_ALARM)syncSettings().catch(console.error);
  if(a.name===ALARM)queueChecks().catch(console.error);
  if(a.name===CONTINUE)processQueue().catch(console.error);
});
chrome.notifications.onClicked.addListener(async id=>{
  if(!id.startsWith("watch:"))return;
  const item=(await read()).searches.find(s=>s.id===id.slice(6));
  if(item&&isMonitored(item.url))await chrome.tabs.create({url:item.url});
  await chrome.notifications.clear(id);
});
chrome.runtime.onMessage.addListener((msg,_sender,reply)=>{
  (async()=>{
    if(msg.type==="syncConfig"){const {syncConfig,syncStatus}=await chrome.storage.local.get(["syncConfig","syncStatus"]);return {ok:true,enabled:!!syncConfig?.enabled,url:syncConfig?.url||"",status:syncStatus||"Not connected"};}
    if(msg.type==="configureSync"){
      const config={enabled:!!msg.enabled,url:String(msg.url||"").trim(),token:String(msg.token||"").trim()};
      if(config.enabled){endpoint(config.url);if(config.token.length<32)throw Error("Enter the private sync token.");}
      await chrome.storage.local.set({syncConfig:config,syncSettingsSignature:null,syncStatus:config.enabled?"Connecting…":"Automatic sync off"});await scheduleSync();return {ok:true};
    }
    if(msg.type==="syncNow"){await syncSettings();return {ok:true};}
    if(msg.type==="exportProfile"){const s=await read();return {ok:true,profile:makeProfile(s.searches,s.theme,s.area)};}
    if(msg.type==="importProfile"){
      const profile=readProfile(msg.profile);
      const newArea=profile.area?await validateArea(profile.area):null;
      const counts=await update(s=>{const {searches,added,skipped}=mergeProfile(s.searches,profile);s.searches=searches;if(profile.theme!==null)s.theme=profile.theme;if(newArea)s.area=newArea;return {added,skipped};});
      await badge();return {ok:true,...counts};
    }
    if(msg.type==="status"){const s=await read();return {ok:true,...s,searches:s.searches.map(({seen,...x})=>isMonitored(x.url)?x:{...x,latest:[],unread:[],progress:null,error:null}),running};}
    if(msg.type==="add"){
      const ids=await update(s=>{
        const planned=planSave(s.searches,msg.urls||[msg.url],msg.name);
        s.searches=planned.searches;
        return planned.ids;
      });
      await queueChecks(ids,true);
      return {ok:true};
    }
    if(msg.type==="check"){
      const current=await read();
      if(current.equipBlocked)throw Error("Automatic access stopped. Open Equip-Bid manually to check its access status.");
      const target=msg.groupId||msg.id;
      const eligible=current.searches.filter(x=>isMonitored(x.url)&&!x.paused&&(!target||groupKey(x)===target||x.id===target));
      if(!eligible.length)throw Error("No enabled searches. Paused searches must be reviewed or resumed explicitly.");
      const ids=target?eligible.map(x=>x.id):null;
      await queueChecks(ids,true);
      return {ok:true};
    }
    if(msg.type==="reviewMonitoring"){
      await update(s=>{s.searches=applyMonitoringReview(s.searches,msg.offeredIds,msg.selectedIds,s.enabled&&!s.equipBlocked);});
      return {ok:true};
    }
    if(msg.type==="settings"){
      const newArea=msg.area!==undefined?await validateArea(msg.area):null;
      await update(s=>{
        if(newArea)s.area=newArea;
        if(msg.theme!==undefined)s.theme=themeValue(msg.theme);
        if(INTERVALS.includes(msg.interval))s.interval=msg.interval;
        if(typeof msg.enabled==="boolean"){s.enabled=msg.enabled;if(!s.enabled)s.queue=s.queue.filter(x=>x.manual);}
        if(typeof msg.notifications==="boolean")s.notifications=msg.notifications;
      });
      if(msg.notifications===false){const active=await chrome.notifications.getAll();for(const id of Object.keys(active))if(id.startsWith("watch:"))await chrome.notifications.clear(id);}
      if(msg.interval!==undefined||msg.enabled!==undefined)await schedule();
      await badge();await ensureContinuation();return {ok:true};
    }
    if(msg.type==="clearAll"){
      const ids=await update(s=>{for(const x of s.searches)x.unread=[];return s.searches.map(x=>x.id);});
      for(const id of ids)try{await chrome.notifications.clear("watch:"+id);}catch{}
      await badge();
      return {ok:true};
    }
    if(["pause","rename","delete","clear"].includes(msg.type)){
      const cleared=await update(s=>{
        const target=msg.groupId||msg.id;
        const group=s.searches.filter(x=>groupKey(x)===target||x.id===target);
        if(!group.length)return;
        const ids=new Set(group.map(x=>x.id));
        if(msg.type==="pause"){
          const pause=!group.every(x=>x.paused);
          for(const item of group){item.paused=pause;delete item.syncReviewPending;}
          if(pause)s.queue=s.queue.filter(x=>!ids.has(x.id));
        }
        if(msg.type==="rename"){
          const name=String(msg.name||"").trim().slice(0,80);
          if(name)for(const item of group)item.name=name;
        }
        if(msg.type==="delete"){
          s.searches=s.searches.filter(x=>!ids.has(x.id));
          s.queue=s.queue.filter(x=>!ids.has(x.id));
        }
        if(msg.type==="clear")for(const item of group)item.unread=[];
        return [...ids];
      });
      if(msg.type==="clear"||msg.type==="delete")for(const id of cleared||[])try{await chrome.notifications.clear("watch:"+id);}catch{}
      await badge();
      await ensureContinuation();return {ok:true};
    }
    throw Error("Unknown action.");
  })().then(reply,e=>reply({ok:false,error:String(e.message||e)}));
  return true;
});
