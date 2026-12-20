export const HOSTS = new Set(["equip-bid.com","www.equip-bid.com","ebauction.com","www.ebauction.com"]);
export const INTERVALS = [15,30,60,120,360];
export const MAX_SEARCHES = 100;
export const isMonitored = url => siteFor(url) === "equip" && !!searchURL(url);
export function siteFor(raw) {
  try {
    const u=new URL(raw);
    if(u.protocol!=="https:"||u.port||u.username||u.password)return null;
    if(HOSTS.has(u.hostname))return "equip";
  }catch{}
  return null;
}
export function siteName(raw){return "Equip-Bid";}
export const ordinaryGoods = text => !/\b(firearms?|guns?|ammunition|ammo|rifles?|shotguns?|pistols?|revolvers?|handguns?|suppressors?|silencers?|weapons?|explosives?|grenades?|crossbows?|tactical knives|switchblades?|brass knuckles|firearm parts|gun parts|gun accessories|cartridges?|shells?|receivers?|magazines?|pistol grips?|ar 15|ak 47|glock|9mm|300 blk|\.223|\.308|\.45 acp|\d+ gauge)\b/i.test(String(text).replace(/[-_+]/g," "));
export function searchURL(raw) {
  try {
    const u=new URL(raw),site=siteFor(raw);
    if(!site||!ordinaryGoods(decodeURIComponent(u.pathname)+" "+[...u.searchParams.values()].join(" ")))return null;
    if(site==="equip"&&!/^\/item\/?$/.test(u.pathname))return null;
    if(site==="equip")u.pathname="/item";
    u.hash="";
    for(const p of ["page","pageNumber","pagenumber","pageNum","pn"])u.searchParams.delete(p);
    return u.href;
  }catch{return null;}
}
export function keywordURL(keyword,site="equip") {
  if(site!=="equip")return null;
  const u=new URL("https://www.equip-bid.com/item");
  u.searchParams.set("searchText",keyword.trim());
  u.searchParams.set("sorting","2");
  return u.href;
}
export function searchName(url){const u=new URL(url);return u.searchParams.get("searchText")||u.searchParams.get("q")||"Filtered items";}
export function safeListing(raw,base) {
  try {
    const u=new URL(raw,base),site=siteFor(u.href);
    if(!site||!ordinaryGoods(decodeURIComponent(u.pathname)))return null;
    const id=u.pathname.match(/^\/item\/[^/]+-(\d+)\/?$/);
    if(!id)return null;u.search="";u.hash="";return {id:id[1],url:u.href};
  }catch{return null;}
}
export function safeImage(raw) {
  try {const u=new URL(raw);return !(u.hostname==="hibid.com"||u.hostname.endsWith(".hibid.com"))&&raw.length<=2048&&u.protocol==="https:"&&!u.username&&!u.password&&!u.port&&!/\.(?:svg|ico)$/i.test(u.pathname)&&ordinaryGoods(decodeURIComponent(u.pathname))?u.href:"";}catch{return "";}
}
export function allowedListing(item) {
  return !!item && ordinaryGoods(item.title) && !!safeListing(item.url,item.url);
}
// A broad thermal keyword is limited to clearly identifiable everyday products.
export const THERMAL_HOUSEHOLD_POLICY=Object.freeze({
  positive:String.raw`\b(?:blankets?|throws?|quilts?|comforters?|curtains?|drapes?|window shades?|blinds?|laminators?|laminating(?: sheets?| pouches?| film)?|label printers?|receipt printers?|thermal printers?|label rolls?|receipt rolls?|printer paper|thermal paper|shipping labels?|label paper|tumblers?|mugs?|cups?|water bottles?|flasks?|food containers?|cookware|cook(?:ing)? pots?|casseroles?|saucepans?|frying pans?|lunch bags?|food delivery bags?|insulated bags?|cooler bags?|coolers?|underwear|baselayers?|base layers?|leggings|shirts?|sweaters?|jackets?|coats?|pants|socks|gloves?|mittens?|beanies?|hats?|scarves|thermal wear|wall insulation|attic insulation|window insulation|insulating film|weather stripping|foam boards?|heat transfer paper|thermal paste|thermal pads?|hair brushes?|heat protectant)\b`,
  excluded:String.raw`\b(?:firearms?|guns?|ammunition|ammo|rifles?|shotguns?|pistols?|revolvers?|handguns?|suppressors?|silencers?|weapons?|explosives?|grenades?|crossbows?|switchblades?|brass knuckles|tactical|military|hunting|shooting|optics?|scopes?|sights?|imagers?|imaging|infrared cameras?|cameras?|night vision|monoculars?|binoculars?|rangefinders?|targeting|target acquisition|receivers?|magazines?|cartridges?|glock|ar 15|ak 47|9mm|300 blk|assorted|mixed lot|mystery|unidentified)\b`
});
export function isThermalSearch(raw){
  try{const p=new URL(raw).searchParams;return [...p.getAll("searchText"),...p.getAll("q")].some(v=>v.trim().toLowerCase()==="thermal");}catch{return false;}
}
export function thermalHouseholdListing(item){
  if(!allowedListing(item))return false;
  const clean=s=>String(s||"").replace(/[-_+]/g," ");
  let pathname;
  try{pathname=decodeURIComponent(new URL(item.url).pathname);}catch{return false;}
  const title=clean(item.title);
  return /\bthermal\b/i.test(title)&&new RegExp(THERMAL_HOUSEHOLD_POLICY.positive,"i").test(title)&&
    !new RegExp(THERMAL_HOUSEHOLD_POLICY.excluded,"i").test(title+" "+clean(pathname));
}
export function searchListingAllowed(item,url){
  return allowedListing(item)&&(!isThermalSearch(url)||thermalHouseholdListing(item));
}
export function compare(previous,found,now=Date.now()){
  const old=new Set(previous.seen||[]);
  const eligible=item=>searchListingAllowed(item,previous.url);
  const prior=new Map((previous.latest||[]).filter(eligible).map(item=>[item.id,item]));
  const unique=[...new Map(found.filter(eligible).map(item=>[item.id,{...item,imageUrl:safeImage(item.imageUrl)||safeImage(prior.get(item.id)?.imageUrl)}])).values()];
  const fresh=previous.initialized?unique.filter(item=>!old.has(item.id)):[];
  const current=new Map(unique.map(x=>[x.id,x]));
  const seen=[...current.keys(),...[...old].filter(id=>!current.has(id)).slice(0,3000)];
  const unread=[...fresh.map(item=>({...item,discoveredAt:now})),...(previous.unread||[]).filter(eligible).map(item=>({...item,...(current.get(item.id)||{})}))];
  return {seen,unread:[...new Map(unread.map(item=>[item.id,item])).values()],fresh,latest:unique,initialized:true};
}
export function enqueue(queue,ids,manual=false){
  const map=new Map(queue.map(x=>[x.id,x]));
  for(const id of ids)map.set(id,{id,manual:manual||map.get(id)?.manual||false});
  return [...map.values()];
}

// Retain existing group IDs so upgrades preserve saved Equip-Bid history.
// Existing records without a groupId retain their identity and history.
export const groupKey = s => s.groupId || s.id;
export const equipOnlySearches = searches => searches.filter(s=>s&&siteFor(s.url)==="equip").map(s=>{
  if(!isThermalSearch(s.url))return s;
  const latest=(s.latest||[]).filter(thermalHouseholdListing),unread=(s.unread||[]).filter(thermalHouseholdListing);
  return {...s,latest,unread,lastCount:latest.length};
});
export function groupSearches(searches){
  const groups=new Map();
  for(const entry of equipOnlySearches(searches)){
    const id=groupKey(entry);
    if(!groups.has(id))groups.set(id,{id,name:entry.name,entries:[]});
    groups.get(id).entries.push(entry);
  }
  return [...groups.values()].map(g=>({...g,paused:g.entries.every(x=>x.paused)}));
}
export function keywordURLs(keyword,site="equip"){
  const k=String(keyword||"").trim();
  if(!k||k.length>120||!ordinaryGoods(k)||site!=="equip")return [];
  return [keywordURL(k,"equip")];
}
export function planSave(searches,rawURLs,name,uuid=()=>crypto.randomUUID()){
  if(!Array.isArray(rawURLs)||rawURLs.length<1||rawURLs.length!==1)throw Error("Choose a supported keyword or item search.");
  const urls=rawURLs.map(searchURL);
  if(urls.some(url=>!url)||new Set(urls.map(siteFor)).size!==urls.length)throw Error("Choose a supported ordinary-goods item search.");
  const existing=searches.filter(x=>urls.includes(x.url));
  const priorGroups=new Set(existing.map(groupKey));
  if(urls.length===1&&existing.length)throw Error("This search is already saved.");
  if(searches.some(x=>priorGroups.has(groupKey(x))&&!urls.includes(x.url)))throw Error("This search already belongs to a different saved group.");
  if(groupSearches(searches).length-priorGroups.size+1>MAX_SEARCHES)throw Error("You can save up to 100 searches.");
  const groupId=existing.length?groupKey(existing[0]):uuid();
  const label=String(existing[0]?.name||name||"Saved search").trim().slice(0,80)||"Saved search";
  const records=searches.map(x=>urls.includes(x.url)?{...x,groupId,name:label,paused:false}:x);
  for(const url of urls)if(!records.some(x=>x.url===url)){
    records.push({id:uuid(),groupId,url,name:label,paused:false,seen:[],unread:[],initialized:false});
  }
  return {searches:records,ids:records.filter(x=>groupKey(x)===groupId).map(x=>x.id),groupId};
}
