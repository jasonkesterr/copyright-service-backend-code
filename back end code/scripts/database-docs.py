#!/usr/bin/env python3
"""Render database deliverables from the PostgreSQL 17 catalogue captured by DatabaseModelTest."""
import argparse
import csv
import io
import json
from pathlib import Path
import re
import xml.etree.ElementTree as xml
import cairo

ROOT = Path(__file__).resolve().parents[1]
MODEL = json.loads((ROOT / 'target/database-model.json').read_text())
GROUPS = {}
for table in MODEL:
    GROUPS.setdefault(table['schema'], []).append(table)
PURPOSE = {
    'account_profile': 'Contact and verification state for one external identity',
    'pending_address': 'Encrypted address held until identity confirmation',
    'profile_address': 'Billing or shipping address for one profile',
    'audit_event': 'Append-only actor, request, action and outcome',
    'checkout_quote': 'Frozen cart and server prices at quotation time',
    'product': 'Sellable code and physical dispatch classification',
    'quote_line': 'Ordered, individually priced selection in an issued quote',
    'download_claim': 'Time-limited proof of a download allocation',
    'download_grant': 'Download allowance for a purchased version',
    'evidence_certificate': 'Issuance, manifest digests and immutable object versions',
    'shipment': 'Carrier and operator record for a dispatched order',
    'shipment_item': 'Physical order line included in the parcel',
    'rate_limit': 'Counter for an abuse protection window',
    'spring_session': 'Browser session lifecycle and principal',
    'spring_session_attributes': 'Serialized server-side session state',
    'durable_job': 'Leased work, attempts and retry schedule',
    'event_outbox': 'Notification of work made available to a worker',
    'customer_order': 'Purchaser, accepted declaration, totals and order state',
    'order_item_file': 'Frozen file version and digest at order creation',
    'order_item': 'Frozen service instruction and fulfilment status',
    'payment_attempt': 'Observed processor state at a verified operation',
    'payment_intent': 'Reconciled provider intent for a frozen order',
    'payment_webhook_inbox': 'Deduplication and processing status of provider notifications',
    'refund': 'Processor refund reference and refunded amount',
    'privacy_request': 'Export or erasure review and controlled result location',
    'certificate_summary': 'Ordered registration view of issued certificates',
    'former_owner': 'Previous subject with limited historical visibility',
    'ownership_history': 'Registration-local summary of a transfer',
    'registration': 'Work identity, ownership and current lifecycle',
    'registration_version': 'Individually deposited version and seal metadata',
    'renewal': 'Applied renewal keyed by the originating order item',
    'version_file': 'Position and immutable object pointer for one deposited file',
    'work_author': 'Ordered author and claimant declaration',
    'work_category': 'Catalogue category code',
    'ownership_transfer': 'Request, review, invitation and acceptance state',
    'transfer_transition': 'Append-only transition captured at each transfer revision',
    'transfer_evidence_draft': 'Staging target for inheritance documents',
    'upload_part': 'Completed multipart part number and opaque provider tag',
    'upload_quota': 'Reserved staging capacity by owner',
    'upload_session': 'Multipart upload, reservation, verification and screening state',
    'request_idempotency': 'Actor-scoped command identity and replay result',
    'outbox_message': 'Local publication for an idempotent handoff',
    'inbox_message': 'Receipt identifying an accepted message',
}
NOTES = {
    'revision': 'Optimistic concurrency counter',
    'position': 'Zero-based collection order within parent',
    'file_name': 'Original display name, never a storage path',
    'owner_id': 'Owning subject at this record’s business boundary',
    'request_hash': 'Digest of request bytes and If-Match input',
    'response_body': 'Encrypted replay response when available',
    'dedup_key': 'Stable logical operation identity',
    'lease_token': 'Current worker claim identity',
    'storage_version': 'Pinned provider version identifier',
    'registration_id_copy': 'Transfer DTO field constrained to match the parent',
    'issuer': 'Issuing authority',
    'expires_at': 'End of validity, UTC instant',
    'etag': 'Multipart provider tag, not used as an evidence digest',
    'sha256': 'Server-computed SHA-256 in lowercase hexadecimal',
    'sha512': 'Server-computed SHA-512 in lowercase hexadecimal',
    'client_sha256': 'Untrusted checksum asserted before upload',
    'created_at': 'Record creation instant',
    'original_registered_at': 'Priority date protected after first assignment',
    'deposited_at': 'Completed deposit instant',
    'current_version_number': 'Version belonging to this registration, checked at commit',
    'version_number': 'One-based sequence within a work',
    'invitation_hash': 'Digest used to match the one-time invitation',
    'job_id': 'Local durable work identifier',
    'max_inactive_interval': 'Session inactivity limit in seconds',
    'snapshot': 'Complete priced cart used to validate a later order',
    'part_number': 'One-based S3 multipart sequence',
    'reserved_bytes': 'Sum of outstanding staging allocations in bytes',
    'scope_key': 'Idempotent issuance scope',
    'binding': 'Download claim binding',
    'hits': 'Count in the current time window',
    'lease_until': 'Claim deadline after which work is eligible for recovery',
    'delivered_at': 'Downstream handoff time, distinct from business completion',
}
LOGICAL = {
    'registration_id': 'registration.registration.id',
    'version_id': 'registration.registration_version.id',
    'order_id': 'orders.customer_order.id',
    'item_id': 'orders.order_item.id',
    'order_item_id': 'orders.order_item.id',
    'transfer_id': 'transfer.ownership_transfer.id',
    'payment_intent_id': 'payment.payment_intent.id',
    'intent_id': 'payment.payment_intent.id',
    'certificate_code': 'evidence.evidence_certificate.code',
    'frozen_by': 'orders.customer_order.id',
    'owner_id': 'OIDC subject',
    'reviewer_id': 'OIDC subject',
    'operator_id': 'OIDC subject',
    'initiator_id': 'OIDC subject',
    'actor_id': 'Subject or system actor',
    'subject': 'OIDC subject',
    'target_id': 'Registration version or transfer evidence draft, by target_type',
    'evidence_upload_id': 'upload.upload_session.id',
}
def keyset(t, col):
    return [k for k in t['constraints'] if col in (k['columns'] or [])]

def foreign(t):
    for k in t['constraints']:
        if k['type'] == 'f':
            ref = re.search(r'REFERENCES (\w+)\.(\w+)\(([^)]+)\)', k['ddl'])
            assert ref and ref[1] == t['schema']
            yield k, ref[2], ref[3]

def classification(t, name):
    if t.startswith('spring_session') or re.search(
            'payload|manifest|address|invitation_hash|storage|bucket|key$|encrypted|response_body|reason|notes|files|binding|snapshot', name):
        return 'Restricted'
    if re.search('email|name|phone|organization|subject|line[12]|city|region|postal|_id$|tracking|description|title', name) or t in (
            'account_profile','profile_address','privacy_request','audit_event','work_author'):
        return 'Confidential'
    return 'Internal'

def dictionary():
    output = io.StringIO()
    writer = csv.writer(output, lineterminator='\n')
    writer.writerow(['Schema','Table','Table purpose','Owner role','Ordinal','Column','PostgreSQL type',
                     'Nullable','Default','Meaning','Classification','Keys','Local references',
                     'Logical reference (no FK)','Constraints','Index definitions','Table triggers',
                     'Table grants'])
    for t in MODEL:
        tab = t['name']
        for i,c in enumerate(t['columns'], 1):
            n = c['name']
            keys = keyset(t,n)
            fk = [k['ddl'] for k in keys if k['type']=='f']
            meaning = NOTES.get(n, n.replace('_',' ').capitalize())
            if n == 'id':
                meaning = 'Identifier for ' + tab.replace('_',' ')
            if n.endswith('_pence'):
                meaning = n[:-6].replace('_',' ').capitalize() + ' in GBP minor units'
            if tab=='spring_session' and n.endswith('_time'):
                meaning += ' in epoch milliseconds'
            indexes = [s for s in t['indexes'] if re.search(r'\b'+n+r'\b',s.split(' USING ')[-1])]
            writer.writerow([t['schema'],tab,PURPOSE[tab],t['owner'],i,n,c['type'],
                             'NO' if c['required'] else 'YES',c['default'],meaning,classification(tab,n),
                             ' '.join({'p':'PK','f':'FK','u':'UQ'}.get(k['type'],'') for k in keys if k['type']!='c'),
                             ' | '.join(fk),'' if fk else LOGICAL.get(n,''),
                             ' | '.join(k['name']+' '+k['ddl'] for k in keys),' | '.join(indexes),
                             ' | '.join(t['triggers'] or []),' | '.join(t['privileges'] or [])])
    return output.getvalue().encode()

NAVY = '#112B45'
INK = '#17354E'
MUTED = '#49687C'
EDGE = '#257A86'
PAPER = '#FFFFFF'
BG = '#EEF3F7'
COLORS = ['#125E73','#254F81','#584880','#17685D']
WIDTH = 410
STEP = 18
GAP = 126
HEIGHT = 27
TYPES = {'timestamp with time zone':'timestamptz','character varying':'varchar',
         'integer':'int4','bigint':'int8','boolean':'bool'}
def size(t):
    return HEIGHT+STEP*len(t['columns'])+8

def layout(groups, count):
    ends = [134]*count
    items = []
    data = []
    for schema,tables in groups.items():
        tables = sorted(tables,key=lambda t:(t['name'] in ('request_idempotency','outbox_message','inbox_message'),
                                              -sum(1 for u in tables for _,r,_ in foreign(u) if r==t['name']),
                                              t['name']))
        h = sum(size(t)+14 for t in tables)+52
        data.append((h,schema,tables))
    for h,s,tables in sorted(data,reverse=True):
        col=ends.index(min(ends))
        items.append((s,tables,24+(WIDTH+GAP)*col,ends[col],h,COLORS[col]))
        ends[col]+=h+20
    return items,count*(WIDTH+GAP)+28,max(ends)+15

class Canvas:
    def __init__(self,book,title,w,h,png=False):
        self.ctx = None
        if png:
            scale = 1.5
            self.surface = cairo.ImageSurface(cairo.FORMAT_RGB24,int(w*scale+1),int(h*scale+1))
            self.ctx = cairo.Context(self.surface)
            self.ctx.scale(scale,scale)
            self.colour(BG)
            self.ctx.paint()
        diagram=xml.SubElement(book,'diagram',id=title.replace(' ','-'),name=title)
        model=xml.SubElement(diagram,'mxGraphModel',grid='1',page='1',pageScale='1',
                             pageWidth=str(w),pageHeight=str(h),background=BG)
        self.root=xml.SubElement(model,'root')
        xml.SubElement(self.root,'mxCell',id='0')
        xml.SubElement(self.root,'mxCell',id='1',parent='0')
        self.coords={}
    def colour(self,hexa):
        self.ctx.set_source_rgb(*(int(hexa[i:i+2],16)/255 for i in (1,3,5)))
    def rect(self,x,y,w,h,fill,text='',colour=INK,fs=12,bold=False,key=None,parent='1',align='left'):
        key=key or 'cell'+str(len(self.root))
        self.coords[key]=(x,y,w,h)
        style=(f'rounded=0;strokeColor=none;fillColor={fill};align={align};verticalAlign=middle;'
               f'spacingLeft=6;spacingRight=6;fontColor={colour};fontSize={fs};fontFamily=DejaVu Sans;'
               f'fontStyle={int(bold)};whiteSpace=nowrap;')
        cell=xml.SubElement(self.root,'mxCell',id=key,parent=parent,value=text,vertex='1',style=style)
        ox,oy=self.coords.get(parent,(0,0))[:2]
        xml.SubElement(cell,'mxGeometry',x=str(x-ox),y=str(y-oy),width=str(w),height=str(h),**{'as':'geometry'})
        if self.ctx:
            c=self.ctx
            self.colour(fill)
            c.rectangle(x,y,w,h)
            c.fill()
            if text:
                self.colour(colour)
                c.select_font_face('DejaVu Sans',0,int(bold))
                c.set_font_size(fs)
                length = c.text_extents(text).x_advance
                assert length<w-9,(text,length,w)
                c.move_to(x+8 if align=='left' else x+w-length-8, y+h/2+fs*.35)
                c.show_text(text)
        return key
    def edge(self,source,target,lane,slot):
        x,y,w,h = self.coords[source]
        xx,yy,ww,hh = self.coords[target]
        sy=y+h/2
        ty=yy+hh*slot
        style=('edgeStyle=orthogonalEdgeStyle;rounded=0;exitX=1;exitY=0.5;entryX=1;'
               f'entryY={slot};startArrow=ERzeroToMany;endArrow=ERmandOne;strokeColor={EDGE};')
        cell=xml.SubElement(self.root,'mxCell',id='edge'+str(len(self.root)),parent='1',
                            source=source,target=target,edge='1',style=style)
        g=xml.SubElement(cell,'mxGeometry',relative='1',**{'as':'geometry'})
        pts=xml.SubElement(g,'Array',**{'as':'points'})
        for yt in (sy,ty):
            xml.SubElement(pts,'mxPoint',x=str(lane),y=str(yt))
        if self.ctx:
            c=self.ctx
            self.colour(EDGE)
            c.set_line_width(1.45)
            c.move_to(x+w,sy)
            c.line_to(lane,sy)
            c.line_to(lane,ty)
            c.line_to(xx+ww,ty)
            c.stroke()
            for delta in [-4,4]:
                c.move_to(x+w,sy+delta)
                c.line_to(x+w+8,sy)
                c.stroke()
            c.arc(xx+ww,ty,2.3,0,6.29)
            c.fill()

def render(book, groups, title, png=False):
    items,width,height=layout(groups,4 if png else 1)
    c=Canvas(book,title,width,height,png)
    c.rect(0,0,width,44,NAVY,'  COPYRIGHTS UK     /     POSTGRESQL 17                                     DATA ARCHITECTURE',PAPER,11,True)
    total=sum(len(ts) for ts in groups.values())
    caption=f"{len(groups)} schemas    /    {total} tables" if png else f"{total} tables"
    c.rect(17,50,width-35,40,BG,('Physical model' if png else title)+'    ·    '+caption,INK,22,True)
    c.rect(17,92,width-35,24,BG,'P   Primary     F   Foreign     U   Unique     ?   Nullable     •   Parent     <   Child',MUTED,11)
    for s,ts,x,y,h,col in items:
        c.rect(x-5,y,WIDTH+GAP-12,h,'#DFE9F0',key=s)
        c.rect(x-5,y,WIDTH+GAP-12,35,col,f' {s.upper()}    /    {len(ts):02d}',PAPER,14,True,parent=s)
        y+=43
        links=[]
        for t in ts:
            key=s+'.'+t['name']
            c.rect(x,y,WIDTH,size(t),PAPER,key=key,parent=s)
            c.rect(x,y,WIDTH,HEIGHT,NAVY,t['name'],PAPER,13,True,key=key+'.title',parent=key)
            for i,field in enumerate(t['columns']):
                n=field['name']
                k=keyset(t,n)
                labels=''.join(v.upper() for v in 'pfu' if any(z['type']==v for z in k))
                row=y+HEIGHT+i*STEP
                fill=PAPER if i%2==0 else '#F0F6F9'
                kind=field['type']
                for a,b in TYPES.items():
                    kind=kind.replace(a,b)
                c.rect(x,row,50,STEP,fill,labels,EDGE,11,True,parent=key)
                c.rect(x+50,row,209,STEP,fill,n,INK,12,'P' in labels,parent=key)
                c.rect(x+259,row,151,STEP,fill,kind+('' if field['required'] else ' ?'),
                       MUTED,11,key=key+'.col.'+n,parent=key,align='right')
            for fk,ref,columns in foreign(t):
                links.append((key+'.col.'+fk['columns'][-1],s+'.'+ref+'.title'))
            y+=size(t)+14
        # Keep connector lanes outside field text and use a distinct entry point for each FK.
        for idx,(src,dst) in enumerate(links):
            incoming=[a for a,b in links if b==dst]
            c.edge(src,dst,x+WIDTH+16+idx*8,(incoming.index(src)+1)/(len(incoming)+1))
    if png:
        data=io.BytesIO()
        c.surface.write_to_png(data)
        c.surface.finish()
        return data.getvalue()

def overview(book):
    c=Canvas(book,'Ownership map',1240,1150)
    c.rect(0,0,1240,48,NAVY,'   COPYRIGHTS UK     /     LOGICAL MODEL',PAPER,15,True)
    c.rect(24,70,1180,50,BG,'Module ownership and external references',INK,28,True)
    c.rect(24,121,1180,36,BG,'The final column lists logical relationships. Physical foreign keys stay inside the owning schema.',MUTED,15)
    for x,w,label in [(32,190,'SCHEMA'),(222,540,'BUSINESS RECORDS'),(762,443,'LOGICAL LINKS')]:
        c.rect(x,180,w,37,NAVY,label,PAPER,13,True)
    rows=[
        ('gateway','Session, session attribute, rate window','Identity subject'),
        ('account','Profile, address, pending encrypted address','External identity provider'),
        ('registration','Work, authors, versions, files and history','Subject, order, transfer, certificate'),
        ('upload','Evidence draft, staging quota, multipart session and part','Registration version or local evidence draft'),
        ('checkout','Product, time-limited quote and priced lines','Registration, version or transfer'),
        ('orders','Frozen purchase and line items','Quote terms, registration, payment intent'),
        ('payment','Intent, attempts, refunds and webhook inbox','Order, provider event'),
        ('evidence','Certificate, signed manifest and storage pointers','Registration version, subject, object vault'),
        ('duplicates','Download grant and single-use claim','Order line, owner and work version'),
        ('fulfillment','Shipment and parcel contents','Order and physical order items'),
        ('transfer','Ownership change, invitation and review history','Registration, upload, subject and order'),
        ('privacy','Account export and erasure review','Subject and protected export location'),
        ('audit','Append-only activity record','Actor, resource and request'),
        ('operations','Work queue and worker notification','Originating command or workflow event')]
    assert set(GROUPS)=={r[0] for r in rows}
    for i,(name,what,links) in enumerate(rows):
        y=217+i*56
        fill=PAPER if i%2==0 else '#E2EDF4'
        c.rect(32,y,190,56,fill,name,EDGE,16,True)
        c.rect(222,y,540,56,fill,what,INK,14)
        c.rect(762,y,443,56,fill,links,MUTED,14)
    c.rect(24,1034,1192,28,BG,'The physical model shows all module tables. Each subsequent tab isolates one schema.',INK,15,True)
    c.rect(24,1072,1192,28,BG,'Follow the foreign key from its final column to the parent table. See DATA_DICTIONARY.csv for composite key order.',MUTED,14)

def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--check',action='store_true')
    args=parser.parse_args()
    book=xml.Element('mxfile',host='app.diagrams.net',compressed='false')
    overview(book)
    image=render(book,GROUPS,'Physical model',True)
    for s,ts in GROUPS.items():
        render(book,{s:ts},s.title())
    xml.indent(book)
    for name,content in [('DATA_DICTIONARY.csv',dictionary()),('DATABASE_ERD.png',image),
                         ('DATABASE_ERD.drawio',xml.tostring(book,encoding='utf-8',xml_declaration=True))]:
        if args.check:
            if (ROOT/name).read_bytes()!=content:
                raise SystemExit('Regenerate '+name)
        else:
            (ROOT/name).write_bytes(content)
    print(len(book),'pages,',len(MODEL),'tables,',sum(len(t['columns']) for t in MODEL),'columns')

if __name__ == '__main__':
    main()
