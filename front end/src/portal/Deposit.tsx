import {useRef,useState,useEffect} from 'react'
import {api,wait} from './api'

async function put(part:any, body:Blob, signal:AbortSignal){
 const url=new URL(part.presignedUrl)
 if(url.origin!=='http://127.0.0.1:9000')throw Error('Only the local deposit store is enabled.')
 return fetch(url,{method:'PUT',credentials:'omit',headers:part.requiredHeaders,redirect:'error',signal,body})
}
export function Deposit({target,done,evidence=false}:any){
 const task=useRef<AbortController>()
 const [busy,set]=useState(false),[msg,say]=useState(''),[pct,progress]=useState(0)
 useEffect(()=>()=>task.current?.abort(),[])
 async function send(files:File[]){
  if(!files.length||task.current)return
  if(evidence&&files.length!==1)return say('Choose one supporting document.')
  if(files.some(f=>!f.size||f.size>104857600))return say('Files must be non-empty and no larger than 100 MiB each.')
  const controller=new AbortController(),{signal}=controller
  task.current=controller;set(true)
  let pending=''
  try{
   for(const file of files){
    signal.throwIfAborted()
    say('Checking '+file.name);progress(0)
    const digest=await crypto.subtle.digest('SHA-256',await file.arrayBuffer())
    const clientSha256=Array.from(new Uint8Array(digest),x=>x.toString(16).padStart(2,'0')).join('')
    signal.throwIfAborted()
    const init=await api(10,[],{targetType:evidence?'TRANSFER_EVIDENCE':'REGISTRATION_VERSION',targetId:target,fileName:file.name,mimeType:file.type||'application/octet-stream',byteSize:file.size,clientSha256})
    pending=init.uploadId
    const etags=[]
    for(const part of init.parts){
     const {partNumber}=part
     say('Sending '+file.name+' · part '+partNumber+' of '+init.parts.length)
     const offset=(partNumber-1)*init.partSizeBytes
     const body=file.slice(offset,offset+init.partSizeBytes)
     let res=await put(part,body,signal)
     if(res.status===403){
      const updated=await api(39,[pending],{partNumbers:[partNumber]})
      res=await put(updated.parts[0],body,signal)
     }
     const etag=res.headers.get('ETag')
     if(!res.ok||!etag)throw Error('Part not acknowledged by the local store.')
     etags.push({partNumber,etag})
     progress(Math.round((offset+body.size)*100/file.size))
    }
    signal.throwIfAborted()
    const id=pending
    await api(11,[id],{etags})
    pending=''
    say('Scanning '+file.name+'…')
    for(let i=0;i<80;i++){
     const status=(await api(38,[id])).status
     if(status==='CLEAN'){await done(id);break}
     if(['QUARANTINED','ABORTED','FAILED','EXPIRED'].includes(status))throw Error('Deposit blocked · '+status)
     if(i===79)throw Error('Scan pending. Refresh before continuing.')
     await wait(1500)
    }
   }
   say('Scan passed. Your deposit is ready.')
  }catch(e){
   let message=signal.aborted?'Upload stopped. Completed deposits remain saved.':e.message
   if(pending)try{await api(40,[pending],undefined,(await api(38,[pending])).etag)}catch{message+=' Check the deposit status before trying again.'}
   say(message)
  }finally{task.current=undefined;set(false)}
 }
 const choose=e=>{send(Array.from(e.target.files));e.target.value=''}
 return <section className="drop" onDragOver={e=>e.preventDefault()} onDrop={e=>{e.preventDefault();send(Array.from(e.dataTransfer.files))}}>
 <h3>{evidence?'Supporting evidence':'Deposit files'}</h3>
 <p>Drop files here or browse. TXT, PDF, JPG, PNG, ZIP, MP3 and MP4 · 100 MiB per file · 500 MiB staging limit. Use fictional material only.</p>
 <div className="row"><label>Choose {evidence?'document':'files'}<input disabled={busy} type="file" multiple={!evidence} onChange={choose}/></label>
 {!evidence&&'webkitdirectory' in document.createElement('input')&&<label>Choose folder<input disabled={busy} type="file" {...{webkitdirectory:''}} onChange={choose}/></label>}</div>
 {!busy?<button className="quiet" onClick={()=>send([new File(['An amber window caught the evening rain. Beyond the quay a paper boat sailed home.'],'quayside.txt',{type:'text/plain'})])}>Use sample text</button>:<><progress value={pct} max={100}/><button className="quiet" onClick={()=>task.current?.abort()}>Stop upload</button></>}
 <p role="status">{msg}</p></section>
}
