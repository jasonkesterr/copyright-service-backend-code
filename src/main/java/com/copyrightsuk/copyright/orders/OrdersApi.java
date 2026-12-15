package com.copyrightsuk.copyright.orders;

import com.copyrightsuk.copyright.orders.api.dto.request.OrderRequests.*;
import com.copyrightsuk.copyright.orders.api.dto.response.OrderResponses.*;
import com.copyrightsuk.copyright.registration.RegistrationApi.FileReference;
import com.copyrightsuk.copyright.shared.security.Actor;
import com.copyrightsuk.copyright.shared.utility.PageResponse;
import java.util.List;

public interface OrdersApi {
  Created create(String owner, Create request);

  Detail detail(String owner, String id);

  PageResponse<Summary> list(
      String owner, String status, int page, int size, String sort, boolean admin);

  Retried retry(String owner, String id);

  Result cancel(String owner, String id, Cancel request);

  byte[] receipt(String owner, String id);

  Dispatched dispatch(Actor actor, String id, String etag, Dispatch request);

  String etag(String owner, String id, boolean admin);

  void preparePayment(String id);

  void reconcile(String id);

  void settle(PaymentGateway.Intent intent);

  void itemCompleted(String orderId, String itemId);

  List<ProcessingItem> processing(String orderId);

  String reconcileJob(Actor actor, String id, String reason);

  void refundTransfer(String orderId, String transferId);

  record ProcessingItem(
      String id,
      String orderId,
      String ownerId,
      String type,
      String registrationId,
      String versionId,
      Integer termYears,
      Integer extensionYears,
      int quantity,
      String status,
      List<FileReference> files) {}
}
