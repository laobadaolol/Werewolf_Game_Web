package com.game.werewolf.service;

import com.game.werewolf.model.GameRoom;
import org.springframework.stereotype.Component;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

@Component
public class RoomManager {
    private final Map<String, GameRoom> activeRooms = new ConcurrentHashMap<>();

    public GameRoom createRoom(String hostUsername) {
        String roomId = generateRandomCode();
        GameRoom room = new GameRoom(roomId, hostUsername);
        activeRooms.put(roomId, room);
        return room;
    }

    public GameRoom getRoom(String roomId) {
        return activeRooms.get(roomId);
    }

    public void deleteRoom(String roomId) {
        activeRooms.remove(roomId);
    }

    private String generateRandomCode() {
        return String.valueOf((int) (Math.random() * 9000) + 1000);
    }
}