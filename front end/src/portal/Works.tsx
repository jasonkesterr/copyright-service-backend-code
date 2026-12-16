import {useState} from 'react'
import {Link,useParams,useNavigate} from 'react-router-dom'
import {api,add,categories,date,download,label,money,useData,save,cart,physical} from './api'
import {Page,State,Action,Form,Input,useUser} from './Controls'
import {Deposit} from './Deposit'
import {StartTransfer} from './Manage'

function options(values:string[]){return values.map(v=><option key={v} value={v}>{label(v)}</option>)}
export function Works(){
 const [page,set]=useState(1),[filter,apply]=useState({})
 const q=useData(7,[],{page,...filter})
 return <><h1>My works</h1><Form action="Search" submit={async f=>{apply(f);set(1)}}>
 <Input title="Title or reference" name="q" required={false} maxLength={500}/>
 <div className="pair"><label>Category<select name="category"><option value="">All categories</option>{options(categories)}</select></label>
 <label>Status<select name="status"><option value="">All statuses</option>{options(['DRAFT','ACTIVE','PENDING_PAYMENT','PROCESSING','EXPIRING_SOON','EXPIRED','TRANSFER_PENDING','TRANSFERRED','QUARANTINED','CANCELLED','ARCHIVED_PURGED'])}</select></label></div></Form>
 {q.data?.items.length===0&&<p>No works found. <Link to="/new">Register work</Link></p>}
 {q.data?.items.map(r=><article key={r.id}><small>{label(r.category)} · {label(r.status)}</small><h3>{r.status==='TRANSFERRED'?r.title:<Link to={'/works/'+r.id}>{r.title} →</Link>}</h3>{r.referenceNumber} · Version {r.currentVersionNumber}</article>)}
 <Page q={q} page={page} change={set}/></>
}
export function Editor({work,close}:any){
 const nav=useNavigate(),user=useUser(),params=new URLSearchParams(location.search)
 const group=params.get('group')
 const initial=['LITERARY','MUSIC','SOFTWARE','ARTISTIC','ARTISTIC','FILM_VIDEO','LITERARY','OTHER'][Number(group)]
 const [authors,set]=useState<any[]>(work?.authors||[{fullName:user.name,country:'GB',role:'Author',isPrimaryClaimant:true}])
 return <><h1>{work?'Edit draft':'Register a work'}</h1>
 <p>01　Work & ownership　 /　 02　Files & review　 /　 03　Checkout</p>
 <Form action={work?'Save changes':'Save draft & continue'} submit={async f=>{
 const payload={title:f.title,category:f.category,description:f.description,creationDate:f.creationDate,
 authors:authors.map((_,i)=>({fullName:f['author'+i],role:f['role'+i],country:f['country'+i].toUpperCase(),isPrimaryClaimant:!!f['claim'+i]}))}
 if(!payload.authors.some(a=>a.isPrimaryClaimant))throw Error('Select at least one primary claimant.')
 if(work){await api(36,[work.id],payload,work.etag);return close()}
 const r=await api(9,[],payload)
 nav('/works/'+r.id+(params.get('term')==='10'?'?term=10':''))
 }}>
 <section><Input title="Title of work" name="title" maxLength={500} value={work?.title}/>
 <div className="pair"><label>Category<select name="category" required defaultValue={work?.category||(group===null?'':initial)}><option value="">Choose a category</option>{options(categories)}</select></label>
 <Input title="Creation date" name="creationDate" type="date" max={new Date().toISOString().slice(0,10)} value={work?.creationDate}/></div>
 <label>Description (optional)<textarea name="description" maxLength={10000} defaultValue={work?.description}/></label></section>
 <section><h3>Authors & claimants</h3>{authors.map((a,i)=><article key={i}>
 <Input title="Author name" name={'author'+i} value={a.fullName}/><div className="pair"><Input title="Role" name={'role'+i} value={a.role}/><Input title="Country code" name={'country'+i} value={a.country} pattern="[a-zA-Z]{2}"/></div>
 <label><input type="checkbox" name={'claim'+i} defaultChecked={a.isPrimaryClaimant}/> Primary claimant</label></article>)}
 <button type="button" className="quiet" onClick={()=>set([...authors,{country:'GB'}])}>Add author</button>
 {authors.length>1&&<button type="button" className="quiet" onClick={()=>set(authors.slice(0,-1))}>Remove last author</button>}</section>
 </Form>{work?<button className="quiet" onClick={close}>Cancel editing</button>:<Link to="/registrations">Cancel</Link>}</>
}
export function Work(){
 const {id}=useParams(),q=useData(8,[id]),w=q.data,nav=useNavigate(),uid=useUser().accountId
 const [edit,set]=useState(false),[renewal,quote]=useState<any>()
 const basket=(item:any)=>{add(uid,{quantity:1,registrationId:id,...item});nav('/basket')}
 const reload=async()=>{await q.refetch();set(false)}
 if(!w)return <State q={q}/>
 if(edit)return <Editor work={w} close={reload}/>
 const draft=w.status==='DRAFT',active=['ACTIVE','EXPIRING_SOON','EXPIRED'].includes(w.status)
 return <><Link to="/registrations">← My works</Link><h1>{w.title}</h1>
 <small>{label(w.status)}　 /　 {label(w.category)}　 /　 {w.referenceNumber||'Awaiting registration'}</small>
 <section><h3>{w.authors.map(a=>a.fullName+' · '+a.role+(a.isPrimaryClaimant?' (claimant)':'')).join(', ')}</h3>
 <p>{w.description}</p><p>Created {date(w.creationDate)}　 ·　 Expires {date(w.expiresAt)}</p>
 <div className="row"><button className="quiet" onClick={reload}>Refresh status</button>
 {draft&&<><button className="quiet" onClick={()=>set(true)}>Edit details</button><Action danger run={async()=>{
 if(!confirm('Cancel this draft and remove its basket items?'))return
 await api(37,[id],undefined,w.etag);save(uid,cart(uid).filter(i=>i.registrationId!==id));nav('/registrations')
 }}>Cancel draft</Action></>}</div></section>
 {w.versions.map(v=>{
 const open=v.status==='DRAFT'&&(draft||active)
 const ready=v.files.length>0&&v.files.every(f=>['SEALED','CLEAN'].includes(f.status))
 return <section key={v.id}><h2>Version {v.versionNumber} · {label(v.status)}</h2><p>{v.revisionNotes}</p>
 {v.files.map(f=><article key={f.id}><details><summary>{f.fileName} · {label(f.status)}</summary><p>{f.byteSize} bytes · {f.mimeType}</p><code>SHA-256　{f.sha256}<br/>SHA-512　{f.sha512}</code></details>
 {open&&<Action danger run={async()=>{if(confirm('Remove '+f.fileName+' from the draft?')){await api(41,[id,v.id,f.id],undefined,(await api(43,[id,v.id])).etag);await reload()}}}>Remove file</Action>}</article>)}
 {v.manifestSha256&&<details><summary>Manifest checksum</summary><code>{v.manifestSha256}</code></details>}
 {open&&<><Deposit target={v.id} done={reload}/>
 <Form action="Add to basket" disabled={!ready} submit={async f=>basket({versionId:v.id,itemType:draft?'NEW_REGISTRATION':'REGISTRATION_UPDATE',termYears:draft?Number(f.term):undefined})}>
 {draft&&<label>Registration term<select name="term" defaultValue={location.search==='?term=10'?10:5}><option value={5}>5 years</option><option value={10}>10 years</option></select></label>}
 <p>{ready?'Review your files and ownership above.':'At least one verified file is required.'}</p></Form><Link to="/registrations">Finish later</Link></>}
 {active&&v.status==='SEALED'&&<details><summary>Order duplicate copy</summary><Form action="Add copy" submit={async f=>basket({itemType:f.type,versionId:v.id})}><label>Format<select name="type">{options(['DUPLICATE_WORK_DIGITAL','DUPLICATE_WORK_USB','DUPLICATE_WORK_CD'])}</select></label></Form></details>}
 </section>})}
 {w.certificates.map(c=><article key={c.certificateCode}><h3>Certificate · {c.certificateCode}</h3><Action run={()=>download(19,[id],'certificate.pdf',{versionNumber:c.versionNumber})}>Download certificate</Action></article>)}
 {active&&<><details><summary>Start a new version</summary><Form action="Save new version" submit={async f=>{await api(12,[id],{revisionNotes:f.notes,carryForwardPreviousFiles:!!f.carry});await reload()}}>
 <Input title="Changes since the previous deposit" name="notes"/><label><input type="checkbox" name="carry"/> Carry forward previous files</label></Form></details>
 <details><summary>Renew registration</summary><Form action="Check renewal" submit={async f=>{const extensionYears=Number(f.years);quote({extensionYears,...await api(13,[id],{extensionYears})})}}><label>Extension<select name="years" onChange={()=>quote(null)}><option>5</option><option>10</option></select> years</label></Form>
 {renewal&&<><p>{money(renewal.feePence)} · expires {date(renewal.projectedExpiresAt)}</p><button onClick={()=>basket({itemType:'RENEWAL',extensionYears:renewal.extensionYears})}>Add renewal</button></>}</details>
 <details><summary>Order certificates or labels</summary><Form action="Add product" submit={async f=>basket({itemType:f.type,quantity:Number(f.quantity)})}><label>Product<select name="type">{options(physical.slice(0,2))}</select></label><Input type="number" name="quantity" title="Quantity" min={1} max={100} value={1}/></Form></details>
 <StartTransfer id={id} basket={basket}/></>}
 {w.status==='TRANSFER_PENDING'&&<Link to="/transfers">Manage transfer →</Link>}</>
}
