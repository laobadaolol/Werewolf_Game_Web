package com.game.werewolf.model;

public enum GamePhase {
    WAITING,        // Đang ở sảnh, chờ đủ người
    NIGHT_ACTION,   // Ban đêm: Sói cắn, Tiên tri soi, Bảo vệ cứu
    DAY_DISCUSSION, // Ban ngày: Mọi người chat thảo luận
    DAY_VOTING,     // Ban ngày: Bỏ phiếu treo cổ
    ENDED           // Game kết thúc
}