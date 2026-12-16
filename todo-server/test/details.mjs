import {DatabaseSync} from 'node:sqlite';
import {readFileSync,readdirSync} from 'node:fs';
import assert from 'node:assert/strict';
import worker from '../src/index.js';
const db=new DatabaseSync(':memory:');
for(const file of readdirSync('migrations').sort()) db.exec(readFileSync('migrations/'+file,'utf8'));
const token='test-only-details-0123456789';
const env={TOKENS:JSON.stringify({[token]:'test'}),DB:{prepare(sql){
 const stmt=db.prepare(sql);
 return {all:()=>({results:stmt.all()}),bind(...args){return {first:()=>stmt.get(...args),all:()=>({results:stmt.all(...args)}),run:()=>({meta:stmt.run(...args)})}},run:()=>stmt.run()};
}}};
async function post(path,body){
 const res=await worker.fetch(new Request('https://example.org/'+path,{method:'POST',headers:{Authorization:'Bearer '+token,'Content-Type':'application/json'},body:JSON.stringify(body)}),env);
 const data=await res.json();
 assert.equal(res.status,200,JSON.stringify(data));
 return data;
}
async function tool(name,args){
 const {result}=await post('mcp',{jsonrpc:'2.0',id:1,method:'tools/call',params:{name,arguments:args}});
 assert.equal(result.isError,false,JSON.stringify(result));
 return result.structuredContent;
}
const date='2026-12-17',id='local-123',details={weekdays:[2,5],steps:[{label:'확인',checked:true}],status:'진행',elapsed:1234,started:0};
const sync=upserts=>post('api/sync',{today:date,calendar:true,upserts});
const first=await sync([{id,title:'로컬',date,details}]);
assert.deepEqual(first.todos[0]?.details,details,JSON.stringify(first));
await tool('update_todo',{id,details:{status:'보류'}});
assert.deepEqual((await sync([{id,title:'legacy'}])).todos[0].details,{...details,status:'보류'});
const journals=changes=>post('api/journals',{changes});
await journals([{date,note:'원문',revision:0}]);
assert.equal((await tool('get_journal',{date})).note,'원문');
await tool('set_journal',{date,note:'수정',revision:1});
const conflict=await journals([{date,note:'stale',revision:1}]);
assert.equal(conflict.saved.length,0);
assert.equal(conflict.entries[0].note,'수정');
await sync([{id,title:'routine',routine:true,date,details}]);
const month=await post('api/sync',{today:date,calendar:true,scoped:true,month:'2026-12'});
assert.equal(month.days[date],undefined);
assert.equal(month.days['2026-12-18'].total,1);
console.log('details and journals OK');
