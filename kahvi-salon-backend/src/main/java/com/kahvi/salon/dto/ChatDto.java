package com.kahvi.salon.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.util.List;

public final class ChatDto {
    private ChatDto() { }

    /** role is "user" or "assistant". */
    public record Turn(@NotBlank @Size(max = 20) String role, @NotBlank @Size(max = 1000) String text) { }

    public record Request(@NotBlank @Size(max = 500) String message, @Size(max = 10) List<@Valid Turn> history) { }

    /** link is an in-app route such as /book or /services (never an external URL). */
    public record Suggestion(String label, String link) { }

    public record Reply(String reply, List<Suggestion> suggestions, boolean ai) { }
}
