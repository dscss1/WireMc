package ua.dscss2.wiremc.paper.event;

import org.bukkit.entity.Player;
import org.bukkit.event.HandlerList;
import org.bukkit.event.player.PlayerEvent;
import ua.dscss2.wiremc.session.Session;

/** A player session has closed and its pending requests have been cancelled. */
public final class WireMCDisconnectedEvent extends PlayerEvent {
    private static final HandlerList HANDLERS = new HandlerList();
    private final Session<Player> session;

    public WireMCDisconnectedEvent(Session<Player> session) {
        super(session.getConnection());
        this.session = session;
    }

    public Session<Player> getSession() { return session; }
    @Override public HandlerList getHandlers() { return HANDLERS; }
    public static HandlerList getHandlerList() { return HANDLERS; }
}
