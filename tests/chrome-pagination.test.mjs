import {test} from "node:test";
import assert from "node:assert/strict";
import fs from "node:fs";
import vm from "node:vm";
import {webcrypto} from "node:crypto";
import {THERMAL_HOUSEHOLD_POLICY,thermalHouseholdListing,equipOnlySearches,compare,keywordURL} from "../chrome/core.js";
import {collectResultSets} from "../chrome/results-model.js";
const source=fs.readFileSync(new URL("../chrome/scanner.js",import.meta.url),"utf8")
  .replace("export async function readResults","async function readResults")
  .replace("export function advancePage","function advancePage");
async function read({query="Chair",count=105,first=1,size=45,layout="anchor",disabled=false,ariaDisabled=false,extra="",prior=[],advance=false,titles=null,thermalPolicy=null}={}){
  const cards=Array.from({length:size},(_,i)=>{
    const id=String(i+first),title=titles?.[i%titles.length]||"Dining chair "+id;
    const heading={textContent:title};
    const link={href:"https://www.equip-bid.com/item/"+title.toLowerCase().replace(/[^a-z0-9]+/g,"-")+"-"+id,textContent:title,querySelector:()=>heading};
    const card={id:"itemCard-"+id,innerText:title+"\n$5\n1 bids\nBid: $6",querySelector:()=>link,
      querySelectorAll(sel){if(sel.includes("/item/"))return [link];if(sel==="a[href]")return [link];return[];}};
    link.closest=()=>card;
    return card;
  });
  let clicked=0;const next={disabled,getAttribute:(name)=>name==="aria-disabled"&&ariaDisabled?"true":null,click(){clicked++;}};
  const document={body:{innerText:"Items ("+count+")"},
    querySelectorAll(sel){if(sel==="main h1")return [{textContent:"Items ("+count+")"}];if(sel==='main [id^="itemCard-"]')return cards;return[];},
    querySelector(sel){if(layout==="anchor"&&sel.includes('main a[role="button"][aria-label="Next page"]'))return next;
      if(layout==="desktop"&&sel.includes('nav[aria-label="Go to page"]'))return next;
      if(layout==="legacy"&&sel.includes('button[aria-label="Next page"]'))return next;return null;}};
  const location={hostname:"www.equip-bid.com",pathname:"/item",href:"https://www.equip-bid.com/item?searchText="+encodeURIComponent(query)+"&sorting=2"+extra};
  let clock=1700000000000;const Date={now:()=>clock};
  const result=await vm.runInNewContext(source+(advance?"\nadvancePage(!!thermalPolicy)":"\nreadResults(prior,5000,thermalPolicy)"),{URL,location,document,Date,prior,thermalPolicy,crypto:webcrypto,TextEncoder,setTimeout(fn,delay){clock+=delay;fn();}});
  return advance?{advanced:result,clicked}:result;
}
test("ordinary chair search recognizes the live link-based control and last page",async()=>{
  const a=await read(),b=await read({first:46,prior:a.items.map(x=>x.id)}),c=await read({first:91,size:15,ariaDisabled:true,prior:b.items.map(x=>x.id)});
  assert.equal(a.count,105); assert.equal(a.hasNext,true);assert.equal(b.hasNext,true);assert.equal(c.hasNext,false);
  assert.equal(new Set([...a.items,...b.items,...c.items].map(x=>x.id)).size,105);
});
test("disabled last-page control is not followed",async()=>{
  assert.equal((await read({ariaDisabled:true})).hasNext,false);
});
test("existing layout continues working",async()=>{
  assert.equal((await read({layout:"legacy"})).hasNext,true);
});
test("ambiguous queries and extra filters do not use the expanded recognition",async()=>{
  assert.equal((await read({query:"Unidentified assorted lot"})).hasNext,false);
  assert.equal((await read({extra:"&q=other"})).hasNext,false);
});

test("next-page action handles the verified link control only for household searches",async()=>{
  assert.deepEqual(await read({advance:true}),{advanced:true,clicked:1});
  assert.deepEqual(await read({advance:true,ariaDisabled:true}),{advanced:false,clicked:0});
  assert.deepEqual(await read({advance:true,query:"Unidentified assorted lot"}),{advanced:false,clicked:0});
  assert.deepEqual(await read({advance:true,extra:"&q=other"}),{advanced:false,clicked:0});
});
test("previous desktop button fallback still works for the household search",async()=>{
  assert.equal((await read({layout:"desktop"})).hasNext,true);
});

const policy={...THERMAL_HOUSEHOLD_POLICY,salt:"fixture-only-salt"};
const ordinary=["Thermal Blanket", "Thermal Blackout Curtains", "Thermal Laminator", "Thermal Cookware", "Thermal Label Printer", "Thermal Tumbler", "Thermal Socks"];
const excluded=["Thermal Unidentified Device", "Thermal Optics with Blanket"];
test("single broad thermal search counts four pages but returns only everyday household listings",async()=>{
  const sizes=[45,45,45,1],keys=new Set(),found=[];let first=1,prior=[];
  for(let i=0;i<sizes.length;i++){
    const titles=i===1?excluded:[...ordinary,...excluded];
    const result=await read({query:"Thermal",count:136,first,size:sizes[i],titles,thermalPolicy:policy,prior,ariaDisabled:i===3});
    assert.equal(result.count,136);
    assert.equal(result.hasNext,i!==3);
    assert.equal(result.pageKeys.length,sizes[i]);
    for(const key of result.pageKeys){assert.match(key,/^[0-9a-f]{64}$/);keys.add(key);}
    for(const item of result.items){assert.ok(thermalHouseholdListing(item));found.push(item);}
    if(i===1)assert.equal(result.items.length,0);
    assert.ok(!JSON.stringify(result).includes("Unidentified"));
    assert.ok(!JSON.stringify(result).includes("Optics"));
    prior=result.pageKeys;first+=sizes[i];
  }
  assert.equal(keys.size,136);
  assert.ok(found.length>0);
  assert.deepEqual(await read({query:"Thermal",advance:true,thermalPolicy:policy}),{advanced:true,clicked:1});
  assert.deepEqual(await read({query:"Thermal",advance:true}),{advanced:false,clicked:0});
  assert.deepEqual(await read({query:"Thermal",extra:"&q=other",advance:true,thermalPolicy:policy}),{advanced:false,clicked:0});
});
test("legacy ambiguous thermal results are not displayed or alerted after update",()=>{
  const item=(title,id)=>({id:String(id),title,url:"https://www.equip-bid.com/item/"+title.toLowerCase().replace(/[^a-z0-9]+/g,"-")+"-"+id});
  const safe=ordinary.map((title,i)=>item(title,i+1)),unsafe=excluded.map((title,i)=>item(title,i+20));
  const search={id:"t",url:keywordURL("Thermal"),initialized:true,seen:[],latest:[...safe,...unsafe],unread:unsafe};
  assert.equal(equipOnlySearches([search])[0].latest.length,safe.length);
  assert.equal(collectResultSets([search]).latest.length,safe.length);
  assert.equal(collectResultSets([search]).unread.length,0);
  const updated=compare(search,[...safe,...unsafe]);
  assert.equal(updated.latest.length,safe.length);assert.equal(updated.fresh.length,safe.length);
  assert.ok(updated.unread.every(thermalHouseholdListing));
});
test("thermal search without the household policy fails closed",async()=>{
  const r=await read({query:"Thermal",titles:ordinary});
  assert.ok(r.error);assert.equal(r.items,undefined);
});
