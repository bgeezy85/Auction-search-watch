(function(){
  // Only use city/region text printed inside the matching listing card.
  function listingCard(anchor, hibid){
    let card=hibid?anchor.closest("app-auction-lot-card"):anchor.closest('[id^="itemCard-"]');
    if(!card){
      for(let p=anchor.parentElement;p&&p.tagName!=="MAIN"&&p.tagName!=="BODY";p=p.parentElement){
        const ids=new Set([...p.querySelectorAll(hibid?'a[href*="/lot/"]':'a[href*="/item/"]')].map(a=>{try{return new URL(a.href).pathname;}catch{return ""}}));
        if(ids.size>1)break;
        if(ids.size===1)card=p;
      }
    }
    return card;
  }
  function auctionHouse(anchor,hibid){
    const card=listingCard(anchor,hibid);
    if(!card)return "";
    const hrefPattern=hibid?/^\/company\/\d+/i:/^\/seller\/\d+/i;
    for(const a of card.querySelectorAll("a[href]")){
      try{
        if(!hrefPattern.test(new URL(a.href).pathname))continue;
        const name=(a.textContent.trim()||a.getAttribute("aria-label")||a.getAttribute("title")||"").replace(/\s+/g," ").trim();
        if(name&&name.length<=160)return name;
      }catch{}
    }
    return "";
  }
  function auctionLocation(anchor,hibid){
    const card=listingCard(anchor,hibid);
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

  const hibid=location.hostname==="hibid.com"||location.hostname.endsWith(".hibid.com");
  const main=document.querySelector("main"), text=main?.innerText||"";
  if(!main)return {ready:false};
  let count=null,map=new Map(), next=null;
  if(hibid){
    if(!/^\/lots(?:\/|$)/.test(location.pathname))return {error:"Unexpected search page"};
    const m=text.match(/Showing\s+[\d,]+\s*[-–]\s*[\d,]+\s+of\s+([\d,]+)\s+lots/i);
    if(m)count=Number(m[1].replaceAll(",",""));
    if(/(?:no lots (?:found|match)|no results found|0 lots found)/i.test(text))count=0;
    for(const a of main.querySelectorAll('a.app-auction-lot-card__title[href*="/lot/"]')){
      const id=new URL(a.href).pathname.match(/^\/lot\/(\d+)(?:\/|$)/)?.[1],title=a.textContent.trim();
      if(id&&title)map.set(id,{id,title:title.slice(0,240),url:a.href,location:auctionLocation(a,hibid),house:auctionHouse(a,hibid)});
    }
    next=main.querySelector('nav[aria-label="Go to page"] button[aria-label="Next"]');
  } else {
    if(!/^\/item\/?$/.test(location.pathname))return {error:"Unexpected search page"};
    const h=[...main.querySelectorAll("h1")].find(el=>/^Items\s*\([\d,]+\)/i.test(el.textContent.trim()));
    if(h)count=Number(h.textContent.match(/\(([\d,]+)\)/)[1].replaceAll(",",""));
    for(const a of main.querySelectorAll("a[href*='/item/']")){
      const title=a.querySelector("h5,h4,h3")?.textContent?.trim(),id=new URL(a.href).pathname.match(/-(\d+)\/?$/)?.[1];
      if(id&&title)map.set(id,{id,title:title.slice(0,240),url:a.href,location:auctionLocation(a,hibid),house:auctionHouse(a,hibid)});
    }
    next=main.querySelector('nav[aria-label="Pagination"] button[aria-label="Next page"],button[aria-label="Next page"]');
  }
  const items=[...map.values()];
  return {ready:count!==null&&(count===0||items.length>0),items,hasNext:!!next&&!next.disabled&&next.getAttribute("aria-disabled")!=="true"};
})()
