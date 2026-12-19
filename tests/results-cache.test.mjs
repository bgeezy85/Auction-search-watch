import {test} from 'node:test';
import assert from 'node:assert/strict';
import {collectResultSets,prepareResults,filterPrepared,filterResults} from '../chrome/results-model.js';
import {keywordURL} from '../chrome/core.js';

const item=(id,title,house,location)=>({id,url:'https://www.equip-bid.com/item/example-'+id,title,house,location});
test('locally saved ordinary-goods results appear once across overlapping searches',()=>{
  const bench=item('101','Workbench','A Auction','Near');
  const drill=item('102','Cordless drill','B Auction','Far');
  const searches=[
    {id:'a',groupId:'a',url:keywordURL('workbench','equip'),latest:[bench],unread:[bench]},
    {id:'b',groupId:'b',url:keywordURL('tools','equip'),latest:[bench,drill],unread:[bench]},
    {id:'c',groupId:'a',url:'https://hibid.com/lots?q=workbench',latest:[drill],unread:[drill]}
  ];
  const all=collectResultSets(searches);
  assert.deepEqual(all.latest.map(x=>x.id),['101','102']);
  assert.deepEqual(all.unread.map(x=>x.id),['101']);
  assert.equal(all.latest[0].isNew,true);
  assert.equal(all.latest[1].isNew,false);
  assert.deepEqual(collectResultSets(searches,'a').latest.map(x=>x.id),['101']);
});
test('area indexing and sort order are reused while local filters change',()=>{
  const rows=[
    {...item('1','Zebra chair','A Auction','Near'),site:'Equip-Bid'},
    {...item('2','Desk','B Auction','Far'),site:'Equip-Bid'},
    {...item('3','Chair','A Auction','Unknown'),site:'Equip-Bid'},
    {...item('4','Wooden chair','A Auction','Near'),site:'Equip-Bid'}
  ];
  let calls=0;
  const area={enabled:true,miles:25,distance(x){calls++;return {Near:5,Far:45,Unknown:null}[x.location];}};
  const indexed=prepareResults(rows,area);
  assert.equal(indexed.nearby,2);
  assert.equal(indexed.outside,1);
  assert.equal(indexed.unknown,1);
  assert.deepEqual(filterPrepared(indexed,{query:'chair',sort:'title'}).rows.map(x=>x.id),['4','1']);
  const previous=indexed.sorted.get('title');
  assert.deepEqual(filterPrepared(indexed,{region:'all',query:'chair',sort:'title'}).rows.map(x=>x.id),['3','4','1']);
  assert.equal(indexed.sorted.get('title'),previous);
  assert.equal(calls,rows.length);
  assert.deepEqual(filterPrepared(indexed,{region:'outside',sort:'nearest'}).rows.map(x=>x.id),['2']);
  assert.deepEqual(filterPrepared(indexed,{region:'unknown'}).rows.map(x=>x.id),['3']);
  assert.deepEqual(filterResults(rows,area,{region:'all',sort:'nearest'}).rows.map(x=>x.id),['4','1','2','3']);
});
