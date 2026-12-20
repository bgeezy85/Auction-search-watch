import {test} from "node:test";
import assert from "node:assert/strict";
import fs from "node:fs";
import vm from "node:vm";
const source=fs.readFileSync(new URL("../chrome/scanner.js",import.meta.url),"utf8")
  .replace("export async function readResults","async function readResults")
  .replace("export function advancePage","function advancePage");
async function read({query="Chair",count=105,first=1,size=40,layout="desktop",disabled=false,ariaDisabled=false,extra="",prior=[]}={}){
  const cards=Array.from({length:size},(_,i)=>{
    const id=String(i+first),title="Dining chair "+id;
    const heading={textContent:title};
    const link={href:"https://www.equip-bid.com/item/dining-chair-"+id,textContent:title,querySelector:()=>heading};
    const card={id:"itemCard-"+id,innerText:"Dining chair\n$5\n1 bids\nBid: $6",querySelector:()=>link,
      querySelectorAll(sel){if(sel.includes("/item/"))return [link];if(sel==="a[href]")return [link];return[];}};
    link.closest=()=>card;
    return card;
  });
  const next={disabled,getAttribute:(name)=>name==="aria-disabled"&&ariaDisabled?"true":null};
  const document={body:{innerText:"Items ("+count+")"},
    querySelectorAll(sel){if(sel==="main h1")return [{textContent:"Items ("+count+")"}];if(sel==='main [id^="itemCard-"]')return cards;return[];},
    querySelector(sel){if(layout==="desktop"&&sel.includes('nav[aria-label="Go to page"]'))return next;
      if(layout==="legacy"&&sel.includes('button[aria-label="Next page"]'))return next;return null;}};
  const location={hostname:"www.equip-bid.com",pathname:"/item",href:"https://www.equip-bid.com/item?searchText="+encodeURIComponent(query)+"&sorting=2"+extra};
  let clock=1700000000000;const Date={now:()=>clock};
  return vm.runInNewContext(source+"\nreadResults(prior,5000)",{URL,location,document,Date,prior,setTimeout(fn,delay){clock+=delay;fn();}});
}
test("ordinary chair search correctly recognizes next and last page on desktop",async()=>{
  const a=await read(),b=await read({first:41,prior:a.items.map(x=>x.id)}),c=await read({first:81,size:25,disabled:true,prior:b.items.map(x=>x.id)});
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
