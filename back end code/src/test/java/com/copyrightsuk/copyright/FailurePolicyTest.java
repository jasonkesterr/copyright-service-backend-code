package com.copyrightsuk.copyright;

import com.copyrightsuk.copyright.operations.application.service.JobDispatcher;
import com.copyrightsuk.copyright.payment.application.service.WebhookService;
import com.copyrightsuk.copyright.shared.config.BusinessPolicy;
import com.copyrightsuk.copyright.shared.exception.ApiException;
import com.copyrightsuk.copyright.shared.security.RequestContextFilter;
import com.copyrightsuk.copyright.shared.utility.*;
import com.copyrightsuk.copyright.upload.UploadApi;
import java.time.*;
import java.util.*;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.*;
import tools.jackson.databind.ObjectMapper;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class FailurePolicyTest {
  final ObjectMapper json=new ObjectMapper();
  final DurableJobs jobs=mock(DurableJobs.class);

  @Test void jobDispatchHonoursLeaseAndFailures(){
    var handler=mock(JobHandler.class);when(handler.type()).thenReturn("SEND");
    var uploads=mock(UploadApi.class);
    var dispatcher=new JobDispatcher(List.of(handler),jobs,uploads);
    assertThrows(IllegalStateException.class,()->new JobDispatcher(List.of(handler,handler),jobs,uploads));
    var pending=new DurableJobs.Job("one","SEND",json.createObjectNode(),1,"lease");
    var missing=new DurableJobs.Job("two","UNKNOWN",json.createObjectNode(),1,"lease");
    when(jobs.claim()).thenReturn(Optional.of(pending),Optional.of(missing),Optional.empty());
    dispatcher.dispatch();dispatcher.dispatch();dispatcher.dispatch();
    verify(handler).handle(pending.id(),pending.payload());verify(jobs).complete(pending);
    verify(jobs).fail(eq(missing),isA(IllegalStateException.class));verify(jobs,never()).complete(missing);
    dispatcher.scan();dispatcher.reconcile();verify(uploads).verifyStaged();verify(uploads).reconcileExpired();
  }

  @Test void webhookRejectsUntrustedEventsBeforeInserting() throws Exception {
    var db=mock(JdbcTemplate.class);
    var secret=UUID.randomUUID().toString();
    var webhook=new WebhookService(db,jobs,json,secret,"acct_expected",false);
    assertThrows(ApiException.class,()->webhook.accept(new byte[1048577],"invalid"));
    assertThrows(ApiException.class,()->webhook.accept(new byte[0],null));
    assertThrows(ApiException.class,()->webhook.accept(new byte[]{(byte)0xff},"invalid"));
    for(String invalid:List.of("type","id","livemode","long-id","long-type","live","account")){
      var event=new HashMap<String,Object>(Map.of("id","evt_test","object","event","type","payment_intent.succeeded","livemode",false,"account","acct_expected"));
      switch(invalid){
       case "long-id" ->event.put("id","x".repeat(201));
       case "long-type" ->event.put("type","y".repeat(101));
       case "live" ->event.put("livemode",true);
       default ->event.remove(invalid);
      }
      var data=json.writeValueAsString(event);
      long now=Instant.now().getEpochSecond();
      var mac=Mac.getInstance("HmacSHA256");
      mac.init(new SecretKeySpec(secret.getBytes(),"HmacSHA256"));
      String signature="t="+now+",v1="+HexFormat.of().formatHex(mac.doFinal((now+"."+data).getBytes()));
      var error=assertThrows(ApiException.class,()->webhook.accept(data.getBytes(),signature));
      assertEquals(400,error.status());
    }
    verifyNoInteractions(db,jobs);
  }

  final Map<String,Long> prices=new HashMap<>();
  BusinessPolicy policy(Map<String,Long> skus,Integer tax,long size,long quota,long part,String refund,String certificate,Duration validity){
    var hour=Duration.ofHours(1);
    return new BusinessPolicy(skus,tax,Map.of("GB",1L),Map.of("GB",".+"),"v1",1,10,1,validity,hour,hour,hour,hour,size,quota,part,Set.of("text/plain"),refund,"UK",certificate);
  }
  @Test void unsupportedPolicyIsRejected(){
    for(String key:List.of("NEW_REGISTRATION_5","NEW_REGISTRATION_10","RENEWAL_5","RENEWAL_10","REGISTRATION_UPDATE","PAPER_CERTIFICATE","NOTICE_LABELS_SHEET","DUPLICATE_WORK_DIGITAL","DUPLICATE_WORK_CD","DUPLICATE_WORK_USB","STANDARD_TRANSFER","INHERITANCE_TRANSFER"))prices.put(key,10L);
    var refund="FULL_BEFORE_ACCEPTANCE";var certificate="RETAIN_VERSION_VALIDITY";var day=Duration.ofDays(1);long part=5242880;
    assertThrows(IllegalArgumentException.class,()->policy(null,0,1,2,part,refund,certificate,day));
    assertThrows(IllegalArgumentException.class,()->policy(Map.of(),0,1,2,part,refund,certificate,day));
    assertThrows(IllegalArgumentException.class,()->policy(prices,null,1,2,part,refund,certificate,day));
    assertThrows(IllegalArgumentException.class,()->policy(prices,0,2,1,part,refund,certificate,day));
    assertThrows(IllegalArgumentException.class,()->policy(prices,0,1,2,Long.MAX_VALUE,refund,certificate,day));
    assertThrows(IllegalArgumentException.class,()->policy(prices,0,part*10001,part*10001,part,refund,certificate,day));
    assertThrows(IllegalArgumentException.class,()->policy(prices,0,1,2,part,"other",certificate,day));
    assertThrows(IllegalArgumentException.class,()->policy(prices,0,1,2,part,refund,"other",day));
    for(var duration:List.of(day.negated(),Duration.ZERO))assertThrows(IllegalArgumentException.class,()->policy(prices,0,1,2,part,refund,certificate,duration));
    var configured=policy(prices,0,1,2,part,refund,certificate,day);
    assertThrows(ApiException.class,()->configured.price("UNKNOWN"));
  }
  @Test void oversizedRequestsAndInvalidCorrelationIds()throws Exception{
    for(var id:List.of("valid.test-1","invalid / value")){
      var req=new MockHttpServletRequest();req.setContent(new byte[1048577]);req.addHeader("X-Request-ID",id);
      var res=new MockHttpServletResponse();
      new RequestContextFilter().doFilter(req,res,(r,s)->fail("oversize request reached MVC"));
      assertEquals(413,res.getStatus());assertEquals("no-store",res.getHeader("Cache-Control"));
      assertEquals(id.startsWith("valid"),id.equals(res.getHeader("X-Request-ID")));
      assertEquals(res.getHeader("X-Request-ID"),json.readTree(res.getContentAsString()).path("error").path("requestId").asText());
    }
  }
}
