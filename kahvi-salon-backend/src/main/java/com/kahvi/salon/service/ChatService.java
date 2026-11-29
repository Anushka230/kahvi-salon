package com.kahvi.salon.service;

import com.kahvi.salon.dto.ChatDto;

public interface ChatService {
    ChatDto.Reply reply(ChatDto.Request request);
}
