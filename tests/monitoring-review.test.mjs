import {test} from "node:test";
import assert from "node:assert/strict";
import {reviewCandidates,applyMonitoringReview} from "../chrome/monitoring-review.js";
import {keywordURL} from "../chrome/core.js";
import {mergeProfile,readProfile} from "../chrome/profile.js";

const saved=(id,name,paused,extra={})=>({id,groupId:id,name,url:keywordURL(name),paused,latest:[{id:"previous"}],unread:[],...extra});
test("review only offers valid paused searches, and new sync is distinguishable from manual pause",()=>{
  const active=saved("active","workbench",false),manual=saved("manual","chair",true);
  const profile=readProfile({format:"auction-watch-settings",version:1,groups:[{name:"Desk",searches:[{site:"equip",keyword:"desk"}]}]});
  const results=mergeProfile([active,manual],profile,()=>"imported").searches;
  assert.equal(results.find(s=>s.id==="manual").paused,true);
  assert.equal(results[2].paused,true);
  assert.equal(results[2].syncReviewPending,true);
  assert.deepEqual(reviewCandidates(results).map(s=>s.id),["imported"]);
  assert.deepEqual(reviewCandidates(results,{includePreviouslyPaused:true}).map(s=>s.id),["manual","imported"]);
  assert.deepEqual(results.slice(0,2),[active,manual]);
});
test("dismiss leaves everything paused; only individually selected offered records can resume",()=>{
  const records=[saved("manual","chair",true),saved("new","desk",true,{syncReviewPending:true}),saved("other","shelf",true,{syncReviewPending:true}),saved("blocked","table",true,{syncReviewPending:true,accessBlocked:true})];
  const dismissed=applyMonitoringReview(records,["new","other"],[],true);
  assert.ok(dismissed.every(s=>s.paused));
  assert.equal(dismissed[1].syncReviewPending,undefined);
  assert.equal(dismissed[2].syncReviewPending,undefined);
  const reviewed=applyMonitoringReview(records,["new","other"],["new","manual","blocked"],true);
  assert.equal(reviewed[0].paused,true);
  assert.equal(reviewed[1].paused,false);
  assert.equal(reviewed[2].paused,true);
  assert.equal(reviewed[3].paused,true);
  assert.deepEqual(reviewed[1].latest,records[1].latest);
  assert.ok(applyMonitoringReview(records,["new"],["new"],false).every(s=>s.paused));
});
