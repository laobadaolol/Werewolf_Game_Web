package com.game.werewolf.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class Player {
    private String username;
    private RoleType role;

    @Builder.Default
    private boolean alive = true;

    private String currentActionTarget;
}