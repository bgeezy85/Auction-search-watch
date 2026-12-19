export const DEFAULT_AREA={enabled:false,zip:"",miles:50};
let loading;
const norm=s=>String(s).normalize("NFKD").toLowerCase().replace(/[^a-z0-9]/g,"");
export function parseIndex(text){
  const zips=new Map(),cities=new Map();
  for(const line of text.split("\n")){
    const [type,key,la,lo,label]=line.split("\t");
    const lat=Number(la),lon=Number(lo);
    if(key&&Number.isFinite(lat)&&Number.isFinite(lon)&&(type==="Z"||type==="C")) (type==="Z"?zips:cities).set(key,{lat,lon,label});
  }
  return {zips,cities};
}
export function getIndex(){
  return loading ||= fetch(chrome.runtime.getURL("geo/geo_index.tsv")).then(r=>{if(!r.ok)throw Error("Location data unavailable");return r.text();}).then(parseIndex).catch(e=>{loading=null;throw e;});
}
export function pointFor(location,index){
  let text=String(location||"").trim(),m=text.match(/(?:^|\D)(\d{5})(?:-\d{4})?\s*$/);
  if(m){const p=index.zips.get(m[1]);if(p)return p;text=text.slice(0,m.index).trim();}
  const comma=text.lastIndexOf(",");
  if(comma<1)return null;
  const city=text.slice(0,comma).trim(),state=norm(text.slice(comma+1));
  for(const name of [city,city.replace(/^st\.?\s+/i,"Saint "),city.replace(/^ft\.?\s+/i,"Fort "),city.replace(/^saint\s+/i,"St "),city.replace(/^fort\s+/i,"Ft ")]){
    const p=index.cities.get(norm(name)+"|"+state);if(p)return p;
  }
  return null;
}
export function milesBetween(a,b){
  if(!a||!b)return null;
  const rad=Math.PI/180,dlat=(b.lat-a.lat)*rad,dlon=(b.lon-a.lon)*rad;
  const h=Math.sin(dlat/2)**2+Math.cos(a.lat*rad)*Math.cos(b.lat*rad)*Math.sin(dlon/2)**2;
  return 3958.7613*2*Math.asin(Math.sqrt(Math.min(1,Math.max(0,h))));
}
export function areaFor(settings,index){
  const a={...DEFAULT_AREA,...settings},origin=index?.zips.get(a.zip);
  const distances=new Map();
  return {...a,origin,distance(item){const location=String(item.location||"");if(!distances.has(location))distances.set(location,milesBetween(origin,index&&pointFor(location,index)));return distances.get(location);},includes(item){if(!this.enabled)return true;const d=this.distance(item);return d!==null&&d<=this.miles;}};
}
export async function validateArea(raw){
  const a={enabled:!!raw.enabled,zip:String(raw.zip||"").trim(),miles:Number(raw.miles)};
  if(!Number.isInteger(a.miles)||a.miles<1||a.miles>500)throw Error("Enter a radius of 1–500 miles.");
  if((a.enabled||a.zip)&&(!/^\d{5}$/.test(a.zip)||!(await getIndex()).zips.has(a.zip)))throw Error("Enter a valid US ZIP code.");
  return a;
}
