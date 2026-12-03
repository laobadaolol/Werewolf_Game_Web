package com.game.werewolf.dto;

import com.game.werewolf.model.GamePhase;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import java.util.List;
import java.util.Map;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class GameEvent {
    private String type; // "PHASE_CHANGE", "ROLE_ASSIGNED", "SEER_RESULT", "GAME_OVER"
    private GamePhase phase;
    private int dayCount;
    private int durationSeconds; // Thời gian đếm ngược của phase hiện tại
    private String message;
    private List<PlayerPublicDTO> players; // Danh sách sống/chết cập nhật
    private Map<String, String> revealedRoles; // Chỉ gửi khi game kết thúc để lật bài
}