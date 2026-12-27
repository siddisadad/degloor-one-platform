export const base='/api/v1';
const SESSION_KEY='degloor-session';
let refreshInFlight;
let lastRefresh;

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

export function saveSession(session){
  if(typeof sessionStorage!=='undefined')sessionStorage.setItem(SESSION_KEY,JSON.stringify(session));
  notifySessionChanged(session);
}

export function clearSession(){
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

async function refreshSession(expiredToken){
  const stored=getStoredSession();
  if(!stored?.refreshToken)return null;
  if(stored.accessToken!==expiredToken)
    return lastRefresh?.expiredToken===expiredToken?lastRefresh.session:null;
  if(refreshInFlight?.expiredToken===expiredToken)return refreshInFlight.promise;
  if(!refreshInFlight){
    const promise=(async()=>{
      const response=await request('/auth/refresh',{
        method:'POST',
        body:{refreshToken:stored.refreshToken}
      });
      const result=await payload(response);
      if(!response.ok)throw apiError(response,result);
      saveSession(result);
      lastRefresh={expiredToken,session:result};
      return result;
    })().finally(()=>{refreshInFlight=undefined;});
    refreshInFlight={expiredToken,promise};
  }
  return refreshInFlight.promise;
}

export async function api(path,{method='GET',body,token,signal}={}){
  let response=await request(path,{method,body,token,signal});
  if(response.status===401&&token&&path!=='/auth/refresh'){
    try{
      const renewed=await refreshSession(token);
      if(renewed?.accessToken)response=await request(path,{method,body,token:renewed.accessToken,signal});
    }catch(error){
      if(error.status===401)clearSession();
      throw error;
    }
  }
  const result=await payload(response);
  if(!response.ok)throw apiError(response,result);
  return result;
}
