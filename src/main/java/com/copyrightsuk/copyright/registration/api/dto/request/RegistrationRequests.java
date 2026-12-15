package com.copyrightsuk.copyright.registration.api.dto.request;

import com.copyrightsuk.copyright.shared.validation.Author;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.time.LocalDate;
import java.util.List;

public final class RegistrationRequests {
  private RegistrationRequests() {}

  public enum Category {
    LITERARY,
    MUSIC,
    SOFTWARE,
    FILM_VIDEO,
    ARTISTIC,
    OTHER
  }

  public record Create(
      @NotBlank @Size(max = 500) String title,
      @NotNull Category category,
      @Size(max = 10000) String description,
      @NotNull @PastOrPresent LocalDate creationDate,
      @NotEmpty @Size(max = 100) List<@NotNull @Valid Author> authors) {}

  public record Edit(
      @Size(min = 1, max = 500) String title,
      Category category,
      @Size(max = 10000) String description,
      @PastOrPresent LocalDate creationDate,
      @Size(min = 1, max = 100) List<@NotNull @Valid Author> authors) {}

  public record Update(
      @NotBlank @Size(max = 10000) String revisionNotes,
      @NotNull Boolean carryForwardPreviousFiles) {}

  public record Renewal(@NotNull Integer extensionYears) {}
}
