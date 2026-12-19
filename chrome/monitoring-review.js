import {isMonitored,ordinaryGoods} from "./core.js";
export function reviewCandidates(searches,{includePreviouslyPaused=false}={}){
  return searches.filter(s=>s?.paused===true&&!s.accessBlocked&&isMonitored(s.url)&&ordinaryGoods(s.name||"")&&(includePreviouslyPaused||s.syncReviewPending===true));
}
// Selection is explicit, never checked by default. The checkbox and dialog
// affect saved preferences only, not the existing request queue or schedule.
export function applyMonitoringReview(searches,offeredIds,selectedIds,mayEnable){
  const offered=new Set(Array.isArray(offeredIds)?offeredIds:[]);
  const selected=new Set(Array.isArray(selectedIds)?selectedIds:[]);
  const eligible=new Set(reviewCandidates(searches,{includePreviouslyPaused:true}).map(s=>s.id));
  return searches.map(s=>{
    if(!offered.has(s.id)||!eligible.has(s.id))return s;
    const {syncReviewPending,...record}=s;
    return mayEnable&&selected.has(s.id)?{...record,paused:false}:record;
  });
}
