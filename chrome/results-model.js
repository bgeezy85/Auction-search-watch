import {isMonitored,allowedListing,siteName,groupKey,safeImage} from "./core.js";
export function collectResults(searches,group="",mode="all"){
  const sources=searches.filter(s=>isMonitored(s.url)&&(!group||groupKey(s)===group)),latest=new Map(),unread=new Map();
  const key=x=>siteName(x.url)+"|"+x.id;
  for(const s of sources){
    for(const x of s.latest||[])if(allowedListing(x))latest.set(key(x),x);
    for(const x of s.unread||[])if(allowedListing(x))unread.set(key(x),x);
  }
  return [...(mode==="new"?unread:latest).values()].map(x=>({...x,imageUrl:safeImage(x.imageUrl),isNew:unread.has(key(x)),site:siteName(x.url),house:String(x.house||"").trim(),location:String(x.location||"").trim()}));
}
export function filterResults(rows,area,options={}){
  const {region=area.enabled?"near":"all",site="both",query="",sort="house"}=options;
  let outside=0,unknown=0;
  const q=query.trim().toLowerCase();
  const source=rows.map(x=>({...x,distance:area.distance(x)})).filter(x=>{
    if(area.enabled){if(x.distance===null)unknown++;else if(x.distance>area.miles)outside++;}
    if(site!=="both"&&siteName(x.url)!==site)return false;
    if(area.enabled&&region!=="all"){
      if(region==="unknown"&&x.distance!==null)return false;
      if(region==="outside"&&!(x.distance!==null&&x.distance>area.miles))return false;
      if(region==="near"&&!(x.distance!==null&&x.distance<=area.miles))return false;
    }
    return (x.title+" "+x.house+" "+x.location+" "+x.site).toLowerCase().includes(q);
  });
  const title=(a,b)=>a.title.localeCompare(b.title,undefined,{sensitivity:"base"});
  const distance=(a,b)=>(a.distance??Infinity)-(b.distance??Infinity)||0;
  const house=(a,b)=>Number(!a.house)-Number(!b.house)||a.house.localeCompare(b.house,undefined,{sensitivity:"base"});
  source.sort(sort==="nearest"?(a,b)=>distance(a,b)||title(a,b):sort==="title"?title:(a,b)=>house(a,b)||distance(a,b)||title(a,b));
  return {rows:source,outside,unknown};
}
