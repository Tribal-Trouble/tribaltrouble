package com.oddlabs.tt.model;

import com.oddlabs.tt.landscape.HeightMap;
import com.oddlabs.tt.landscape.World;
import com.oddlabs.tt.pathfinder.UnitGrid;
import com.oddlabs.tt.procedural.Landscape;
import com.oddlabs.tt.render.SpriteKey;
import com.oddlabs.tt.util.BoundingBox;
import com.oddlabs.util.LinkedList;
import org.jspecify.annotations.NonNull;

import java.util.List;

public abstract class AbstractElementNode<T extends Element<T>> extends BoundingBox {
    private final LinkedList<T> models = new LinkedList<>();

    private int child_count = 0;

    private final AbstractElementNode<T> owner;

    protected AbstractElementNode(AbstractElementNode<T> owner) {
        this.owner = owner;
    }

    protected final int getChildCount() {
        return child_count - models.size();
    }

    protected final AbstractElementNode<T> insertElement(@NonNull T model) {
        checkBoundsZ(model.bmin_z);
        checkBoundsZ(model.bmax_z);
        return doInsertElement(model);
    }

    protected abstract AbstractElementNode<T> doInsertElement(T model);

    public final void removeElement(@NonNull T model) {
        models.remove(model);
    }

    protected final void incElementCount() {
        child_count++;
    }

    protected final AbstractElementNode<T> reinsertElement(@NonNull T model) {
        child_count--;
        assert child_count >= 0;
        if (contains(model) || owner == null) {
            return insertElement(model);
        } else {
            return owner.reinsertElement(model);
        }
    }

    private int getDepth() {
        if (owner != null)
            return 1 + owner.getDepth();
        else
            return 0;
    }

    protected final @NonNull AbstractElementNode<T> addElement(@NonNull T model) {
        models.addLast(model);
        return this;
    }

    public static <T extends Element<T>> @NonNull AbstractElementNode<T> newRoot(@NonNull HeightMap heightmap) {
        AbstractElementNode<T> root = new ElementNode<>(null, heightmap.getGridUnitsPerWorld(), 0, 0);
        return root;
    }

    public static void buildSupplies(@NonNull World world, @NonNull List<int[]> iron_positions,
            @NonNull List<int[]> rock_positions, List<List<float[]>> plants,
            Landscape.@NonNull TerrainType terrain) {
        buildRockSupplies(world, rock_positions);
        buildIronSupplies(world, iron_positions);
        addPlants(world, plants, terrain);
    }

    private static void buildRockSupplies(@NonNull World world, @NonNull List<int[]> positions) {
        SpriteKey[] sprite_renderers = world.getLandscapeResources().getRockFragments();
        int num_supplies = positions.size();
        IO.println("num_rocks = " + num_supplies);
        for (int i = 0; i < num_supplies; i++) {
            int[] coords = positions.get(i);
            int grid_x = coords[0];
            int grid_y = coords[1];
            float x = UnitGrid.coordinateFromGrid(grid_x) + (world.getRandom().nextFloat() - .5f);
            float y = UnitGrid.coordinateFromGrid(grid_y) + (world.getRandom().nextFloat() - .5f);
            float rotation = world.getRandom().nextFloat() * 360f;
            new RockSupply(world, sprite_renderers[i % sprite_renderers.length], 2f, grid_x, grid_y, x, y, rotation,
                    true);
        }
    }

    private static void buildIronSupplies(@NonNull World world, @NonNull List<int[]> positions) {
        SpriteKey[] sprite_renderers = world.getLandscapeResources().getIronFragments();
        int num_supplies = positions.size();
        IO.println("num_iron = " + num_supplies);
        for (int i = 0; i < num_supplies; i++) {
            int[] coords = positions.get(i);
            int grid_x = coords[0];
            int grid_y = coords[1];
            float x = UnitGrid.coordinateFromGrid(grid_x) + (world.getRandom().nextFloat() - .5f);
            float y = UnitGrid.coordinateFromGrid(grid_y) + (world.getRandom().nextFloat() - .5f);
            float rotation = world.getRandom().nextFloat() * 360f;
            new IronSupply(world, sprite_renderers[i % sprite_renderers.length], 2f, grid_x, grid_y, x, y, rotation,
                    true);
        }
    }

    private static void addPlants(@NonNull World world, List<List<float[]>> plants,
            Landscape.@NonNull TerrainType terrain) {
        int num_plants = 0;
        for (int t = 0; t < plants.size(); t++) {
            List<float[]> positions = plants.get(t);
            num_plants += positions.size();
            for (float[] position : positions) {
                float dir_x = world.getRandom().nextFloat();
                float dir_y = world.getRandom().nextFloat();
                float len_sqr = dir_x * dir_x + dir_y * dir_y;
                if (len_sqr < .001) {
                    dir_x = 1f;
                    dir_y = 0f;
                } else {
                    float inv_len = 1f / (float) Math.sqrt(len_sqr);
                    dir_x *= inv_len;
                    dir_y *= inv_len;
                }
                new Plants(world, position[0], position[1], dir_x, dir_y,
                        world.getLandscapeResources().getPlants()[terrain.ordinal()][t], 2, 0.6f);
            }
        }
        IO.println("num_plants = " + num_plants);
    }

    public abstract void visit(ElementNodeVisitor<T> visitor);

    public final void visitElements(@NonNull ElementNodeVisitor<T> visitor) {
        T model = models.getFirst();
        while (model != null) {
            visitor.visit(model);
            model = model.getNext();
        }
    }
}
