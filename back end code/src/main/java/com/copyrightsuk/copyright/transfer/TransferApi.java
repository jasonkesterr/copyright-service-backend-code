package com.copyrightsuk.copyright.transfer;

import com.copyrightsuk.copyright.shared.security.Actor;
import com.copyrightsuk.copyright.shared.utility.PageResponse;
import com.copyrightsuk.copyright.transfer.api.dto.request.TransferRequests.*;
import com.copyrightsuk.copyright.transfer.api.dto.response.TransferResponses.*;
import com.copyrightsuk.copyright.upload.UploadApi;

public interface TransferApi {
  Created create(Actor actor, String registrationId, Create request);

  Accepted accept(Actor actor, String transferId, Accept request);

  Result cancel(Actor actor, String id, Cancel request);

  Summary detail(Actor actor, String id);

  PageResponse<Summary> list(Actor actor, String status, int page, int size, boolean admin);

  Result verify(Actor actor, String id, Verify request);

  void resend(Actor actor, String id);

  UploadApi.EvidenceFile evidence(Actor actor, String id, String fileId);

  void reserveOrder(String owner, String id, String orderId);

  void paid(String id, String orderId);

  void unpaidCancelled(String id, String orderId);
}
