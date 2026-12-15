package com.copyrightsuk.copyright;

import com.copyrightsuk.copyright.audit.AuditApi;
import com.copyrightsuk.copyright.registration.*;
import com.copyrightsuk.copyright.registration.application.service.RegistrationService;
import com.copyrightsuk.copyright.registration.infrastructure.repository.*;
import com.copyrightsuk.copyright.registration.infrastructure.persistence.*;
import com.copyrightsuk.copyright.registration.api.dto.request.RegistrationRequests.Update;
import com.copyrightsuk.copyright.checkout.application.service.CheckoutService;
import com.copyrightsuk.copyright.checkout.api.dto.request.CheckoutRequests.*;
import com.copyrightsuk.copyright.checkout.infrastructure.repository.QuoteRepository;
import com.copyrightsuk.copyright.checkout.infrastructure.persistence.QuoteEntity;
import com.copyrightsuk.copyright.shared.security.*;
import com.copyrightsuk.copyright.shared.config.BusinessPolicy;
import com.copyrightsuk.copyright.shared.exception.ApiException;
import com.copyrightsuk.copyright.shared.utility.*;
import com.copyrightsuk.copyright.upload.UploadApi;
import com.copyrightsuk.copyright.transfer.application.service.TransferService;
import com.copyrightsuk.copyright.transfer.infrastructure.repository.TransferRepository;
import com.copyrightsuk.copyright.transfer.infrastructure.persistence.TransferEntity;
import com.copyrightsuk.copyright.transfer.api.dto.request.TransferRequests.*;
import com.copyrightsuk.copyright.account.AccountApi;
import com.copyrightsuk.copyright.orders.application.service.OrderService;
import com.copyrightsuk.copyright.orders.infrastructure.repository.*;
import com.copyrightsuk.copyright.orders.infrastructure.persistence.*;
import com.copyrightsuk.copyright.orders.PaymentGateway;
import com.copyrightsuk.copyright.orders.api.dto.request.OrderRequests;
import com.copyrightsuk.copyright.checkout.CheckoutApi;
import com.copyrightsuk.copyright.transfer.TransferApi;
import java.util.*;
import java.time.*;
import org.junit.jupiter.api.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static com.copyrightsuk.copyright.checkout.api.dto.request.CheckoutRequests.ItemType.*;

class LifecycleTest {
 final Clock clock=Clock.fixed(Instant.parse("2026-12-01T00:00:00Z"),ZoneOffset.UTC);
 final AuditApi audit=mock(AuditApi.class);
 final BusinessPolicy policy=mock(BusinessPolicy.class);
 final RegistrationApi api=mock(RegistrationApi.class);
 final UploadApi uploads=mock(UploadApi.class);
 final DurableJobs jobs=mock(DurableJobs.class);
 void rejected(int code,Runnable operation){assertEquals(code,assertThrows(ApiException.class,operation::run).status());}
 Actor actor(String id){return new Actor(id,id+"@example.test",true,id,Set.of("COMPLIANCE_ADMIN","FULFILLMENT_OPS"),id,clock.instant(),List.of("otp"));}
 RegistrationApi.FileReference file(String status){return new RegistrationApi.FileReference("file","work","text/plain",4,"hash","hash2",status,"bucket","key","v1");}
 @Test void conflictingEditsAndSealing(){
  var repository=mock(RegistrationRepository.class);var versions=mock(VersionRepository.class);
  var service=new RegistrationService(mock(org.springframework.context.ApplicationEventPublisher.class),repository,versions,audit,policy,clock);
  var r=new RegistrationEntity();r.ownerId="a";var v=new VersionEntity();String id=r.id(),vid=v.id();
  when(repository.lock(id)).thenReturn(Optional.of(r));when(versions.findById(vid)).thenReturn(Optional.of(v));
  when(versions.findByRegistrationIdOrderByVersionNumber(id)).thenReturn(List.of(v));
  v.registrationId="other";
  rejected(404,()->service.version("a",id,vid));rejected(404,()->service.freeze("a",id,vid,"order"));
  rejected(404,()->service.removeFile("a",id,vid,"file",v.etag()));
  rejected(409,()->service.quarantine(id,vid));rejected(409,()->service.beginProcessing(id,vid,"order"));
  Runnable seal=()->service.seal(id,vid,"order",5,"h","h2","ref",null);
  rejected(404,seal);
  v.registrationId=id;
  rejected(409,seal);rejected(404,()->service.removeFile("a",id,vid,"file",v.etag()));
  rejected(404,()->service.updateFile(vid,file("CLEAN")));
  rejected(409,()->service.freeze("a",id,vid,"order"));
  service.attach("a",vid,file("STAGED"));service.attach("a",vid,file("STAGED"));assertEquals(1,v.files.size());
  rejected(409,()->service.freeze("a",id,vid,"order"));
  rejected(409,()->service.beginProcessing(id,vid,"order"));
  rejected(409,()->service.beginTransfer("a",id,"t"));
  r.frozenBy="order";rejected(409,()->service.cancel("a",id,r.etag()));
  rejected(409,()->service.edit("a",id,r.etag(),null));rejected(409,()->service.freeze("a",id,vid,"other"));
  rejected(409,()->service.freeze("a",id,vid,"order"));
  v.status="QUARANTINED";rejected(409,()->service.beginProcessing(id,vid,"order"));
  v.status="PROCESSING";rejected(409,seal);r.frozenBy="other";rejected(409,seal);
  v.status="SEALED";r.frozenBy="order";service.beginProcessing(id,vid,"order");seal.run();
  rejected(409,()->service.updateFile(vid,file("STAGED")));rejected(409,()->service.quarantine(id,vid));
  r.frozenBy=null;rejected(409,()->service.target("a",vid,true));assertEquals("SEALED",v.status);
  r.status="ACTIVE";rejected(409,()->service.edit("a",id,r.etag(),null));
  r.originalRegisteredAt=Instant.EPOCH;
  var update=new Update("revision",false);
  rejected(409,()->service.extend(id,"item",5));rejected(409,()->service.renewal("a",id,5));
  r.expiresAt=Instant.EPOCH;r.transferId="t";
  rejected(409,()->service.extend(id,"item",5));rejected(409,()->service.renewal("a",id,5));
  rejected(409,()->service.freeze("a",id,null,"order"));
  rejected(409,()->service.target("a",vid,true));rejected(409,()->service.update("a",id,update));
  rejected(409,()->service.changeOwner(id,"other","a","b",null));
  service.cancelTransfer(id,"other");assertEquals("t",r.transferId);
  r.transferId=null;r.frozenBy="order";rejected(409,()->service.update("a",id,update));
  rejected(409,()->service.beginTransfer("a",id,"t"));rejected(409,()->service.renewal("a",id,5));
  r.frozenBy=null;service.renewal("a",id,5);service.extend(id,"item",5);service.extend(id,"item",5);
  assertEquals(Instant.parse("2031-12-01T00:00:00Z"),r.expiresAt);
  assertEquals(Instant.EPOCH,r.originalRegisteredAt);
  service.update("a",id,update);verify(versions).save(argThat(n->n.files.isEmpty()));
  for(String status:List.of("DRAFT","PROCESSING")){
   v.status=status;rejected(409,()->service.update("a",id,update));rejected(409,()->service.beginTransfer("a",id,"t"));
  }
  service.quarantine(id,vid);assertEquals("ACTIVE",r.status);
 }
 CartItem item(ItemType type,String version,int quantity){
  return new CartItem(type,"r",version,type==NEW_REGISTRATION?5:null,type==RENEWAL?10:null,quantity,type==STANDARD_TRANSFER?"t":null);}
 void registration(String status,String transfer){when(api.snapshot("a","r")).thenReturn(new RegistrationApi.Snapshot("r","a","title",status,"v",null,transfer,null));}
 @Test void pricingAndQuoteFailures(){
  var repo=mock(QuoteRepository.class);
  var service=new CheckoutService(api,uploads,repo,policy,clock);
  var draft=item(NEW_REGISTRATION,"v",1);var paper=item(PAPER_CERTIFICATE,null,1);
  var update=item(REGISTRATION_UPDATE,"v",1);var renewal=item(RENEWAL,null,1);
  when(policy.delivery()).thenReturn(Map.of("GB",1L));when(policy.price(any())).thenReturn(100L);
  registration("DRAFT",null);
  rejected(422,()->service.price("a",null,null));
  rejected(422,()->service.price("a",List.of(),null));
  rejected(422,()->service.price("a",Collections.nCopies(101,draft),null));
  for(var line:List.of(item(null,null,1),item(PAPER_CERTIFICATE,null,0),item(PAPER_CERTIFICATE,null,101),item(NEW_REGISTRATION,"v",2)))rejected(422,()->service.price("a",List.of(line),null));
  rejected(409,()->service.price("a",List.of(item(NEW_REGISTRATION,null,1)),null));
  rejected(409,()->service.price("a",List.of(paper),"GB"));
  when(api.target(eq("a"),anyString(),eq(true))).thenReturn(new RegistrationApi.Target("wrong","v","a","DRAFT","x"));
  rejected(404,()->service.price("a",List.of(draft),null));
  when(api.target(eq("a"),anyString(),eq(true))).thenReturn(new RegistrationApi.Target("r","v","a","DRAFT","x"));
  rejected(422,()->service.price("a",List.of(draft,draft),null));
  rejected(422,()->service.price("a",List.of(draft,item(NEW_REGISTRATION,"v2",1)),null));
  assertEquals(201,service.price("a",List.of(paper,draft),"GB").totalPence());
  registration("ACTIVE",null);
  rejected(409,()->service.price("a",List.of(draft),null));rejected(409,()->service.price("a",List.of(item(REGISTRATION_UPDATE,null,1)),null));
  rejected(422,()->service.price("a",List.of(paper),null));rejected(422,()->service.price("a",List.of(paper),"FR"));
  rejected(422,()->service.price("a",List.of(update,renewal),null));rejected(422,()->service.price("a",List.of(renewal,update),null));
  for(var bad:List.of(new CartItem(PAPER_CERTIFICATE,"r",null,5,null,1,null),new CartItem(PAPER_CERTIFICATE,"r",null,null,5,1,null),new CartItem(PAPER_CERTIFICATE,"r",null,null,null,1,"t")))rejected(422,()->service.price("a",List.of(bad),"GB"));
  var cart=service.validateQuote("a",null,List.of(renewal),null);
  var q=new QuoteEntity();q.ownerId="b";q.snapshot=cart;when(repo.findById("q")).thenReturn(Optional.of(q));
  rejected(404,()->service.validateQuote("a","q",List.of(renewal),null));q.ownerId="a";q.expiresAt=Instant.EPOCH;
  rejected(409,()->service.validateQuote("a","q",List.of(renewal),null));q.expiresAt=clock.instant().plusSeconds(3);
  rejected(409,()->service.validateQuote("a","q",List.of(paper),"GB"));
  registration("ACTIVE","t");rejected(409,()->service.price("a",List.of(renewal),null));
  rejected(409,()->service.price("a",List.of(item(STANDARD_TRANSFER,null,1)),null));
  registration("TRANSFER_PENDING","other");rejected(409,()->service.price("a",List.of(item(STANDARD_TRANSFER,null,1)),null));
 }
 @Test void transferParticipantAndPaymentRaces(){
  var repo=mock(TransferRepository.class);
  var service=new TransferService(repo,api,uploads,mock(AccountApi.class),audit,policy,clock,jobs,mock(SecretCipher.class),new tools.jackson.databind.ObjectMapper(),"https://example.test/accept");
  var t=new TransferEntity();
  t.initiatorId="owner";t.toEmail="recipient@example.test";t.registrationId="r";t.status="PENDING_PAYMENT";t.transferType="STANDARD";
  String id=t.id();when(repo.lock(id)).thenReturn(Optional.of(t));
  var owner=actor("owner");var next=actor("recipient");var outsider=actor("unknown");
  var request=new Accept("invitation",true);var cancel=new Cancel("changed");
  var decision=new Verify(Decision.REJECTED,"reviewed");
  assertNotNull(service.detail(owner,id));assertNotNull(service.detail(next,id));
  rejected(404,()->service.detail(outsider,id));rejected(404,()->service.cancel(next,id,cancel));
  rejected(404,()->service.reserveOrder("unknown",id,"o"));
  rejected(404,()->service.accept(outsider,id,request));
  rejected(403,()->service.verify(next,id,decision));rejected(409,()->service.verify(outsider,id,decision));
  rejected(409,()->service.resend(owner,id));service.reserveOrder("owner",id,"o");service.reserveOrder("owner",id,"o");
  rejected(409,()->service.reserveOrder("owner",id,"other"));rejected(409,()->service.paid(id,"other"));
  rejected(409,()->service.cancel(owner,id,cancel));service.unpaidCancelled(id,"other");assertEquals("o",t.orderId);
  service.unpaidCancelled(id,"o");assertNull(t.orderId);service.reserveOrder("owner",id,"o");
  t.status="CANCELLED";rejected(409,()->service.cancel(owner,id,cancel));rejected(409,()->service.paid(id,"o"));
  rejected(409,()->service.reserveOrder("owner",id,"another"));
  t.status="PENDING_ACCEPTANCE";rejected(409,()->service.accept(next,id,request));
  t.transferType="INHERITANCE";rejected(409,()->service.accept(next,id,request));
  t.reviewerId="admin";rejected(410,()->service.accept(next,id,request));
  t.invitationExpiresAt=Instant.EPOCH;rejected(410,()->service.accept(next,id,request));
  t.invitationExpiresAt=clock.instant().plusSeconds(100);t.lastInvitationAt=clock.instant();
  rejected(429,()->service.resend(owner,id));
  rejected(403,()->service.accept(next,id,new Accept("invitation",false)));
  rejected(403,()->service.accept(next,id,new Accept(null,true)));
  t.toEmail=owner.email();rejected(404,()->service.accept(owner,id,request));
  t.toEmail=next.email();t.transferType="STANDARD";t.paid=true;
  service.paid(id,"o");service.unpaidCancelled(id,"o");assertEquals("o",t.orderId);
  when(policy.refundPolicy()).thenReturn("REJECT_PAID_CANCELLATION","FULL_BEFORE_ACCEPTANCE");
  rejected(409,()->service.cancel(owner,id,cancel));service.cancel(owner,id,cancel);
  verify(jobs).enqueue(eq("REFUND_TRANSFER"),eq("transfer-refund:"+id),eq(Map.of("orderId","o","transferId",id)));
  verify(api,never()).changeOwner(any(),any(),any(),any(),any());
 }
 final OrderRepository orders=mock(OrderRepository.class);
 final OrderItemRepository lines=mock(OrderItemRepository.class);
 final PaymentGateway payment=mock(PaymentGateway.class);
 final TransferApi transfers=mock(TransferApi.class);
 final OrderService service=new OrderService(orders,lines,mock(CheckoutApi.class),api,uploads,transfers,payment,policy,audit,jobs,clock,mock(org.springframework.context.ApplicationEventPublisher.class));
 final OrderEntity order=new OrderEntity();
 final OrderItemEntity line=new OrderItemEntity();
 final String oid=order.id();
 void prepare(){
  order.ownerId="a";order.totalPence=100;
  when(orders.lock(oid)).thenReturn(Optional.of(order));
  line.orderId=oid;line.transferId="transfer";line.itemType=STANDARD_TRANSFER;line.unitPricePence=80;line.taxPence=20;line.quantity=1;
  when(lines.findByOrderIdOrderByCreatedAtAsc(oid)).thenReturn(List.of(line));
  when(lines.findById(line.id())).thenReturn(Optional.of(line));
 }
 PaymentGateway.Intent intent(String status){return new PaymentGateway.Intent("pi",status,100,"gbp",oid,"a",null,false);}
 @Test void providerIntentBindingAndCancellation(){
  prepare();
  var success=intent("succeeded");
  rejected(409,()->service.settle(success));rejected(409,()->service.processing(oid));
  order.paymentIntentId="pi";
  for(var wrong:List.of(new PaymentGateway.Intent("pi","succeeded",100,"gbp","wrong","a",null,false),
   new PaymentGateway.Intent("pi","succeeded",100,"gbp",oid,"b",null,false),
   new PaymentGateway.Intent("pi","succeeded",101,"gbp",oid,"a",null,false),
   new PaymentGateway.Intent("pi","succeeded",100,"usd",oid,"a",null,false),
   new PaymentGateway.Intent("other","succeeded",100,"gbp",oid,"a",null,false))){
   when(payment.retrieve("pi")).thenReturn(wrong);
   rejected(409,()->service.reconcile(oid));assertNull(order.settledAt);
  }
  service.settle(intent("processing"));assertNull(order.settledAt);
  when(payment.retrieve("pi")).thenReturn(intent("canceled"));rejected(409,()->service.retry("a",oid));
  when(payment.retrieve("pi")).thenReturn(intent("requires_payment_method"));
  when(payment.cancel("pi","cancel:"+oid)).thenReturn(intent("processing"),intent("canceled"));
  rejected(409,()->service.cancel("a",oid,new OrderRequests.Cancel("stop")));
  assertEquals("PENDING_PAYMENT",order.status);
  service.cancel("a",oid,new OrderRequests.Cancel("stop"));
  verify(transfers).unpaidCancelled("transfer",oid);
  rejected(409,()->service.settle(success));rejected(409,()->service.retry("a",oid));
  order.paymentIntentId=null;service.preparePayment(oid);service.reconcile(oid);
  assertEquals("CANCELLED",order.status);
 }
 @Test void settledRefundIsIdempotent(){
  prepare();rejected(409,()->service.refundTransfer(oid,"transfer"));
  when(payment.create(oid,"a",100)).thenReturn(intent("requires_payment_method"));
  when(payment.retrieve("pi")).thenReturn(intent("processing"),intent("succeeded"));
  service.reconcile(oid);assertNull(order.settledAt);
  service.retry("a",oid);service.retry("a",oid);assertNotNull(order.settledAt);
  verify(transfers,times(1)).paid("transfer",oid);
  order.paymentIntentId=null;rejected(409,()->service.refundTransfer(oid,"transfer"));order.paymentIntentId="pi";
  service.refundTransfer(oid,"transfer");service.refundTransfer(oid,"transfer");
  verify(payment,times(1)).refund("pi",100,"refund-transfer:transfer");assertEquals("REFUNDED",order.status);
 }
 @Test void physicalDispatchAndItemStateChecks(){
  prepare();var operator=actor("operator");
  Runnable process=()->service.itemCompleted(oid,line.id());
  var dispatch=new OrderRequests.Dispatch("post","track",clock.instant(),null);
  Runnable send=()->service.dispatch(operator,oid,order.etag(),dispatch);
  line.orderId="other";rejected(404,process);line.orderId=oid;
  rejected(409,process);rejected(409,send);order.settledAt=clock.instant();
  rejected(409,process);rejected(409,send);
  line.status="COMPLETED";process.run();order.status="PAID_PENDING_FULFILLMENT";
  rejected(422,()->service.dispatch(operator,oid,order.etag(),new OrderRequests.Dispatch("post","track",clock.instant().plusSeconds(1),null)));
  rejected(409,send);line.itemType=PAPER_CERTIFICATE;rejected(409,send);
  line.status="PENDING_FULFILLMENT";send.run();assertEquals("DISPATCHED",order.status);
 }
}
