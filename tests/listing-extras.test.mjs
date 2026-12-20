import {test} from "node:test";
import assert from "node:assert/strict";
import {safeListingExtras,bidText} from "../chrome/listing-extras.js";
import {collectResultSets} from "../chrome/results-model.js";
import {keywordURL} from "../chrome/core.js";

const now=Date.now();
const item={id:"12",url:"https://www.equip-bid.com/item/wood-table-12",title:"Wood table",currentBidCents:2550,bidCheckedAt:now,imageUrl:"https://images.example.com/table-main.jpg",lastAlbumImageUrl:"https://images.example.com/table-last.jpg"};
test("valid price and primary image are retained but old album image is ignored",()=>{
  assert.deepEqual(safeListingExtras(item,now),{currentBidCents:2550,bidCheckedAt:now});
  const r=collectResultSets([{id:"a",url:keywordURL("table"),latest:[item],unread:[item]}]);
  assert.equal(r.latest[0].currentBidCents,2550);assert.equal(r.unread[0].bidCheckedAt,now);
  assert.equal(Object.hasOwn(r.latest[0],"lastAlbumImageUrl"),false);assert.equal(Object.hasOwn(r.unread[0],"lastAlbumImageUrl"),false);assert.equal(r.latest[0].imageUrl,item.imageUrl);
  assert.equal(bidText(2550),"$25.50");
});
test("missing or invalid metadata is unavailable, not fabricated",()=>{
  assert.equal(safeListingExtras({...item,currentBidCents:"25.50"},now).currentBidCents,null);
  assert.equal(safeListingExtras({...item,bidCheckedAt:null},now).currentBidCents,null);
  assert.equal(safeListingExtras({...item,title:"Unidentified assorted lot"},now).currentBidCents,2550);
  assert.equal(safeListingExtras({...item,title:"Ruger 10/22 rifle"},now).currentBidCents,2550);
  assert.equal(bidText(null),"Price unavailable");
});

test("LEGO science kits retain the price from the bid count display",()=>{
  const toy={...item,url:"https://www.equip-bid.com/item/klutz-lego-gadgets-12",title:"Klutz LEGO Gadgets STEM Science Activity Kit 58 Pieces",currentBidCents:100};
  assert.deepEqual(safeListingExtras(toy,now),{currentBidCents:100,bidCheckedAt:now});
  const r=collectResultSets([{id:"a",url:keywordURL("lego"),latest:[toy],unread:[toy]}]);
  assert.equal(r.latest[0].currentBidCents,100);
  assert.equal(bidText(r.latest[0].currentBidCents),"$1.00");
});
