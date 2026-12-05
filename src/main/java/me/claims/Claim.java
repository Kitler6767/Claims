package me.claims;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

public class Claim {
    final UUID owner;
    final Set<UUID> trusted = new HashSet<>();

    Claim(UUID owner) {
        this.owner = owner;
    }

    boolean allows(UUID id) {
        return owner.equals(id) || trusted.contains(id);
    }
}
