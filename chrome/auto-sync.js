import {readProfile} from "./profile.js";
export const SYNC_ALARM="auction-settings-sync";
export function endpoint(raw){
  const u=new URL(String(raw).trim());
  if(u.protocol!=="https:"||u.username||u.password||u.search||u.hash)throw Error("Enter an HTTPS sync server URL.");
  return u.origin+u.pathname.replace(/\/+$/,"")+"/v1/sync";
}
export async function exchange(config,profile,publishSettings){
  const url=endpoint(config.url);
  if(!config.token||config.token.length<32)throw Error("Enter the server's private sync token.");
  const response=await fetch(url,{method:"POST",headers:{"Content-Type":"application/json","Authorization":"Bearer "+config.token},body:JSON.stringify({profile,publishSettings}),redirect:"error",credentials:"omit",cache:"no-store",signal:AbortSignal.timeout(12000)});
  if(!response.ok)throw Error("Sync server returned HTTP "+response.status+".");
  const body=await response.text();
  if(body.length>300000)throw Error("Sync response too large.");
  return readProfile(JSON.parse(body).profile);
}
