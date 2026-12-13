package com.fluxlauncher.mod.feature.hiteffects;

import com.fluxlauncher.mod.config.FluxConfig;
import com.fluxlauncher.mod.config.FluxConfigManager;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.particle.BillboardParticle;
import net.minecraft.client.particle.BillboardParticleSubmittable;
import net.minecraft.client.render.Camera;
import net.minecraft.client.texture.Sprite;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.LivingEntity;
import net.minecraft.util.Atlases;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Box;
import org.joml.Quaternionf;

import java.util.Arrays;

final class Effects {
    private enum Motion { SWEEP, RING, FLASH, SHARD, DRIFT, ORBIT }

    enum Shape {
        FLAME(Motion.SWEEP), RING(Motion.RING), EMBER(Motion.DRIFT),
        CUT(Motion.FLASH), FRACTURE(Motion.RING), SHARD(Motion.SHARD),
        BOLT(Motion.FLASH), SHOCK(Motion.FLASH), STATIC(Motion.SHARD),
        ICE(Motion.SWEEP), CRYSTAL(Motion.RING), SPLINTER(Motion.SHARD),
        RIFT(Motion.ORBIT), GRAVITY(Motion.ORBIT), MOTE(Motion.DRIFT),
        PETALS(Motion.ORBIT), ROSETTE(Motion.RING), PETAL(Motion.DRIFT);

        final Motion motion;
        Shape(Motion motion) { this.motion = motion; }
        final Identifier id = Identifier.of("hiteffects", name().toLowerCase(java.util.Locale.ROOT));
    }

    private static final Emitter[] POOL = new Emitter[12];
    static { Arrays.setAll(POOL, i -> new Emitter()); }
    private static ClientWorld world;
    private static int cursor;

    static void trackWorld(ClientWorld next) {
        if (world == next) return;
        for (Emitter e : POOL) e.clear();
        world = next;
    }

    static void emit(ClientWorld level, LivingEntity target, boolean critical) {
        trackWorld(level);
        Emitter e = POOL[cursor];
        cursor = (cursor + 1) % POOL.length;
        e.clear();

        FluxConfig.HitEffectsConfig cfg = FluxConfigManager.get().hitEffects;
        HitEffectsManager.Preset preset = HitEffectsManager.getPreset();

        double x = target.getX(), y = target.getBodyY(0.6), z = target.getZ();
        var camera = MinecraftClient.getInstance().gameRenderer.getCamera().getCameraPos();
        double dx = camera.x - x, dz = camera.z - z;
        double distance = Math.hypot(dx, dz);
        if (distance > .001) {
            double offset = Math.min(distance * .5, target.getWidth() * .60 + .08);
            x += dx / distance * offset;
            z += dz / distance * offset;
        }
        float scaleVal = Math.clamp(cfg.scale, 0.4f, 2.0f);
        float size = (float) (scaleVal * Math.clamp(target.getHeight() * .48, .55, 1.35) * (critical ? 1.22 : 1));
        float tilt = (level.random.nextFloat() - .5f) * 1.1f;
        if ((cursor & 1) != 0) tilt += (float) Math.PI;
        int duration = preset.duration;
        e.spawn(level, preset.stroke, x, y, z, size * 1.21f, tilt, 0, 0, 0, preset.turn, duration, 0, 1);
        e.spawn(level, preset.burst, x, y, z, size, tilt - .36f, 0, 0, 0, -.37f, duration + 3, .7f, .80f);
        e.spawn(level, preset.stroke, x, y + .10, z, size * .76f, tilt - .40f,
                0, .006, 0, preset.turn * .68f, duration, 1.65f, .59f);
        if (critical) {
            e.spawn(level, preset.stroke, x, y + .05, z, size * .99f, tilt + 1.38f,
                    0, 0, 0, -preset.turn, duration + 1, 1.10f, .91f);
        }

        int sparks = (int) Math.round(Math.clamp(cfg.density, 0f, 1f) * (critical ? 14 : 9));
        for (int i = 0; i < sparks; i++) {
            double angle = Math.PI * 2 * (i + level.random.nextDouble() * .6) / sparks;
            double speed = size * (.045 + level.random.nextDouble() * .078);
            e.spawn(level, preset.spark, x, y, z, size * (.075f + level.random.nextFloat() * .12f),
                    (float) angle, Math.cos(angle) * speed, (level.random.nextDouble() - .31) * speed * 1.65,
                    Math.sin(angle) * speed, preset.turn * 1.4f, duration + level.random.nextInt(7),
                    level.random.nextFloat() * 2.3f, .90f);
        }
    }

    private static final class Emitter {
        final Mark[] marks = new Mark[18];
        int count;

        void clear() {
            while (count > 0) {
                Mark mark = marks[--count];
                mark.markDead();
                marks[count] = null;
            }
        }

        void spawn(ClientWorld level, Shape shape, double x, double y, double z, float size, float angle,
                   double vx, double vy, double vz, float turn, int life, float delay, float intensity) {
            MinecraftClient client = MinecraftClient.getInstance();
            Sprite sprite = client.getAtlasManager().getAtlasTexture(Atlases.PARTICLES).getSprite(shape.id);
            Mark mark = new Mark(level, sprite, shape, x, y, z, size, angle, vx, vy, vz, turn, life, delay, intensity);
            marks[count++] = mark;
            client.particleManager.addParticle(mark);
        }
    }

    private static final class Mark extends BillboardParticle {
        private final float baseSize, strength, turn, delay, lifetime, angle;
        private final Shape shape;
        private final Quaternionf rotation = new Quaternionf();

        Mark(ClientWorld level, Sprite sprite, Shape shape, double x, double y, double z, float size, float angle,
             double vx, double vy, double vz, float turn, int life, float delay, float intensity) {
            super(level, x, y, z, sprite);
            FluxConfig.HitEffectsConfig cfg = FluxConfigManager.get().hitEffects;
            float spd = Math.clamp(cfg.speed, 0.5f, 2.0f);
            float op = Math.clamp(cfg.opacity, 0.0f, 1.0f);
            this.shape = shape;
            baseSize = size;
            strength = op * intensity;
            this.turn = turn;
            this.angle = angle;
            this.delay = delay / spd;
            lifetime = life / spd;
            scale = size;
            red = green = blue = 1;
            alpha = strength;
            maxAge = (int) Math.ceil(lifetime + this.delay) + 1;
            velocityX = vx * spd;
            velocityY = vy * spd;
            velocityZ = vz * spd;
            collidesWithWorld = false;
            double endX = x + velocityX * maxAge, endY = y + velocityY * maxAge, endZ = z + velocityZ * maxAge;
            double r = size * 2.3;
            setBoundingBox(new Box(Math.min(x, endX) - r, Math.min(y, endY) - r, Math.min(z, endZ) - r,
                    Math.max(x, endX) + r, Math.max(y, endY) + r, Math.max(z, endZ) + r));
        }

        @Override
        public void tick() {
            lastX = x;
            lastY = y;
            lastZ = z;
            if (++age >= maxAge) {
                markDead();
                return;
            }
            if (age >= delay) {
                x += velocityX;
                y += velocityY;
                z += velocityZ;
                if (shape.motion == Motion.DRIFT) {
                    velocityY += .003;
                    velocityX *= .94;
                    velocityZ *= .94;
                }
            }
        }

        @Override
        public void render(BillboardParticleSubmittable batch, Camera camera, float partial) {
            float t = progress(partial);
            if (t <= 0 || t >= 1) return;
            float ease = 1 - (1 - t) * (1 - t);
            float rotationProgress = shape.motion == Motion.ORBIT ? t : ease;
            rotation.set(camera.getRotation()).rotateZ(angle + turn * rotationProgress);
            float fadeIn = Math.min(1, t * (shape.motion == Motion.FLASH ? 50 : 15));
            float fadeOut = 1 - t * t;
            if (shape.motion == Motion.FLASH) fadeOut *= 1 - .62f * t;
            alpha = strength * fadeIn * fadeOut;
            render(batch, camera, rotation, partial);
        }

        private float progress(float partial) {
            return Math.clamp((age + partial - delay) / lifetime, 0, 1);
        }

        @Override
        public float getSize(float partial) {
            float t = progress(partial);
            float ease = 1 - (1 - t) * (1 - t);
            return baseSize * switch (shape.motion) {
                case RING -> .29f + 1.34f * ease;
                case SHARD -> 1.07f - .88f * t;
                case DRIFT -> 1 - .66f * t;
                case FLASH -> .79f + .43f * ease;
                case SWEEP -> .58f + .66f * ease;
                case ORBIT -> .56f + .86f * (float) Math.sin(t * 2.1);
            };
        }

        @Override
        protected int getBrightness(float partial) { return 0xF000F0; }

        @Override
        protected RenderType getRenderType() { return RenderType.PARTICLE_ATLAS_TRANSLUCENT; }
    }
}
