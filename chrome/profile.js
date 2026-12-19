import {groupSearches,siteFor,searchURL,ordinaryGoods,keywordURL,planSave,equipOnlySearches} from './core.js';
export const PROFILE_FORMAT='auction-watch-settings';
export const THEMES=['system','light','dark'];
export const themeValue=x=>THEMES.includes(x)?x:'system';
function term(url){
  const normalized=searchURL(url);
  if(!normalized)return null;
  const p=new URL(normalized),site=siteFor(normalized),keyword=(p.searchParams.get("searchText")||"").trim();
  return keyword&&keyword.length<=120&&!keyword.includes("://")&&ordinaryGoods(keyword)?{site,keyword}:null;
}
const cleanName=(s,fallback)=>typeof s==='string'&&s.trim()&&ordinaryGoods(s)?s.trim().slice(0,80):fallback;
const signature=x=>x.site+'|'+x.keyword.toLowerCase();
export function makeProfile(searches,theme,area){
  const groups=groupSearches(searches).map(g=>{
    const searches=g.entries.map(s=>term(s.url)).filter(Boolean);
    return searches.length?{name:cleanName(g.name,searches[0].keyword),searches}:null;
  }).filter(Boolean);
  return {format:PROFILE_FORMAT,version:1,groups,settings:{theme:themeValue(theme),area:{enabled:!!area?.enabled,zip:String(area?.zip||''),miles:Math.max(1,Math.min(500,Number(area?.miles)||50))}}};
}
export function readProfile(raw){
  const p=typeof raw==='string'?JSON.parse(raw):raw;
  if(!p||p.format!==PROFILE_FORMAT||p.version!==1||!Array.isArray(p.groups)||p.groups.length>100)throw Error('Choose an Auction Search Watch settings file.');
  const groups=[];
  for(const g of p.groups){
    if(!g||!Array.isArray(g.searches)||g.searches.length<1||g.searches.length>2)throw Error('Invalid saved search group.');
    const searches=g.searches.filter(s=>s?.site!=="hibid").map(s=>{
      if(!s||s.site!=="equip"||typeof s.keyword!=='string')throw Error('Invalid search.');
      const keyword=s.keyword.trim();
      if(!keyword||keyword.length>120||keyword.includes('://')||!ordinaryGoods(keyword))throw Error('File contains an unsupported search. Nothing was imported.');
      return {site:s.site,keyword};
    });
    if(new Set(searches.map(s=>s.site)).size!==searches.length)throw Error('Invalid search group.');
    if(searches.length)groups.push({name:cleanName(g.name,searches[0].keyword),searches});
  }
  const a=p.settings?.area;
  const theme=p.settings?.theme;
  if(theme!==undefined&&!THEMES.includes(theme))throw Error("Invalid theme.");
  const area=a&&typeof a.enabled==='boolean'&&typeof a.zip==='string'&&Number.isInteger(a.miles)&&a.miles>=1&&a.miles<=500?{enabled:a.enabled,zip:a.zip,miles:a.miles}:null;
  if(a!==undefined&&!area)throw Error("Invalid ZIP radius settings.");
  return {groups,theme:theme??null,area};
}
export function mergeProfile(existing,profile,uuid=()=>crypto.randomUUID()){
  let searches=equipOnlySearches(existing),added=0,skipped=0;
  for(const group of profile.groups){
    const old=new Set(searches.map(s=>term(s.url)).filter(Boolean).map(signature));
    const remaining=group.searches.filter(s=>s.site==="equip"&&!old.has(signature(s)));
    if(!remaining.length){skipped++;continue;}
    if(groupSearches(searches).length>=100){skipped++;continue;}
    const urls=remaining.map(s=>keywordURL(s.keyword,s.site));
    try{
      const planned=planSave(searches,urls,group.name,uuid),priorIds=new Set(searches.map(s=>s.id));
      searches=planned.searches.map(s=>priorIds.has(s.id)?s:{...s,paused:true,syncReviewPending:true});
      added++;
    }catch{skipped++;}
  }
  return {searches,added,skipped};
}
export function applyTheme(value){
  const preference=themeValue(value);
  document.documentElement.dataset.theme=preference==="system"?(matchMedia("(prefers-color-scheme: dark)").matches?"dark":"light"):preference;
}
