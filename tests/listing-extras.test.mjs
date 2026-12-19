import {test} from "node:test";
import assert from "node:assert/strict";
import {safeListingExtras,bidText} from "../chrome/listing-extras.js";
import {collectResultSets} from "../chrome/results-model.js";
import {keywordURL} from "../chrome/core.js";

const now=Date.now();
const item={id:"12",url:"https://www.equip-bid.com/item/wood-table-12",title:"Wood table",currentBidCents:2550,bidCheckedAt:now,imageUrl:"https://images.example.com/table-main.jpg",lastAlbumImageUrl:"https://images.example.com/table-last.jpg"};
test("valid price and distinct last photo are retained in saved result cards",()=>{
  assert.deepEqual(safeListingExtras(item,now),{currentBidCents:2550,bidCheckedAt:now,lastAlbumImageUrl:item.lastAlbumImageUrl});
  const r=collectResultSets([{id:"a",url:keywordURL("table"),latest:[item],unread:[item]}]);
  assert.equal(r.latest[0].currentBidCents,2550);assert.equal(r.unread[0].bidCheckedAt,now);
  assert.equal(bidText(2550),"$25.50");
});
test("missing or invalid metadata is unavailable, not fabricated",()=>{
  assert.equal(safeListingExtras({...item,currentBidCents:"25.50"},now).currentBidCents,null);
  assert.equal(safeListingExtras({...item,bidCheckedAt:null},now).currentBidCents,null);
  assert.equal(safeListingExtras({...item,lastAlbumImageUrl:item.imageUrl},now).lastAlbumImageUrl,"");
  assert.equal(safeListingExtras({...item,title:"Unidentified assorted lot"},now).currentBidCents,null);
  assert.equal(safeListingExtras({...item,title:"Unidentified assorted lot"},now).lastAlbumImageUrl,"");
  assert.equal(bidText(null),"Price unavailable");
});
