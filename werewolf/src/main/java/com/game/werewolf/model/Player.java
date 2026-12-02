package com.game.werewolf.model;

import lombok.Data;

@Data
public class Player {
    private String username;
    private String sessionId; // ID kết nối WebSocket để gửi tin riêng
    private RoleType role;
    private boolean isAlive = true;
    private String currentActionTarget = null;

    public Player(String username, String sessionId) {
        this.username = username;
        this.sessionId = sessionId;
    }
}