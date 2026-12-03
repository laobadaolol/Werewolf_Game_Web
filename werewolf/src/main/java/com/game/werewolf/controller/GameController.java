package com.game.werewolf.controller;

import com.game.werewolf.dto.GameActionRequest;
import com.game.werewolf.dto.RoomRequest;
import com.game.werewolf.engine.GameEngineService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.messaging.handler.annotation.DestinationVariable;
import org.springframework.messaging.handler.annotation.MessageMapping;
import org.springframework.messaging.handler.annotation.Payload;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.*;

@Controller
@CrossOrigin("*")
@RequiredArgsConstructor
public class GameController {

    private final GameEngineService gameEngineService;

    @PostMapping("/api/game/{roomId}/start")
    @ResponseBody
    public ResponseEntity<?> startGame(@PathVariable("roomId") String roomId, @RequestBody RoomRequest request) {
        try {
        gameEngineService.startGame(roomId, request.getUsername());
        return ResponseEntity.ok("Trận đấu đã bắt đầu!");
    } catch (Throwable e) {
        e.printStackTrace();
        return ResponseEntity.badRequest().body(e.getClass().getSimpleName() + ": " + e.getMessage());
    }
}

    @MessageMapping("/game/{roomId}/action")
    public void handleAction(@DestinationVariable("roomId") String roomId, @Payload GameActionRequest request) {
        gameEngineService.handlePlayerAction(roomId, request);
}
}