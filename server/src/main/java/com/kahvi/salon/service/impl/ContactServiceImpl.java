package com.kahvi.salon.service.impl;

import com.kahvi.salon.dto.ContactMessageResponse;
import com.kahvi.salon.dto.ContactRequest;
import com.kahvi.salon.entity.ContactMessage;
import com.kahvi.salon.exception.NotFoundException;
import com.kahvi.salon.repository.ContactMessageRepository;
import com.kahvi.salon.service.ContactService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

@Service
@Transactional(readOnly = true)
public class ContactServiceImpl implements ContactService {

    private final ContactMessageRepository repo;

    public ContactServiceImpl(ContactMessageRepository repo) {
        this.repo = repo;
    }

    @Override @Transactional
    public void submit(ContactRequest r) {
        ContactMessage m = new ContactMessage();
        m.setName(r.name().trim());
        m.setEmail(r.email().trim());
        m.setPhone(r.phone());
        m.setMessage(r.message().trim());
        repo.save(m);
    }

    @Override
    public List<ContactMessageResponse> list() {
        return repo.findAllByOrderByCreatedAtDesc().stream()
                .map(m -> new ContactMessageResponse(m.getId(), m.getName(), m.getEmail(), m.getPhone(), m.getMessage(), m.getCreatedAt(), m.isHandled()))
                .toList();
    }

    @Override @Transactional
    public void markHandled(UUID id) {
        ContactMessage m = repo.findById(id).orElseThrow(() -> new NotFoundException("Message not found"));
        m.setHandled(true);
    }
}
