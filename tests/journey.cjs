const {chromium}=require('playwright')
const {randomUUID}=require('crypto')
const assert=require('node:assert/strict')
const fs=require('fs')
const base='http://127.0.0.1:4180'
const inbox='http://127.0.0.1:8025/api/v1/'
const email='author-'+randomUUID()+'@example.test'
let password=randomUUID()+'Aa4!'
const delay=ms=>new Promise(r=>setTimeout(r,ms))
async function mail(subject){
 for(let i=0;i<25;i++){
  const result=await (await fetch(inbox+'messages')).json()
  const m=result.messages.find(m=>m.Subject===subject&&m.To.some(t=>t.Address===email))
  if(m)return (await (await fetch(inbox+'message/'+m.ID)).json()).Text.match(/^([\w-]{43})\s*$/m)[1]
  await delay(1000)
 }
 throw Error('Mail not received')
}
async function main(){
 const browser=await chromium.launch({executablePath:process.env.BROWSER_BIN||'/usr/bin/brave-browser',args:['--disable-gpu','--renderer-process-limit=2','--disable-background-networking']})
 const p=await browser.newPage({viewport:{width:1440,height:1000},reducedMotion:'reduce'})
 const errors=[],external=[]
 p.on('pageerror',e=>errors.push(e.message))
 p.on('console',m=>{if(m.type()==='error')console.log(m.text().split('?')[0].slice(0,110))})
 p.on('dialog',d=>d.accept())
 await p.route('**/*',r=>{
 const u=new URL(r.request().url())
 if(u.hostname==='127.0.0.1')return r.continue()
 external.push(u.hostname);return r.abort()
 })
 p.on('response',r=>{const url=new URL(r.url());if(r.status()>=400||url.pathname.startsWith('/api/'))console.log(r.request().method(),url.pathname.replace(/[a-f0-9-]{32,}/g,'{id}').slice(0,90),r.status())})
 const field=n=>p.locator('main [name="'+n+'"]'),fill=(n,value)=>field(n).fill(value)
 const button=name=>p.getByRole('button',{name,exact:typeof name==='string'}),click=name=>button(name).click()
 const text=t=>p.getByText(t,{exact:false}).first().waitFor()
 const go=path=>p.goto(base+path,{waitUntil:'domcontentloaded'})
 const shot=async name=>{
  await p.waitForTimeout(450)
  assert.equal(await p.evaluate(()=>document.documentElement.scrollWidth>innerWidth),false,'Horizontal overflow '+name)
  fs.mkdirSync('outputs/web-integration/screens',{recursive:true})
  await p.screenshot({path:'outputs/web-integration/screens/'+name+'.png',animations:'disabled',mask:[p.locator('header a[href="/account"]')]})
 }
 const pdf=async name=>{
 const [d]=await Promise.all([p.waitForEvent('download'),click(name)])
 assert.equal(fs.readFileSync(await d.path()).subarray(0,4).toString(),'%PDF')
 }
 p.setDefaultTimeout(22000)
 try{
 await go('/');await text('Register your work');await shot('01-home')
 await p.locator('a[href="/new?group=0"]').click()
 await fill('name','Morgan Reed');await fill('email',email);await fill('password',password);await fill('confirm',password+'x')
 await p.locator('input[type=checkbox]').last().check();await click('Create account');await text('must match')
 await fill('confirm',password);await click('Create account');await text('Verify your email')
 await fill('token',await mail('Verify your email'));await click('Confirm email')
 await text('Welcome back');await fill('email',email);await fill('password',password);await click('Sign in')
 await field('title').waitFor()
 assert.equal(await field('category').inputValue(),'LITERARY')
 for(const [n,k] of ['LITERARY','MUSIC','SOFTWARE','ARTISTIC','ARTISTIC','FILM_VIDEO','LITERARY','OTHER'].entries()){
  await go('/new?group='+n);assert.equal(await field('category').inputValue(),k)
 }
 await go('/new?term=10');await field('category').selectOption('LITERARY')
 await fill('title','The Quayside · Poems');await fill('creationDate','2025-06-24');await shot('02-register')
 await click('Save draft & continue');await text('Deposit files')
 const work=new URL(p.url()).pathname
 await click('Edit details');await fill('description','A collection of harbour poems.');await click('Save changes')
 await text('A collection of harbour poems.');await click('Use sample text')
 await p.getByText(/Scan passed/).waitFor({timeout:100000});await shot('03-deposit')
 await click('Add to basket');await click('Review checkout');await text('£108.00')
 await p.locator('main input[type=checkbox]').check();await shot('04-checkout')
 await click('Create order');await text('Local payment');await click(/Simulate payment/)
 await text('Test payment received');await pdf('Download receipt')
 await shot('05-payment')
 await go(work)
 for(let i=0;i<32&&!await button('Download certificate').isVisible();i++){await delay(2500);await click('Refresh status')}
 await pdf('Download certificate')
 const code=(await p.locator('h3').filter({hasText:'Certificate ·'}).first().innerText()).split(' · ')[1]
 await shot('06-sealed')
 await go('/verify');await fill('code',code);await click('Verify certificate');await text('Valid local certificate')
 await go('/dashboard');await text('Welcome,');await p.setViewportSize({width:390,height:844});await shot('07-mobile')
 await p.setViewportSize({width:1440,height:1000})
 await go('/admin');await p.locator('select').selectOption('25');await p.locator('[role=alert]').first().waitFor()
 await click('Sign out');await p.waitForURL(base+'/')
 await go('/reset');await fill('email',email);await click('Request reset');await field('token').waitFor()
 password=randomUUID()+'Aa7!'
 await fill('token',await mail('Reset your password'));await fill('password',password);await fill('confirm',password);await click('Set new password')
 await text('Welcome back');await fill('email',email);await fill('password',password);await click('Sign in');await text('Welcome,')
 assert.deepEqual(errors,[]);assert.deepEqual(external,[])
 console.log('PASS local registration, all category defaults, deposit, quote, payment, PDFs, public verification, mobile, staff denial, logout, reset and login')
 }catch(e){
 console.log('Failed at',new URL(p.url()).pathname,errors,external)
 console.log((await p.locator('main').innerText().catch(()=>'' )).replaceAll(email,'[test]').replace(/[\w-]{32,}/g,'[reference]').slice(-630))
 throw e
 }finally{await browser.close()}
}
main().catch(e=>{console.error(e.message.split('\n')[0]);process.exitCode=1})
