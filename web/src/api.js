export const base='/api/v1';
export function query(params){return new URLSearchParams(Object.entries(params).filter(([,v])=>v!==undefined&&v!==null&&v!=='')).toString();}
export async function api(path,{method='GET',body,token,signal}={}){
  const multipart=typeof FormData!=='undefined'&&body instanceof FormData;
  const response=await fetch(base+path,{method,signal,headers:{...(body===undefined||multipart?{}:{'Content-Type':'application/json'}),...(token?{Authorization:`Bearer ${token}`}:{})},...(body===undefined?{}:{body:multipart?body:JSON.stringify(body)})});
  if(response.status===204)return null;
  const payload=await response.json().catch(()=>null);
  if(!response.ok)throw Object.assign(new Error(payload?.message||`Request failed (${response.status})`),{status:response.status,fieldErrors:payload?.fieldErrors||{}});
  return payload;
}
