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
        // Thêm chủ phòng vào danh sách người chơi
        room.addPlayer(new Player(request.getUsername(), null));

        return ResponseEntity.ok(room);
    }

    // 2. API Tham gia phòng có sẵn
    @PostMapping("/join")
    public ResponseEntity<?> joinRoom(@RequestBody RoomRequest request) {
        GameRoom room = roomManager.getRoom(request.getRoomId());

        if (room == null) {
            return ResponseEntity.badRequest().body("Mã phòng không tồn tại!");
        }
        if (room.getCurrentPhase() != GamePhase.WAITING) {
            return ResponseEntity.badRequest().body("Phòng này đã bắt đầu chơi!");
        }

        // Thêm người chơi mới nếu chưa có trong phòng
        room.getPlayers().putIfAbsent(request.getUsername(), new Player(request.getUsername(), null));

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
    public ResponseEntity<?> getRoomInfo(@PathVariable String roomId) {
        GameRoom room = roomManager.getRoom(roomId);
        if (room == null) {
            return ResponseEntity.notFound().build();
        }
        return ResponseEntity.ok(room);
    }
}