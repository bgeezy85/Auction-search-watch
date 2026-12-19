import {ordinaryGoods,allowedListing,safeImage} from "./core.js";
// Metadata is limited to clearly ordinary goods and never triggers page reads.
function ordinaryDetail(title){
  const t=String(title||"").toLowerCase().replace(/[-_+]/g," ");
  return ordinaryGoods(t)&&/\b(?:desk|chair|sofa|couch|table|workbench|bookcase|bookshelf|dresser|nightstand|refrigerator|dishwasher|washing machine|microwave|toaster|stand mixer|sewing machine|air fryer|vacuum cleaner|computer monitor|laptop|3d printer|laser engraver|garden hose|lawn mower|planter|lamp|rug|wall art|coffee maker|cookware|glassware|housewares|tumbler|mug)\b/i.test(t)
    && !/\b(?:tactical|assorted|mixed lot|mystery)\b/i.test(t);
}
export function safeListingExtras(item,now=Date.now()){
  const none={currentBidCents:null,bidCheckedAt:null,lastAlbumImageUrl:""};
  if(!allowedListing(item)||!ordinaryDetail(item.title))return none;
  const amount=item.currentBidCents,checked=item.bidCheckedAt;
  const valid=Number.isSafeInteger(amount)&&amount>=0&&amount<=999999999&&Number.isSafeInteger(checked)&&checked>=1577836800000&&checked<=now+60000;
  const album=safeImage(item.lastAlbumImageUrl),main=safeImage(item.imageUrl);
  return {currentBidCents:valid?amount:null,bidCheckedAt:valid?checked:null,lastAlbumImageUrl:album&&album!==main?album:""};
}
export function bidText(amount){return amount===null||amount===undefined?"Price unavailable":new Intl.NumberFormat("en-US",{style:"currency",currency:"USD"}).format(amount/100);}
