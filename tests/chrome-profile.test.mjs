import {test} from 'node:test';
import assert from 'node:assert/strict';
import {makeProfile,readProfile,mergeProfile} from '../chrome/profile.js';
import {keywordURL} from '../chrome/core.js';
import {areaFor,parseIndex} from '../chrome/geo.js';
import {filterResults} from '../chrome/results-model.js';

const source=[{id:'one',groupId:'one',name:'Woodwork',url:keywordURL('workbench','equip')},{id:'two',groupId:'one',name:'Woodwork',url:keywordURL('workbench','hibid')}];
test('portable settings preserve group, theme and radius; imports are idempotent and paused',()=>{
 const exported=makeProfile(source,'dark',{enabled:true,zip:'64101',miles:50});
 assert.equal(exported.format,'auction-watch-settings');assert.equal(exported.groups.length,1);
 const decoded=readProfile(JSON.stringify(exported));
 assert.equal(decoded.theme,'dark');assert.equal(decoded.area.miles,50);
 let seq=0;const merged=mergeProfile([],decoded,()=>String(++seq));
 assert.equal(merged.added,1);assert.equal(merged.searches.length,2);assert.ok(merged.searches.every(x=>x.paused));
 assert.equal(mergeProfile(merged.searches,decoded).added,0);
});
test('reject invalid profile metadata; omitted settings are not replaced',()=>{
 const base={format:'auction-watch-settings',version:1,groups:[]};
 assert.equal(readProfile(base).theme,null);
 assert.throws(()=>readProfile({...base,settings:{theme:'unknown'}}));
 assert.throws(()=>readProfile({...base,settings:{area:{enabled:false,zip:'',miles:501}}}));
 assert.throws(()=>readProfile({...base,groups:[{name:'Bad',searches:[{site:'equip',keyword:'https://example.com'}]}]}));
});
test('distance and query filtering reuse a local location index',()=>{
 const index=parseIndex('Z\t64101\t39.1\t-94.6\tKansas City, MO\nC\tkansascity|mo\t39.1\t-94.6\tKansas City, MO');
 const area=areaFor({enabled:true,zip:'64101',miles:50},index);
 const x={title:'Workbench',house:'Local auction',site:'Equip-Bid',location:'Kansas City, MO'};
 assert.equal(filterResults([x],area,{query:'bench'}).rows.length,1);
 assert.equal(filterResults([x],area,{query:'chair'}).rows.length,0);
 assert.equal(area.distance(x),0);
});
