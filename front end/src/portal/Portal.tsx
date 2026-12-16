import {useState,useEffect} from 'react'
import {Link,useLocation,useNavigate,Navigate,Routes,Route} from 'react-router-dom'
import {LayoutDashboard,Library,ShoppingBag,ReceiptText,ArrowRightLeft,UserRound,ShieldCheck,LogOut,LockKeyhole,Plus,FileCheck2} from 'lucide-react'
import logo from '@/assets/logo.png'
import {api,cart,date,label,money,useData,save} from './api'
import {Form,Input,Address,address,User,useUser,State,Action} from './Controls'
import {Works,Work,Editor} from './Works'
import {Basket,Orders,Order} from './Commerce'
import {Transfers,Admin,Privacy} from './Manage'
import './portal.css'

const menu=[['/dashboard','Overview',LayoutDashboard],['/registrations','My works',Library],['/basket','Basket',ShoppingBag],['/orders','Orders',ReceiptText],['/transfers','Transfers',ArrowRightLeft],['/account','Profile',UserRound],['/privacy-centre','Privacy centre',LockKeyhole],['/admin','Administration',ShieldCheck]] as const
export default function Portal(){
 const {pathname:p,search}=useLocation()
 const isPublic=['/signup','/login','/reset','/verify-email','/verify'].includes(p)
 const q=useData(isPublic?0:5)
 const [,render]=useState(0)
 useEffect(()=>{const update=()=>render(v=>v+1); window.addEventListener('basket',update);return()=>window.removeEventListener('basket',update)},[])
 useEffect(()=>{document.getElementById('main')?.focus()},[p])
 const user=q.data
 const next=p==='/new'?p+search:'/dashboard'
 const signup=p==='/new'?'/signup':'/login'
 const name=user?.name||user?.email
 if(p==='/transfer'&&search)return <Invitation/>
 if(!isPublic&&!user&&(q.error as any)?.status===401)return <Navigate to={signup+'?next='+encodeURIComponent(p==='/new'?next:p+search)} replace/>
 return <div className="vault"><header><Link to="/"><img src={logo} alt="Copyright Vault home"/></Link><div className="row"><Link to="/verify"><FileCheck2/> Verify certificate</Link>{user?<Link to="/account">{name}</Link>:<Link to={p==='/login'?'/signup':'/login'}>{p==='/login'?'Register':'Sign in'}</Link>}</div></header>
 <div className={'layout '+(isPublic?'public':'')}>
 {user&&<nav aria-label="Workspace"><Link className="btn" to="/new"><Plus/>Register work</Link>{menu.map(([to,title,Icon])=><Link key={to} to={to} aria-current={p===to?'page':undefined}><Icon/>{title}{to==='/basket'?' · '+cart(user.accountId).length:''}</Link>)}<Action run={async()=>{await api(34);sessionStorage.removeItem('vault.invite');save(user.accountId,[]);location.replace('/')}}><LogOut/> Sign out</Action></nav>}
 <main key={p} id="main" tabIndex={-1}><small>LOCAL WORKSPACE　 /　 TEST DATA ONLY</small>
 {isPublic?<Auth path={p}/>:!user?<State q={q}/>:<User.Provider value={user}><Routes>
 <Route path="/dashboard" element={<Dashboard/>}/><Route path="/new" element={<Editor/>}/><Route path="/registrations" element={<Works/>}/><Route path="/works/:id" element={<Work/>}/><Route path="/account" element={<Profile/>}/><Route path="/basket" element={<Basket/>}/><Route path="/orders" element={<Orders/>}/><Route path="/orders/:id" element={<Order/>}/><Route path="/transfers" element={<Transfers/>}/><Route path="/admin" element={<Admin/>}/><Route path="/privacy-centre" element={<Privacy/>}/><Route path="*" element={<Navigate to="/dashboard" replace/>}/>
 </Routes></User.Provider>}
 </main></div></div>
}
function Invitation(){
 const query=new URLSearchParams(location.search)
 // Transfer secrets stay out of browser storage. The recipient pastes the token from their message.
 return <Navigate replace to={'/transfers?id='+encodeURIComponent(query.get('transferId')||'')}/>
}
function Auth({path:p}){
 const nav=useNavigate()
 const [challenge,set]=useState(''),[result,show]=useState<any>(),[visible,toggle]=useState(false)
 const query=new URLSearchParams(location.search),dest=query.get('next')||'/dashboard'
 const next=/^\/(new|dashboard|registrations|works\/[\w-]+|orders(?:\/[\w-]+)?|basket|transfers|admin|account|privacy-centre)(\?[\w=&%-]*)?$/.test(dest)?dest:'/dashboard'
 const suffix='?next='+encodeURIComponent(next)
 const signup=p==='/signup',login=p==='/login',reset=p==='/reset',check=p==='/verify',verify=p==='/verify-email'
 const [hasAddress,expand]=useState(false)
 return <><h1>{challenge?'Two-step verification':signup?'Create your account':login?'Welcome back':verify?'Verify your email':check?'Verify a certificate':'Reset your password'}</h1>
 <section>{(verify||reset)&&<p>Use the code sent to your test inbox. <a href="http://127.0.0.1:8025" target="_blank" rel="noreferrer">Open Mailpit ↗</a></p>}
 {query.get('registered')&&<p>Account ID · {query.get('registered')}</p>}
 <Form key={challenge+String(result?.accepted)} action={challenge?'Verify code':signup?'Create account':login?'Sign in':check?'Verify certificate':verify?'Confirm email':result?.accepted?'Set new password':'Request reset'} submit={async f=>{
 if(f.confirm&&f.confirm!==f.password)throw Error('The passwords must match.')
 if(check){show(undefined);return show(await api(29,[f.code.trim()]))}
 if(verify){await api(33,[],{token:f.token.trim()});return nav('/login'+suffix+'&verified=1')}
 if(reset){if(!result?.accepted){await api(3,[],{email:f.email});return show({accepted:true})}
 await api(4,[],{token:f.token.trim(),newPassword:f.password});return nav('/login'+suffix)}
 if(signup){const r=await api(1,[],{email:f.email,name:f.name,password:f.password,address:hasAddress?address(f):undefined});return nav((r.status==='ACTIVE'?'/login':'/verify-email')+suffix+'&registered='+encodeURIComponent(r.accountId))}
 const r=challenge?await api(32,[],{challengeId:challenge,otp:f.otp}):await api(2,[],{email:f.email,password:f.password})
 if(r.status==='MFA_REQUIRED')return set(r.challengeId)
 if(r.status==='AUTHENTICATED')location.replace(next)
 }}>
 {challenge?<><Input name="otp" title="Authenticator code" autoComplete="one-time-code" inputMode="numeric" pattern="[0-9]{6,8}"/><button type="button" className="quiet" onClick={()=>set('')}>Start again</button></>:check?<Input name="code" title="Certificate code" maxLength={100}/>:<>
 {query.has('verified')&&<p>Email verified. Sign in to continue.</p>}
 {signup&&<Input name="name" title="Full name" autoComplete="name"/>}
 {verify||result?.accepted?<Input name="token" title="Email code" autoComplete="off"/>:<Input name="email" title="Email address" type="email" autoComplete="username"/>}
 {(login||signup||result?.accepted)&&<><Input name="password" title={login?'Password':'Password · at least 12 characters'} minLength={login?1:12} type={visible?'text':'password'} autoComplete={login?'current-password':'new-password'}/>
 {!login&&<Input name="confirm" type={visible?'text':'password'} title="Confirm password" autoComplete="new-password"/>}
 <label><input type="checkbox" checked={visible} onChange={e=>toggle(e.target.checked)}/> Show password</label></>}
 {signup&&<><label><input type="checkbox" onChange={e=>expand(e.target.checked)}/> Add a shipping address</label>{hasAddress&&<Address/>}<label><input required type="checkbox"/> I accept the <a href="/terms" target="_blank">terms</a> and will use fictional details only.</label></>}
 </>}
 </Form>
 {check&&result&&<article><h3>{result.valid?'Valid local certificate':'Certificate unavailable'}</h3><p>{result.referenceNumber} · {result.status}</p><code>{result.manifestSha256}</code></article>}
 {login&&!challenge&&<><a className="btn quiet" href="/api/v1/auth/oidc/start?returnTo=/dashboard">Sign in with Keycloak</a><Link to="/reset">Forgot password?</Link> · <Link to="/verify-email">Verify email</Link></>}
 <p>{login?<Link to={'/signup'+suffix}>Create an account</Link>:<Link to={'/login'+suffix}>Already registered? Sign in</Link>}</p>
 </section></>
}
function Dashboard(){
 const u=useUser(),works=useData(7,[],{pageSize:5}),orders=useData(16,[],{pageSize:5})
 return <><h1>Welcome, {u.name||u.email}</h1><div className="pair">{[[works,'Registered works & drafts','/registrations'],[orders,'Orders','/orders']].map(([q,title,path]:any)=><section key={title}><Link to={path}>{title} →</Link><h1>{q.data?.pagination.totalItems??'—'}</h1>{!q.data?<State q={q}/>:q.data.items.length===0?<p>Nothing here yet.</p>:q.data.items.map((x:any)=><article key={x.id||x.orderId}><Link to={x.id?'/works/'+x.id:'/orders/'+x.orderId}>{x.title||x.orderNumber}</Link><p>{label(x.status)} · {x.id?date(x.originalRegisteredAt):money(x.totalPence)}</p></article>)}</section>)}</div><Link className="btn" to="/new">Register a work →</Link></>
}
function Profile(){
 const u=useUser()
 return <><h1>Account details</h1><p>{u.email} · {u.accountId}</p><Form action="Save details" submit={async f=>{
 const payload:any={name:f.name,organization:f.organization,phone:f.phone}
 for(const k of ['shipping','billing'])if(f[k+'line1'])payload[k+'Address']=address(f,k)
 await api(6,[],payload,u.etag);location.assign('/dashboard')
 }}>
 <section><Input name="name" title="Full name" value={u.name}/><Input name="organization" title="Organisation" required={false} value={u.organization}/><Input name="phone" title="Phone" type="tel" required={false} value={u.phone}/></section>
 {['shipping','billing'].map(k=><details key={k}><summary>{label(k)} address</summary><OptionalAddress prefix={k} value={u[k+'Address']}/></details>)}
 </Form><Action run={async()=>{await api(35);return 'Session refreshed.'}}>Refresh session</Action></>
}
function OptionalAddress({prefix,value}:any){
 const [edit,set]=useState(false)
 return <><p>{value?[value.line1,value.city,value.postalCode].join(', '):'No address saved'}</p><label><input type="checkbox" onChange={e=>set(e.target.checked)}/> Edit address</label>{edit&&<Address prefix={prefix} value={value} title={label(prefix)}/>}</>
}
