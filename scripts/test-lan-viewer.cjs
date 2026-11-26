const fs = require('node:fs');
const assert = require('node:assert/strict');
const {JSDOM} = require('jsdom');
(async () => {
  const html = fs.readFileSync(require('node:path').join(__dirname, '../library/src/main/assets/chucker-http-inspection.html'), 'utf8');
  let data = {total:3,records:[
    {method:'GET',url:'https://example.invalid/api/tasks',status:200,time:80,started:'now',curl:"curl -X 'GET' 'https://example.invalid/api/tasks'",response:'HTTP/1.1 200 OK'},
    {method:'POST',url:'https://example.invalid/api/submit',status:422,time:81,started:'now',curl:"curl -X 'POST' 'https://example.invalid/api/submit'",response:'HTTP/1.1 422 Unprocessable Entity\nContent-Type: application/json\n\n{"message":"preview response"}'},
    {method:'POST',url:'https://example.invalid/api/heartbeat',status:200,time:82,started:'now',curl:"curl -X 'POST' 'https://example.invalid/api/heartbeat'",response:'HTTP/1.1 200 OK'}
  ]};
  const dom = new JSDOM(html, {url:'http://192.168.1.10:8081/', runScripts:'outside-only', pretendToBeVisual:true});
  const w=dom.window, d=w.document;
  let clipboard='', interval;
  w.fetch=async()=>({ok:true,json:async()=>data});
  w.setInterval=fn=>{interval=fn;};
  d.execCommand=name=>{assert.equal(name,'copy');clipboard=d.activeElement.value;return true;};
  const tick=()=>new Promise(resolve=>setImmediate(resolve));
  w.eval(d.querySelector('script').textContent);
  await tick();
  assert.equal(d.querySelectorAll('#list .row').length,3);
  d.getElementById('filter').value='422';d.getElementById('filter').oninput();
  assert.equal(d.querySelectorAll('#list .row').length,1);
  d.querySelector('#list .row').click();
  assert.match(d.getElementById('response').textContent,/422 Unprocessable Entity/);
  d.getElementById('copy-curl').click();await tick();
  const curl=clipboard;assert.match(curl,/curl -X 'POST'/);assert.match(curl,/'https:\/\/example.invalid\/api\/submit'/);
  assert(!curl.includes('---------- RESPONSE ----------'));
  d.getElementById('copy-response').click();await tick();
  assert.equal(clipboard,data.records[1].response);assert(!clipboard.includes('curl -X'));
  d.getElementById('copy-all').click();await tick();
  const combined=clipboard;assert(combined.startsWith(curl+'\n\n---------- RESPONSE ----------\n'));assert(combined.includes('preview response'));
  assert.match(d.getElementById('copy-notice').textContent,/已复制到剪贴板/);
  data={total:1,records:[{method:'GET',url:'https://example.invalid/changed',status:200,time:1,started:'now',curl:null,curlError:'正文不完整',response:'<img src=x onerror="alert(1)">'}]};
  d.getElementById('refresh').click();await tick();
  d.getElementById('copy-all').click();await tick();assert.equal(clipboard,combined);
  d.getElementById('filter').value='';d.getElementById('filter').oninput();d.querySelector('#list .row').click();
  assert.equal(d.querySelector('#response img'),null);assert.match(d.getElementById('response').textContent,/<img/);
  assert.match(d.getElementById('copy-notice').textContent,/正文不完整/);assert(d.getElementById('copy-curl').disabled);assert(d.getElementById('copy-all').disabled);
  assert.equal(d.getElementById('copy-response').disabled,false);
  d.getElementById('copy-response').click();await tick();assert.equal(clipboard,data.records[0].response);
  data.records[0].curl='curl -X GET example.invalid';
  d.getElementById('refresh').click();await tick();d.querySelector('#list .row').click();
  Object.defineProperty(w,'isSecureContext',{value:true,configurable:true});
  Object.defineProperty(w.navigator,'clipboard',{value:{writeText:async text=>{clipboard=text;}},configurable:true});
  d.getElementById('copy-curl').click();await tick();assert.equal(clipboard,data.records[0].curl);
  d.getElementById('copy-response').click();await tick();assert.equal(clipboard,data.records[0].response);
  Object.defineProperty(w,'isSecureContext',{value:false,configurable:true});d.execCommand=()=>false;
  d.getElementById('copy-curl').click();await tick();assert.match(d.getElementById('copy-notice').textContent,/复制未成功/);
  assert.equal(typeof interval,'function');dom.window.close();
  console.log('PASS: response-only clipboard (including unavailable cURL), search, HTTP clipboard fallback, secure clipboard, paired response, snapshot consistency, omitted body and text-only rendering.');
})().catch(error=>{console.error(error);process.exitCode=1;});
