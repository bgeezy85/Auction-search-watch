import {allowedListing} from "./core.js";
// Every listing provides its own metadata; no keyword-level gating.
export function safeListingExtras(item,now=Date.now()){
  const none={currentBidCents:null,bidCheckedAt:null};
  if(!allowedListing(item))return none;
  const amount=item.currentBidCents,checked=item.bidCheckedAt;
  const valid=Number.isSafeInteger(amount)&&amount>=0&&amount<=999999999&&Number.isSafeInteger(checked)&&checked>=1577836800000&&checked<=now+60000;
  return {currentBidCents:valid?amount:null,bidCheckedAt:valid?checked:null};
}
export function bidText(amount){return amount===null||amount===undefined?"Price unavailable":new Intl.NumberFormat("en-US",{style:"currency",currency:"USD"}).format(amount/100);}
