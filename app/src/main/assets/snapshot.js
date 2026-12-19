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
  // Prefer the photo inside the same listing link; never use another card's images.
  function listingImage(anchor,hibid){
    const card=listingCard(anchor,hibid);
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
  if(hibid?!/^\/lots(?:\/|$)/.test(location.pathname):!/^\/item\/?$/.test(location.pathname))
    return {error:"The site redirected away from the public item search."};
  const main=document.querySelector("main,[role=main]") || (hibid&&document.querySelector("app-auction-lot-card")?document.querySelector("body"):null);
  if(!main)return {ready:false,reason:"Public search page is still loading"};
  const text=(main.innerText||"").replace(/\s+/g," ");
  if(/\b(?:access denied|request blocked|verify (?:that )?you are human|security challenge|too many requests)\b/i.test(text)&&!main.querySelector("app-auction-lot-card,[id^='itemCard-']"))
    return {error:"Website access is restricted. Open the search manually to check the site's message."};
  let count=null,end=null,map=new Map(),next=null,empty=false;
  if(hibid){
    const m=text.match(/(?:showing\s+)?[\d,]+\s*(?:[-–—]|to)\s*([\d,]+)\s+of\s+([\d,]+)\s*(?:lots?|results?|items?)/i);
    if(m){end=Number(m[1].replace(/,/g,""));count=Number(m[2].replace(/,/g,""));}
    empty=/(?:no (?:lots|results|items) (?:found|match(?:ed|ing)?)|no results found|0\s+(?:lots|results)\s+found|your search returned no (?:lots|results))/i.test(text);
    if(empty)count=0;
    // Mobile and desktop can render different title markup. Only read public result-card links.
    const links=new Set(main.querySelectorAll('a.app-auction-lot-card__title[href*="/lot/"]'));
    for(const card of main.querySelectorAll("app-auction-lot-card")){
      const anchors=[...card.querySelectorAll('a[href*="/lot/"]')];
      const a=anchors.find(x=>x.matches(".app-auction-lot-card__title")||x.querySelector("h2,h3,h4,h5"))||anchors.find(x=>x.textContent.trim().length>3);
      if(a)links.add(a);
    }
    for(const a of links){
      try{
        const id=new URL(a.href).pathname.match(/^\/lot\/(\d+)(?:\/|$)/)?.[1];
        const title=(a.querySelector("h2,h3,h4,h5")?.textContent||a.textContent||a.getAttribute("aria-label")||"").trim();
        if(id&&title)map.set(id,{id,title:title.slice(0,240),url:a.href,location:auctionLocation(a,hibid),house:auctionHouse(a,hibid),imageUrl:listingImage(a,hibid)});
      }catch{}
    }
  } else {
    const h=[...main.querySelectorAll("h1")].find(el=>/^Items\s*\([\d,]+\)/i.test(el.textContent.trim()));
    if(h)count=Number(h.textContent.match(/\(([\d,]+)\)/)[1].replace(/,/g,""));
    for(const a of main.querySelectorAll("a[href*='/item/']")){
      try {
        const title=a.querySelector("h5,h4,h3")?.textContent?.trim(),id=new URL(a.href).pathname.match(/-(\d+)\/?$/)?.[1];
        if(id&&title)map.set(id,{id,title:title.slice(0,240),url:a.href,location:auctionLocation(a,hibid),house:auctionHouse(a,hibid),imageUrl:listingImage(a,hibid)});
      }catch{}
    }
    empty=count===0;
  }
  next=document.querySelector('nav[aria-label="Go to page"] button[aria-label="Next"],nav[aria-label="Pagination"] button[aria-label="Next page"],button[aria-label="Next page"],nav[aria-label*="pagination" i] button[aria-label="Next"]');
  const hasNext=!!next&&!next.disabled&&next.getAttribute("aria-disabled")!=="true";
  const items=[...map.values()];
  const busy=[...main.querySelectorAll('[aria-busy="true"],[role="progressbar"]')].some(e=>e.getAttribute("aria-hidden")!=="true"&&e.getClientRects().length>0);
  const ready=!busy&&((empty&&!items.length)||(items.length>0&&(count===null||count>0)));
  return {ready,items,hasNext,moreExpected:end!==null&&count!==null&&end<count,reason:busy?"Website is loading results":items.length?"Waiting for stable results":"No readable public results yet"};
})()
