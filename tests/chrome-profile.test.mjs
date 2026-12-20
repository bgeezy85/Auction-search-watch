import {test} from 'node:test';
import assert from 'node:assert/strict';
import {makeProfile,readProfile,mergeProfile} from '../chrome/profile.js';
import {keywordURL,keywordURLs,searchURL,equipOnlySearches} from '../chrome/core.js';
import {areaFor,parseIndex} from '../chrome/geo.js';
import {filterResults} from '../chrome/results-model.js';

const source=[{id:'one',groupId:'one',name:'Woodwork',url:keywordURL('workbench','equip')},{id:'two',groupId:'one',name:'Woodwork',url:'https://hibid.com/lots?q=workbench'}];
test('portable settings preserve group, theme and radius; imports are idempotent and paused',()=>{
 const exported=makeProfile(source,'dark',{enabled:true,zip:'64101',miles:50});
 assert.equal(exported.format,'auction-watch-settings');assert.equal(exported.groups.length,1);
 const decoded=readProfile(JSON.stringify(exported));
 assert.equal(decoded.theme,'dark');assert.equal(decoded.area.miles,50);
 let seq=0;const merged=mergeProfile([],decoded,()=>String(++seq));
 assert.equal(merged.added,1);assert.equal(merged.searches.length,1);assert.ok(merged.searches.every(x=>x.paused));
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

test('older paired profiles retain only Equip-Bid and removed shortcuts cannot be restored',()=>{
 const legacy={format:'auction-watch-settings',version:1,groups:[{name:'Tools',searches:[{site:'equip',keyword:'workbench'},{site:'hibid',keyword:'workbench'}]},{name:'Old',searches:[{site:'hibid',keyword:'shelf'}]}]};
 const decoded=readProfile(legacy);assert.equal(decoded.groups.length,1);assert.deepEqual(decoded.groups[0].searches,[{site:'equip',keyword:'workbench'}]);
 const existing={...source[0],latest:[{id:'100',title:'Workbench'}],unread:[]};
 assert.deepEqual(equipOnlySearches([existing,source[1]]),[existing]);
 assert.deepEqual(mergeProfile([existing,source[1]],decoded).searches,[existing]);
 assert.equal(searchURL(source[1].url),null);
 assert.deepEqual(keywordURLs('workbench','hibid'),[]);
 assert.deepEqual(keywordURLs('workbench'),[keywordURL('workbench','equip')]);
});
test('firearm and ammunition keywords are accepted by search entry and profiles',()=>{
 assert.ok(searchURL('https://www.equip-bid.com/item?searchText=Ruger+10%2F22&sorting=2'));
 assert.equal(searchURL(keywordURL('9mm ammo')),keywordURL('9mm ammo'));
 assert.deepEqual(keywordURLs('9mm ammo'),[keywordURL('9mm ammo')]);
 const profile={format:'auction-watch-settings',version:1,groups:[{name:'Guns',searches:[{site:'equip',keyword:'rifle'}]}]};
 assert.equal(readProfile(profile).groups[0].searches[0].keyword,'rifle');
 const merged=mergeProfile([],readProfile(profile));
 assert.equal(merged.added,1);assert.equal(new URL(merged.searches[0].url).searchParams.get('searchText'),'rifle');
});

test('search parameters are not restricted: long keywords, http links and non-item paths',()=>{
 const long='a very long keyword '.repeat(12).trim();
 assert.deepEqual(keywordURLs(long),[keywordURL(long)]);
 const norm=u=>{const x=new URL(searchURL(u));return x.origin+x.pathname+'|'+x.searchParams.get('searchText');};
 assert.equal(norm('http://www.equip-bid.com/item?searchText=gun&sorting=2'),'https://www.equip-bid.com/item|gun');
 assert.equal(norm('https://www.equip-bid.com/seller/42?searchText=gun'),'https://www.equip-bid.com/item|gun');
 assert.equal(searchURL('https://www.equip-bid.com/item?searchText=gun&categoryId=7&page=3').includes('categoryId=7'),true);
 assert.equal(searchURL('https://www.equip-bid.com/item?searchText=gun&page=3').includes('page=3'),false);
});

