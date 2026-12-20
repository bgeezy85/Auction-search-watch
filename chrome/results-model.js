import {safeListingExtras} from "./listing-extras.js";
import {isMonitored,searchListingAllowed,siteName,groupKey,safeImage} from "./core.js";
export function collectResultSets(searches,group=""){
  const sources=searches.filter(s=>isMonitored(s.url)&&(!group||groupKey(s)===group)),latest=new Map(),unread=new Map();
  const key=x=>siteName(x.url)+"|"+x.id;
  for(const s of sources){
    for(const x of s.latest||[])if(searchListingAllowed(x,s.url))latest.set(key(x),x);
    for(const x of s.unread||[])if(searchListingAllowed(x,s.url))unread.set(key(x),x);
  }
  const normalize=items=>[...items.values()].map(({lastAlbumImageUrl:unused,...x})=>({...x,imageUrl:safeImage(x.imageUrl),...safeListingExtras(x),isNew:unread.has(key(x)),site:siteName(x.url),house:String(x.house||"").trim(),location:String(x.location||"").trim()}));
  return {latest:normalize(latest),unread:normalize(unread)};
}
export function collectResults(searches,group="",mode="all"){
  const sets=collectResultSets(searches,group);return mode==="new"?sets.unread:sets.latest;
}
// Index only already-validated, locally saved results. Sorting is reused until
// the result content or radius changes; no auction-site requests are involved.
export function prepareResults(rows,area){
  let outside=0,unknown=0,nearby=0;
  const indexed=rows.map(x=>{
    const distance=area.distance(x);
    if(!area.enabled)nearby++;else if(distance===null)unknown++;else if(distance>area.miles)outside++;else nearby++;
    return {row:{...x,distance},searchText:(x.title+" "+x.house+" "+x.location+" "+x.site).toLowerCase()};
  });
  return {area,indexed,nearby,outside,unknown,sorted:new Map()};
}
export function filterPrepared(prepared,options={}){
  const {area,indexed,outside,unknown,sorted}=prepared;
  const {region=area.enabled?"near":"all",site="both",query="",sort="house"}=options;
  const q=query.trim().toLowerCase(),sortKey=sort==="nearest"||sort==="title"?sort:"house";
  if(!sorted.has(sortKey)){
    const title=(a,b)=>a.title.localeCompare(b.title,undefined,{sensitivity:"base"});
    const distance=(a,b)=>(a.distance??Infinity)-(b.distance??Infinity)||0;
    const house=(a,b)=>Number(!a.house)-Number(!b.house)||a.house.localeCompare(b.house,undefined,{sensitivity:"base"});
    const cmp=sortKey==="nearest"?(a,b)=>distance(a,b)||title(a,b):sortKey==="title"?title:(a,b)=>house(a,b)||distance(a,b)||title(a,b);
    sorted.set(sortKey,[...indexed].sort((a,b)=>cmp(a.row,b.row)));
  }
  const rows=sorted.get(sortKey).filter(({row:x,searchText})=>{
    if(site!=="both"&&siteName(x.url)!==site)return false;
    if(area.enabled&&region!=="all"){
      if(region==="unknown"&&x.distance!==null)return false;
      if(region==="outside"&&!(x.distance!==null&&x.distance>area.miles))return false;
      if(region==="near"&&!(x.distance!==null&&x.distance<=area.miles))return false;
    }
    return searchText.includes(q);
  }).map(x=>x.row);
  return {rows,outside,unknown};
}
export function filterResults(rows,area,options={}){
  return filterPrepared(prepareResults(rows,area),options);
}
