package com.ember.duality.gametest;

import com.mojang.authlib.GameProfile;
import io.netty.channel.embedded.EmbeddedChannel;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.Connection;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.game.ClientboundCustomPayloadPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.levelgen.Heightmap;

import java.util.UUID;

/**
 * The connected mock player shared by this package's in-server verification suites — the
 * {@code TridentGameTests} fixture with two additions the todo.md verification work needs:
 * a handle on the {@link EmbeddedChannel} (so voice lines sent to the player can be counted
 * from the outbound queue), and ground-seeking placement (these tests stand the player on the
 * generated terrain rather than on a structure corner, because the arenas they measure — the
 * Threshold's disc, a hunter's ambush ring — sit in the real world).
 *
 * <p>Everything else is the trident fixture's reasoning verbatim: {@code ServerPlayer.tick()}
 * deliberately skips {@code Player.tick()}, so the full LivingEntity pass is run in
 * {@code doTick()} from the tick override, once per game tick exactly as a real player receives —
 * the mock's Connection sits on an EmbeddedChannel that is never registered with
 * ServerConnectionListener, so the network listener that would drive it never fires.
 */
final class GametestPlayers {

    private GametestPlayers() {
    }

    /** A connected mock player plus the channel its server-to-client packets queue up on. */
    static final class Connected {
        final ServerPlayer player;
        final EmbeddedChannel channel;

        /**
         * SimpleChannel does not put the message object on the wire — it wraps it in a vanilla
         * {@code ClientboundCustomPayloadPacket} on the mod's channel, with the body
         * {@code [message index byte][encoded message]}. The whisper rides duality:main at the
         * index ModNetwork.register hands RelicWhisperPacket (the 8th registration, counting from
         * zero) — pin that here, because the body of any other duality packet will not decode as
         * a string.
         */
        private static final ResourceLocation VOICE_CHANNEL =
                new ResourceLocation("duality", "main");
        private static final int WHISPER_MESSAGE_INDEX = 7;

        Connected(ServerPlayer player, EmbeddedChannel channel) {
            this.player = player;
            this.channel = channel;
        }

        /**
         * How many Relic whisper lines have been sent to this player so far. The queue is never
         * drained (nothing on the test side reads it), so this is a running total — callers take a
         * baseline and assert on the delta.
         */
        int whispers() {
            int count = 0;
            for (Object message : channel.outboundMessages()) {
                if (whisperLine(message) != null) count++;
            }
            return count;
        }

        /**
         * How many whispers whose exact line belongs to the given pool have been sent. The voice
         * layer plays many triggers at once (milestones, exploration chatter, balance color), so
         * a specific revelation is only countable against its own line pool —
         * {@code DialogueDB.linesFor(trigger)} is the authority on what a trigger may say.
         */
        int whispersOf(java.util.Set<String> spokenLines) {
            int count = 0;
            for (Object message : channel.outboundMessages()) {
                String line = whisperLine(message);
                if (line != null && spokenLines.contains(line)) count++;
            }
            return count;
        }

        /** Every whisper line captured so far, in send order — the failure-message forensics. */
        java.util.List<String> whisperLines() {
            java.util.List<String> lines = new java.util.ArrayList<>();
            for (Object message : channel.outboundMessages()) {
                String line = whisperLine(message);
                if (line != null) lines.add(line);
            }
            return lines;
        }

        /** The whisper line inside a captured packet, or null if the packet is not a whisper. */
        private static String whisperLine(Object message) {
            if (!(message instanceof ClientboundCustomPayloadPacket payload)) return null;
            if (!payload.getIdentifier().equals(VOICE_CHANNEL)) return null;
            FriendlyByteBuf body = payload.getData();
            if (body.readByte() != WHISPER_MESSAGE_INDEX) return null;
            return body.readUtf();
        }
    }

    /**
     * A survival or creative mock player, placed through the real {@code placeNewPlayer} on open
     * ground at the test's structure origin, facing south (+Z) like the trident fixture's wielders
     * — so "in front of the player" is always +Z.
     */
    static Connected connected(GameTestHelper helper, boolean creative) {
        ServerPlayer player = new ServerPlayer(helper.getLevel().getServer(),
                helper.getLevel(), new GameProfile(UUID.randomUUID(), "duality-todo-test")) {
            @Override
            public void tick() {
                super.tick();
                doTick();
            }

            @Override
            public boolean isSpectator() {
                return false;
            }

            @Override
            public boolean isCreative() {
                return creative;
            }
        };
        Connection connection = new Connection(PacketFlow.SERVERBOUND);
        EmbeddedChannel channel = new EmbeddedChannel(connection);
        try {
            helper.getLevel().getServer().getPlayerList().placeNewPlayer(connection, player);
            // placeNewPlayer settles the game mode from the server's own settings — pin it, so
            // survival tests stay survival (abilities.instabuild is what inventory contracts read).
            player.setGameMode(creative ? GameType.CREATIVE : GameType.SURVIVAL);
            // ServerPlayer joins with a 60-tick spawn invulnerability that quietly returns false
            // from every hurt() — longer than several of these suites' entire timelines, and it
            // made their first damage assertions vacuously green. The fixture stands in for a
            // player mid-session, not one who materialized a heartbeat ago.
            clearSpawnGrace(player);
            // The tests' structures are 1x3x1 markers, not platforms: stand the player on the
            // terrain's own motion-blocking surface at the structure origin.
            BlockPos ground = helper.getLevel().getHeightmapPos(
                    Heightmap.Types.MOTION_BLOCKING, helper.absolutePos(BlockPos.ZERO));
            player.moveTo(ground.getX() + 0.5, ground.getY(), ground.getZ() + 0.5, 0.0f, 0.0f);
            return new Connected(player, channel);
        } catch (RuntimeException | Error failure) {
            channel.finishAndReleaseAll();
            throw failure;
        }
    }

    static void check(boolean condition, GameTestHelper helper, String message) {
        if (!condition) {
            helper.fail(message);
        }
    }

    static void remove(net.minecraft.world.entity.Entity entity) {
        if (entity == null) {
            return;
        }
        if (entity instanceof ServerPlayer player) {
            // The full logout path, dead or not: a bare discard leaves the player in the
            // PlayerList, still visible to every server-wide scan (the hidden hunters
            // re-ambushed a "removed" quarry a hundred ticks later in the first run) and none
            // of the PlayerLoggedOutEvent cleanups run.
            player.server.getPlayerList().remove(player);
            return;
        }
        if (entity.isAlive()) {
            entity.discard();
        }
    }

    private static void clearSpawnGrace(ServerPlayer player) {
        try {
            java.lang.reflect.Field field = ServerPlayer.class.getDeclaredField("spawnInvulnerableTime");
            field.setAccessible(true);
            field.setInt(player, 0);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("cannot clear the mock player's spawn grace", e);
        }
    }
}
