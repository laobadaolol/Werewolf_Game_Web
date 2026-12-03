package com.game.werewolf.engine;

import com.game.werewolf.dto.GameActionRequest;
import com.game.werewolf.dto.GameEvent;
import com.game.werewolf.dto.PlayerPublicDTO;
import com.game.werewolf.model.GamePhase;
import com.game.werewolf.model.GameRoom;
import com.game.werewolf.model.Player;
import com.game.werewolf.model.RoleType;
import com.game.werewolf.service.RoomManager;
import jakarta.annotation.PreDestroy;
import lombok.RequiredArgsConstructor;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Service;

import java.util.*;
import java.util.concurrent.*;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class GameEngineService {

    private final RoomManager roomManager;
    private final SimpMessagingTemplate messagingTemplate;

    // Bộ lập lịch chạy đa luồng để tự động chuyển Ngày/Đêm cho nhiều phòng cùng lúc
    private final ScheduledExecutorService scheduler = Executors.newScheduledThreadPool(4);
    private final Map<String, ScheduledFuture<?>> roomTimers = new ConcurrentHashMap<>();

    private static final int NIGHT_SECONDS = 20;
    private static final int DISCUSSION_SECONDS = 20;
    private static final int VOTING_SECONDS = 15;

    // =========================================================================
    // 1. BẮT ĐẦU GAME & CHIA VAI TRÒ TỰ ĐỘNG
    // =========================================================================
    public void startGame(String roomId, String requesterUsername) {
        GameRoom room = roomManager.getRoom(roomId);
        if (room == null) throw new IllegalArgumentException("Phòng không tồn tại!");

        synchronized (room) {
            if (!room.getHostUsername().equals(requesterUsername)) {
                throw new IllegalArgumentException("Chỉ chủ phòng mới có quyền bắt đầu game!");
            }
            if (room.getCurrentPhase() != GamePhase.WAITING) {
                throw new IllegalArgumentException("Trận đấu đã bắt đầu!");
            }
            int totalPlayers = room.getPlayers().size();
            if (totalPlayers < 4) {
                throw new IllegalArgumentException("Cần tối thiểu 4 người chơi để bắt đầu!");
            }

            assignRoles(room);
            room.setDayCount(0);

            // Gửi tin nhắn riêng cho từng người biết vai trò của mình
            for (Player player : room.getPlayers().values()) {
                GameEvent roleEvent = GameEvent.builder()
                        .type("ROLE_ASSIGNED")
                        .message("Vai trò của bạn trong ván này là: " + player.getRole())
                        .build();
                sendPrivateMessage(roomId, player.getUsername(), roleEvent);
            }

            // Bắt đầu Đêm đầu tiên
            startNightPhase(room);
        }
    }

    private void assignRoles(GameRoom room) {
        List<Player> playerList = new ArrayList<>(room.getPlayers().values());
        int total = playerList.size();

        // Tỉ lệ vai trò cân bằng: ~1/3 là Sói (tối thiểu 1), 1 Tiên tri, 1 Bảo vệ, còn lại là Dân
        int wolfCount = Math.max(1, total / 3);
        List<RoleType> roles = new ArrayList<>();

        for (int i = 0; i < wolfCount; i++) roles.add(RoleType.WOLF);
        roles.add(RoleType.SEER);
        roles.add(RoleType.GUARD);
        while (roles.size() < total) {
            roles.add(RoleType.VILLAGER);
        }

        // Xáo trộn ngẫu nhiên danh sách vai trò rồi gán
        Collections.shuffle(roles);
        for (int i = 0; i < total; i++) {
            Player p = playerList.get(i);
            p.setRole(roles.get(i));
            p.setAlive(true);
            p.setCurrentActionTarget(null);
        }
    }

    // =========================================================================
    // 2. TIẾP NHẬN HÀNH ĐỘNG (CẮN / SOI / BẢO VỆ / VOTE)
    // =========================================================================
    public void handlePlayerAction(String roomId, GameActionRequest req) {
        GameRoom room = roomManager.getRoom(roomId);
        if (room == null) return;

        synchronized (room) {
            Player actor = room.getPlayers().get(req.getUsername());
            Player target = room.getPlayers().get(req.getTargetUsername());

            // Kiểm tra điều kiện hợp lệ cơ bản
            if (actor == null || !actor.isAlive()) return;
            if (target == null || !target.isAlive()) return;

            GamePhase phase = room.getCurrentPhase();

            if (phase == GamePhase.NIGHT_ACTION) {
                // Dân thường không có kỹ năng ban đêm
                if (actor.getRole() == RoleType.VILLAGER) return;
                // Sói không được tự cắn đồng đội (tuỳ luật, ở đây chặn cắn Sói)
                if (actor.getRole() == RoleType.WOLF && target.getRole() == RoleType.WOLF) return;

                actor.setCurrentActionTarget(target.getUsername());
                sendPrivateMessage(roomId, actor.getUsername(), GameEvent.builder()
                        .type("ACTION_CONFIRMED")
                        .message("Đã chọn mục tiêu: " + target.getUsername())
                        .build());

            } else if (phase == GamePhase.DAY_VOTING) {
                // Ban ngày ai còn sống cũng được vote (không tự vote chính mình)
                if (actor.getUsername().equals(target.getUsername())) return;

                actor.setCurrentActionTarget(target.getUsername());
                broadcastPublicEvent(roomId, GameEvent.builder()
                        .type("VOTE_CAST")
                        .message(actor.getUsername() + " đã bỏ phiếu cho " + target.getUsername())
                        .build());
            }
        }
    }

    // =========================================================================
    // 3. VÒNG LẶP NGÀY / ĐÊM VÀ XỬ LÝ LOGIC XUNG ĐỘT
    // =========================================================================
    private void startNightPhase(GameRoom room) {
        synchronized (room) {
            if (room.getCurrentPhase() == GamePhase.ENDED) return;

            room.setDayCount(room.getDayCount() + 1);
            room.setCurrentPhase(GamePhase.NIGHT_ACTION);
            room.resetActions();

            broadcastPublicEvent(room.getRoomId(), GameEvent.builder()
                    .type("PHASE_CHANGE")
                    .phase(GamePhase.NIGHT_ACTION)
                    .dayCount(room.getDayCount())
                    .durationSeconds(NIGHT_SECONDS)
                    .message("Đêm thứ " + room.getDayCount() + " bắt đầu. Cả làng đi ngủ...")
                    .players(getPublicPlayers(room))
                    .build());

            scheduleNext(room.getRoomId(), () -> resolveNightPhase(room), NIGHT_SECONDS);
        }
    }

    private void resolveNightPhase(GameRoom room) {
        synchronized (room) {
            if (room.getCurrentPhase() != GamePhase.NIGHT_ACTION) return;

            // A. Xử lý Bảo Vệ (Guard)
            String guardedTarget = room.getPlayers().values().stream()
                    .filter(p -> p.isAlive() && p.getRole() == RoleType.GUARD)
                    .map(Player::getCurrentActionTarget)
                    .filter(Objects::nonNull)
                    .findFirst()
                    .orElse(null);

            // B. Xử lý Tiên Tri (Seer) -> Gửi kết quả soi riêng cho Tiên Tri
            room.getPlayers().values().stream()
                    .filter(p -> p.isAlive() && p.getRole() == RoleType.SEER && p.getCurrentActionTarget() != null)
                    .findFirst()
                    .ifPresent(seer -> {
                        Player inspected = room.getPlayers().get(seer.getCurrentActionTarget());
                        if (inspected != null) {
                            String resultText = (inspected.getRole() == RoleType.WOLF)
                                    ? inspected.getUsername() + " LÀ MA SÓI!"
                                    : inspected.getUsername() + " là người tốt (Phe Dân).";
                            sendPrivateMessage(room.getRoomId(), seer.getUsername(), GameEvent.builder()
                                    .type("SEER_RESULT")
                                    .message("[Tiên Tri] " + resultText)
                                    .build());
                        }
                    });

            // C. Xử lý Ma Sói (Wolf) -> Tổng hợp phiếu cắn của bầy Sói
            String wolfTarget = getMostVotedTarget(room.getPlayers().values().stream()
                    .filter(p -> p.isAlive() && p.getRole() == RoleType.WOLF)
                    .collect(Collectors.toList()));

            // D. Giải quyết xung đột Sói cắn vs Bảo Vệ cứu
            String nightSummary;
            if (wolfTarget != null && !wolfTarget.equals(guardedTarget)) {
                Player victim = room.getPlayers().get(wolfTarget);
                if (victim != null) {
                    victim.setAlive(false);
                    nightSummary = "Trời sáng! Đêm qua " + victim.getUsername() + " đã bị Ma Sói sát hại.";
                } else {
                    nightSummary = "Trời sáng! Đêm qua là một đêm bình yên, không ai chết.";
                }
            } else {
                nightSummary = "Trời sáng! Đêm qua là một đêm bình yên, không ai chết.";
            }

            // Kiểm tra thắng thua sau đêm
            String winner = room.checkWinCondition();
            if (!"NONE".equals(winner)) {
                endGame(room, winner, nightSummary);
                return;
            }

            startDayDiscussion(room, nightSummary);
        }
    }

    private void startDayDiscussion(GameRoom room, String nightSummary) {
        room.setCurrentPhase(GamePhase.DAY_DISCUSSION);
        room.resetActions();

        broadcastPublicEvent(room.getRoomId(), GameEvent.builder()
                .type("PHASE_CHANGE")
                .phase(GamePhase.DAY_DISCUSSION)
                .dayCount(room.getDayCount())
                .durationSeconds(DISCUSSION_SECONDS)
                .message(nightSummary + " Mọi người có " + DISCUSSION_SECONDS + " giây để thảo luận.")
                .players(getPublicPlayers(room))
                .build());

        scheduleNext(room.getRoomId(), () -> startDayVoting(room), DISCUSSION_SECONDS);
    }

    private void startDayVoting(GameRoom room) {
        synchronized (room) {
            if (room.getCurrentPhase() != GamePhase.DAY_DISCUSSION) return;

            room.setCurrentPhase(GamePhase.DAY_VOTING);
            room.resetActions();

            broadcastPublicEvent(room.getRoomId(), GameEvent.builder()
                    .type("PHASE_CHANGE")
                    .phase(GamePhase.DAY_VOTING)
                    .dayCount(room.getDayCount())
                    .durationSeconds(VOTING_SECONDS)
                    .message("Hết giờ thảo luận! Bắt đầu bỏ phiếu treo cổ (" + VOTING_SECONDS + " giây).")
                    .players(getPublicPlayers(room))
                    .build());

            scheduleNext(room.getRoomId(), () -> resolveDayVoting(room), VOTING_SECONDS);
        }
    }

    private void resolveDayVoting(GameRoom room) {
        synchronized (room) {
            if (room.getCurrentPhase() != GamePhase.DAY_VOTING) return;

            List<Player> alivePlayers = room.getPlayers().values().stream()
                    .filter(Player::isAlive)
                    .collect(Collectors.toList());

            String executedTarget = getMostVotedTarget(alivePlayers);
            String voteSummary;

            if (executedTarget != null) {
                Player victim = room.getPlayers().get(executedTarget);
                if (victim != null) {
                    victim.setAlive(false);
                    voteSummary = "Dân làng đã đồng lòng treo cổ " + victim.getUsername() + "!";
                } else {
                    voteSummary = "Phiếu bầu hòa hoặc không đủ phiếu. Hôm nay không ai bị treo cổ.";
                }
            } else {
                voteSummary = "Phiếu bầu hòa hoặc không đủ phiếu. Hôm nay không ai bị treo cổ.";
            }

            // Kiểm tra thắng thua sau khi treo cổ
            String winner = room.checkWinCondition();
            if (!"NONE".equals(winner)) {
                endGame(room, winner, voteSummary);
                return;
            }

            // Thông báo kết quả vote rồi sang Đêm tiếp theo
            broadcastPublicEvent(room.getRoomId(), GameEvent.builder()
                    .type("VOTE_RESULT")
                    .message(voteSummary)
                    .players(getPublicPlayers(room))
                    .build());

            scheduleNext(room.getRoomId(), () -> startNightPhase(room), 3);
        }
    }

    private void endGame(GameRoom room, String winnerTeam, String lastEventMessage) {
        cancelTimer(room.getRoomId());
        room.setCurrentPhase(GamePhase.ENDED);

        Map<String, String> allRoles = room.getPlayers().values().stream()
                .collect(Collectors.toMap(Player::getUsername, p -> p.getRole().name()));

        String winText = "WOLVES".equals(winnerTeam) ? "PHE MA SÓI CHIẾN THẮNG!" : "PHE DÂN LÀNG CHIẾN THẮNG!";

        broadcastPublicEvent(room.getRoomId(), GameEvent.builder()
                .type("GAME_OVER")
                .phase(GamePhase.ENDED)
                .dayCount(room.getDayCount())
                .message(lastEventMessage + " | KẾT THÚC: " + winText)
                .players(getPublicPlayers(room))
                .revealedRoles(allRoles)
                .build());
    }

    // =========================================================================
    // 4. HÀM TIỆN ÍCH (TÍNH PHIẾU, LẬP LỊCH, GỬI WEBSOCKET)
    // =========================================================================

    // Trả về username có số phiếu cao nhất; trả về null nếu hòa phiếu hoặc chưa ai chọn
    private String getMostVotedTarget(List<Player> voters) {
        Map<String, Integer> voteCounts = new HashMap<>();

        for (Player voter : voters) {
            String target = voter.getCurrentActionTarget();
            if (target != null && !target.isBlank()) {
                voteCounts.merge(target, 1, Integer::sum);
            }
        }

        if (voteCounts.isEmpty()) {
            return null;
        }

        String topTarget = null;
        int maxVotes = 0;
        boolean isTie = false;

        for (Map.Entry<String, Integer> entry : voteCounts.entrySet()) {
            int count = entry.getValue();
            if (count > maxVotes) {
                maxVotes = count;
                topTarget = entry.getKey();
                isTie = false;
            } else if (count == maxVotes) {
                isTie = true;
            }
        }

        return isTie ? null : topTarget;
    }

    // Hủy lịch cũ (nếu có) và đặt lịch chuyển pha tiếp theo cho phòng
    private void scheduleNext(String roomId, Runnable task, int delaySeconds) {
        cancelTimer(roomId);
        ScheduledFuture<?> future = scheduler.schedule(() -> {
            try {
                task.run();
            } catch (Exception e) {
                e.printStackTrace();
            }
        }, delaySeconds, TimeUnit.SECONDS);
        roomTimers.put(roomId, future);
    }

    // Hủy bộ đếm hiện tại của phòng mà không ngắt luồng đang chạy
    private void cancelTimer(String roomId) {
        ScheduledFuture<?> existing = roomTimers.remove(roomId);
        if (existing != null && !existing.isDone()) {
            existing.cancel(false);
        }
    }

    // Chuyển danh sách người chơi sang DTO công khai (ẩn vai trò để chống gian lận)
    private List<PlayerPublicDTO> getPublicPlayers(GameRoom room) {
        return room.getPlayers().values().stream()
                .map(p -> PlayerPublicDTO.builder()
                        .username(p.getUsername())
                        .alive(p.isAlive())
                        .build())
                .collect(Collectors.toList());
    }

    // Gửi sự kiện công khai cho tất cả người chơi trong phòng
    private void broadcastPublicEvent(String roomId, GameEvent event) {
        messagingTemplate.convertAndSend("/topic/room/" + roomId + "/game", event);
    }

    // Gửi sự kiện bí mật (vai trò, kết quả soi, xác nhận chọn) cho đúng 1 người chơi
    private void sendPrivateMessage(String roomId, String username, GameEvent event) {
        messagingTemplate.convertAndSend("/topic/room/" + roomId + "/private/" + username, event);
    }

    // Dọn dẹp thread pool khi tắt server Spring Boot
    @PreDestroy
    public void shutdown() {
        scheduler.shutdownNow();
    }
}