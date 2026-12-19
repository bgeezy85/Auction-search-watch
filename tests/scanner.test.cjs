const test=require('node:test');
const assert=require('node:assert/strict');
const fs=require('node:fs'),vm=require('node:vm');
const src=fs.readFileSync('app/src/main/assets/snapshot.js','utf8');
const link=(id,title)=>({href:'https://hibid.com/lot/'+id+'/table',textContent:title,querySelector:()=>null,getAttribute:()=>null,closest:()=>null,parentElement:null});
function scan({text,items=[],next=false,cardFallback=false,busy=false}){
  const links=items.map(([id,title])=>link(id,title));
  const cards=cardFallback?links.map(a=>({querySelectorAll:()=>[Object.assign(a,{matches:()=>false})]})):[];
  const main={innerText:text,querySelector:()=>cards[0]||null,
    querySelectorAll(sel){if(sel==='app-auction-lot-card')return cards;if(sel.includes('app-auction-lot-card__title'))return cardFallback?[]:links;if(sel.includes('aria-busy'))return busy?[{getAttribute:()=>null,getClientRects:()=>[{}]}]:[];return []}};
  const n={disabled:false,getAttribute:()=>null};
  const document={querySelector(sel){return sel.startsWith('main')?main:sel.startsWith('nav')&&next?n:null;}};
  return JSON.parse(JSON.stringify(vm.runInNewContext(src,{location:{hostname:'hibid.com',pathname:'/lots'},document,URL})));
}
test('normal first page with a Next control',()=>{
  const r=scan({text:'Showing 1 - 2 of 8 lots',items:[[1,'Wood table'],[2,'Desk']],next:true});
  assert.equal(r.ready,true);assert.equal(r.items.length,2);assert.equal(r.hasNext,true);assert.equal(r.moreExpected,true);
});
test('final page',()=>{
  const r=scan({text:'Showing 7 – 8 of 8 lots',items:[[7,'Bench'],[8,'Chair']]});
  assert.equal(r.ready,true);assert.equal(r.hasNext,false);assert.equal(r.moreExpected,false);
});
test('mobile result card without a count label',()=>{
  const r=scan({text:'Search results',items:[[9,'Coffee table']],cardFallback:true});
  assert.equal(r.ready,true);assert.equal(r.items[0].id,'9');
});
test('verified empty result',()=>assert.equal(scan({text:'No lots found'}).ready,true));
test('loading screen must not establish baseline',()=>assert.equal(scan({text:'Loading results'}).ready,false));
test('visible progress spinner must wait',()=>assert.equal(scan({text:'Showing 1–1 of 1 lots',items:[[1,'Table']],busy:true}).ready,false));
test('count indicates missing next page',()=>assert.equal(scan({text:'Showing 1–2 of 8 lots',items:[[1,'Table'],[2,'Desk']]}).moreExpected,true));
test('blocked page not treated as an empty result',()=>assert.ok(scan({text:'Access denied'}).error));

function photoScan(images) {
  const a={href:'https://hibid.com/lot/12/wood-table',textContent:'Wood table',querySelector:()=>null,getAttribute:()=>null,matches:()=>true};
  const seller={href:'https://hibid.com/company/20',textContent:'Sample Auction Company',getAttribute:()=>null};
  const other={href:'https://hibid.com/lot/99/other-table',textContent:'Other table',getAttribute:()=>null};
  const makeImg=opt=>({
    currentSrc:opt.current||'',src:opt.src||'',width:opt.width??300,height:opt.height??200,naturalWidth:opt.width??300,naturalHeight:opt.height??200,
    getAttribute(name){return name==='src'?opt.src||'':name==='data-src'?opt.lazy||'':name==='alt'?opt.alt||'':name==='class'?opt.className||'':null;},
    closest(){return opt.owner==='seller'?seller:opt.owner==='other'?other:opt.owner==='none'?null:a;}
  });
  const card={innerText:'',querySelectorAll(sel){if(sel==='img')return images.map(makeImg);if(sel==='a[href]')return [a,seller];if(sel.includes('/lot/'))return [a];return [];}};
  a.closest=()=>card;a.parentElement=card;
  const main={innerText:'Showing 1 - 1 of 1 lots',querySelector:()=>card,querySelectorAll(sel){if(sel==='app-auction-lot-card')return [card];if(sel.includes('app-auction-lot-card__title'))return [a];return [];}};
  const document={baseURI:'https://hibid.com/lots',querySelector(sel){return sel.startsWith('main')?main:null;}};
  return JSON.parse(JSON.stringify(vm.runInNewContext(src,{location:{hostname:'hibid.com',pathname:'/lots'},document,URL}))).items[0];
}
test('main photo belongs to the same listing, never a seller logo or another item',()=>{
  const r=photoScan([
    {src:'https://images.example.com/seller-logo.jpg',owner:'seller',alt:'Seller logo'},
    {src:'https://images.example.com/other-table.jpg',owner:'other'},
    {src:'https://images.example.com/main-table.jpg',owner:'lot',alt:'Wood table'},
    {src:'https://images.example.com/secondary.jpg',owner:'none'}
  ]);
  assert.equal(r.imageUrl,'https://images.example.com/main-table.jpg');
});
test('lazy-loaded main photo is used instead of placeholder',()=>{
  const r=photoScan([{src:'https://images.example.com/placeholder.png',current:'https://images.example.com/placeholder.png',lazy:'https://images.example.com/wood-table.jpg',owner:'lot'}]);
  assert.equal(r.imageUrl,'https://images.example.com/wood-table.jpg');
});
test('invalid or non-HTTPS photos are not saved',()=>{
  const r=photoScan([{src:'http://images.example.com/photo.jpg',owner:'lot'},{src:'data:image/gif;base64,abc',owner:'lot'},{src:'https://images.example.com/company-logo.png',owner:'seller'}]);
  assert.equal(r.imageUrl,'');
});
test('missing photo does not prevent valid listing results',()=>assert.equal(photoScan([]).title,'Wood table'));
