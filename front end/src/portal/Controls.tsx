import {useState,createContext,useContext,useRef} from 'react'
import {Link} from 'react-router-dom'
export const User=createContext<any>(null)
export const useUser=()=>useContext(User)
export function Form({children,submit,action,disabled=false,className=''}:any){
 const [busy,set]=useState(false),[msg,say]=useState(''),lock=useRef(false)
 return <form className={className} onSubmit={async e=>{
  e.preventDefault(); if(lock.current)return
  lock.current=true;set(true);say('')
  try{const note=await submit(Object.fromEntries(new FormData(e.currentTarget)));if(typeof note==='string')say(note)}
  catch(err){say(err.message)} finally{lock.current=false;set(false)}
 }}><fieldset disabled={busy}>{children}
 {msg&&<p role="alert">{msg}</p>}
 {action&&<button disabled={busy||disabled}>{busy?'Working…':action}</button>}</fieldset></form>
}
export function Action({children,run,danger=false,disabled=false}:any){
 return <Form className={danger?'inlineAction danger':'inlineAction'} submit={run} action={children} disabled={disabled}/>
}
export function Input({name,title,value,required=true,...props}:any){
 return <label>{title}<input name={name} required={required} defaultValue={value} {...props}/></label>
}
export function Address({prefix='',value={},title='Delivery address'}:any){
 return <section><h3>{title}</h3><div className="pair">{Object.entries({line1:'Address',line2:'Address line 2 (optional)',city:'Town or city',region:'Region (optional)',postalCode:'Postcode'}).map(([n,t])=><Input key={n} name={prefix+n} title={t} value={value?.[n]} required={!['line2','region'].includes(n)}/>)}<label>Country<select name={prefix+'countryCode'}><option value="GB">United Kingdom</option></select></label></div></section>
}
export const address=(f,p='')=>Object.fromEntries(['line1','line2','city','region','postalCode','countryCode'].filter(k=>f[p+k]).map(k=>[k,f[p+k]]))
export function State({q}:any){
 return q.error?<div role="alert">{q.error.message} <button type="button" className="quiet" onClick={()=>q.refetch()}>Retry</button></div>:<p role="status">Loading…</p>
}
export function Page({q,page,change}:any){
 if(!q.data)return <State q={q}/>
 const last=q.data.pagination?.totalPages||1
 return <div className="row">{last>1&&<><button className="quiet" disabled={page<=1} onClick={()=>change(page-1)}>Previous</button><span>{page} / {last}</span><button className="quiet" disabled={page>=last} onClick={()=>change(page+1)}>Next</button></>}<button className="quiet" onClick={()=>q.refetch()}>Refresh</button></div>
}
export const Back=()=> <Link to="/dashboard">Back to overview</Link>
