package com.copyrightsuk.copyright.checkout;

import com.copyrightsuk.copyright.checkout.api.dto.request.CheckoutRequests.CartItem;
import com.copyrightsuk.copyright.checkout.api.dto.response.CheckoutResponses.Quote;
import java.util.List;

public interface CheckoutApi {
  Quote quote(String owner, List<CartItem> items, String country);

  PricedCart price(String owner, List<CartItem> items, String country);

  PricedCart validateQuote(String owner, String quoteId, List<CartItem> items, String country);

  record PricedLine(CartItem item, long unitPricePence, long taxPence) {}

  record PricedCart(
      List<PricedLine> lines,
      long subtotalPence,
      long shippingPence,
      long taxPence,
      long totalPence,
      boolean physical,
      String country) {}
}
