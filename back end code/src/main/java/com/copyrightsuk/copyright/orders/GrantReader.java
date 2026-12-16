package com.copyrightsuk.copyright.orders;

import com.copyrightsuk.copyright.orders.api.dto.response.OrderResponses.Grant;
import java.util.List;

public interface GrantReader {
  List<Grant> forOrder(String owner, String orderId);
}
