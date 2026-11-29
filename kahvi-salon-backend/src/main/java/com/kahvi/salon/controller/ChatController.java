package com.kahvi.salon.controller;

import com.kahvi.salon.dto.ChatDto;
import com.kahvi.salon.service.ChatService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/chat")
@Tag(name = "Assistant")
public class ChatController {
    private final ChatService chat;

    public ChatController(ChatService chat) { this.chat = chat; }

    @PostMapping
    @Operation(summary = "Ask the salon assistant (answers only from the salon's own data)")
    public ChatDto.Reply ask(@Valid @RequestBody ChatDto.Request request) { return chat.reply(request); }
}
