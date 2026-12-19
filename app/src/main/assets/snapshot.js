(function(){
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

  if(!["equip-bid.com","www.equip-bid.com","ebauction.com","www.ebauction.com"].includes(location.hostname))return {error:"Unsupported auction website.",accessRestricted:true};
  if(!/^\/item\/?$/.test(location.pathname))
    return {error:"The site redirected away from the public item search."};
  const main=document.querySelector("main,[role=main]");
  if(!main)return {ready:false,reason:"Public search page is still loading"};
  const text=(main.innerText||"").replace(/\s+/g," ");
  if(/\b(?:access denied|request blocked|verify (?:that )?you are human|security challenge|too many requests)\b/i.test(text)&&!main.querySelector("[id^='itemCard-']"))
    return {error:"Website access is restricted. Monitoring has been paused.",accessRestricted:true};
  let count=null,end=null,map=new Map(),next=null,empty=false;
    const h=[...main.querySelectorAll("h1")].find(el=>/^Items\s*\([\d,]+\)/i.test(el.textContent.trim()));
    if(h)count=Number(h.textContent.match(/\(([\d,]+)\)/)[1].replace(/,/g,""));
    for(const a of main.querySelectorAll("a[href*='/item/']")){
      try {
        const title=a.querySelector("h5,h4,h3")?.textContent?.trim(),id=new URL(a.href).pathname.match(/-(\d+)\/?$/)?.[1];
        if(id&&title)map.set(id,{id,title:title.slice(0,240),url:a.href,location:auctionLocation(a),house:auctionHouse(a),imageUrl:listingImage(a),...listingExtras(a,title)});
      }catch{}
    }
    empty=count===0;
  next=document.querySelector('nav[aria-label="Go to page"] button[aria-label="Next"],nav[aria-label="Pagination"] button[aria-label="Next page"],button[aria-label="Next page"],nav[aria-label*="pagination" i] button[aria-label="Next"]');
  const hasNext=!!next&&!next.disabled&&next.getAttribute("aria-disabled")!=="true";
  const items=[...map.values()];
  const busy=[...main.querySelectorAll('[aria-busy="true"],[role="progressbar"]')].some(e=>e.getAttribute("aria-hidden")!=="true"&&e.getClientRects().length>0);
  const ready=!busy&&((empty&&!items.length)||(items.length>0&&(count===null||count>0)));
  return {ready,items,hasNext,moreExpected:end!==null&&count!==null&&end<count,reason:busy?"Website is loading results":items.length?"Waiting for stable results":"No readable public results yet"};
})()
