package com.game.werewolf.dto;

import lombok.Data;

@Data
public class RoomRequest {
    private String username;
    private String roomId; // Bỏ trống khi tạo phòng mới, bắt buộc khi vào phòng
}