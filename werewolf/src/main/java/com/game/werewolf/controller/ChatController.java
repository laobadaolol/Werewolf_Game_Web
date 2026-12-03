package com.game.werewolf.controller;

import com.game.werewolf.dto.ChatMessage;
import com.game.werewolf.model.GamePhase;
import com.game.werewolf.model.GameRoom;
import com.game.werewolf.model.Player;
import com.game.werewolf.model.RoleType;
import com.game.werewolf.service.RoomManager;
import lombok.RequiredArgsConstructor;
import org.springframework.messaging.handler.annotation.DestinationVariable;
import org.springframework.messaging.handler.annotation.MessageMapping;
import org.springframework.messaging.handler.annotation.Payload;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Controller;

@Controller
@RequiredArgsConstructor
public class ChatController {

    private final RoomManager roomManager;
    private final SimpMessagingTemplate messagingTemplate;

    @MessageMapping("/chat/{roomId}")
    public void sendMessage(@DestinationVariable("roomId") String roomId, @Payload ChatMessage message) {
        GameRoom room = roomManager.getRoom(roomId);
        if (room == null) return;

        Player sender = room.getPlayers().get(message.getSender());
        if (sender == null) return;

        // Luật 1: Nếu game đang diễn ra và người chơi đã chết -> Chặn không cho gửi tin nhắn
        boolean isGameRunning = room.getCurrentPhase() != GamePhase.WAITING 
                             && room.getCurrentPhase() != GamePhase.ENDED;
        if (isGameRunning && !sender.isAlive()) {
            return; 
        }

        message.setType("CHAT");

        // Luật 2: Phân luồng kênh chat Sói và kênh chat Tổng
        if ("WOLF".equalsIgnoreCase(message.getChannel())) {
            // Chỉ cho phép Ma Sói gửi tin vào kênh này
            if (sender.getRole() == RoleType.WOLF) {
                messagingTemplate.convertAndSend("/topic/room/" + roomId + "/wolf", message);
            }
        } else {
            // Kênh chat chung ban ngày / sảnh chờ
            message.setChannel("PUBLIC");
            messagingTemplate.convertAndSend("/topic/room/" + roomId + "/public", message);
        }
    }
}