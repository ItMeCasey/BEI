package com.itmecasey.bei.compat;

import com.itmecasey.bei.Bei;
import com.itmecasey.bei.index.BeiRecipe;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.world.item.ItemStack;

/**
 * Safe multi-bridge dispatcher for optional recipe-viewer plugin bridges (JEI, REI, EMI).
 * Each bridge is loaded by reflection and isolated with its own failure flag: if one bridge is absent
 * or throws, the other bridges and BEI carry on unaffected.
 */
public final class JeiHooks {
    private static final Object UNSET = new Object();

    private static final class Slot {
        final String name;
        final String className;
        Object type = UNSET;
        boolean failed;

        Slot(String name, String className) {
            this.name = name;
            this.className = className;
        }

        synchronized Class<?> bridgeClass() {
            if (type == UNSET) {
                try {
                    type = Class.forName(className, false, JeiHooks.class.getClassLoader());
                } catch (ClassNotFoundException | LinkageError e) {
                    type = null;
                }
            }
            return failed ? null : (Class<?>) type;
        }

        synchronized Object call(String methodName, Class<?>[] types, Object[] args, Object fallback) {
            Class<?> cls = bridgeClass();
            if (cls == null) {
                return fallback;
            }
            try {
                Method method;
                try {
                    method = cls.getMethod(methodName, types);
                } catch (NoSuchMethodException e) {
                    return fallback; // This viewer has no such hook; not a failure.
                }
                return method.invoke(null, args);
            } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
                failed = true;
                Bei.LOGGER.warn("The {} bridge failed and is switched off; BEI continues without it", name, e);
                return fallback;
            }
        }
    }

    private static final Slot JEI = new Slot("JEI", "com.itmecasey.bei.compat.JeiBridge");
    private static final Slot REI = new Slot("REI", "com.itmecasey.bei.compat.ReiBridge");
    private static final Slot EMI = new Slot("EMI", "com.itmecasey.bei.compat.EmiBridge");
    private static final Slot[] ALL = {JEI, REI, EMI};

    private JeiHooks() {
    }

    /** Early SPI bootstrap so mod classes with static viewer references (e.g. REI CategoryIdentifier) initialize safely. */
    public static void initEarly() {
        REI.call("attachInternalsOnce", new Class<?>[0], new Object[0], null);
    }

    public static void loadOnce() {
        for (Slot slot : ALL) {
            slot.call("loadOnce", new Class<?>[0], new Object[0], null);
        }
    }

    /** Where the browser panel may start on this screen: pushed right by areas any plugin keeps clear. */
    public static int extraRight(Object screen, int guiRight) {
        int right = guiRight;
        for (Slot slot : ALL) {
            int r = (Integer) slot.call("extraRight", new Class<?>[] {Object.class, int.class},
                    new Object[] {screen, guiRight}, guiRight);
            right = Math.max(right, r);
        }
        return right;
    }

    /** Where the left-side bookmarks panel must stop on this screen: pushed left by areas any plugin keeps clear. */
    public static int extraLeft(Object screen, int guiLeft) {
        int left = guiLeft;
        for (Slot slot : ALL) {
            int l = (Integer) slot.call("extraLeft", new Class<?>[] {Object.class, int.class},
                    new Object[] {screen, guiLeft}, guiLeft);
            left = Math.min(left, l);
        }
        return left;
    }

    /** A click on a machine screen that lands on a plugin's recipe click area opens that category's recipes. */
    public static boolean clickAreas(Object screen, int guiLeft, int guiTop, double mouseX, double mouseY) {
        for (Slot slot : ALL) {
            if ((Boolean) slot.call("clickAreas",
                    new Class<?>[] {Object.class, int.class, int.class, double.class, double.class},
                    new Object[] {screen, guiLeft, guiTop, mouseX, mouseY}, Boolean.FALSE)) {
                return true;
            }
        }
        return false;
    }

    /** Drop targets for a dragged item on this screen, aggregated across all active bridges. */
    @SuppressWarnings("unchecked")
    public static List<GhostTarget> ghostTargets(Object screen, ItemStack stack) {
        List<GhostTarget> out = new ArrayList<>();
        for (Slot slot : ALL) {
            List<GhostTarget> part = (List<GhostTarget>) slot.call("ghostTargets",
                    new Class<?>[] {Object.class, ItemStack.class}, new Object[] {screen, stack}, List.of());
            if (part != null && !part.isEmpty()) {
                out.addAll(part);
            }
        }
        return out;
    }

    /** Runs all bridges again; the game's recipes just arrived. */
    public static void reload() {
        for (Slot slot : ALL) {
            slot.call("reload", new Class<?>[0], new Object[0], null);
        }
    }

    /** Recipes contributed by JEI, then REI, then EMI, deduplicating identical recipe IDs/categories across bridges. */
    @SuppressWarnings("unchecked")
    public static List<BeiRecipe> contribute() {
        List<BeiRecipe> out = new ArrayList<>();
        Set<String> seenIds = new HashSet<>();
        for (Slot slot : ALL) {
            List<BeiRecipe> part = (List<BeiRecipe>) slot.call("contribute", new Class<?>[0], new Object[0], List.of());
            if (part == null || part.isEmpty()) {
                continue;
            }
            for (BeiRecipe recipe : part) {
                String key = (recipe.type() == null ? "" : recipe.type()) + "|" + recipe.id();
                if (seenIds.add(key)) {
                    out.add(recipe);
                }
            }
        }
        return out;
    }

    /** The game recipe as a plugin's category extension lays it out, or null when no extension covers it. */
    public static BeiRecipe extended(Object holder, BeiRecipe current) {
        if (current == null) {
            return null;
        }
        for (Slot slot : ALL) {
            BeiRecipe ext = (BeiRecipe) slot.call("extended",
                    new Class<?>[] {Object.class, BeiRecipe.class}, new Object[] {holder, current}, null);
            if (ext != null) {
                return ext;
            }
        }
        return null;
    }

    public static BeiRecipe extendedById(String id, BeiRecipe current) {
        if (current == null) {
            return null;
        }
        for (Slot slot : ALL) {
            BeiRecipe ext = (BeiRecipe) slot.call("extendedById",
                    new Class<?>[] {String.class, BeiRecipe.class}, new Object[] {id, current}, null);
            if (ext != null) {
                return ext;
            }
        }
        return null;
    }

    public static boolean handlesRecipeType(String recipeType) {
        for (Slot slot : ALL) {
            if ((Boolean) slot.call("handlesRecipeType", new Class<?>[] {String.class},
                    new Object[] {recipeType}, Boolean.FALSE)) {
                return true;
            }
        }
        return false;
    }

    public static void onDisconnect() {
        for (Slot slot : ALL) {
            slot.call("onRuntimeUnavailable", new Class<?>[0], new Object[0], null);
        }
    }
}
