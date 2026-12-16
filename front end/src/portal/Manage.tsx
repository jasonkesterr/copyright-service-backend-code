import {useState} from 'react'
import {Link,useNavigate} from 'react-router-dom'
import {api,add,date,download,label,useData} from './api'
import {useUser,Form,Action,State,Page,Input} from './Controls'
import {Deposit} from './Deposit'

export function StartTransfer({id,basket}:any){
 const [inherit,set]=useState(false),[draft,start]=useState(''),[upload,attach]=useState('')
 const nav=useNavigate()
 return <details><summary>Transfer ownership</summary>
 <p>Use a verified recipient address. Inheritance evidence and acceptance require recent multifactor authentication.</p>
 <label>Transfer type<select onChange={e=>set(e.target.value==='inherit')}><option>Standard</option><option value="inherit">Inheritance</option></select></label>
 {inherit&&(!draft?<Action run={async()=>start((await api(48,[],{registrationId:id})).evidenceDraftId)}>Prepare evidence</Action>:upload?<p>Evidence verified.</p>:<Deposit evidence target={draft} done={attach}/>)}
 <Form action={inherit?'Submit for review':'Continue to basket'} disabled={inherit&&!upload} submit={async f=>{
 if(!confirm('Start a transfer to '+f.toEmail+'? This locks changes to the work.'))return
 const r=await api(21,[id],{...f,transferType:inherit?'INHERITANCE':'STANDARD',supportingDocumentUploadId:inherit?upload:undefined})
 if(inherit)nav('/transfers?id='+r.transferId)
 else basket({itemType:'STANDARD_TRANSFER',transferId:r.transferId})
 }}><Input name="toName" title="Recipient"/><Input name="toEmail" title="Recipient email" type="email"/><Input name="reason" title="Reason for transfer"/></Form></details>
}
export function Transfers(){
 const [page,set]=useState(1)
 const q=useData(50,[],{page}),uid=useUser().accountId,nav=useNavigate()
 const id=new URLSearchParams(location.search).get('id'),detail=useData(id?49:0,[id]),t=detail.data
 const reload=async()=>{await detail.refetch();await q.refetch()}
 return <><h1>Transfers</h1>
 {id&&(t?<section><h2>{t.toName} · {label(t.status)}</h2><p>{t.toEmail} · {label(t.transferType)} · {date(t.createdAt)}</p>
 {t.status==='PENDING_PAYMENT'&&<button onClick={()=>{add(uid,{registrationId:t.registrationId,transferId:id,itemType:'STANDARD_TRANSFER',quantity:1});nav('/basket')}}>Add transfer to basket</button>}
 {t.status==='PENDING_ACCEPTANCE'&&<><Form action="Accept ownership" submit={async f=>{
 const r=await api(22,[id],{acceptanceToken:f.token.trim(),declarationAccepted:true})
 nav('/works/'+r.registrationId)
 }}><Input name="token" title="Invitation token from email" autoComplete="off"/><label><input required type="checkbox"/> I agree to accept ownership as the named recipient.</label></Form>
 <Action run={async()=>{await api(51,[id]);return 'Invitation queued.'}}>Resend invitation</Action></>}
 {t.status.startsWith('PENDING_')&&<Form action="Cancel transfer" submit={async f=>{if(confirm('Cancel this transfer?')){await api(23,[id],f);await reload()}}}><Input name="reason" title="Cancellation reason"/></Form>}
 <Link to="/transfers">Close</Link></section>:<State q={detail}/>)}
 {q.data?.items.map(x=><article key={x.transferId}><Link to={'/transfers?id='+x.transferId}>{x.toName} · {label(x.status)} →</Link><p>{label(x.transferType)} · {date(x.createdAt)}</p></article>)}
 {q.data&&!q.data.items.length&&<p>No transfers yet. Open an active work to begin.</p>}<Page q={q} page={page} change={set}/></>
}
export function Privacy(){
 const [id,set]=useState(''),q=useData(id?57:0,[id]),r=q.data
 return <><h1>Privacy centre</h1><section><h2>Profile export</h2>
 <Action run={async()=>set((await api(56)).requestId)}>Request export</Action>
 <Form action="Check status" submit={async f=>{if(id===f.id)await q.refetch();else set(f.id)}} key={id}><Input name="id" title="Export request ID" value={id}/></Form>
 {id&&(r?<article>{label(r.status)} {r.downloadUrl?.startsWith('http://127.0.0.1:9000/')&&<a rel="noreferrer" href={r.downloadUrl}>Download export</a>}</article>:<State q={q}/>)}</section>
 <section><h2>Erasure review</h2><p>Evidence subject to retention may need to remain in the vault.</p>
 <Form action="Request review" submit={async f=>{if(confirm('Submit an erasure request for review?')){const result=await api(58,[],f);return label(result.status)+' · '+result.requestId}}}><Input name="reason" title="Reason"/></Form></section></>
}
export function Admin(){
 const [area,select]=useState(0)
 return <><h1>Administration</h1><p>Staff only. The service checks each role and any required second factor before granting access.</p>
 <label>Workspace<select value={area} onChange={e=>select(Number(e.target.value))}><option value={0}>Choose a queue</option><option value={25}>Dispatch</option><option value={27}>Transfer review</option><option value={53}>Audit log</option><option value={54}>Payment reconciliation</option><option value={55}>Failed jobs</option></select></label>
 {area>=54?<section key={area}><Form action={area===54?'Reconcile order':'Retry job'} submit={async f=>{
 if(!confirm('Submit this operation?'))return
 await api(area,[f.id],{reason:f.reason});return 'Submitted for processing.'
 }}><Input name="id" title={area===54?'Order ID':'Job ID'}/><Input name="reason" title="Reason"/></Form></section>:area>0&&<Queue key={area} area={area}/>}</>
}
function Queue({area}){
 const [page,set]=useState(1),[resourceId,filter]=useState('')
 const q=useData(area,[],{page,resourceId})
 return <>{area===53&&<Form action="Filter" submit={async f=>{filter(f.resource);set(1)}}><Input name="resource" title="Resource ID" required={false}/></Form>}
 {q.data?.items.map(x=><section key={x.orderId||x.transferId||x.eventId}>
 {area===25?<><h3>{x.orderNumber}</h3><p>{x.orderId}</p><Form action="Confirm dispatch" submit={async f=>{await api(26,[x.orderId],f,q.data.orderTags[x.orderId]);await q.refetch()}}>
 <Input name="courier" title="Courier"/><Input name="trackingNumber" title="Tracking number"/><Input name="verificationRef" title="Verification reference"/></Form></>:area===27?<><h3>{x.toName} · {x.transferId}</h3>
 <Form action="Download evidence" submit={f=>download(52,[x.transferId,f.id],'evidence.bin')}><Input name="id" title="Evidence file ID"/></Form>
 <Form action="Record decision" submit={async f=>{if(confirm('Submit '+f.decision+'?')){await api(28,[x.transferId],f);await q.refetch()}}}><label>Decision<select name="decision" required defaultValue=""><option value="">Choose decision</option><option>APPROVED</option><option>REJECTED</option></select></label><Input name="complianceNotes" title="Review notes"/></Form></>:<><h3>{x.action} · {x.outcome}</h3><p>{x.occurredAt} · {x.resourceId}</p><code>Request {x.requestId}</code></>}
 </section>)}
 {q.data&&!q.data.items.length&&<p>The queue is empty.</p>}<Page q={q} page={page} change={set}/></>
}
