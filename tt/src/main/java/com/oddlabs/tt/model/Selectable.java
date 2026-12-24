package com.oddlabs.tt.model;

import com.oddlabs.tt.animation.Animated;
import com.oddlabs.tt.model.behaviour.Behaviour;
import com.oddlabs.tt.model.behaviour.Controller;
import com.oddlabs.tt.pathfinder.Occupant;
import com.oddlabs.tt.pathfinder.ScanFilter;
import com.oddlabs.tt.pathfinder.UnitGrid;
import com.oddlabs.tt.player.Player;
import com.oddlabs.tt.util.StateChecksum;
import com.oddlabs.tt.util.Target;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

public abstract class Selectable<T extends Template> extends Model implements Target, Animated, ModelToolTip {
    private final @NonNull Player owner;
    private @Nullable Behaviour current_behaviour;
    private final Abilities abilities = new Abilities(Abilities.NONE);
    private final @NonNull T template;
    private final List<@NonNull Controller> controller_stack = new ArrayList<>();

    private boolean dead;
    private boolean should_decide;
    private Behaviour.@NonNull State last = Behaviour.State.DONE;
    /**
     * Whether the selectable still carries out an order it was given; read only by the GUI, never by the
     * simulation. The default controller gives itself orders only while it is alone on the stack, so its
     * orders never set this.
     */
    private boolean obeying;

    private int grid_x;
    private int grid_y;
    private int layer;

    protected Selectable(@NonNull Player owner, @NonNull T template) {
        super(owner.getWorld());
        this.owner = owner;
        this.template = template;
        this.layer = UnitGrid.LAND;
    }

    public void setLayer(int layer) {
        this.layer = layer;
    }

    public int getLayer() {
        return layer;
    }

    @Override
    public final float getShadowDiameter() {
        return template.getShadowDiameter();
    }

    public final @NonNull T getTemplate() {
        return template;
    }

    public float getDefenseChance() {
        return template.getDefenseChance();
    }

    @Override
    public final float getNoDetailSize() {
        return template.getNoDetailSize();
    }

    public abstract boolean isEnabled();

    public float getHitOffsetZ() {
        return template.getHitOffsetZ(0);
    }

    public final @NonNull Controller getCurrentController() {
        return controller_stack.getLast();
    }

    @NullMarked
    protected final List<Controller> getControllerStack() {
        return controller_stack;
    }

    @Override
    public final void animate(float t) {
        last = current_behaviour.animate(t);
        switch (last) {
            case UNINTERRUPTIBLE -> {
            }
            case INTERRUPTIBLE -> {
                if (should_decide)
                    decide();
            }
            case DONE -> decide();
        }
        doAnimate(t);
        owner.getWorld().updateGlobalChecksum(grid_x + grid_y);
    }

    protected void doAnimate(float t) {
    }

    protected final boolean isBlocking() {
        return current_behaviour.isBlocking();
    }

    public final @Nullable Behaviour getCurrentBehaviour() {
        return current_behaviour;
    }

    public final @NonNull UnitGrid getUnitGrid() {
        return owner.getWorld().getUnitGrid();
    }

    public final void scanVicinity(@NonNull ScanFilter filter) {
        assert !isDead();
        getUnitGrid().scan(filter, getGridX(), getGridY(), UnitGrid.LAND);
        getUnitGrid().scan(filter, getGridX(), getGridY(), UnitGrid.SEA);
    }

    private static boolean isAdjacent(@NonNull UnitGrid unit_grid, int grid_x, int grid_y, @NonNull Occupant occ) {
        return isAdjacent(unit_grid, grid_x, grid_y, occ, UnitGrid.LAND);
    }

    private static boolean isAdjacent(@NonNull UnitGrid unit_grid, int grid_x, int grid_y, @NonNull Occupant occ,
            int layer) {
        for (int x = grid_x - 1; x <= grid_x + 1; x++) {
            for (int y = grid_y - 1; y <= grid_y + 1; y++) {
                if (unit_grid.getOccupant(x, y, layer) == occ) {
                    return true;
                }
            }
        }
        return false;
    }

    public final boolean isCloseEnough(float max_dist, @NonNull Target target) {
        assert !isDead();
        return isCloseEnough(getUnitGrid(), max_dist, getGridX(), getGridY(), target, UnitGrid.LAND);
    }

    public final boolean isCloseEnough(float max_dist, @NonNull Target target, int layer) {
        assert !isDead();
        return isCloseEnough(getUnitGrid(), max_dist, getGridX(), getGridY(), target, layer);
    }

    public static boolean isCloseEnough(@NonNull UnitGrid unit_grid, float max_dist, int grid_x, int grid_y,
            @NonNull Target target) {
        return isCloseEnough(unit_grid, max_dist, grid_x, grid_y, target, UnitGrid.LAND);

    }

    public static boolean isCloseEnough(@NonNull UnitGrid unit_grid, float max_dist, int grid_x, int grid_y,
            @NonNull Target target, int layer) {
        if (max_dist == 0f && target instanceof Occupant occupant) {
            return isAdjacent(unit_grid, grid_x, grid_y, occupant, layer);
        } else {
            int dx = grid_x - target.getGridX();
            int dy = grid_y - target.getGridY();
            int dist_squared = dx * dx + dy * dy;
            float max_dist_squared = max_dist * max_dist;
            return dist_squared <= max_dist_squared;
        }
    }

    @Override
    protected final void register() {
        super.register();
        owner.getWorld().getAnimationManagerGameTime().registerAnimation(this);
        enable();
    }

    private void decide() {
        if (last != Behaviour.State.UNINTERRUPTIBLE) {
            doDecide();
        } else {
            should_decide = true;
        }
    }

    private void doDecide() {
        should_decide = false;
        current_behaviour = null;
        getCurrentController().decide();
    }

    protected final void forceDecide() {
        current_behaviour.forceInterrupted();
        last = Behaviour.State.INTERRUPTIBLE;
        doDecide();
    }

    protected final void setShouldDecide(boolean value) {
        this.should_decide = value;
    }

    public final void pushController(@NonNull Controller controller) {
        assert !isDead();
        controller_stack.add(controller);
        decide();
    }

    public final void pushControllers(@NonNull Controller @NonNull... controllers) {
        assert !isDead();
        controller_stack.addAll(Arrays.asList(controllers));
        decide();
    }

    public final void swapController(@NonNull Controller controller) {
        assert !isDead();
        controller_stack.removeLast();
        pushController(controller);
    }

    public final void popController() {
        assert !isDead();
        controller_stack.removeLast();
        forgetFinishedOrder();
        decide();
    }

    /** Pushes the controller of an order the selectable was given, rather than one it gives itself. */
    public final void pushGivenOrder(@NonNull Controller controller) {
        obeying = true;
        pushController(controller);
    }

    public final boolean isObeyingOrder() {
        return obeying;
    }

    private void forgetFinishedOrder() {
        if (controller_stack.size() == 1) {
            obeying = false;
        }
    }

    public final void setBehaviour(@NonNull Behaviour behaviour) {
        assert !isDead();
        assert last != Behaviour.State.UNINTERRUPTIBLE : "Invalid behaviour state";
        current_behaviour = behaviour;
    }

    public final @NonNull Controller getPrimaryController() {
        assert !isDead();
        return controller_stack.size() > 1 ? controller_stack.get(1) : controller_stack.getFirst(); // Jump over the default controller
    }

    protected final void clearControllerStack() {
        Controller default_controller = controller_stack.getFirst();
        controller_stack.clear();
        controller_stack.add(default_controller);
        obeying = false;
    }

    public final void initTarget(@Nullable Target target, @NonNull Action action, boolean aggressive) {
        assert !isDead();
        owner.getWorld().getNotificationListener().orderReceived(this);
        if (target == null)
            return;
        clearControllerStack();
        obeying = true;
        setTarget(target, action, aggressive);
        // If setTarget pushed nothing, as when a unit is told to target itself, the order is already over.
        forgetFinishedOrder();
    }

    protected abstract void setTarget(@NonNull Target target, @NonNull Action action, boolean aggressive);

    public abstract AttackScanFilter.@NonNull Priority getAttackPriority();

    public abstract int getStatusValue();

    public final @NonNull Abilities getAbilities() {
        return abilities;
    }

    @Override
    public final int getGridX() {
        return grid_x;
    }

    @Override
    public final int getGridY() {
        return grid_y;
    }

    public final int getIslandId() {
        return getUnitGrid().getIslandId(grid_x, grid_y);
    }

    public final void setGridPosition(int grid_x, int grid_y) {
        assert !isDead();
        assert owner.getWorld().getHeightMap().isGridInside(grid_x,
                grid_y) : grid_x + " " + grid_y + " " + this.grid_x + " " + this.grid_y;
        this.grid_x = grid_x;
        this.grid_y = grid_y;
    }

    public final @NonNull Player getOwnerNoCheck() {
        return owner;
    }

    public final @NonNull Player getOwner() {
        return getOwnerNoCheck();
    }

    @Override
    public void remove() {
        super.remove();
        owner.getWorld().getAnimationManagerGameTime().removeAnimation(this);
    }

    @Override
    public final void updateChecksum(@NonNull StateChecksum checksum) {
        /*		checksum.update(getGridX());
        		checksum.update(getGridY());
        		checksum.update(getPositionX());
        		checksum.update(getPositionY());*/
    }

    protected final void disable() {
        owner.getWorld().getNotificationListener().unregisterTarget(this);
        owner.getUnits().remove(this);
    }

    protected final void enable() {
        owner.getWorld().getNotificationListener().registerTarget(this);
        owner.getUnits().add(this);
//(new Throwable()).printStackTrace();
    }

    protected void removeDying() {
        disable();
        dead = true;
    }

    @Override
    public final boolean isDead() {
        return dead;
    }

    public void hit(int damage, float direction_x, float direction_y, @NonNull Player attacker) {
        if (owner.isEnemy(attacker))
            owner.getWorld().getNotificationListener().newAttackNotification(this);
    }


    public static <T extends Template> @NonNull Class<Selectable<T>> genericClass() {
        //noinspection unchecked
        return (Class<Selectable<T>>) (Class<?>) Selectable.class;
    }

    public static <T extends Template> Selectable<T> @NonNull [] newArray(int length) {
        //noinspection unchecked
        return new Selectable[length];
    }

    public static <T extends Template> Selectable<T> @NonNull [] newArray(
            @NonNull Selectable<T> @NonNull... selectables) {
        return selectables;
    }
}
