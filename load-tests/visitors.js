import http from 'k6/http';
import exec from 'k6/execution';
import {check,sleep} from 'k6';
import {Trend} from 'k6/metrics';

const paths=JSON.parse(__ENV.ROUTES);
const durations={};
for (const [name] of paths) if(!durations[name]) durations[name]=new Trend('route_'+name,true);
export const options={
 scenarios:{visitors:{executor:'per-vu-iterations',vus:Number(__ENV.VUS),iterations:Number(__ENV.LOOPS),maxDuration:'120s'}},
 summaryTrendStats:['avg','med','p(95)','p(99)','max'],
 thresholds:{checks:['rate==1']},
 systemTags:['status','name','method','scenario','expected_response'],
 discardResponseBodies:true
};
export default function(){
 if(exec.vu.iterationInScenario===0) sleep((exec.vu.idInTest-1)/Number(__ENV.RAMP));
 const index=exec.scenario.iterationInTest;
 const [name,path]=paths[index%paths.length];
 const r=http.get(__ENV.BASE_URL+path,{tags:{name},timeout:'20s',redirects:0});
 durations[name].add(r.timings.duration);
 check(r,{'HTTP 200 JSON':r=>r.status===200&&String(r.headers['Content-Type']).includes('application/json')});
 sleep(Number(__ENV.PAUSE||3));
}
export function handleSummary(data){
 return {['/out/'+__ENV.RUN+'.json']:JSON.stringify(data)};
}
