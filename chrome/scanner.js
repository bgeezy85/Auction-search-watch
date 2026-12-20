// Executed in the inactive results tab; reads only public search result cards.
export async function readResults(priorIds = [], maxWait = 18000, thermalPolicy = null) {

  // Only use city/region text printed inside the matching listing card.
  function listingCard(anchor){
    let card=anchor.closest('[id^="itemCard-"]');
    if(!card){
      for(let p=anchor.parentElement;p&&p.tagName!=="MAIN"&&p.tagName!=="BODY";p=p.parentElement){
        const ids=new Set([...p.querySelectorAll('a[href*="/item/"]')].map(a=>{try{return new URL(a.href).pathname;}catch{return ""}}));
        if(ids.size>1)break;
        if(ids.size===1)card=p;
      }
    }
    return card;
  }
  function auctionHouse(anchor){
    const card=listingCard(anchor);
    if(!card)return "";
    const hrefPattern=/^\/seller\/\d+/i;
    for(const a of card.querySelectorAll("a[href]")){
      try{
        if(!hrefPattern.test(new URL(a.href).pathname))continue;
        const name=(a.textContent.trim()||a.getAttribute("aria-label")||a.getAttribute("title")||"").replace(/\s+/g," ").trim();
        if(name&&name.length<=160)return name;
      }catch{}
    }
    return "";
  }
  // Prefer the photo inside the same listing link; never use another card's images.
  function listingImage(anchor){
    const card=listingCard(anchor);
    if(!card)return "";
    let target;
    try{target=new URL(anchor.href).pathname.replace(/\/$/,"");}catch{return "";}
    const sameLink=a=>{try{return new URL(a.href).pathname.replace(/\/$/,"")===target;}catch{return false;}};
    const ignored=/(?:^|[\s/_-])(?:logo|avatar|placeholder|spacer|spinner|transparent|tracking|no[-_ ]?image|no[-_ ]?photo|default[-_ ]?image)(?:[\s/_.-]|$)/i;
    function photoUrl(img){
      const attrs=[img.currentSrc,img.getAttribute("data-src"),img.getAttribute("data-original"),img.getAttribute("src"),img.src];
      const lazySet=img.getAttribute("data-srcset")||img.getAttribute("srcset");
      if(lazySet)for(const part of lazySet.split(","))attrs.push(part.trim().split(/\s+/)[0]);
      for(const raw of attrs){
        if(!raw||raw.length>2048||ignored.test(raw))continue;
        try{
          const u=new URL(raw,document.baseURI||anchor.href);
          if(u.protocol==="https:"&&!u.username&&!u.password&&(!u.port||u.port==="443")&&!/\.(?:svg|ico)(?:$|\?)/i.test(u.pathname))return u.href;
        }catch{}
      }
      return "";
    }
    let chosen="",best=-1;
    const photos=[...card.querySelectorAll("img")];
    for(const [i,img] of photos.entries()){
      const context=[img.getAttribute("alt"),img.getAttribute("class"),img.getAttribute("id")].filter(Boolean).join(" ");
      if(ignored.test(context))continue;
      const link=img.closest("a[href]");
      if(link&&!sameLink(link))continue; // Excludes logos linked to seller or another lot.
      const url=photoUrl(img);if(!url)continue;
      const w=Number(img.naturalWidth||img.width||img.getAttribute("width")||0);
      const h=Number(img.naturalHeight||img.height||img.getAttribute("height")||0);
      if((w>0&&w<32)||(h>0&&h<32))continue;
      const score=(link&&sameLink(link)?1000:0)+(/photo|thumbnail|image|picture/i.test(context)?50:0)+Math.min(20,Math.min(w,h)/20)-i/100;
      if(score>best){best=score;chosen=url;}
    }
    return chosen;
  }
  function ordinaryDetail(title){
    const t=String(title||"").toLowerCase().replace(/[-_+]/g," ");
    return /\b(?:desk|chair|sofa|couch|table|workbench|bookcase|bookshelf|dresser|nightstand|refrigerator|dishwasher|washing machine|microwave|toaster|stand mixer|sewing machine|air fryer|vacuum cleaner|computer monitor|laptop|3d printer|laser engraver|garden hose|lawn mower|planter|lamp|rug|wall art|coffee maker|cookware|glassware|housewares|tumbler|mug|lego|science activity kit)\b/i.test(t)
      && !/\b(?:firearms?|guns?|ammunition|ammo|rifles?|shotguns?|pistols?|revolvers?|handguns?|suppressors?|silencers?|weapons?|explosives?|grenades?|crossbows?|switchblades?|brass knuckles|tactical|cartridges?|receivers?|magazines?|glock|ar 15|ak 47|9mm|300 blk|assorted|mixed lot|mystery)\b/i.test(t);
  }
  function listingExtras(anchor,title){
    const unavailable={currentBidCents:null,bidCheckedAt:null};
    if(!ordinaryDetail(title))return unavailable;
    const card=listingCard(anchor);if(!card)return unavailable;
    const text=String(card.innerText||"").slice(0,5000);
    if(/\b(?:firearms?|guns?|ammunition|ammo|rifles?|shotguns?|pistols?|revolvers?|handguns?|suppressors?|silencers?|weapons?|explosives?|grenades?|crossbows?|switchblades?|brass knuckles|tactical|cartridges?|receivers?|magazines?|glock|ar 15|ak 47|9mm|300 blk)\b/i.test(text.replace(/[-_+]/g," ")))return unavailable;
    // The current bid is either labelled or displayed on its own line beside a positive bid count.
    const values=new Set();
    const pattern=/\b(?:current|high(?:est)?)\s+bid\s*:?\s*\$\s*(\d{1,3}(?:,\d{3})+|\d+)(?:\.(\d{2}))?(?![\d.,])/gi;
    for(const m of text.matchAll(pattern)){
      const cents=Number(m[1].replace(/,/g,""))*100+Number(m[2]||0);
      if(Number.isSafeInteger(cents)&&cents>=0&&cents<=999999999)values.add(cents);
    }
    // Search-card format: "$1" beside "1 bids". The next-bid
    // button starts with "Bid:", and is not a current bid.
    const byCount=/(?:^|\n)[^\S\r\n]*\$\s*(\d{1,3}(?:,\d{3})+|\d+)(?:\.(\d{2}))?\s+[1-9]\d*\s+bids?\b/gi;
    for(const m of text.matchAll(byCount)){
      // Do not accept an amount after a split-line starting/next-bid label.
      const before=text.slice(0,m.index).trimEnd().split(/\r?\n/).pop()||"";
      if(/\b(?:starting|next|minimum|max(?:imum)?)\s+bid\s*:?\s*$/i.test(before)||/^\s*bid\s*:?\s*$/i.test(before))continue;
      const cents=Number(m[1].replace(/,/g,""))*100+Number(m[2]||0);
      if(Number.isSafeInteger(cents)&&cents>=0&&cents<=999999999)values.add(cents);
    }
    const cents=values.size===1?[...values][0]:null;
    return {currentBidCents:cents,bidCheckedAt:cents===null?null:Date.now()};
  }
  function auctionLocation(anchor){
    const card=listingCard(anchor);
    if(!card)return "";
    const regions="AL|AK|AZ|AR|CA|CO|CT|DE|FL|GA|HI|ID|IL|IN|IA|KS|KY|LA|ME|MD|MA|MI|MN|MS|MO|MT|NE|NV|NH|NJ|NM|NY|NC|ND|OH|OK|OR|PA|RI|SC|SD|TN|TX|UT|VT|VA|WA|WV|WI|WY|DC|AB|BC|MB|NB|NL|NS|NT|NU|ON|PE|QC|SK|YT|Alabama|Alaska|Arizona|Arkansas|California|Colorado|Connecticut|Delaware|Florida|Georgia|Hawaii|Idaho|Illinois|Indiana|Iowa|Kansas|Kentucky|Louisiana|Maine|Maryland|Massachusetts|Michigan|Minnesota|Mississippi|Missouri|Montana|Nebraska|Nevada|New Hampshire|New Jersey|New Mexico|New York|North Carolina|North Dakota|Ohio|Oklahoma|Oregon|Pennsylvania|Rhode Island|South Carolina|South Dakota|Tennessee|Texas|Utah|Vermont|Virginia|Washington|West Virginia|Wisconsin|Wyoming|District of Columbia|Alberta|British Columbia|Manitoba|New Brunswick|Newfoundland and Labrador|Nova Scotia|Ontario|Prince Edward Island|Quebec|Saskatchewan|Yukon";
    const re=new RegExp("^[\\p{L}][\\p{L} .’'-]{0,60},\\s*(?:"+regions+")(?:\\s+\\d{5}(?:-\\d{4})?)?$","iu");
    const clean=s=>String(s||"").trim().replace(/^(?:location|pickup location|pickup)\s*:\s*/i,"").replace(/\s+/g," ");
    const valid=s=>re.test(s)&&s!==clean(anchor.textContent);
    const prioritized=[];
    for(const el of card.querySelectorAll('[class*="location" i],[class*="address" i],[title],[aria-label]')){
      if(el.closest("a[href*='/lot/'],a[href*='/item/']"))continue;
      for(const raw of [el.getAttribute("title"),el.getAttribute("aria-label"),el.innerText]){const s=clean(raw);if(valid(s))prioritized.push(s);}
    }
    if(prioritized.length)return prioritized[0];
    const candidates=[...new Set((card.innerText||"").split(/\n/).map(clean).filter(valid))];
    return candidates.length===1?candidates[0]:"";
  }
  // Filter the broad thermal search before extracting any listing metadata.
  // Count opaque per-check keys for excluded cards, never expose their item IDs.
  function thermalOrdinary(title,url,card){
    if(!card)return false;
    const clean=v=>String(v||"").replace(/[-_+]/g," ");
    let path;try{path=decodeURIComponent(new URL(url).pathname);}catch{return false;}
    const t=clean(title),details=clean(card?.innerText||"");
    return /\bthermal\b/i.test(t)&&new RegExp(thermalPolicy.positive,"i").test(t)&&
      !new RegExp(thermalPolicy.excluded,"i").test(t+" "+clean(path)+" "+details);
  }
  const countKey=async id=>Array.from(new Uint8Array(await crypto.subtle.digest("SHA-256",new TextEncoder().encode(thermalPolicy.salt+":"+id))),b=>b.toString(16).padStart(2,"0")).join("");
  const start = Date.now();
  const old = priorIds.join(",");
  let stableSince = 0, last = "";
  while (Date.now()-start < maxWait) {
    if(!["equip-bid.com","www.equip-bid.com","ebauction.com","www.ebauction.com"].includes(location.hostname))return {error:"Unsupported auction website.",blocked:true};
    if(!/^\/item\/?$/.test(location.pathname))return {error:"The site redirected away from item search."};
    const bodyText=(document.body?.innerText||"").slice(0,12000);
    if(/(?:access denied|request blocked|verify (?:that )?you are human|security challenge|too many requests)/i.test(bodyText)&&!document.querySelector('[id^="itemCard-"]'))return {error:"Website access restricted. Automatic checks stopped.",blocked:true};
    const heading = [...document.querySelectorAll("main h1")].find(el => /^Items\s*\([\d,]+\)/i.test(el.textContent.trim()));
    const count = heading ? Number(heading.textContent.match(/\(([\d,]+)\)/)[1].replaceAll(",","")) : null;
    let thermalQuery=false;
    try{const p=new URL(location.href).searchParams;thermalQuery=[...p.getAll("searchText"),...p.getAll("q")].some(v=>v.trim().toLowerCase()==="thermal");}catch{}
    if(thermalQuery!==!!thermalPolicy)return {error:"Search changed or household filter unavailable. Previous results retained."};
    const map = new Map(),raw=new Set();
    function record(id,link,title,card){
      raw.add(id);
      if(thermalQuery&&!thermalOrdinary(title,link.href,card))return;
      map.set(id,{id,title:title.trim().slice(0,240),url:link.href,location:auctionLocation(link),house:auctionHouse(link),imageUrl:listingImage(link),...listingExtras(link,title)});
    }
    for (const card of document.querySelectorAll('main [id^="itemCard-"]')) {
      const id = card.id.match(/^itemCard-(\d+)$/)?.[1];
      const link = [...card.querySelectorAll('a[href^="/item/"],a[href*="/item/"]')].find(a=>a.querySelector("h5,h4,h3")) || card.querySelector('a[href^="/item/"],a[href*="/item/"]');
      const title = link?.querySelector("h5,h4,h3")?.textContent || link?.textContent || link?.querySelector("img")?.alt;
      if (id && link && title?.trim()) record(id,link,title,card);
    }
    // Alternate markup uses a heading within a link even if card IDs change.
    if (!raw.size) for (const h of document.querySelectorAll("main a[href*='/item/'] h5, main a[href*='/item/'] h4, main a[href*='/item/'] h3")) {
      const a=h.closest("a"), id = new URL(a.href).pathname.match(/-(\d+)\/?$/)?.[1];
      if (id && h.textContent.trim()) record(id,a,h.textContent,listingCard(a));
    }
    const items=[...map.values()], pageKeys=thermalQuery?await Promise.all([...raw].map(countKey)):items.map(x=>x.id),signature=pageKeys.join(",");
    // Match the existing navigation control for clearly everyday household searches.
    // No new selector/requests for ambiguous search terms or arbitrary filters.
    let householdPagination=false;
    try {
      const params=new URL(location.href).searchParams;
      const allowedKeys=new Set(["searchText","sorting","page","pageNumber","pagenumber","pageNum","pn"]);
      const term=String(params.get("searchText")||"").trim().toLowerCase();
      householdPagination=params.getAll("searchText").length===1&&[...params.keys()].every(k=>allowedKeys.has(k))&&
        (/^(?:chairs?|desks?|sofas?|furniture|storage bins?|lego)$/.test(term)||(term==="thermal"&&thermalQuery));
    } catch {}
    const next = document.querySelector(householdPagination
      ? 'nav[aria-label="Go to page"] button[aria-label="Next"],nav[aria-label="Pagination"] button[aria-label="Next page"],button[aria-label="Next page"],main a[role="button"][aria-label="Next page"]'
      : 'nav[aria-label="Pagination"] button[aria-label="Next page"],button[aria-label="Next page"]');
    const ready = count !== null && ((count===0 && !pageKeys.length) || (count>0 && pageKeys.length>0));
    if (ready && (!old || signature !== old)) {
      if (signature !== last || !stableSince) {last=signature;stableSince=Date.now();}
      if (Date.now()-stableSince >= 900) return {items,count,...(thermalQuery?{pageKeys}:{}),hasNext:!!next&&!next.disabled&&next.getAttribute("aria-disabled")!=="true"};
    } else stableSince=0;
    await new Promise(r=>setTimeout(r,300));
  }
  return {error:"Results did not finish loading or the site layout changed. Try opening the search manually."};
}
export function advancePage(thermalApproved=false) {
  let householdPagination=false;
  try {
    const params=new URL(location.href).searchParams;
    const allowedKeys=new Set(["searchText","sorting","page","pageNumber","pagenumber","pageNum","pn"]);
    const term=String(params.get("searchText")||"").trim().toLowerCase();
    householdPagination=params.getAll("searchText").length===1&&[...params.keys()].every(k=>allowedKeys.has(k))&&
      (/^(?:chairs?|desks?|sofas?|furniture|storage bins?|lego)$/.test(term)||(term==="thermal"&&thermalApproved));
  } catch {}
  const next=document.querySelector(householdPagination
    ? 'nav[aria-label="Go to page"] button[aria-label="Next"],nav[aria-label="Pagination"] button[aria-label="Next page"],button[aria-label="Next page"],main a[role="button"][aria-label="Next page"]'
    : 'nav[aria-label="Go to page"] button[aria-label="Next"],nav[aria-label="Pagination"] button[aria-label="Next page"],button[aria-label="Next page"]');
  if (!next || next.disabled || next.getAttribute("aria-disabled")==="true") return false;
  next.click(); return true;
}
