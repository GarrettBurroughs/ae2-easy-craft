package com.ae2easycraft.ghost;

import java.lang.ref.WeakReference;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Future;

import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.inventory.Container;
import net.minecraft.inventory.IInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ChatComponentTranslation;
import net.minecraft.world.World;

import com.ae2easycraft.AE2EasyCraftMod;
import com.ae2easycraft.Config;
import com.ae2easycraft.bridge.IGhostGridContainer;
import com.ae2easycraft.ghost.GhostDeliveryPlanner.DeliveryPlan;
import com.ae2easycraft.ghost.GhostPlanMerger.CpuSnapshot;
import com.ae2easycraft.ghost.GhostPlanMerger.ItemRequirement;
import com.ae2easycraft.ghost.GhostPlanMerger.JobPlanInput;
import com.ae2easycraft.ghost.GhostPlanMerger.MergedItemLine;
import com.ae2easycraft.ghost.GhostPlanMerger.MergedPlan;
import com.ae2easycraft.ghost.GhostSlotAggregator.AggregatedRequest;
import com.ae2easycraft.network.NetworkHandler;
import com.ae2easycraft.network.PacketSyncGhostCraftPlan;
import com.ae2easycraft.network.PacketSyncGhostCraftPlan.CpuOption;
import com.ae2easycraft.network.PacketSyncGhostCraftPlan.PlanEntry;
import com.google.common.collect.ImmutableSet;

import appeng.api.AEApi;
import appeng.api.config.Actionable;
import appeng.api.networking.IGrid;
import appeng.api.networking.IGridNode;
import appeng.api.networking.crafting.ICraftingCPU;
import appeng.api.networking.crafting.ICraftingGrid;
import appeng.api.networking.crafting.ICraftingJob;
import appeng.api.networking.crafting.ICraftingLink;
import appeng.api.networking.crafting.ICraftingRequester;
import appeng.api.networking.security.BaseActionSource;
import appeng.api.networking.storage.IStorageGrid;
import appeng.api.storage.IMEMonitor;
import appeng.api.storage.data.IAEItemStack;
import appeng.api.storage.data.IItemList;
import appeng.util.Platform;
import appeng.util.item.AEItemStack;

/**
 * Per-terminal-session {@link ICraftingRequester} coordinating Feature F2:
 * async crafting plan calculation -> unified confirmation screen -> parallel/sequential CPU
 * submission -> direct crafting-grid injection with safe ME storage fallback.
 */
public class GhostCraftingSession implements ICraftingRequester {

    private static final class PendingCalc {

        final IAEItemStack targetAe;
        final Future<ICraftingJob> future;

        PendingCalc(IAEItemStack targetAe, Future<ICraftingJob> future) {
            this.targetAe = targetAe;
            this.future = future;
        }
    }

    private static final class CompiledJob {

        final IAEItemStack targetAe;
        final ICraftingJob job;

        CompiledJob(IAEItemStack targetAe, ICraftingJob job) {
            this.targetAe = targetAe;
            this.job = job;
        }
    }

    private final UUID playerId;
    private final int windowId;
    private final WeakReference<EntityPlayerMP> playerRef;
    private final WeakReference<Container> containerRef;
    private final IGrid grid;
    private final IGridNode actionNode;
    private final BaseActionSource actionSource;
    private final World world;

    private static final int MAX_SEQUENTIAL_CPU_WAIT_TICKS = 40;
    private static final int SEQUENTIAL_SETTLE_TICKS = 2;

    private final List<PendingCalc> planningCalcs = new ArrayList<>();
    private final List<CompiledJob> compiledJobs = new ArrayList<>();
    private final List<ICraftingCPU> offeredCpus = new ArrayList<>();
    private final Set<ICraftingLink> activeLinks = new HashSet<>();
    private final Deque<IAEItemStack> sequentialQueue = new ArrayDeque<>();
    private PendingCalc sequentialNextCalc;
    private ICraftingJob pendingSequentialJob;
    private int sequentialCpuRetryTicks;
    private int sequentialSettleTicks;
    private ICraftingCPU preferredSequentialCpu;

    private boolean awaitingConfirm;
    private boolean detached;

    public GhostCraftingSession(EntityPlayerMP player, Container container, IGhostGridContainer ghostContainer) {
        this.playerId = player.getUniqueID();
        this.windowId = container.windowId;
        this.playerRef = new WeakReference<>(player);
        this.containerRef = new WeakReference<>(container);
        this.grid = ghostContainer.ae2easycraft$getGhostTargetGrid();
        this.actionNode = ghostContainer.ae2easycraft$getGhostActionNode();
        this.actionSource = ghostContainer.ae2easycraft$getGhostActionSource();
        this.world = player.worldObj;
    }

    public UUID getPlayerId() {
        return playerId;
    }

    public int getWindowId() {
        return windowId;
    }

    public boolean matchesContainer(Container container) {
        return container != null && this.containerRef.get() == container;
    }

    public void startPlanning() {
        cancelPendingPlanning();
        this.compiledJobs.clear();
        this.offeredCpus.clear();
        this.awaitingConfirm = false;

        IGhostGridContainer ghostContainer = getOpenGhostContainer();
        EntityPlayerMP player = this.playerRef.get();
        if (ghostContainer == null || player == null || this.grid == null || this.actionSource == null) {
            return;
        }

        IInventory matrix = ghostContainer.ae2easycraft$getGhostCraftingMatrix();
        if (matrix == null) {
            return;
        }

        ItemStack[] realGrid = new ItemStack[9];
        int size = Math.min(9, matrix.getSizeInventory());
        for (int i = 0; i < size; i++) {
            realGrid[i] = matrix.getStackInSlot(i);
        }

        List<AggregatedRequest<ItemStack, IAEItemStack>> aggregated = GhostSlotAggregator
            .aggregate(ghostContainer.ae2easycraft$getGhostGrid(), realGrid, stack -> {
                IAEItemStack ae = AEItemStack.create(stack);
                if (ae != null) {
                    ae.setStackSize(1);
                }
                return ae;
            });

        if (aggregated.isEmpty()) {
            return;
        }

        ICraftingGrid craftingGrid = this.grid.getCache(ICraftingGrid.class);
        if (craftingGrid == null) {
            return;
        }

        for (AggregatedRequest<ItemStack, IAEItemStack> req : aggregated) {
            IAEItemStack targetAe = req.getKey()
                .copy();
            targetAe.setStackSize(req.getTotalNeeded());
            Future<ICraftingJob> future = craftingGrid
                .beginCraftingJob(this.world, this.grid, this.actionSource, targetAe, null);
            if (future != null) {
                this.planningCalcs.add(new PendingCalc(targetAe, future));
            }
        }
    }

    public void tickServer() {
        // 1. Poll initial multi-item plan calculation futures
        if (!this.planningCalcs.isEmpty()) {
            if (this.detached || getOpenGhostContainer() == null) {
                cancelPendingPlanning();
                return;
            }
            boolean allDone = true;
            for (PendingCalc calc : this.planningCalcs) {
                if (!calc.future.isDone()) {
                    allDone = false;
                    break;
                }
            }
            if (allDone) {
                finishPlanningAndSendConfirmPacket();
            }
        }

        // 2. Poll pending sequential job waiting for a CPU to finish flushing
        if (this.pendingSequentialJob != null) {
            if (this.detached || getOpenGhostContainer() == null) {
                this.pendingSequentialJob = null;
                this.sequentialCpuRetryTicks = 0;
                this.sequentialQueue.clear();
                return;
            }
            trySubmitPendingSequentialJob();
            return;
        }

        // 3. Poll next sequential queue crafting calculation if in progress
        if (this.sequentialNextCalc != null) {
            if (this.detached || getOpenGhostContainer() == null) {
                this.sequentialNextCalc.future.cancel(true);
                this.sequentialNextCalc = null;
                this.sequentialQueue.clear();
                return;
            }
            if (this.sequentialNextCalc.future.isDone()) {
                PendingCalc doneCalc = this.sequentialNextCalc;
                this.sequentialNextCalc = null;
                submitSequentialCalculatedJob(doneCalc);
            }
        } else if (!this.sequentialQueue.isEmpty() && this.activeLinks.isEmpty() && !this.detached) {
            if (this.sequentialSettleTicks > 0) {
                this.sequentialSettleTicks--;
            } else {
                startNextSequentialCalc();
            }
        }
    }

    private void finishPlanningAndSendConfirmPacket() {
        List<PendingCalc> completed = new ArrayList<>(this.planningCalcs);
        this.planningCalcs.clear();
        this.compiledJobs.clear();
        this.offeredCpus.clear();

        EntityPlayerMP player = this.playerRef.get();
        IGhostGridContainer ghostContainer = getOpenGhostContainer();
        if (player == null || ghostContainer == null || this.grid == null) {
            return;
        }

        IStorageGrid storageGrid = this.grid.getCache(IStorageGrid.class);
        ICraftingGrid craftingGrid = this.grid.getCache(ICraftingGrid.class);
        IMEMonitor<IAEItemStack> itemMonitor = storageGrid != null ? storageGrid.getItemInventory() : null;
        if (craftingGrid == null || itemMonitor == null) {
            return;
        }

        final Map<IAEItemStack, Long> simulatedStorageCache = new HashMap<>();
        List<JobPlanInput<IAEItemStack>> mergerInputs = new ArrayList<>();
        Map<IAEItemStack, ItemStack> displayStacks = new HashMap<>();

        for (PendingCalc calc : completed) {
            ICraftingJob job;
            try {
                job = calc.future.get();
            } catch (InterruptedException | ExecutionException e) {
                AE2EasyCraftMod.LOG.warn("Ghost crafting plan calculation failed for {}", calc.targetAe, e);
                continue;
            }
            if (job == null) {
                continue;
            }
            this.compiledJobs.add(new CompiledJob(calc.targetAe, job));

            IItemList<IAEItemStack> planList = AEApi.instance()
                .storage()
                .createItemList();
            job.populatePlan(planList);

            boolean isSim = job.isSimulation();
            List<ItemRequirement<IAEItemStack>> reqs = new ArrayList<>();
            for (IAEItemStack entry : planList) {
                if (entry == null) {
                    continue;
                }
                IAEItemStack key = entry.copy();
                key.setStackSize(1);
                key.setCountRequestable(0);
                if (!displayStacks.containsKey(key)) {
                    ItemStack display = entry.getItemStack();
                    display.stackSize = 1;
                    displayStacks.put(key, display);
                }
                long toExtract = Math.max(0L, entry.getStackSize());
                long toCraft = Math.max(0L, entry.getCountRequestable());
                long reportedMissing = 0L;
                // Mirror AE2's ContainerCraftConfirm: only check missing shortage when job.isSimulation()
                if (isSim && toExtract > 0L) {
                    long inStorage = querySimulatedStorage(itemMonitor, key, simulatedStorageCache);
                    if (toExtract > inStorage) {
                        reportedMissing = toExtract - inStorage;
                    }
                }
                boolean craftableInNetwork = toCraft > 0L || !craftingGrid.getCraftingFor(key, null, 0, this.world)
                    .isEmpty();
                reqs.add(new ItemRequirement<>(key, toExtract, toCraft, reportedMissing, craftableInNetwork));
            }

            mergerInputs.add(new JobPlanInput<>(calc.targetAe, job.getByteTotal(), isSim, reqs));
        }

        if (mergerInputs.isEmpty()) {
            player.addChatMessage(new ChatComponentTranslation("chat.ae2easycraft.ghost.missing_materials"));
            return;
        }

        // Snapshot free CPUs sorted by storage capacity descending
        List<ICraftingCPU> freeCpus = new ArrayList<>();
        for (ICraftingCPU cpu : craftingGrid.getCpus()) {
            if (cpu != null && !cpu.isBusy()) {
                freeCpus.add(cpu);
            }
        }
        Collections.sort(freeCpus, new Comparator<ICraftingCPU>() {

            @Override
            public int compare(ICraftingCPU a, ICraftingCPU b) {
                int cmp = Long.compare(b.getAvailableStorage(), a.getAvailableStorage());
                if (cmp != 0) {
                    return cmp;
                }
                return Integer.compare(b.getCoProcessors(), a.getCoProcessors());
            }
        });

        List<CpuSnapshot> cpuSnapshots = new ArrayList<>(freeCpus.size());
        List<CpuOption> cpuOptions = new ArrayList<>(freeCpus.size());
        for (ICraftingCPU cpu : freeCpus) {
            this.offeredCpus.add(cpu);
            String name = cpu.getName() != null ? cpu.getName() : "";
            cpuSnapshots.add(new CpuSnapshot(name, cpu.getAvailableStorage(), cpu.getCoProcessors(), false));
            cpuOptions.add(new CpuOption(name, cpu.getAvailableStorage(), cpu.getCoProcessors()));
        }

        MergedPlan<IAEItemStack> merged = GhostPlanMerger.merge(
            mergerInputs,
            key -> querySimulatedStorage(itemMonitor, key, simulatedStorageCache),
            cpuSnapshots,
            Config.queueSequentialWhenSingleCpu);

        List<PlanEntry> packetEntries = new ArrayList<>(
            merged.getLines()
                .size());
        for (MergedItemLine<IAEItemStack> line : merged.getLines()) {
            ItemStack stack = displayStacks.get(line.getKey());
            if (stack == null) {
                stack = line.getKey()
                    .getItemStack();
                stack.stackSize = 1;
            }
            packetEntries.add(new PlanEntry(stack, line.getAvailable(), line.getToCraft(), line.getMissing()));
        }

        this.awaitingConfirm = true;
        NetworkHandler.CHANNEL.sendTo(
            new PacketSyncGhostCraftPlan(
                this.windowId,
                merged.canStart(),
                merged.requiresSequentialQueue(),
                merged.hasMissingMaterials(),
                merged.hasEnoughCpu(),
                merged.getTotalBytes(),
                merged.getMaxSingleJobBytes(),
                merged.getJobCount(),
                cpuOptions,
                packetEntries),
            player);
    }

    public void confirmAndSubmit(int selectedCpuIndex) {
        if (!this.awaitingConfirm || this.detached) {
            return;
        }
        this.awaitingConfirm = false;

        EntityPlayerMP player = this.playerRef.get();
        IGhostGridContainer ghostContainer = getOpenGhostContainer();
        if (player == null || ghostContainer == null || !ghostContainer.ae2easycraft$isGhostTerminalUsable()) {
            this.compiledJobs.clear();
            return;
        }

        ICraftingGrid craftingGrid = this.grid != null ? this.grid.getCache(ICraftingGrid.class) : null;
        if (craftingGrid == null) {
            this.compiledJobs.clear();
            return;
        }

        ICraftingCPU explicitCpu = null;
        if (selectedCpuIndex >= 0 && selectedCpuIndex < this.offeredCpus.size()) {
            explicitCpu = this.offeredCpus.get(selectedCpuIndex);
        }
        this.preferredSequentialCpu = explicitCpu;

        List<CompiledJob> jobsToRun = new ArrayList<>(this.compiledJobs);
        this.compiledJobs.clear();

        int startedNow = 0;
        for (CompiledJob compiled : jobsToRun) {
            if (compiled.job.isSimulation()) {
                player.addChatMessage(new ChatComponentTranslation("chat.ae2easycraft.ghost.missing_materials"));
                continue;
            }

            // If user selected a specific CPU, submit the first job there and queue the rest sequentially
            if (explicitCpu != null) {
                if (startedNow == 0 && !explicitCpu.isBusy()
                    && explicitCpu.getAvailableStorage() >= compiled.job.getByteTotal()) {
                    ICraftingLink link = craftingGrid
                        .submitJob(compiled.job, this, explicitCpu, false, this.actionSource);
                    if (link != null) {
                        this.activeLinks.add(link);
                        startedNow++;
                        continue;
                    }
                }
                if (Config.queueSequentialWhenSingleCpu) {
                    this.sequentialQueue.addLast(compiled.targetAe);
                }
                continue;
            }

            // Auto CPU mode: submit directly if a free CPU accepts it, else queue sequentially
            ICraftingLink link = craftingGrid.submitJob(compiled.job, this, null, false, this.actionSource);
            if (link != null) {
                this.activeLinks.add(link);
                startedNow++;
            } else if (Config.queueSequentialWhenSingleCpu) {
                this.sequentialQueue.addLast(compiled.targetAe);
            } else {
                player.addChatMessage(new ChatComponentTranslation("chat.ae2easycraft.ghost.no_cpu"));
            }
        }

        if (startedNow == 0 && !this.sequentialQueue.isEmpty()) {
            startNextSequentialCalc();
        }
    }

    public void cancelPending() {
        cancelPendingPlanning();
        this.compiledJobs.clear();
        this.offeredCpus.clear();
        this.awaitingConfirm = false;
    }

    public void detach() {
        this.detached = true;
        cancelPending();
        this.sequentialQueue.clear();
        this.pendingSequentialJob = null;
        this.sequentialCpuRetryTicks = 0;
        this.sequentialSettleTicks = 0;
        if (this.sequentialNextCalc != null) {
            this.sequentialNextCalc.future.cancel(true);
            this.sequentialNextCalc = null;
        }
    }

    public boolean isIdleAndFinished() {
        return this.planningCalcs.isEmpty() && !this.awaitingConfirm
            && this.activeLinks.isEmpty()
            && this.sequentialQueue.isEmpty()
            && this.sequentialNextCalc == null
            && this.pendingSequentialJob == null;
    }

    private long querySimulatedStorage(IMEMonitor<IAEItemStack> itemMonitor, IAEItemStack key,
        Map<IAEItemStack, Long> cache) {
        Long cached = cache.get(key);
        if (cached != null) {
            return cached;
        }
        IAEItemStack req = key.copy();
        req.setStackSize(Long.MAX_VALUE / 4L);
        IAEItemStack sim = itemMonitor.extractItems(req, Actionable.SIMULATE, this.actionSource);
        long avail = sim != null ? sim.getStackSize() : 0L;
        cache.put(key, avail);
        return avail;
    }

    private void cancelPendingPlanning() {
        for (PendingCalc calc : this.planningCalcs) {
            calc.future.cancel(true);
        }
        this.planningCalcs.clear();
    }

    private void startNextSequentialCalc() {
        if (this.detached || this.sequentialQueue.isEmpty()
            || this.sequentialNextCalc != null
            || this.pendingSequentialJob != null) {
            return;
        }
        IGhostGridContainer ghostContainer = getOpenGhostContainer();
        if (ghostContainer == null || !ghostContainer.ae2easycraft$isGhostTerminalUsable() || this.grid == null) {
            this.sequentialQueue.clear();
            return;
        }
        ICraftingGrid craftingGrid = this.grid.getCache(ICraftingGrid.class);
        if (craftingGrid == null) {
            this.sequentialQueue.clear();
            return;
        }

        IAEItemStack nextTarget = this.sequentialQueue.pollFirst();
        if (nextTarget == null) {
            return;
        }
        // Recalculate how many empty ghost slots still need this item before starting the craft
        int stillNeeded = countMatchingEmptyGhostSlots(ghostContainer, nextTarget.getItemStack());
        if (stillNeeded <= 0) {
            startNextSequentialCalc();
            return;
        }
        IAEItemStack adjusted = nextTarget.copy();
        adjusted.setStackSize(stillNeeded);

        Future<ICraftingJob> future = craftingGrid
            .beginCraftingJob(this.world, this.grid, this.actionSource, adjusted, null);
        if (future != null) {
            this.sequentialNextCalc = new PendingCalc(adjusted, future);
        }
    }

    private void submitSequentialCalculatedJob(PendingCalc doneCalc) {
        EntityPlayerMP player = this.playerRef.get();
        IGhostGridContainer ghostContainer = getOpenGhostContainer();
        if (player == null || ghostContainer == null
            || !ghostContainer.ae2easycraft$isGhostTerminalUsable()
            || this.grid == null) {
            this.sequentialQueue.clear();
            return;
        }

        ICraftingJob job;
        try {
            job = doneCalc.future.get();
        } catch (InterruptedException | ExecutionException e) {
            AE2EasyCraftMod.LOG.warn("Sequential ghost craft calculation failed", e);
            return;
        }

        if (job == null || job.isSimulation()) {
            player.addChatMessage(new ChatComponentTranslation("chat.ae2easycraft.ghost.missing_materials"));
            this.sequentialQueue.clear();
            return;
        }

        this.pendingSequentialJob = job;
        this.sequentialCpuRetryTicks = 0;
        trySubmitPendingSequentialJob();
    }

    private void trySubmitPendingSequentialJob() {
        if (this.pendingSequentialJob == null) {
            return;
        }
        EntityPlayerMP player = this.playerRef.get();
        IGhostGridContainer ghostContainer = getOpenGhostContainer();
        if (player == null || ghostContainer == null
            || !ghostContainer.ae2easycraft$isGhostTerminalUsable()
            || this.grid == null) {
            this.pendingSequentialJob = null;
            this.sequentialCpuRetryTicks = 0;
            this.sequentialQueue.clear();
            return;
        }

        ICraftingGrid craftingGrid = this.grid.getCache(ICraftingGrid.class);
        if (craftingGrid == null) {
            this.pendingSequentialJob = null;
            this.sequentialCpuRetryTicks = 0;
            this.sequentialQueue.clear();
            return;
        }

        ICraftingCPU targetCpu = null;
        if (this.preferredSequentialCpu != null && !this.preferredSequentialCpu.isBusy()
            && this.preferredSequentialCpu.getAvailableStorage() >= this.pendingSequentialJob.getByteTotal()) {
            targetCpu = this.preferredSequentialCpu;
        }

        ICraftingLink link = craftingGrid
            .submitJob(this.pendingSequentialJob, this, targetCpu, false, this.actionSource);
        if (link != null) {
            this.activeLinks.add(link);
            this.pendingSequentialJob = null;
            this.sequentialCpuRetryTicks = 0;
            return;
        }

        // Wait up to MAX_SEQUENTIAL_CPU_WAIT_TICKS for the just-finished CPU to flush and become idle
        this.sequentialCpuRetryTicks++;
        if (this.sequentialCpuRetryTicks > MAX_SEQUENTIAL_CPU_WAIT_TICKS) {
            this.pendingSequentialJob = null;
            this.sequentialCpuRetryTicks = 0;
            player.addChatMessage(new ChatComponentTranslation("chat.ae2easycraft.ghost.no_cpu"));
            this.sequentialQueue.clear();
        }
    }

    private IGhostGridContainer getOpenGhostContainer() {
        if (this.detached) {
            return null;
        }
        EntityPlayerMP player = this.playerRef.get();
        Container container = this.containerRef.get();
        if (player == null || container == null || player.openContainer != container) {
            return null;
        }
        if (!(container instanceof IGhostGridContainer)) {
            return null;
        }
        return (IGhostGridContainer) container;
    }

    private int countMatchingEmptyGhostSlots(IGhostGridContainer ghostContainer, ItemStack targetStack) {
        return findMatchingEmptyGhostSlots(ghostContainer, targetStack).size();
    }

    private List<Integer> findMatchingEmptyGhostSlots(IGhostGridContainer ghostContainer, ItemStack targetStack) {
        List<Integer> matched = new ArrayList<>();
        IInventory matrix = ghostContainer.ae2easycraft$getGhostCraftingMatrix();
        ItemStack[] ghosts = ghostContainer.ae2easycraft$getGhostGrid();
        if (matrix == null || ghosts == null || targetStack == null) {
            return matched;
        }
        int size = Math.min(9, Math.min(matrix.getSizeInventory(), ghosts.length));
        for (int i = 0; i < size; i++) {
            if (matrix.getStackInSlot(i) == null && ghosts[i] != null && isSameCraftedItem(ghosts[i], targetStack)) {
                matched.add(i);
            }
        }
        return matched;
    }

    private static boolean isSameCraftedItem(ItemStack a, ItemStack b) {
        if (Platform.isSameItemPrecise(a, b)) {
            return true;
        }
        if (a == null || b == null || a.getItem() != b.getItem() || a.getItemDamage() != b.getItemDamage()) {
            return false;
        }
        return hasEmptyOrNoTag(a) && hasEmptyOrNoTag(b);
    }

    private static boolean hasEmptyOrNoTag(ItemStack stack) {
        return !stack.hasTagCompound() || stack.getTagCompound()
            .hasNoTags();
    }

    @Override
    public IGridNode getActionableNode() {
        return this.actionNode;
    }

    @Override
    public IGridNode getGridNode(net.minecraftforge.common.util.ForgeDirection dir) {
        return this.actionNode;
    }

    @Override
    public appeng.api.util.AECableType getCableConnectionType(net.minecraftforge.common.util.ForgeDirection dir) {
        return appeng.api.util.AECableType.NONE;
    }

    @Override
    public void securityBreak() {
        // Virtual session requester; nothing to break in world
    }

    @Override
    public ImmutableSet<ICraftingLink> getRequestedJobs() {
        return ImmutableSet.copyOf(this.activeLinks);
    }

    @Override
    public IAEItemStack injectCraftedItems(ICraftingLink link, IAEItemStack items, Actionable mode) {
        if (items == null || items.getStackSize() <= 0) {
            return items;
        }

        IGhostGridContainer ghostContainer = getOpenGhostContainer();
        if (ghostContainer == null || !ghostContainer.ae2easycraft$isGhostTerminalUsable()) {
            // Terminal closed, player logged out, or out of wireless range: return untouched so AE2
            // stores the crafted items safely into the ME network!
            return items;
        }

        IInventory matrix = ghostContainer.ae2easycraft$getGhostCraftingMatrix();
        if (matrix == null) {
            return items;
        }

        ItemStack template = items.getItemStack();
        List<Integer> matchingSlots = findMatchingEmptyGhostSlots(ghostContainer, template);
        DeliveryPlan delivery = GhostDeliveryPlanner.plan(items.getStackSize(), matchingSlots);
        if (delivery.getPlacedCount() <= 0) {
            return items;
        }

        if (mode == Actionable.MODULATE) {
            for (int slot : delivery.getSlotsToPopulate()) {
                ItemStack single = template.copy();
                single.stackSize = 1;
                matrix.setInventorySlotContents(slot, single);
                ghostContainer.ae2easycraft$setGhostSlot(slot, null);
            }
            ghostContainer.ae2easycraft$notifyGhostMatrixChanged();
            ghostContainer.ae2easycraft$syncGhostGridToClient();
        }

        if (delivery.getRemainderForStorage() <= 0L) {
            return null;
        }
        IAEItemStack remainder = items.copy();
        remainder.setStackSize(delivery.getRemainderForStorage());
        return remainder;
    }

    @Override
    public void jobStateChange(ICraftingLink link) {
        if (link == null) {
            return;
        }
        if (link.isDone() || link.isCanceled()) {
            this.activeLinks.remove(link);
            // Prune any other finished links
            Iterator<ICraftingLink> it = this.activeLinks.iterator();
            while (it.hasNext()) {
                ICraftingLink existing = it.next();
                if (existing == null || existing.isDone() || existing.isCanceled()) {
                    it.remove();
                }
            }
            if (!this.detached && !this.sequentialQueue.isEmpty() && this.sequentialNextCalc == null) {
                // Defer 2 ticks so CraftingCPUCluster finishes completeJob() + updateCraftingLogic()
                // and flushes any leftover intermediate items back into ME storage before we recalculate.
                this.sequentialSettleTicks = SEQUENTIAL_SETTLE_TICKS;
            }
        }
    }
}
