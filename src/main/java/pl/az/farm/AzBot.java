package pl.az.farm;

import net.minecraft.block.BlockState;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.ingame.GenericContainerScreen;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.ItemEntity;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.tag.BlockTags;
import net.minecraft.registry.tag.ItemTags;
import net.minecraft.screen.GenericContainerScreenHandler;
import net.minecraft.screen.slot.Slot;
import net.minecraft.screen.slot.SlotActionType;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;

/**
 * Bot: sciana kłody w obszarze, zbiera drop, sadzi sadzonki, odklada do skrzynki.
 */
public class AzBot {
    public static final AzBot INSTANCE = new AzBot();

    private enum Mode { WORK, STORE }

    private MinecraftClient mc;
    private ClientPlayerEntity p;
    private ClientWorld w;

    public boolean running = false;
    private Mode mode = Mode.WORK;
    private long now = 0;

    // ruch
    private boolean driving = false;
    private int stuck = 0;
    private Vec3d lastPos = Vec3d.ZERO;

    // zadania
    private BlockPos currentLog;
    private Object lastTarget;
    private int targetTicks;
    private int cooldown;
    private final Map<BlockPos, Long> blacklist = new HashMap<>();

    // skrzynka
    private int openWait, openTries, clickDelay, lastSlot = -1, lastCount, sameFails, storeStuck;

    // ---------------------------------------------------------------- start / stop

    public void start() {
        mc = MinecraftClient.getInstance();
        if (!AzMod.CONFIG.hasRegion()) {
            AzMod.msg("§cNajpierw ustaw dwa rogi (klawisze X i Y albo /az gui).");
            return;
        }
        if (AzMod.CONFIG.getChest() == null) {
            AzMod.msg("§eUwaga: nie ustawiono skrzynki - bot zatrzyma sie gdy ekwipunek sie zapelni.");
        }
        resetState();
        running = true;
        AzMod.msg("§aBot WLACZONY.");
    }

    public void stop(String reason) {
        mc = MinecraftClient.getInstance();
        boolean was = running;
        running = false;
        releaseKeys();
        resetState();
        if (reason != null && (was || !reason.isEmpty())) AzMod.msg("§c" + reason);
    }

    private void resetState() {
        mode = Mode.WORK;
        currentLog = null;
        lastTarget = null;
        targetTicks = 0;
        stuck = 0;
        cooldown = 0;
        openWait = 0;
        openTries = 0;
        clickDelay = 0;
        lastSlot = -1;
        sameFails = 0;
        storeStuck = 0;
        blacklist.clear();
    }

    // ---------------------------------------------------------------- glowna petla

    public void tick(MinecraftClient client) {
        mc = client;
        if (!running) return;
        p = client.player;
        w = client.world;
        if (p == null || w == null || client.interactionManager == null) {
            stop("Rozlaczono - bot zatrzymany.");
            return;
        }
        if (p.isDead() || p.getHealth() <= 6f) {
            stop("Niskie HP lub smierc - bot zatrzymany.");
            return;
        }
        now++;

        if (mc.currentScreen != null) {
            boolean chestScreen = mode == Mode.STORE && mc.currentScreen instanceof GenericContainerScreen;
            if (!chestScreen) {
                releaseKeys();
                return;
            }
        }

        if (mode == Mode.STORE) {
            store();
            return;
        }

        // WORK
        if (shouldStore()) {
            startStore();
            return;
        }
        if (freeSlots() == 0 && AzMod.CONFIG.getChest() == null) {
            stop("Ekwipunek pelny, brak skrzynki - bot zatrzymany.");
            return;
        }

        boolean busy = chop() || pickup() || plant();
        if (!busy) {
            releaseKeys();
            if (AzMod.CONFIG.getChest() != null && countItems(s -> s.isIn(ItemTags.LOGS)) > 0) {
                startStore();
            }
        }
    }

    // ---------------------------------------------------------------- scinanie

    private boolean chop() {
        if (currentLog == null || !w.getBlockState(currentLog).isIn(BlockTags.LOGS) || blacklisted(currentLog)) {
            currentLog = findLog();
        }
        if (currentLog == null) return false;
        BlockPos log = currentLog;

        if (track(log) > 300) {
            blacklist(log);
            currentLog = null;
            return true;
        }

        Vec3d c = Vec3d.ofCenter(log);
        double eyeDist = p.getEyePos().distanceTo(c);
        if (eyeDist > 4.2) {
            boolean arrived = walkTo(c, 1.5);
            if (arrived || stuck > 60) {
                blacklist(log);
                currentLog = null;
                stuck = 0;
            }
            return true;
        }

        releaseKeys();
        if (!lookAt(c)) return true;

        HitResult hr = p.raycast(4.5, 1.0f, false);
        if (hr instanceof BlockHitResult b && hr.getType() == HitResult.Type.BLOCK) {
            BlockPos hp = b.getBlockPos();
            BlockState hs = w.getBlockState(hp);
            if (hp.equals(log) || hs.isIn(BlockTags.LEAVES) || hs.isIn(BlockTags.LOGS)) {
                mine(hp, b.getSide());
            } else {
                blacklist(log);
                currentLog = null;
            }
        }
        return true;
    }

    private BlockPos findLog() {
        AzConfig c = AzMod.CONFIG;
        BlockPos.Mutable m = new BlockPos.Mutable();
        BlockPos best = null;
        double bd = Double.MAX_VALUE;
        for (int x = c.minX(); x <= c.maxX(); x++) {
            for (int z = c.minZ(); z <= c.maxZ(); z++) {
                for (int y = c.minY() - 1; y <= c.maxY(); y++) {
                    m.set(x, y, z);
                    if (!w.getBlockState(m).isIn(BlockTags.LOGS)) continue;
                    if (blacklisted(m)) continue;
                    double dx = x + 0.5 - p.getX(), dz = z + 0.5 - p.getZ();
                    double d = dx * dx + dz * dz + (y - c.minY()) * 2.0;
                    if (d < bd) {
                        bd = d;
                        best = m.toImmutable();
                    }
                }
            }
        }
        return best;
    }

    private void mine(BlockPos pos, Direction side) {
        hold(s -> s.isIn(ItemTags.AXES));
        mc.interactionManager.updateBlockBreakingProgress(pos, side);
        p.swingHand(Hand.MAIN_HAND);
    }

    // ---------------------------------------------------------------- zbieranie dropu

    private boolean pickup() {
        AzConfig c = AzMod.CONFIG;
        Box box = new Box(c.minX() - 1, c.minY() - 3, c.minZ() - 1, c.maxX() + 2, c.maxY(), c.maxZ() + 2);
        List<ItemEntity> list = w.getEntitiesByClass(ItemEntity.class, box, e -> {
            ItemStack s = e.getStack();
            return (s.isIn(ItemTags.LOGS) || s.isIn(ItemTags.SAPLINGS)) && !blacklisted(e.getBlockPos());
        });
        if (list.isEmpty()) return false;

        ItemEntity best = null;
        double bd = Double.MAX_VALUE;
        for (ItemEntity e : list) {
            double d = e.squaredDistanceTo(p);
            if (d < bd) {
                bd = d;
                best = e;
            }
        }
        BlockPos key = best.getBlockPos().toImmutable();
        if (track(key) > 300 || stuck > 60) {
            blacklist(key);
            stuck = 0;
            return true;
        }
        walkTo(best.getPos(), 0.3);
        return true;
    }

    // ---------------------------------------------------------------- sadzenie

    private boolean plant() {
        if (countItems(s -> s.isIn(ItemTags.SAPLINGS)) == 0) return false;
        BlockPos spot = findPlantSpot();
        if (spot == null) return false;

        if (track(spot) > 200 || stuck > 60) {
            blacklist(spot);
            stuck = 0;
            return true;
        }

        Vec3d top = new Vec3d(spot.getX() + 0.5, spot.getY(), spot.getZ() + 0.5);
        if (p.getEyePos().distanceTo(top) > 4.0) {
            walkTo(top, 2.0);
            return true;
        }
        releaseKeys();
        if (!hold(s -> s.isIn(ItemTags.SAPLINGS))) return true;
        if (!lookAt(top)) return true;
        if (cooldown > 0) {
            cooldown--;
            return true;
        }
        BlockHitResult bhr = new BlockHitResult(top, Direction.UP, spot.down(), false);
        mc.interactionManager.interactBlock(p, Hand.MAIN_HAND, bhr);
        p.swingHand(Hand.MAIN_HAND);
        cooldown = 3;
        return true;
    }

    private BlockPos findPlantSpot() {
        AzConfig c = AzMod.CONFIG;
        int sp = Math.max(2, c.spacing);
        BlockPos best = null;
        double bd = Double.MAX_VALUE;
        for (int x = c.minX(); x <= c.maxX(); x += sp) {
            for (int z = c.minZ(); z <= c.maxZ(); z += sp) {
                for (int y = c.minY() + 2; y >= c.minY() - 2; y--) {
                    BlockPos pos = new BlockPos(x, y, z);
                    if (!w.getBlockState(pos).isAir()) continue;
                    if (!w.getBlockState(pos.down()).isIn(BlockTags.DIRT)) continue;
                    if (!blacklisted(pos)) {
                        double dx = x + 0.5 - p.getX(), dz = z + 0.5 - p.getZ();
                        double d = dx * dx + dz * dz;
                        if (d < bd) {
                            bd = d;
                            best = pos;
                        }
                    }
                    break;
                }
            }
        }
        return best;
    }

    // ---------------------------------------------------------------- skrzynka

    private boolean shouldStore() {
        if (AzMod.CONFIG.getChest() == null) return false;
        int logs = countItems(s -> s.isIn(ItemTags.LOGS));
        return logs >= 256 || (logs > 0 && freeSlots() <= 2);
    }

    private void startStore() {
        mode = Mode.STORE;
        openWait = 0;
        openTries = 0;
        clickDelay = 0;
        lastSlot = -1;
        sameFails = 0;
        storeStuck = 0;
        releaseKeys();
    }

    private void store() {
        BlockPos chest = AzMod.CONFIG.getChest();
        if (chest == null) {
            mode = Mode.WORK;
            return;
        }

        if (mc.currentScreen instanceof GenericContainerScreen gs) {
            handleChestScreen(gs);
            return;
        }

        Vec3d c = Vec3d.ofCenter(chest);
        if (p.getEyePos().distanceTo(c) > 3.8) {
            walkTo(c, 2.2);
            storeStuck++;
            if (storeStuck > 600 || stuck > 120) {
                stop("Nie moge dojsc do skrzynki - bot zatrzymany.");
            }
            return;
        }

        releaseKeys();
        if (!lookAt(c)) return;
        if (openWait > 0) {
            openWait--;
            return;
        }
        if (openTries++ > 6) {
            stop("Nie moge otworzyc skrzynki - bot zatrzymany.");
            return;
        }
        Vec3d eye = p.getEyePos();
        Direction side = Direction.getFacing(eye.x - c.x, eye.y - c.y, eye.z - c.z);
        Vec3d hit = c.add(Vec3d.of(side.getVector()).multiply(0.5));
        mc.interactionManager.interactBlock(p, Hand.MAIN_HAND, new BlockHitResult(hit, side, chest, false));
        p.swingHand(Hand.MAIN_HAND);
        openWait = 20;
    }

    private void handleChestScreen(GenericContainerScreen gs) {
        if (clickDelay > 0) {
            clickDelay--;
            return;
        }
        GenericContainerScreenHandler h = gs.getScreenHandler();
        for (Slot slot : h.slots) {
            if (!(slot.inventory instanceof PlayerInventory)) continue;
            ItemStack st = slot.getStack();
            if (st.isEmpty() || !st.isIn(ItemTags.LOGS)) continue;

            if (slot.id == lastSlot) {
                if (st.getCount() >= lastCount) sameFails++;
                else sameFails = 0;
                if (sameFails >= 2) {
                    p.closeHandledScreen();
                    stop("Skrzynka jest pelna - bot zatrzymany.");
                    return;
                }
            } else {
                sameFails = 0;
            }
            lastSlot = slot.id;
            lastCount = st.getCount();
            mc.interactionManager.clickSlot(h.syncId, slot.id, 0, SlotActionType.QUICK_MOVE, p);
            clickDelay = 3;
            return;
        }
        // nic wiecej do odlozenia
        p.closeHandledScreen();
        mode = Mode.WORK;
        lastSlot = -1;
        openTries = 0;
    }

    // ---------------------------------------------------------------- ruch

    /** @return true gdy jestesmy juz blisko celu (w poziomie) */
    private boolean walkTo(Vec3d target, double stopHoriz) {
        double dx = target.x - p.getX(), dz = target.z - p.getZ();
        double hd = Math.sqrt(dx * dx + dz * dz);
        if (hd <= stopHoriz) {
            releaseKeys();
            stuck = 0;
            return true;
        }
        float yaw = (float) (MathHelper.atan2(dz, dx) * 57.29577951308232) - 90f;
        rotate(yaw, 0f, 25f);

        Vec3d pos = p.getPos();
        double moved = Math.sqrt((pos.x - lastPos.x) * (pos.x - lastPos.x) + (pos.z - lastPos.z) * (pos.z - lastPos.z));
        lastPos = pos;
        if (driving && moved < 0.03) stuck++;
        else stuck = 0;

        if (stuck > 20 && clearLeaves()) {
            return false;
        }

        mc.options.forwardKey.setPressed(true);
        mc.options.jumpKey.setPressed(p.horizontalCollision || stuck > 10);
        mc.options.leftKey.setPressed(stuck > 25 && stuck < 40);
        driving = true;
        return false;
    }

    /** gdy cos blokuje droge (liscie), rozwal to */
    private boolean clearLeaves() {
        Vec3d dir = Vec3d.fromPolar(0f, p.getYaw());
        BlockPos feet = BlockPos.ofFloored(p.getPos().add(dir.multiply(0.8)));
        for (BlockPos b : new BlockPos[]{feet.up(), feet}) {
            if (w.getBlockState(b).isIn(BlockTags.LEAVES)) {
                releaseKeys();
                Vec3d c = Vec3d.ofCenter(b);
                if (lookAt(c)) mine(b, Direction.getFacing(p.getX() - c.x, 0, p.getZ() - c.z));
                return true;
            }
        }
        return false;
    }

    private void releaseKeys() {
        if (!driving || mc == null || mc.options == null) {
            driving = false;
            return;
        }
        mc.options.forwardKey.setPressed(false);
        mc.options.backKey.setPressed(false);
        mc.options.leftKey.setPressed(false);
        mc.options.rightKey.setPressed(false);
        mc.options.jumpKey.setPressed(false);
        driving = false;
    }

    private void rotate(float ty, float tp, float step) {
        float yaw = p.getYaw();
        float dy = MathHelper.wrapDegrees(ty - yaw);
        float dp = tp - p.getPitch();
        p.setYaw(yaw + MathHelper.clamp(dy, -step, step));
        p.setPitch(MathHelper.clamp(p.getPitch() + MathHelper.clamp(dp, -step, step), -90f, 90f));
    }

    /** obraca gracza w strone punktu; true gdy juz patrzy (w tolerancji) */
    private boolean lookAt(Vec3d t) {
        Vec3d eye = p.getEyePos();
        double dx = t.x - eye.x, dy = t.y - eye.y, dz = t.z - eye.z;
        double hd = Math.sqrt(dx * dx + dz * dz);
        float yaw = (float) (MathHelper.atan2(dz, dx) * 57.29577951308232) - 90f;
        float pitch = (float) -(MathHelper.atan2(dy, hd) * 57.29577951308232);
        rotate(yaw, pitch, 30f);
        return Math.abs(MathHelper.wrapDegrees(yaw - p.getYaw())) < 3f && Math.abs(pitch - p.getPitch()) < 3f;
    }

    // ---------------------------------------------------------------- ekwipunek

    private static int handlerSlot(int invIndex) {
        return invIndex < 9 ? 36 + invIndex : invIndex;
    }

    private int countItems(Predicate<ItemStack> pred) {
        int n = 0;
        PlayerInventory inv = p.getInventory();
        for (int i = 0; i < 36; i++) {
            ItemStack s = inv.getStack(i);
            if (!s.isEmpty() && pred.test(s)) n += s.getCount();
        }
        return n;
    }

    private int freeSlots() {
        int n = 0;
        PlayerInventory inv = p.getInventory();
        for (int i = 0; i < 36; i++) if (inv.getStack(i).isEmpty()) n++;
        return n;
    }

    private int spareHotbarSlot() {
        PlayerInventory inv = p.getInventory();
        for (int i = 8; i >= 0; i--) {
            if (!inv.getStack(i).isIn(ItemTags.AXES)) return i;
        }
        return 8;
    }

    /** wybiera przedmiot do reki; jesli jest w ekwipunku, wrzuca go na hotbar (wtedy false, sprobuj w nastepnym ticku) */
    private boolean hold(Predicate<ItemStack> pred) {
        PlayerInventory inv = p.getInventory();
        for (int i = 0; i < 9; i++) {
            if (pred.test(inv.getStack(i))) {
                inv.selectedSlot = i;
                return true;
            }
        }
        for (int i = 9; i < 36; i++) {
            if (pred.test(inv.getStack(i))) {
                int hb = spareHotbarSlot();
                mc.interactionManager.clickSlot(0, handlerSlot(i), hb, SlotActionType.SWAP, p);
                inv.selectedSlot = hb;
                return false;
            }
        }
        return false;
    }

    // ---------------------------------------------------------------- pomocnicze

    private int track(Object t) {
        if (!t.equals(lastTarget)) {
            lastTarget = t;
            targetTicks = 0;
        } else {
            targetTicks++;
        }
        return targetTicks;
    }

    private void blacklist(BlockPos pos) {
        blacklist.put(pos.toImmutable(), now + 1200);
        lastTarget = null;
        targetTicks = 0;
    }

    private boolean blacklisted(BlockPos pos) {
        Long exp = blacklist.get(pos);
        return exp != null && exp > now;
    }
}
