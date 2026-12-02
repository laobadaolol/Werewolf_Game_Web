package com.game.werewolf.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@AllArgsConstructor
@NoArgsConstructor
public class ChatMessage {
    private String sender;
    private String content;
    private String type;    // "CHAT", "JOIN", "SYSTEM"
    private String channel; // "PUBLIC" (chat tổng) hoặc "WOLF" (kênh riêng của Sói)
}