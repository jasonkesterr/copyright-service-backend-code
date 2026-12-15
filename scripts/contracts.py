#!/usr/bin/env python3
"""Rebuild the public API description and client collection from the two read-only exports."""
from pathlib import Path
import csv,json,re,sys
root=Path(__file__).resolve().parent.parent
spec=Path(sys.argv[1]) if len(sys.argv)>1 else root/'docs'/'contracts'
def read(name):
 with (spec/name).open(encoding='utf-8-sig',newline='') as f:return list(csv.DictReader(f))
rows=read('Copyright_API_Catalogue.xls')
definitions=read('Copyright_API_Schemas.csv')
assert len(rows)==61 and len(definitions)==26
schemas={}
primitive={'id':{'type':'string','maxLength':255},'opaque':{'type':'string'},'string':{'type':'string'},
 'int':{'type':'integer','format':'int32'},'long':{'type':'integer','format':'int64'},'date':{'type':'string','format':'date'},
 'datetime':{'type':'string','format':'date-time'},'boolean':{'type':'boolean'},'country':{'type':'string','pattern':'^[A-Z]{2}$'},
 'uri':{'type':'string','format':'uri-reference'},'email':{'type':'string','format':'email'},'relativePath':{'type':'string','pattern':'^/[^/]*$'},
 'object':{'type':'object'},'map<string,string>':{'type':'object','additionalProperties':{'type':'string'}},'true':{'type':'boolean','const':True}}
for n in [64,128]:primitive['hex'+str(n)]={'type':'string','pattern':'^[0-9a-f]{'+str(n)+'}$'}
def parts(s):
 depth=0;start=0
 for i,c in enumerate(s):
  if c in '{(<':depth+=1
  if c in '})>':depth-=1
  if c==',' and not depth:yield s[start:i];start=i+1
 if s[start:]:yield s[start:]
def schema(t):
 t=t.strip().removesuffix('?')
 if t.startswith('[') and t.endswith(']'):return {'type':'array','items':schema(t[1:-1])}
 if t.endswith('[]'):return {'type':'array','items':schema(t[:-2])}
 if t in primitive:return dict(primitive[t])
 if t.startswith('enum('):
  values=t[5:-1].split(',')
  return {'type':'integer','enum':list(map(int,values))} if values[0].isdigit() else {'type':'string','enum':values}
 if t.startswith('{'):
  fields={};required=[]
  for f in parts(t[1:-1]):
   key,kind=f.split(':',1)
   if not kind.endswith('?'):required.append(key)
   fields[key]=schema(kind)
   if key in ['password','newPassword','otp','token','acceptanceToken']:fields[key]['writeOnly']=True
   if key in ['termYears','extensionYears']:fields[key]['enum']=[5,10]
  return {'type':'object','properties':fields,**({'required':required} if required else {})}
 if t.startswith('Page<'):
  return schema('{items:'+t[5:-1]+'[],pagination:{page:int,pageSize:int,totalItems:long,totalPages:int}}')
 if ' + ' in t:
  base,more=t.split(' + ');return {'allOf':[schema(base),schema(more)]}
 if t.isupper():return {'type':'string','const':t}
 return {'$ref':'#/components/schemas/'+t}
for item in definitions:
 name=item['Schema / type']
 if name in ['Page<T>','Primitive conventions']:continue
 schemas[name]=dict(schema(item['Field schema']),description=item['Validation / usage'])
for n in ['RegistrationSummary','OrderSummary','TransferSummary','AuditEvent']:
 schemas[n+'Page']=schema('Page<'+n+'>')
def sample(s,k=''):
 if '$ref' in s:return sample(schemas[s['$ref'].split('/')[-1]],k)
 if 'enum' in s:return s['enum'][0]
 if 'const' in s:return s['const']
 if s.get('type')=='object':return {key:sample(v,key) for key,v in s.get('properties',{}).items() if key in s.get('required',[]) or key in ['declarationVersion','acceptanceToken','declarationAccepted']}
 if s.get('type')=='array':return [sample(s['items'],k)]
 if s.get('type')=='boolean':return True
 if s.get('type')=='integer':return 1
 return {'email':'{{email}}','country':'GB','countryCode':'GB','creationDate':'2025-01-01','dispatchedAt':'2025-01-01T00:00:00Z','toEmail':'{{recipientEmail}}','declarationVersion':'local-v1','mimeType':'text/plain','fileName':'work.txt','title':'First work','fullName':'Alex Example','role':'author','name':'Alex Example','city':'London','postalCode':'SW1A 1AA','line1':'1 Test Lane'}.get(k,'{{'+k+'}}')
def dump(path,data):path.write_text(json.dumps(data,indent=2,ensure_ascii=False)+'\n')
routes={}
for file in (root/'src/main/java').rglob('*Controller.java'):
 text=file.read_text();prefix=re.search(r'@RequestMapping\(\s*"([^"]+)"\s*\)',text)
 for match in re.finditer(r'@(Get|Post|Delete|Patch|Put)Mapping(?:\(\s*"([^"]*)"\s*\))?',text):
  path=(prefix[1] if prefix else '')+(match[2] or '')
  assert (match[1].upper(),path) not in routes,('Duplicate MVC route',path)
  routes[(match[1].upper(),path)]=str(file.relative_to(root))
security={'Bearer':{'type':'http','scheme':'bearer','bearerFormat':'JWT'},'Session':{'type':'apiKey','in':'cookie','name':'SESSION'},'StripeSignature':{'type':'apiKey','in':'header','name':'Stripe-Signature'},'Csrf':{'type':'apiKey','in':'header','name':'X-XSRF-TOKEN'}}
api={'openapi':'3.1.0','info':{'title':'Copyrights UK REST API Service','version':'0.0.1-SNAPSHOT'},'servers':[{'url':'http://127.0.0.1:8080'}],'paths':{},'components':{'schemas':schemas,'securitySchemes':security}}
collection={'info':{'name':'Copyrights UK REST API Service','schema':'https://schema.getpostman.com/json/collection/v2.1.0/collection.json'},'variable':[{'key':'baseUrl','value':'http://127.0.0.1:8080'},{'key':'managementUrl','value':'http://127.0.0.1:9081'}],'item':[]}
matrix=[]
for i,row in enumerate(rows,1):
 method,path,ident=row['Method'],row['Path'],row['API ID']
 headers=row['Headers'];auth=row['Authentication / authorization']
 request=row['Request payload schema'];success=row['Success response schema / HTTP status']
 public=auth.startswith('Public')
 roles=[] if public or i==42 else [{'StripeSignature':[]}] if i==24 else [{'Bearer':[]}] if i>=59 else [{'Bearer':[]},{'Session':[],**({'Csrf':[]} if method!='GET' else {})}]
 if i in [34,35]:roles=[{'Session':[],'Csrf':[]}]
 params=[];responses={}
 op={'operationId':ident,'summary':ident+' '+row['Module']+' '+method+' '+path,'description':row['High-level workflow / validation']+'\n\n'+auth,'tags':[row['Module']],'security':roles,'parameters':params,'responses':responses}
 url=('{{managementUrl}}' if i>=59 else '{{baseUrl}}')+re.sub(r'\{(\w+)\}',r'{{\1}}',path)
 if i>=59:op['servers']=[{'url':'http://127.0.0.1:9081'}]
 post={'method':method,'url':url,'header':[],'description':op['description']}
 if i==42:
  post.update(url='{{presignedUrl}}',auth={'type':'noauth'},body={'mode':'file','file':{'src':''}},protocolProfileBehavior={'disableCookies':True})
  api['x-external-s3-upload']={'operationId':ident,'method':'PUT','url':path,'headers':headers,'description':op['description'],'success':success}
  loc='src/main/java/com/copyrightsuk/copyright/upload/infrastructure/adapter/S3StorageAdapter.java'
 else:
  loc='Spring Boot Actuator + application.yml' if i>=59 else routes[(method,path)]
  api['paths'].setdefault(path,{})[method.lower()]=op
  if i in [34,35]:
   post['auth']={'type':'noauth'}
   post['header'].append({'key':'X-XSRF-TOKEN','value':'{{csrfToken}}'})
  elif roles and i!=24:post['auth']={'type':'bearer','bearer':[{'key':'token','value':'{{token}}','type':'string'}]}
  for key,required,kind in [('X-Request-ID',False,'string'),('Idempotency-Key',True,'uuid'),('If-Match',True,'string'),('Stripe-Signature',True,'string')]:
   if key not in headers:continue
   params.append({'in':'header','name':key,'required':required,'schema':{'type':'string',**({'format':kind} if kind=='uuid' else {})}})
   post['header'].append({'key':key,'value':{'X-Request-ID':'{{$guid}}','Idempotency-Key':'{{$guid}}','If-Match':'{{etag}}','Stripe-Signature':'{{stripeSignature}}'}[key]})
  raw=row['Path / query parameters']
  if raw!='—':
   for entry in parts(raw):
    name,typ=entry.split(':',1);kind,_,default=typ.partition('=')
    inside='{'+name+'}' in path
    required=inside or (not kind.endswith('?') and not default)
    definition=schema(kind)
    if default:definition['default']=default
    if name in ['page','pageSize']:definition.update(minimum=1,default=1 if name=='page' else 20)
    if name=='pageSize':definition['maximum']=100
    if name=='category':definition=schema('Category')
    params.append({'in':'path' if inside else 'query','name':name,'required':required,'schema':definition})
    if not inside and required:post['url']+=('&' if '?' in post['url'] else '?')+name+'={{'+name+'}}'
  if request!='—':
   rs=schema('StripeEvent' if i==24 else request)
   if i!=24:rs['additionalProperties']=False
   for key,field in rs.get('properties',{}).items():
    if key in ['items','authors','etags','partNumbers']:field['minItems']=1
    if key in ['items','authors']:field['maxItems']=100
   op['requestBody']={'required':True,'content':{'application/json':{'schema':rs}}}
   body=sample(rs)
   if i in [14,15]:body['items'][0].update(termYears=5,versionId='{{versionId}}')
   post['body']={'mode':'raw','raw':json.dumps(body,indent=2),'options':{'raw':{'language':'json'}}}
   post['header'].append({'key':'Content-Type','value':'application/json'})
  status,detail=success.split(' ',1);mime={18:'application/zip',19:'application/pdf',20:'application/pdf',52:'application/octet-stream',61:'text/plain'}.get(i,'application/json')
  if i==18:status='200'
  post['header'].append({'key':'Accept','value':mime})
  response={'description':success,'headers':{'X-Request-ID':{'schema':{'type':'string'}}}}
  if i in [5,6,8,17,36,38,43]:response['headers']['ETag']={'schema':{'type':'string'}}
  if i==25:
   response['headers']['X-Order-ETags']={'description':'JSON map from order ID to quoted ETag. Send the selected value as If-Match when dispatching.','content':{'application/json':{'schema':{'type':'object','additionalProperties':{'type':'string'}}}}}
  if status=='302':response['headers']['Location']={'schema':{'type':'string','format':'uri-reference'}}
  if status=='200' or status in ['201','202']:
   shape=schema(detail.split('}')[0]+'}' if detail.startswith('{') else detail.split()[0]) if mime=='application/json' else {'type':'string','format':'binary' if i!=61 else 'text'}
   response['content']={mime:{'schema':shape}}
  responses[status]=response
  for code in sorted(set(re.findall(r'\b[45]\d\d\b',row['Error status (ErrorEnvelope)']))):
   responses[code]={'description':'Error','content':{'application/json':{'schema':schema('{status:DOWN}' if i in (59,60) and code=='503' else 'ErrorEnvelope')}}}
 collection['item'].append({'name':op['summary'],'request':post})
 matrix.append([ident,method,path,row['Module'],loc,auth,success,row['Contract status'],'External SigV4' if i==42 else 'Actuator' if i>=59 else 'MVC mapping'])
assert len(routes)==57,len(routes)
assert {row['API ID'] for row in rows} == {f'API-{n:03}' for n in range(1,62)}
def validate_refs(value):
 if isinstance(value,dict):
  if '$ref' in value:
   ref=value['$ref']
   assert ref.startswith('#/components/schemas/') and ref.removeprefix('#/components/schemas/') in schemas,ref
  for child in value.values():validate_refs(child)
 elif isinstance(value,list):
  for child in value:validate_refs(child)
validate_refs(api)
dump(root/'src/main/resources/static/openapi.json',api)
dump(root/'docs/Copyrights-UK.postman_collection.json',collection)
with (root/'API_TRACEABILITY_MATRIX.csv').open('w',newline='') as output:
 w=csv.writer(output);w.writerow(['API ID','Method','Path','Module','Implementation','Access','Success','Source contract status','Mapping']);w.writerows(matrix)
print('Mapped',len(routes),'MVC routes, 3 Actuator endpoints and one external upload')
