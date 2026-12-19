import {createServer} from "node:http";
import {timingSafeEqual} from "node:crypto";
import {readFileSync,writeFileSync,renameSync,mkdirSync} from "node:fs";
import {dirname} from "node:path";
import {readProfile,PROFILE_FORMAT} from "../chrome/profile.js";

const limit=300000;
export function mergeProfiles(previous,incoming,publishSettings){
  const current=previous?readProfile(previous):{groups:[],theme:null,area:null};
  const next=readProfile(incoming);
  const groups=current.groups.map(g=>({name:g.name,searches:g.searches.slice()}));
  const key=x=>x.site+"|"+x.keyword.toLowerCase();
  const keys=new Set(groups.flatMap(g=>g.searches.map(key)));
  for(const g of next.groups){
    const remaining=g.searches.filter(s=>!keys.has(key(s)));
    if(!remaining.length||groups.length>=100)continue;
    groups.push({name:g.name,searches:remaining});
    for(const entry of remaining)keys.add(key(entry));
  }
  return {format:PROFILE_FORMAT,version:1,groups,settings:{
    theme:(publishSettings?next.theme:current.theme)??current.theme??next.theme??"dark",
    area:(publishSettings?next.area:current.area)??current.area??next.area??{enabled:false,zip:"",miles:50}
  }};
}
function equal(a,b){const x=Buffer.from(a),y=Buffer.from(b);return x.length===y.length&&timingSafeEqual(x,y);}
export function start({token,filename,port=8787,host="127.0.0.1"}){
  if(typeof token!=="string"||token.length<32)throw Error("Set a unique sync token of at least 32 characters.");
  mkdirSync(dirname(filename),{recursive:true,mode:0o700});
  let profile=null;
  try{profile=JSON.parse(readFileSync(filename,"utf8"));readProfile(profile);}
  catch(e){if(e.code!=="ENOENT")throw e;}
  const server=createServer(async(req,res)=>{
    res.setHeader("Content-Type","application/json");
    res.setHeader("Cache-Control","no-store");
    const send=(code,json)=>{res.statusCode=code;res.end(JSON.stringify(json));};
    if(req.method!=="POST"||req.url!=="/v1/sync")return send(404,{error:"Not found"});
    if(!equal(req.headers.authorization||"","Bearer "+token))return send(401,{error:"Unauthorized"});
    if(!String(req.headers["content-type"]||"").startsWith("application/json"))return send(415,{error:"JSON required"});
    try{
      let size=0;const chunks=[];
      for await(const chunk of req){size+=chunk.length;if(size>limit){send(413,{error:"Profile too large"});return;}chunks.push(chunk);}
      const payload=JSON.parse(Buffer.concat(chunks).toString("utf8"));
      const updated=mergeProfiles(profile,payload.profile,payload.publishSettings===true);
      const text=JSON.stringify(updated);
      if(Buffer.byteLength(text)>limit)return send(413,{error:"Profile too large"});
      if(text!==JSON.stringify(profile)){writeFileSync(filename+".tmp",text,{mode:0o600});renameSync(filename+".tmp",filename);}
      profile=updated;send(200,{profile});
    }catch{send(400,{error:"Invalid settings profile"});}
  });
  server.requestTimeout=15000;server.headersTimeout=10000;
  return server.listen(port,host);
}
if(process.argv[1]&&new URL(import.meta.url).pathname===process.argv[1]){
  start({token:process.env.AUCTION_SYNC_TOKEN,filename:process.env.AUCTION_SYNC_FILE||"./private-sync/profile.json",port:Number(process.env.PORT||8787)});
  console.log("Personal settings sync listening on localhost.");
}
