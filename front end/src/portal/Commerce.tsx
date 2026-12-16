import {useState,useEffect} from 'react'
import {Link,useNavigate,useParams} from 'react-router-dom'
import {api,cart,save,physical,money,date,label,useData,download,Item} from './api'
import {useUser,Action,Form,Input,Page,State,address,Address} from './Controls'

function Line({item:x,modify}: {item:Item,modify:(item?:Item)=>void}){
 const q=useData(8,[x.registrationId])
 const extra=physical.slice(0,2)
 return <article><Link to={'/works/'+x.registrationId}>{q.data?.title||x.registrationId}</Link><p>{label(x.itemType)} {x.extensionYears&&'· '+x.extensionYears+' years'}</p>
 <div className="row">{x.termYears&&<label>Term<select value={x.termYears} onChange={e=>modify({...x,termYears:Number(e.target.value)})}><option value={5}>5 years</option><option value={10}>10 years</option></select></label>}
 {physical.includes(x.itemType)&&<label>Quantity<select value={x.quantity} onChange={e=>modify({...x,quantity:Number(e.target.value)})}>{Array.from({length:100},(_,i)=><option key={i}>{i+1}</option>)}</select></label>}
 <button className="quiet" onClick={()=>modify()}>Remove</button></div>
 {['NEW_REGISTRATION','REGISTRATION_UPDATE'].includes(x.itemType)&&<p>Optional extras · {extra.map(name=><button key={name} className="quiet" onClick={()=>modify({itemType:name,registrationId:x.registrationId,quantity:1})}>+ {label(name)}</button>)}</p>}
 </article>
}
export function Basket(){
 const u=useUser(),nav=useNavigate()
 const [items,set]=useState(()=>cart(u.accountId)),[quote,show]=useState<any>()
 const delivery=items.some(i=>physical.includes(i.itemType))
 function update(next:Item[]){save(u.accountId,next);set(next);show(null)}
 return <><h1>Your basket</h1>{!items.length?<p>Your basket is empty. <Link to="/registrations">View my works →</Link></p>:<>
 {items.map((x,i)=><Line key={i} item={x} modify={item=>{
 const others=items.filter((_,j)=>j!==i)
 if(!item)return update(others)
 if(item.itemType===x.itemType)return update(items.map((k,j)=>j===i?item:k))
 if(!items.some(k=>k.itemType===item.itemType&&k.registrationId===item.registrationId))update([...items,item])
 }}/>)}
 <Action run={async()=>{show(await api(14,[],{items,shippingCountryCode:delivery?'GB':undefined}))}}>{quote?'Refresh quote':'Review checkout'}</Action>
 {quote&&<section key={quote.quoteId}><h2>Checkout</h2>
 <dl>{[['Subtotal',quote.subtotalPence],['Delivery',quote.shippingPence],['VAT',quote.taxPence],['Total',quote.totalPence]].map(([title,num])=><div key={title}><dt>{title}</dt><dd>{money(num)}</dd></div>)}</dl>
 <p>Quoted until {new Date(quote.expiresAt).toLocaleTimeString('en-GB')}. No money will be taken.</p>
 <Form action="Create order" submit={async f=>{
 const order=await api(15,[],{items,shippingAddress:delivery?address(f):undefined,quoteId:quote.quoteId,declarationAccepted:true,declarationVersion:'local-v1'})
 update([]);nav('/orders/'+order.orderId)
 }}>
 {delivery&&<Address value={u.shippingAddress}/>}
 <p>Separate billing details are saved in <Link to="/account">your profile</Link>. They are not collected by this test payment.</p>
 <label><input type="checkbox" required/> I confirm the information is accurate for this test and I am authorised to submit these works.</label></Form></section>}
 </>}</>
}
export function Orders(){
 const [page,set]=useState(1),[status,filter]=useState('')
 const q=useData(16,[],{page,status})
 return <><h1>Order history</h1><label>Status<select value={status} onChange={e=>{set(1);filter(e.target.value)}}><option value="">All orders</option>{['PENDING_PAYMENT','PAID_PENDING_PROCESSING','PAID_PENDING_FULFILLMENT','COMPLETED','CANCELLED'].map(x=><option key={x} value={x}>{label(x)}</option>)}</select></label>
 {q.data?.items.map(o=><article key={o.orderId}><small>{date(o.createdAt)} · {label(o.status)}</small><h3><Link to={'/orders/'+o.orderId}>{o.orderNumber} · {money(o.totalPence)} →</Link></h3></article>)}
 {!q.data?.items.length&&<p>No matching orders.</p>}<Page page={page} q={q} change={set}/></>
}
export function Order(){
 const {id}=useParams(),q=useData(17,[id]),o=q.data
 const [submitted,mark]=useState(false)
 const grants=useData(o?.items.some(x=>x.itemType==='DUPLICATE_WORK_DIGITAL')?46:0,[id])
 useEffect(()=>{
 if(!o||!['PAID_PENDING_PROCESSING','PROCESSING'].includes(o.status)&&!(submitted&&o.status==='PENDING_PAYMENT'))return
 const interval=setInterval(()=>q.refetch(),4000)
 return ()=>clearInterval(interval)
 },[submitted,o?.status])
 if(!o)return <State q={q}/>
 return <><Link to="/orders">← Orders</Link><h1>{o.orderNumber}</h1>
 <p role="status">{label(o.status)} · {date(o.createdAt)} · {money(o.totalPence)}</p>
 <section>{o.items.map(x=><article key={x.orderItemId}>
 <Link to={'/works/'+x.registrationId}>{label(x.itemType)} {x.termYears||x.extensionYears||''} →</Link>
 <p>{x.quantity} × {money(x.unitPricePence)} · {label(x.status)} {x.trackingNumber}</p></article>)}
 {o.shippingAddress&&<p>Delivery · {o.shippingAddress.line1}, {o.shippingAddress.city}, {o.shippingAddress.postalCode}</p>}
 <button className="quiet" onClick={()=>{q.refetch();if(grants.data)grants.refetch()}}>Refresh order</button></section>
 {o.status==='PENDING_PAYMENT'&&<><section><h2>Local payment</h2>
 <p>Simulation only. No card, wallet or real charge.</p>
 <Form action={'Simulate payment · '+money(o.totalPence)} disabled={submitted} submit={async()=>{
 const intent=await api(44,[id])
 if(intent.paymentIntentClientSecret){
 const result=await fetch('/_local/confirm',{method:'POST',headers:{'Content-Type':'application/json'},body:JSON.stringify({orderId:id,secret:intent.paymentIntentClientSecret})})
 if(!result.ok)throw Error('Payment not confirmed. Refresh the order before retrying.')
 }
 mark(true);await q.refetch();return 'Confirmation submitted. Waiting for settlement.'
 }}><label>Test method<select><option>Card demo · 4242</option><option>Digital wallet demo</option></select></label></Form></section>
 <details><summary>Cancel unpaid order</summary><Form action="Cancel order" submit={async f=>{if(confirm('Cancel the unpaid order?')){await api(45,[id],{reason:f.reason});await q.refetch()}}}><Input name="reason" title="Reason"/></Form></details></>}
 {o.paymentStatus==='PAID'&&<section><h2>Test payment received</h2><p>Certificate processing and delivery may continue after payment.</p><Action run={()=>download(20,[id],'receipt.pdf')}>Download receipt</Action></section>}
 {(grants.data?.items||o.grants||[]).map(g=><article key={g.grantId}><p>{label(g.status)} · {g.downloadCount} of {g.maxDownloads} downloads · expires {date(g.expiresAt)}</p><Action run={async()=>{const ids=[g.registrationId,g.grantId];if(confirm('Use a download allowance?')){await api(47,ids);await download(18,ids,'deposit.zip');await grants.refetch()}}}>Claim & download ZIP</Action></article>)}
 <Link to="/dashboard">Return to overview →</Link></>
}
