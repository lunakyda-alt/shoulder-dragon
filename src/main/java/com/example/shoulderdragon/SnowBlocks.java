package com.example.shoulderdragon;

import net.fabricmc.fabric.api.client.model.loading.v1.ModelLoadingPlugin;
import net.fabricmc.fabric.api.client.model.loading.v1.ModelModifier;
import net.fabricmc.fabric.api.client.model.loading.v1.wrapper.WrapperBlockStateModel;
import net.fabricmc.fabric.api.renderer.v1.mesh.MutableQuadView;
import net.fabricmc.fabric.api.renderer.v1.mesh.QuadEmitter;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.LeavesBlock;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.BlockRenderLayer;
import net.minecraft.client.render.model.BlockStateModel;
import net.minecraft.client.texture.Sprite;
import net.minecraft.util.Atlases;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.random.Random;
import net.minecraft.world.BlockRenderView;

import java.util.function.Predicate;

/**
 * Снежный покров и сосульки. Они добавляются прямо в модели блоков, поэтому строятся вместе с чанками:
 * лежат на всю дальность прорисовки и почти ничего не стоят по FPS. Видно только тебе.
 */
public final class SnowBlocks {
    private static final Identifier SPRITE = Identifier.of(ShoulderDragonClient.MOD_ID, "block/snow_cover");
    private static final float EDGE = 0.015f;
    private static volatile boolean snow;
    private static volatile boolean icicles;

    public static void register() {
        ModelLoadingPlugin.register(plugin -> plugin.modifyBlockModelAfterBake()
                .register(ModelModifier.WRAP_LAST_PHASE, (model, context) ->
                        holdsSnow(context.state()) ? new Snowy(model) : model));
    }

    /** Следит за настройками; когда они меняются, чанки строятся заново. */
    public static void tick(MinecraftClient client) {
        DragonConfig config = DragonConfig.get();
        boolean wantSnow = config.ambience && config.snowCover;
        boolean wantIcicles = config.ambience && config.icicles;
        if (client.world == null || (wantSnow == snow && wantIcicles == icicles)) return;
        snow = wantSnow;
        icicles = wantIcicles;
        client.worldRenderer.reload();
    }

    private static boolean holdsSnow(BlockState state) {
        if (state.isOf(Blocks.SNOW_BLOCK)) return false;
        return state.getBlock() instanceof LeavesBlock || state.isOpaqueFullCube();
    }

    /** Лежит ли снег на этом блоке: он целый (или листва), а над ним открытое небо. */
    public static boolean covered(BlockRenderView view, BlockPos pos) {
        if (!holdsSnow(view.getBlockState(pos))) return false;
        BlockPos above = pos.up();
        BlockState over = view.getBlockState(above);
        return over.getFluidState().isEmpty() && over.getCollisionShape(view, above).isEmpty()
                && view.isSkyVisible(above);
    }

    private static final class Snowy extends WrapperBlockStateModel {
        Snowy(BlockStateModel model) {
            super(model);
        }

        @Override
        public void emitQuads(QuadEmitter emitter, BlockRenderView view, BlockPos pos, BlockState state, Random random,
                              Predicate<Direction> cullTest) {
            super.emitQuads(emitter, view, pos, state, random, cullTest);
            if ((!snow && !icicles) || !covered(view, pos)) return;
            Sprite sprite = MinecraftClient.getInstance().getAtlasManager()
                    .getAtlasTexture(Atlases.BLOCKS).getSprite(SPRITE);
            if (snow) blanket(emitter, sprite, view, pos);
            if (icicles) icicles(emitter, sprite, view, pos);
        }

        @Override
        public Object createGeometryKey(BlockRenderView view, BlockPos pos, BlockState state, Random random) {
            // форма зависит от соседей, поэтому запоминать её нельзя
            return snow || icicles ? null : super.createGeometryKey(view, pos, state, random);
        }
    }

    /** Есть ли снег (или стена) в соседнем столбике: тогда край не нужно скруглять. */
    private static boolean joined(BlockRenderView view, BlockPos pos, int dx, int dz) {
        BlockPos next = pos.add(dx, 0, dz);
        return view.getBlockState(next.up()).isOpaqueFullCube() || covered(view, next);
    }

    private static void blanket(QuadEmitter emitter, Sprite sprite, BlockRenderView view, BlockPos pos) {
        boolean[][] open = new boolean[3][3];
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) open[dx + 1][dz + 1] = (dx != 0 || dz != 0) && !joined(view, pos, dx, dz);
        }
        // высоты в сетке 3x3: у открытого края снег скруглённо спадает, внутри лежит волнами
        float[][] height = new float[3][3];
        for (int i = 0; i < 3; i++) {
            for (int j = 0; j < 3; j++) {
                boolean edge = false;
                for (int dx = i == 0 ? -1 : 0; dx <= (i == 2 ? 1 : 0); dx++) {
                    for (int dz = j == 0 ? -1 : 0; dz <= (j == 2 ? 1 : 0); dz++) edge |= open[dx + 1][dz + 1];
                }
                height[i][j] = edge ? EDGE : drift(pos.getX() + i / 2.0, pos.getZ() + j / 2.0);
            }
        }
        for (int i = 0; i < 2; i++) {
            for (int j = 0; j < 2; j++) {
                top(emitter, pos, height, i, j, 0);
                top(emitter, pos, height, i, j + 1, 1);
                top(emitter, pos, height, i + 1, j + 1, 2);
                top(emitter, pos, height, i + 1, j, 3);
                finish(emitter, sprite, Direction.UP);
            }
        }
        for (Direction side : Direction.Type.HORIZONTAL) {
            if (open[side.getOffsetX() + 1][side.getOffsetZ() + 1]) lip(emitter, sprite, pos, side);
        }
    }

    private static float drift(double x, double z) {
        double wave = Math.sin(x * 0.9 + z * 0.35) * Math.cos(z * 0.8 - x * 0.25) + 0.45 * Math.sin(x * 2.3 + z * 1.9);
        return (float) (0.13 + 0.05 * wave);
    }

    private static void top(QuadEmitter emitter, BlockPos pos, float[][] height, int i, int j, int vertex) {
        float h = height[i][j];
        // картинка растянута на 4 блока, поэтому узор не повторяется на каждом
        emitter.pos(vertex, i / 2f, 1f + h, j / 2f);
        emitter.uv(vertex, (Math.floorMod(pos.getX(), 4) + i / 2f) / 4f,
                (Math.floorMod(pos.getZ(), 4) + j / 2f) / 4f);
        emitter.color(vertex, DragonMesh.mix(0xFFD2DEF5, 0xFFFFFFFF, Math.min(1f, h / 0.14f)));
    }

    /** Снежная «шапка», свисающая с открытого края неровными наплывами. */
    private static void lip(QuadEmitter emitter, Sprite sprite, BlockPos pos, Direction side) {
        // две точки края: левая и правая, если смотреть снаружи
        float out = 0.006f;
        float lx = side == Direction.SOUTH ? 0 : side == Direction.NORTH ? 1 : side == Direction.EAST ? 1 + out : -out;
        float lz = side == Direction.SOUTH ? 1 + out : side == Direction.NORTH ? -out : side == Direction.EAST ? 1 : 0;
        float rx = side == Direction.SOUTH ? 1 : side == Direction.NORTH ? 0 : lx;
        float rz = side == Direction.EAST ? 0 : side == Direction.WEST ? 1 : lz;
        for (int part = 0; part < 4; part++) {
            float a = part / 4f, b = (part + 1) / 4f;
            float ax = lx + (rx - lx) * a, az = lz + (rz - lz) * a;
            float bx = lx + (rx - lx) * b, bz = lz + (rz - lz) * b;
            corner(emitter, 0, ax, 1f + EDGE, az, a, 0f, 0xFFF6F9FF);
            corner(emitter, 1, ax, 1f - drip(pos, ax, az), az, a, 0.12f, 0xFFC9D7F2);
            corner(emitter, 2, bx, 1f - drip(pos, bx, bz), bz, b, 0.12f, 0xFFC9D7F2);
            corner(emitter, 3, bx, 1f + EDGE, bz, b, 0f, 0xFFF6F9FF);
            finish(emitter, sprite, side);
        }
    }

    private static float drip(BlockPos pos, float x, float z) {
        double wx = pos.getX() + x, wz = pos.getZ() + z;
        return (float) (0.1 + 0.055 * Math.sin((wx + wz) * 5.3) + 0.04 * Math.sin((wx - wz) * 11.7));
    }

    private static void icicles(QuadEmitter emitter, Sprite sprite, BlockRenderView view, BlockPos pos) {
        if (!view.getBlockState(pos.down()).isAir()) return;
        long seed = pos.asLong();
        for (Direction side : Direction.Type.HORIZONTAL) {
            if (!view.getBlockState(pos.offset(side)).isAir()) continue;
            for (int i = 0; i < 3; i++) {
                float chance = hash(seed, side.ordinal() * 7 + i);
                if (chance < 0.45f) continue;
                float along = (i - 1) * 0.3f + (hash(seed, side.ordinal() * 11 + i) - 0.5f) * 0.14f;
                float x = 0.5f + side.getOffsetX() * 0.42f + side.getOffsetZ() * along;
                float z = 0.5f + side.getOffsetZ() * 0.42f + side.getOffsetX() * along;
                float length = 0.14f + 0.42f * hash(seed, side.ordinal() * 13 + i) * chance;
                icicle(emitter, sprite, x, z, length);
            }
        }
    }

    private static void icicle(QuadEmitter emitter, Sprite sprite, float x, float z, float length) {
        float r = 0.025f + length * 0.07f;
        float[][] around = {{-r, -r}, {-r, r}, {r, r}, {r, -r}};
        Direction[] faces = {Direction.WEST, Direction.SOUTH, Direction.EAST, Direction.NORTH};
        for (int i = 0; i < 4; i++) {
            float[] a = around[i], b = around[(i + 1) % 4];
            corner(emitter, 0, x + a[0], 0f, z + a[1], 0.1f, 0.1f, 0xFFB9DCFA);
            corner(emitter, 1, x, -length, z, 0.15f, 0.2f, 0xFFF2FAFF);
            corner(emitter, 2, x, -length, z, 0.15f, 0.2f, 0xFFF2FAFF);
            corner(emitter, 3, x + b[0], 0f, z + b[1], 0.2f, 0.1f, 0xFFB9DCFA);
            finish(emitter, sprite, faces[i]);
        }
    }

    private static void corner(QuadEmitter emitter, int vertex, float x, float y, float z, float u, float v,
                               int color) {
        emitter.pos(vertex, x, y, z);
        emitter.uv(vertex, u, v);
        emitter.color(vertex, color);
    }

    private static void finish(QuadEmitter emitter, Sprite sprite, Direction face) {
        emitter.spriteBake(sprite, MutableQuadView.BAKE_NORMALIZED);
        emitter.renderLayer(BlockRenderLayer.SOLID);
        emitter.nominalFace(face);
        emitter.emit();
    }

    private static float hash(long seed, int n) {
        long h = (seed + n * 0x9E3779B97F4A7C15L) * 0xBF58476D1CE4E5B9L;
        return ((h ^ h >>> 31) >>> 40) / (float) (1 << 24);
    }
}
