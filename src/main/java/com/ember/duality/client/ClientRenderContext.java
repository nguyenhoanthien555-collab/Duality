package com.ember.duality.client;

import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.phys.Vec2;

import java.util.*;

/**
 * Immutable runtime snapshot of the client rendering environment.
 *
 * Captures everything a renderer module needs to know about the
 * current frame: the player, camera, window dimensions, GUI scale,
 * delta time for smooth animations, and input state.
 *
 * Built once per render tick and passed to all renderer dispatch
 * calls. No renderer should query Minecraft.getInstance() directly —
 * they receive this context instead.
 *
 * === DESIGN BIBLE REFERENCE ===
 * 01_CORE_FRAMEWORK.md §8 — Rendering Separation
 */
public class ClientRenderContext {

    private final Minecraft minecraft;
    private final LocalPlayer player;
    private final ClientLevel level;
    private final Camera camera;
    private final int windowWidth;
    private final int windowHeight;
    private final int guiScale;
    private final int fps;
    private final float deltaTime;
    private final float partialTicks;
    private final Screen currentScreen;
    private final Vec2 mousePosition;
    private final Map<String, Object> metadata;

    private ClientRenderContext(Builder builder) {
        this.minecraft = builder.minecraft;
        this.player = builder.player;
        this.level = builder.level;
        this.camera = builder.camera;
        this.windowWidth = builder.windowWidth;
        this.windowHeight = builder.windowHeight;
        this.guiScale = builder.guiScale;
        this.fps = builder.fps;
        this.deltaTime = builder.deltaTime;
        this.partialTicks = builder.partialTicks;
        this.currentScreen = builder.currentScreen;
        this.mousePosition = builder.mousePosition;
        this.metadata = Collections.unmodifiableMap(new HashMap<>(builder.metadata));
    }

    public Minecraft getMinecraft() { return minecraft; }
    public LocalPlayer getPlayer() { return player; }
    public ClientLevel getLevel() { return level; }
    public Camera getCamera() { return camera; }
    public int getWindowWidth() { return windowWidth; }
    public int getWindowHeight() { return windowHeight; }
    public int getGuiScale() { return guiScale; }
    public int getFps() { return fps; }
    public float getDeltaTime() { return deltaTime; }
    public float getPartialTicks() { return partialTicks; }
    public Screen getCurrentScreen() { return currentScreen; }
    public Vec2 getMousePosition() { return mousePosition; }

    @SuppressWarnings("unchecked")
    public <T> T getMetadata(String key, Class<T> type) {
        Object v = metadata.get(key);
        return type.isInstance(v) ? (T) v : null;
    }

    /** Capture the current client state. Called once per render tick. */
    public static ClientRenderContext capture() {
        Minecraft mc = Minecraft.getInstance();
        return new Builder()
                .minecraft(mc)
                .player(mc.player)
                .level(mc.level)
                .camera(mc.gameRenderer.getMainCamera())
                .windowWidth(mc.getWindow().getWidth())
                .windowHeight(mc.getWindow().getHeight())
                .guiScale((int) mc.getWindow().getGuiScale())
                .fps(mc.getFps())
                .deltaTime(mc.getDeltaFrameTime())
                .partialTicks(mc.getFrameTime())
                .currentScreen(mc.screen)
                .mousePosition(new Vec2(
                        (float) mc.mouseHandler.xpos(),
                        (float) mc.mouseHandler.ypos()))
                .build();
    }

    public static Builder builder() { return new Builder(); }

    public static class Builder {
        private Minecraft minecraft;
        private LocalPlayer player;
        private ClientLevel level;
        private Camera camera;
        private int windowWidth;
        private int windowHeight;
        private int guiScale;
        private int fps;
        private float deltaTime;
        private float partialTicks;
        private Screen currentScreen;
        private Vec2 mousePosition;
        private final Map<String, Object> metadata = new HashMap<>();

        public Builder minecraft(Minecraft m) { this.minecraft = m; return this; }
        public Builder player(LocalPlayer p) { this.player = p; return this; }
        public Builder level(ClientLevel l) { this.level = l; return this; }
        public Builder camera(Camera c) { this.camera = c; return this; }
        public Builder windowWidth(int w) { this.windowWidth = w; return this; }
        public Builder windowHeight(int h) { this.windowHeight = h; return this; }
        public Builder guiScale(int s) { this.guiScale = s; return this; }
        public Builder fps(int f) { this.fps = f; return this; }
        public Builder deltaTime(float d) { this.deltaTime = d; return this; }
        public Builder partialTicks(float p) { this.partialTicks = p; return this; }
        public Builder currentScreen(Screen s) { this.currentScreen = s; return this; }
        public Builder mousePosition(Vec2 m) { this.mousePosition = m; return this; }
        public Builder putMetadata(String k, Object v) { this.metadata.put(k, v); return this; }

        public ClientRenderContext build() { return new ClientRenderContext(this); }
    }
}
