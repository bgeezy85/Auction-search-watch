import {test} from "node:test";
import assert from "node:assert/strict";
import {mkdtempSync,rmSync} from "node:fs";
import {tmpdir} from "node:os";
import {join} from "node:path";
import {once} from "node:events";
import {start,mergeProfiles} from "../sync-server/server.mjs";
import {endpoint} from "../chrome/auto-sync.js";
const profile=(keyword,theme="dark")=>({format:"auction-watch-settings",version:1,groups:[{name:keyword,searches:[{site:"equip",keyword}]}],settings:{theme,area:{enabled:false,zip:"",miles:50}}});
test("merge is additive; only subsequent local settings edits overwrite shared settings",()=>{
 let a=mergeProfiles(null,profile("workbench"),false);
 a=mergeProfiles(a,profile("chair","light"),false);
 assert.equal(a.groups.length,2);assert.equal(a.settings.theme,"dark");
 a=mergeProfiles(a,profile("chair","light"),true);assert.equal(a.groups.length,2);assert.equal(a.settings.theme,"light");
});
test("personal server authenticates two simulated clients and saves validated settings",async()=>{
 const dir=mkdtempSync(join(tmpdir(),"auction-sync-"));const token="test-token-".repeat(4);
 const server=start({token,filename:join(dir,"profile.json"),port:0});
 try{
  await once(server,"listening");
  const url="http://127.0.0.1:"+server.address().port+"/v1/sync";
  const post=(key,p,publishSettings=false)=>fetch(url,{method:"POST",headers:{"Content-Type":"application/json",Authorization:"Bearer "+key},body:JSON.stringify({profile:p,publishSettings})});
  assert.equal((await post("wrong",profile("workbench"))).status,401);
  assert.equal((await post(token,profile("workbench"))).status,200);
  const b=await post(token,profile("chair","light"));assert.equal(b.status,200);
  const shared=(await b.json()).profile;assert.equal(shared.groups.length,2);assert.equal(shared.settings.theme,"dark");
  const invalid=await post(token,{...profile("chair"),version:99});assert.equal(invalid.status,400);
  const c=await post(token,profile("workbench","light"),true);assert.equal((await c.json()).profile.settings.theme,"light");
 }finally{server.closeAllConnections();await new Promise(r=>server.close(r));rmSync(dir,{recursive:true,force:true});}
});
test("clients reject insecure server URLs",()=>{
 assert.equal(endpoint("https://example.com"),"https://example.com/v1/sync");assert.throws(()=>endpoint("http://example.com"));
});
