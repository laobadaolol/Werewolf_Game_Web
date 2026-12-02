package com.game.werewolf.model;

import lombok.Data;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

@Data
public class GameRoom {
    private String roomId;
    private String hostUsername;
    private GamePhase currentPhase = GamePhase.WAITING;
    private int dayCount = 0;
    private Map<String, Player> players = new ConcurrentHashMap<>();

    public GameRoom(String roomId, String hostUsername) {
        this.roomId = roomId;
        this.hostUsername = hostUsername;
    }

    public void addPlayer(Player player) {
        players.put(player.getUsername(), player);
    }

    public void removePlayer(String username) {
        players.remove(username);
    }

    public void resetActions() {
        players.values().forEach(p -> p.setCurrentActionTarget(null));
    }

    public String checkWinCondition() {
        long aliveWolves = players.values().stream()
                .filter(p -> p.isAlive() && p.getRole() == RoleType.WOLF)
                .count();
        long aliveVillagers = players.values().stream()
                .filter(p -> p.isAlive() && p.getRole() != RoleType.WOLF)
                .count();

        if (aliveWolves == 0) return "VILLAGERS";
        if (aliveWolves >= aliveVillagers) return "WOLVES";
        return "NONE";
    }
}