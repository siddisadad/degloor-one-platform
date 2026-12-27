export const base='/api/v1';
const SESSION_KEY='degloor-session';
let refreshInFlight;
let lastRefresh;
let sessionGeneration=0;

export function query(params){
  return new URLSearchParams(Object.entries(params).filter(([,v])=>v!==undefined&&v!==null&&v!=='')).toString();
}

export function getStoredSession(){
  if(typeof sessionStorage==='undefined')return null;
  try{
    const session=JSON.parse(sessionStorage.getItem(SESSION_KEY));
    if(session?.accessToken&&session?.refreshToken&&session?.user)return session;
  }catch{}
  sessionStorage.removeItem(SESSION_KEY);
  return null;
}

function notifySessionChanged(session){
  if(typeof window!=='undefined')window.dispatchEvent(new CustomEvent('degloor-session-changed',{detail:session}));
}

function storeSession(session){
  if(typeof sessionStorage!=='undefined')sessionStorage.setItem(SESSION_KEY,JSON.stringify(session));
  notifySessionChanged(session);
}

export function saveSession(session){
  const previous=getStoredSession();
  if(previous?.accessToken!==session.accessToken||previous?.refreshToken!==session.refreshToken){
    sessionGeneration++;
    lastRefresh=undefined;
  }
  storeSession(session);
}

export function clearSession(){
  sessionGeneration++;
  lastRefresh=undefined;
  if(typeof sessionStorage!=='undefined')sessionStorage.removeItem(SESSION_KEY);
  notifySessionChanged(null);
}

function request(path,{method,body,token,signal}={}){
  const multipart=typeof FormData!=='undefined'&&body instanceof FormData;
  return fetch(base+path,{
    method,signal,
    headers:{...(body===undefined||multipart?{}:{'Content-Type':'application/json'}),...(token?{Authorization:`Bearer ${token}`}:{})},
    ...(body===undefined?{}:{body:multipart?body:JSON.stringify(body)})
  });
}

async function payload(response){
  if(response.status===204)return null;
  return response.json().catch(()=>null);
}

function apiError(response,result){
  return Object.assign(new Error(result?.message||`Request failed (${response.status})`),{
    status:response.status,
    fieldErrors:result?.fieldErrors||{}
  });
}

async function refreshSession(expiredToken,generation){
  if(generation!==sessionGeneration)return null;
  const stored=getStoredSession();
  if(!stored?.refreshToken)return null;
  if(stored.accessToken!==expiredToken){
    return lastRefresh?.generation===generation&&lastRefresh.expiredToken===expiredToken
      &&lastRefresh.session.accessToken===stored.accessToken?stored:null;
  }
  if(refreshInFlight?.generation===generation&&refreshInFlight.expiredToken===expiredToken)
    return refreshInFlight.promise;
  const current=()=>generation===sessionGeneration
    &&getStoredSession()?.accessToken===stored.accessToken
    &&getStoredSession()?.refreshToken===stored.refreshToken;
  const flight={generation,expiredToken};
  flight.promise=(async()=>{
    const response=await request('/auth/refresh',{method:'POST',body:{refreshToken:stored.refreshToken}});
    const result=await payload(response);
    if(!current())return null;
    if(!response.ok){
      if(response.status===401)clearSession();
      throw apiError(response,result);
    }
    if(!result?.accessToken||!result?.refreshToken||result.user?.id!==stored.user.id)
      throw new Error('Invalid session refresh response');
    lastRefresh={generation,expiredToken,session:result};
    storeSession(result);
    return result;
  })().finally(()=>{if(refreshInFlight===flight)refreshInFlight=undefined;});
  refreshInFlight=flight;
  return flight.promise;
}

export async function api(path,{method='GET',body,token,signal}={}){
  const generation=sessionGeneration;
  let response=await request(path,{method,body,token,signal});
  if(response.status===401&&token&&!['/auth/refresh','/auth/logout'].includes(path)){
    const renewed=await refreshSession(token,generation);
    if(renewed?.accessToken&&generation===sessionGeneration)
      response=await request(path,{method,body,token:renewed.accessToken,signal});
  }
  if(token&&path!=='/auth/logout'&&generation!==sessionGeneration)
    throw Object.assign(new Error('Session changed'),{status:401});
  const result=await payload(response);
  if(!response.ok)throw apiError(response,result);
  return result;
}
