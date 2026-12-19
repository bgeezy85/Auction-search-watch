const test=require('node:test'),assert=require('node:assert/strict'),fs=require('node:fs'),vm=require('node:vm');
const src=fs.readFileSync('app/src/main/assets/snapshot.js','utf8');

function scan({count=1,items=[[12,'Wood table']],next=false,blocked=false,busy=false,images=[],loading=false}={}){
  const links=items.map(([id,title,cardDetails=""])=>{
    const a={href:'https://www.equip-bid.com/item/wood-table-'+id,textContent:title,querySelector:()=>({textContent:title}),getAttribute:()=>null};
    const seller={href:'https://www.equip-bid.com/seller/20',textContent:'Sample Auction Company',getAttribute:()=>null};
    const other={href:'https://www.equip-bid.com/item/other-99',textContent:'Other table',getAttribute:()=>null};
    const makeImg=opt=>({currentSrc:opt.current||'',src:opt.src||'',width:opt.width??300,height:opt.height??200,naturalWidth:opt.width??300,naturalHeight:opt.height??200,getAttribute(name){return name==='src'?opt.src||'':name==='data-src'?opt.lazy||'':name==='alt'?opt.alt||'':name==='class'?opt.className||'':null;},closest(){return opt.owner==='seller'?seller:opt.owner==='other'?other:opt.owner==='none'?null:a;}});
    const card={innerText:'Lee’s Summit, MO\n'+cardDetails,querySelectorAll(sel){if(sel==='img')return images.map(makeImg);if(sel==='a[href]')return [a,seller];if(sel.includes('/item/'))return [a];return [];}};
    a.closest=()=>card;a.parentElement=card;return a;
  });
  const main={innerText:blocked?'Access denied':loading?'Loading results':'Items ('+count+')',querySelector:()=>blocked?null:links[0]||null,querySelectorAll(sel){
    if(sel==='h1')return loading||blocked?[]:[{textContent:'Items ('+count+')'}];
    if(sel.includes('/item/'))return links;
    if(sel.includes('aria-busy'))return busy?[{getAttribute:()=>null,getClientRects:()=>[{}]}]:[];
    return [];
  }};
  const n={disabled:false,getAttribute:()=>null};
  const document={baseURI:'https://www.equip-bid.com/item',querySelector(sel){return sel.startsWith('main')?main:sel.startsWith('nav')&&next?n:null;}};
  return JSON.parse(JSON.stringify(vm.runInNewContext(src,{location:{hostname:'www.equip-bid.com',pathname:'/item'},document,URL})));
}
test('unsupported marketplace cannot be read',()=>{
  const r=vm.runInNewContext(src,{location:{hostname:'hibid.com',pathname:'/lots'},URL,document:{querySelector(){throw Error('No unsupported-site DOM access permitted');}}});
  assert.equal(r.accessRestricted,true);
});
test('valid Equip-Bid results and next page',()=>{
  const r=scan({count:2,items:[[1,'Desk'],[2,'Chair']],next:true});assert.equal(r.ready,true);assert.equal(r.items.length,2);assert.equal(r.hasNext,true);
});
test('verified empty results',()=>assert.equal(scan({count:0,items:[]}).ready,true));
test('loading is not a baseline',()=>assert.equal(scan({loading:true,items:[]}).ready,false));
test('visible progress spinner waits',()=>assert.equal(scan({busy:true}).ready,false));
test('blocked page requests access hold',()=>assert.equal(scan({blocked:true,items:[]}).accessRestricted,true));
test('main photo belongs to same Equip-Bid listing',()=>{
  const r=scan({images:[{src:'https://images.example.com/seller-logo.jpg',owner:'seller',alt:'Seller logo'},{src:'https://images.example.com/other-table.jpg',owner:'other'},{src:'https://images.example.com/main-table.jpg',owner:'lot',alt:'Wood table'}]});
  assert.equal(r.items[0].imageUrl,'https://images.example.com/main-table.jpg');
});
test('lazy-loaded photo instead of placeholder',()=>{
  const r=scan({images:[{src:'https://images.example.com/placeholder.png',current:'https://images.example.com/placeholder.png',lazy:'https://images.example.com/wood-table.jpg',owner:'lot'}]});
  assert.equal(r.items[0].imageUrl,'https://images.example.com/wood-table.jpg');
});
test('non-HTTPS image not saved',()=>assert.equal(scan({images:[{src:'http://images.example.com/photo.jpg',owner:'lot'}]}).items[0].imageUrl,''));
test('no photo still returns valid result',()=>assert.equal(scan().items[0].title,'Wood table'));

test('explicit current bid is stored with its observation time; other amounts are not substituted',()=>{
  const r=scan({count:2,items:[[12,'Wood table','Current Bid: $25.50\nNext Bid: $27.50'],[13,'Desk','Starting bid: $10.00']]});
  assert.equal(r.items[0].currentBidCents,2550);assert.ok(r.items[0].bidCheckedAt>0);
  assert.equal(r.items[1].currentBidCents,null);assert.equal(r.items[1].bidCheckedAt,null);
  const multiple=scan({items:[[12,'Wood table','Current bid $25.00\nCurrent bid $30.00']]});
  assert.equal(multiple.items[0].currentBidCents,null);
});
test('only the main listing photo is supplied even if album images exist',()=>{
  const images=[{src:'https://images.example.com/table-main.jpg',owner:'lot',alt:'Main photo'},
  {src:'https://images.example.com/table-detail.jpg',owner:'lot',alt:'Photo 2 of 4'},
  {src:'https://images.example.com/table-final.jpg',owner:'lot',alt:'Photo 4 of 4'},
  {src:'https://images.example.com/another-final.jpg',owner:'other',alt:'Photo 4 of 4'}];
  const r=scan({images});assert.equal(r.items[0].imageUrl,images[0].src);assert.equal(Object.hasOwn(r.items[0],"lastAlbumImageUrl"),false);
  const unlabeled=scan({images:images.slice(0,2)});assert.equal(Object.hasOwn(unlabeled.items[0],"lastAlbumImageUrl"),false);
});

test('current bid displayed beside bid count in ordinary-goods search card',()=>{
  const title='Klutz LEGO Gadgets STEM Science Activity Kit 58 Pieces';
  const r=scan({items:[[12,title,'Closes Dec 20 at 9:18 PM CST\n'+title+'\n$1\n1 bids\nOpen Box\nBid: $2']]});
  assert.equal(r.items[0].currentBidCents,100);
  assert.ok(r.items[0].bidCheckedAt>0);
  for(const [contents,cents] of [
    ['$25.50 2 bids\nBid: $27.50',2550],
    ['$1,250.00\n12 bids\nBid: $1,275.00',125000],
    ['$1\n0 bids\nBid: $1',null],
    ['Bid: $2',null],
    ['Starting bid:\n$2\n1 bids',null],
    ['$1\n1 bids\nCurrent bid: $2',null],
    ['Fee $1.50\nBid: $2',null]
  ]){
    assert.equal(scan({items:[[12,'Wood table',contents]]}).items[0].currentBidCents,cents,contents);
  }
});
