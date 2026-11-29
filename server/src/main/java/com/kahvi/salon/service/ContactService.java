package com.kahvi.salon.service;

import com.kahvi.salon.dto.ContactMessageResponse;
import com.kahvi.salon.dto.ContactRequest;

import java.util.List;
import java.util.UUID;

public interface ContactService {
    void submit(ContactRequest request);
    List<ContactMessageResponse> list();
    void markHandled(UUID id);
}
