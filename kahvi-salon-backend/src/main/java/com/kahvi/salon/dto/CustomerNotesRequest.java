package com.kahvi.salon.dto;

import jakarta.validation.constraints.Size;

public record CustomerNotesRequest(@Size(max = 2000) String notes) { }
