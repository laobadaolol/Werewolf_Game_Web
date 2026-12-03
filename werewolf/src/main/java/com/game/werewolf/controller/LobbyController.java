package com.game.werewolf.controller;

import com.game.werewolf.dto.ChatMessage;
import com.game.werewolf.dto.RoomRequest;
import com.game.werewolf.model.GamePhase;
import com.game.werewolf.model.GameRoom;
import com.game.werewolf.model.Player;
import com.game.werewolf.service.RoomManager;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/lobby")
@CrossOrigin("*")
@RequiredArgsConstructor
public class LobbyController {

    private final RoomManager roomManager;
    private final SimpMessagingTemplate messagingTemplate;

    // 1. API Tạo phòng mới
    @PostMapping("/create")
    public ResponseEntity<?> createRoom(@RequestBody RoomRequest request) {
        if (request.getUsername() == null || request.getUsername().isBlank()) {
            return ResponseEntity.badRequest().body("Tên người chơi không được để trống");
        }

        GameRoom room = roomManager.createRoom(request.getUsername());
        // Khởi tạo chủ phòng bằng Player.builder() và thêm trực tiếp vào Map players
        Player host = Player.builder()
                .username(request.getUsername())
                .alive(true)
                .build();
        room.getPlayers().put(request.getUsername(), host);

        return ResponseEntity.ok(room);
    }

    // 2. API Tham gia phòng có sẵn
    @PostMapping("/join")
    public ResponseEntity<?> joinRoom(@RequestBody RoomRequest request) {
        if (request.getUsername() == null || request.getUsername().isBlank()) {
            return ResponseEntity.badRequest().body("Tên người chơi không được để trống");
        }

        GameRoom room = roomManager.getRoom(request.getRoomId());
        if (room == null) {
            return ResponseEntity.badRequest().body("Mã phòng không tồn tại!");
        }
        if (room.getCurrentPhase() != GamePhase.WAITING) {
            return ResponseEntity.badRequest().body("Phòng này đã bắt đầu chơi!");
        }

        // Thêm người chơi mới nếu chưa có trong phòng
        Player newPlayer = Player.builder()
                .username(request.getUsername())
                .alive(true)
                .build();
        room.getPlayers().putIfAbsent(request.getUsername(), newPlayer);

        // Bắn thông báo real-time cho cả phòng biết có người mới vào
        ChatMessage joinNotice = new ChatMessage(
                "SYSTEM",
                request.getUsername() + " đã tham gia phòng!",
                "JOIN",
                "PUBLIC"
        );
        messagingTemplate.convertAndSend("/topic/room/" + room.getRoomId() + "/public", joinNotice);

        return ResponseEntity.ok(room);
    }

    // 3. API Lấy thông tin hiện tại của phòng
    @GetMapping("/{roomId}")
    public ResponseEntity<?> getRoomInfo(@PathVariable("roomId") String roomId) {
    GameRoom room = roomManager.getRoom(roomId);
    if (room == null) {
        return ResponseEntity.notFound().build();
    }
    return ResponseEntity.ok(room);
}
}