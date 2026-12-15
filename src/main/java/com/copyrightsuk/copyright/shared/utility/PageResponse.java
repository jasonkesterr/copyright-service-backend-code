package com.copyrightsuk.copyright.shared.utility;

import java.util.List;

public record PageResponse<T>(List<T> items, Pagination pagination) {
  public record Pagination(int page, int pageSize, long totalItems, int totalPages) {}

  public static org.springframework.data.domain.Pageable pageable(
      int page, int size, String sort, java.util.Set<String> allowed) {
    if (page < 1 || size < 1 || size > 100)
      throw new com.copyrightsuk.copyright.shared.exception.ApiException(
          400, "INVALID_PAGE", "page must be positive and pageSize between 1 and 100");
    String[] order = sort.split(",", -1);
    if (order.length > 2
        || !allowed.contains(order[0])
        || (order.length == 2 && !java.util.Set.of("asc", "desc").contains(order[1])))
      throw new com.copyrightsuk.copyright.shared.exception.ApiException(
          400, "INVALID_SORT", "Unsupported sort");
    var direction =
        order.length == 2 && order[1].equals("asc")
            ? org.springframework.data.domain.Sort.Direction.ASC
            : org.springframework.data.domain.Sort.Direction.DESC;
    return org.springframework.data.domain.PageRequest.of(
        page - 1,
        size,
        org.springframework.data.domain.Sort.by(direction, order[0])
            .and(org.springframework.data.domain.Sort.by("id")));
  }

  public static <S, T> PageResponse<T> from(
      org.springframework.data.domain.Page<S> page, java.util.function.Function<S, T> mapper) {
    return new PageResponse<>(
        page.getContent().stream().map(mapper).toList(),
        new Pagination(
            page.getNumber() + 1, page.getSize(), page.getTotalElements(), page.getTotalPages()));
  }
}
