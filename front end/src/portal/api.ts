import endpoints from './endpoints.json'
import {useQuery} from '@tanstack/react-query'
export const money=(p:number)=>new Intl.NumberFormat('en-GB',{style:'currency',currency:'GBP'}).format(p/100)
export const date=(d:string)=>d?new Date(d).toLocaleDateString('en-GB',{day:'numeric',month:'short',year:'numeric'}):'—'
export const label=(s:string)=>s?.replace(/_/g,' ').toLowerCase().replace(/^./,a=>a.toUpperCase())
export const wait=(ms:number)=>new Promise(r=>setTimeout(r,ms))
export class ApiError extends Error {constructor(public status:number,message:string){super(message)}}
let refresh:Promise<any>|undefined
export async function api(n:number, ids:string[]=[], data?:any, tag?:string, key=crypto.randomUUID(), retry=true):Promise<any>{
 const [method,template]=endpoints[n].split(' ')
 let i=0
 let url=template.replace(/\{\w+\}/g,()=>{
  const v=ids[i++]
  if(!v||v==='..'||v==='.')throw Error('Enter a valid reference.')
  return encodeURIComponent(v)
 })
 if(!url.startsWith('/api/v1/')||n===24)throw Error('Unsupported browser operation.')
 const headers:Record<string,string>={'X-Request-ID':crypto.randomUUID()}
 const opts:RequestInit={method,headers,cache:'no-store',credentials:'same-origin',redirect:'error'}
 if(method==='GET'){
  if(data)url+='?'+new URLSearchParams(Object.entries(data).filter(([,v])=>v!==undefined&&v!=='') as string[][])
 }else{
  headers['Idempotency-Key']=key
  const csrf=document.cookie.split('; ').find(c=>c.startsWith('XSRF-TOKEN='))
  if(csrf)headers['X-XSRF-TOKEN']=decodeURIComponent(csrf.slice(11))
  if(tag)headers['If-Match']=tag
  if(data!==undefined){headers['Content-Type']='application/json';opts.body=JSON.stringify(data)}
 }
 let res:Response
 try{res=await fetch(url,opts)}catch{
  if(retry&&[9,15,21,22,26,36,47,56,58].includes(n))return api(n,ids,data,tag,key,false)
  throw Error('Connection lost. Check the saved state before retrying.')
 }
 if(res.status===204)return {}
 if(res.ok&&[18,19,20,52].includes(n))return res.blob()
 const json=await res.json().catch(()=>({}))
 if(!res.ok){
  const e=json.error
  if(retry&&e?.code==='INVALID_TOKEN'&&n!==35){
   refresh??=api(35).finally(()=>refresh=undefined)
   await refresh
   return api(n,ids,data,tag,key,false)
  }
  throw new ApiError(res.status,[e?.message||'Request failed ('+res.status+')',...(e?.details||[]).map(d=>[d.field,d.issue||d.message].join(' '))].join(' · '))
 }
 return {...json,etag:res.headers.get('ETag')||json.etag,orderTags:JSON.parse(res.headers.get('X-Order-ETags')||'{}')}
}
export function useData(n:number,ids:string[]=[],data?:any,interval?:number){
 return useQuery({queryKey:[n,...ids,data],queryFn:()=>api(n,ids,data),enabled:!!n,refetchInterval:interval||false})
}
export async function download(n:number,ids:string[],filename:string,data?:any){
 const blob=await api(n,ids,data)
 const a=document.createElement('a')
 a.href=URL.createObjectURL(blob);a.download=filename;a.click()
 setTimeout(()=>URL.revokeObjectURL(a.href),30000)
}
export const categories=['LITERARY','MUSIC','SOFTWARE','ARTISTIC','FILM_VIDEO','OTHER']
export const physical=['PAPER_CERTIFICATE','NOTICE_LABELS_SHEET','DUPLICATE_WORK_CD','DUPLICATE_WORK_USB']
export type Item={itemType:string,registrationId:string,versionId?:string,termYears?:number,extensionYears?:number,transferId?:string,quantity:number}
export const cartKey=(id:string)=>'vault.basket.'+id
export function cart(id:string):Item[]{return JSON.parse(sessionStorage.getItem(cartKey(id))||'[]')}
export function save(id:string,items:Item[]){sessionStorage.setItem(cartKey(id),JSON.stringify(items));window.dispatchEvent(new Event('basket'))}
export function add(id:string,item:Item){
 const items=cart(id).filter(i=>!(i.itemType===item.itemType&&i.registrationId===item.registrationId&&i.versionId===item.versionId))
 save(id,[...items,item])
}
