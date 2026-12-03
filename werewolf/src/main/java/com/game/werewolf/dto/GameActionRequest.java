package com.game.werewolf.dto;

import lombok.Data;

@Data
public class GameActionRequest {
    private String username;       // Người thực hiện hành động
    private String targetUsername; // Mục tiêu bị chọn
}